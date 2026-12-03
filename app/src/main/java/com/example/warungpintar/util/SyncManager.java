package com.example.warungpintar.util;

import android.os.Handler;
import android.os.Looper;
import com.example.warungpintar.data.DataStore;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.Locale;
import java.util.TreeMap;
import org.json.JSONArray;
import org.json.JSONObject;

/*
 * SyncManager : login ke server Better Auth + sinkronisasi dua arah dengan penggabungan per-record.
 * (cermin web/js/dataStore.js dan server/src/merge.ts)
 *
 * IDE UTAMA
 *  - Produk   : id = nama ternormalisasi; pemenang = updatedAt terbaru; dihapus = tombstone.
 *  - Log stok : id = waktu|produk|jenis|jumlah|catatan; gabungan (union).
 *  - Transaksi: id = nota|produk|jumlah|metode; gabungan (union) -> transaksi satu perangkat TIDAK pernah hilang.
 *  - Stok     : dihitung = baseStock + total delta log setelah baseAt (bukan disalin mentah).
 *  - Array lama DataStore tidak diubah bentuknya: perubahan lokal dideteksi dengan MEMBANDINGKAN array
 *    dengan catatan terakhir (metadata "sync_meta" di SharedPreferences).
 */
public class SyncManager {

    // Alamat server. Emulator Android: 10.0.2.2 = komputer Anda. HP asli: ganti dengan IP LAN komputer / alamat hosting (https).
    public static final String SERVER_URL = "http://10.0.2.2:3000";
    private static final long POLL_MS = 4000;   // pengecekan otomatis tiap 4 detik saat layar aktif

    public interface Callback { void onResult(String error); }   // error "" = berhasil

    private static final Handler main = new Handler(Looper.getMainLooper());
    private static boolean busy = false, dirty = false, polling = false;
    private static String state = "idle";   // idle | busy | ok | offline | expired
    private static long lastSyncAt = 0;
    private static Runnable dataListener = null, statusListener = null;

    // ===============================================================
    // TOKEN & HTTP
    // ===============================================================
    public static String getToken() {
        return DataStore.getPrefs() == null ? "" : DataStore.getPrefs().getString("auth_token", "");
    }

    // APA FUNGSI : satu panggilan HTTP ke server. Hasil: {kodeStatus, isiJawaban, tokenBaruDariHeader}.
    // CARA KERJA : HttpURLConnection; token Bearer dipasang di header Authorization; wajib dipanggil dari Thread.
    private static String[] http(String method, String path, String body) throws Exception {
        HttpURLConnection con = (HttpURLConnection) new URL(SERVER_URL + path).openConnection();
        con.setRequestMethod(method);
        con.setConnectTimeout(12000);
        con.setReadTimeout(15000);
        con.setRequestProperty("Content-Type", "application/json");
        String token = getToken();
        if (!token.isEmpty()) { con.setRequestProperty("Authorization", "Bearer " + token); }
        if (body != null) {
            con.setDoOutput(true);
            OutputStream out = con.getOutputStream();
            out.write(body.getBytes("UTF-8"));
            out.close();
        }
        int code = con.getResponseCode();
        InputStream in = code >= 400 ? con.getErrorStream() : con.getInputStream();
        StringBuilder sb = new StringBuilder();
        if (in != null) {
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, "UTF-8"));
            String line;
            while ((line = reader.readLine()) != null) { sb.append(line); }
            reader.close();
        }
        String newToken = con.getHeaderField("set-auth-token");
        return new String[]{"" + code, sb.toString(), newToken == null ? "" : newToken};
    }

    // Menerjemahkan kode error Better Auth menjadi kalimat Indonesia (sama dengan web/js/auth.js)
    private static String errorText(String body) {
        try {
            JSONObject o = new JSONObject(body);
            String code = o.optString("code", "");
            if (code.contains("ALREADY_TAKEN") || code.contains("USER_ALREADY_EXISTS")) { return "Username sudah terdaftar! Silakan gunakan tab Masuk untuk login."; }
            if (code.contains("INVALID_USERNAME_OR_PASSWORD") || code.contains("INVALID_PASSWORD")) { return "Username atau kata sandi salah."; }
            if (code.contains("PASSWORD_TOO_SHORT")) { return "Kata sandi minimal 6 karakter."; }
            if (code.contains("USERNAME_IS_INVALID") || code.contains("USERNAME_TOO")) { return "Username 3-20 karakter: huruf kecil, angka, _ . atau -"; }
            return o.optString("message", "Terjadi kesalahan.");
        } catch (Exception e) {
            return "Terjadi kesalahan.";
        }
    }

    // ===============================================================
    // LOGIN / DAFTAR / KELUAR  (/api/auth/sign-in/username, /sign-up/email, /sign-out)
    // ===============================================================
    public static void signIn(String rawUser, String password, Callback callback) {
        final String user = rawUser.trim().toLowerCase(Locale.ROOT);
        authRequest("/api/auth/sign-in/username", "{\"username\":" + JSONObject.quote(user) + ",\"password\":" + JSONObject.quote(password) + "}", user, callback);
    }

    // Email diturunkan dari username bila pengguna tidak punya (username@warungpintar.local)
    public static void signUp(String rawUser, String password, Callback callback) {
        final String user = rawUser.trim().toLowerCase(Locale.ROOT);
        authRequest("/api/auth/sign-up/email", "{\"email\":" + JSONObject.quote(user + "@warungpintar.local") + ",\"password\":" + JSONObject.quote(password)
                + ",\"name\":" + JSONObject.quote(user) + ",\"username\":" + JSONObject.quote(user) + "}", user, callback);
    }

    // APA FUNGSI : kerangka login & daftar. Thread kirim permintaan -> ambil token -> main thread membuka sesi.
    private static void authRequest(final String path, final String body, final String user, final Callback callback) {
        new Thread(() -> {
            String error = "";
            String token = "";
            try {
                String[] r = http("POST", path, body);
                if (!r[0].startsWith("2")) { error = errorText(r[1]); }
                else {
                    token = r[2];
                    if (token.isEmpty()) { token = new JSONObject(r[1]).optString("token", ""); }
                    if (token.isEmpty()) { error = "Server tidak mengirim token."; }
                }
            } catch (Exception e) {
                error = "Tidak dapat terhubung ke server. Periksa internet / alamat server.";
            }
            final String finalError = error;
            final String finalToken = token;
            main.post(() -> {
                if (finalError.isEmpty()) {
                    DataStore.getPrefs().edit().putString("auth_token", finalToken).apply();   // token disimpan di penyimpanan privat aplikasi
                    DataStore.startSession(user);
                    requestSync();
                }
                callback.onResult(finalError);
            });
        }).start();
    }

    // Keluar: hapus token lokal lebih dulu, lalu beri tahu server (tidak menunggu hasilnya)
    public static void signOut() {
        final String token = getToken();
        if (DataStore.getPrefs() != null) { DataStore.getPrefs().edit().remove("auth_token").apply(); }
        stopPolling();
        busy = false; dirty = false; state = "idle"; lastSyncAt = 0;
        if (token.isEmpty()) { return; }
        new Thread(() -> {
            try {
                HttpURLConnection con = (HttpURLConnection) new URL(SERVER_URL + "/api/auth/sign-out").openConnection();
                con.setRequestMethod("POST");
                con.setRequestProperty("Content-Type", "application/json");
                con.setRequestProperty("Authorization", "Bearer " + token);
                con.setDoOutput(true);
                con.getOutputStream().write("{}".getBytes("UTF-8"));
                con.getResponseCode();
            } catch (Exception e) { /* offline: token lokal sudah dihapus */ }
        }).start();
    }

    // ===============================================================
    // STATUS, PENDENGAR, POLLING 4 DETIK
    // ===============================================================
    public static void setListeners(Runnable onDataChanged, Runnable onStatusChanged) { dataListener = onDataChanged; statusListener = onStatusChanged; }
    public static void clearListeners() { dataListener = null; statusListener = null; }

    // Teks lencana: Tersinkron • Baru saja | Menyinkronkan... | Mode Offline - Menunggu Koneksi
    public static String statusText() {
        if (state.equals("busy")) { return "Menyinkronkan..."; }
        if (state.equals("offline")) { return "Mode Offline - Menunggu Koneksi"; }
        if (state.equals("expired")) { return "Sesi berakhir - silakan masuk lagi"; }
        if (lastSyncAt == 0) { return "Belum tersinkron"; }
        long d = (System.currentTimeMillis() - lastSyncAt) / 1000;
        return "Tersinkron • " + (d < 10 ? "Baru saja" : (d < 60 ? d + " detik lalu" : (d / 60) + " menit lalu"));
    }
    private static void setState(String s) {
        state = s;
        if (statusListener != null) { statusListener.run(); }
    }

    private static final Runnable pollTask = new Runnable() {
        public void run() {
            if (!polling) { return; }
            runSync();
            if (statusListener != null) { statusListener.run(); }
            main.postDelayed(this, POLL_MS);
        }
    };
    // Dipanggil di onResume layar: sinkron langsung + ulang tiap 4 detik. Berhenti di onPause.
    public static void startPolling() {
        if (polling) { return; }
        polling = true;
        main.post(pollTask);
    }
    public static void stopPolling() { polling = false; main.removeCallbacks(pollTask); }

    // Dipanggil setiap data lokal berubah (lewat DataStore.saveCounters). Ditunda 250 ms agar 3 penyimpanan
    // dalam satu penjualan menjadi satu sinkron.
    private static final Runnable syncTask = new Runnable() { public void run() { runSync(); } };
    public static void requestSync() {
        main.removeCallbacks(syncTask);
        main.postDelayed(syncTask, 250);
    }

    // ===============================================================
    // SINKRONISASI: TARIK DULU -> GABUNG -> DORONG -> TERAPKAN
    // ===============================================================
    private static void runSync() {
        if (getToken().isEmpty() || DataStore.loggedInUser.isEmpty()) { return; }
        if (busy) { dirty = true; return; }
        busy = true;
        setState("busy");
        final JSONObject local;
        try { local = buildLocalPayload(); } catch (Exception e) { busy = false; setState("offline"); return; }
        new Thread(() -> {
            String failure = "";
            JSONObject result = null;
            try {
                String[] r = http("GET", "/api/store/sync", null);
                if (r[0].equals("401")) { throw new SecurityException("expired"); }
                if (!r[0].startsWith("2")) { throw new Exception("http " + r[0]); }
                JSONObject server = new JSONObject(r[1]).getJSONObject("payload");
                JSONObject merged = merge(local, server);
                result = server;
                if (!signature(merged).equals(signature(merge(server, emptyPayload())))) {   // ada yang baru -> kirim gabungannya
                    JSONObject body = new JSONObject();
                    body.put("payload", merged);
                    String[] p = http("POST", "/api/store/sync", body.toString());
                    if (!p[0].startsWith("2")) { throw new Exception("http " + p[0]); }
                    result = new JSONObject(p[1]).getJSONObject("payload");
                }
            } catch (SecurityException e) {
                failure = "expired";
            } catch (Exception e) {
                failure = "offline";
            }
            final String fFailure = failure;
            final JSONObject fResult = result;
            main.post(() -> finishSync(fFailure, fResult));
        }).start();
    }

    // APA FUNGSI : menerapkan jawaban server. Digabung lagi dengan data lokal TERBARU (kalau pengguna baru saja
    //              menjual sesuatu saat sinkron berjalan, perubahan itu tidak hilang).
    private static void finishSync(String failure, JSONObject serverPayload) {
        busy = false;
        if (!failure.isEmpty()) {
            if (failure.equals("expired")) { DataStore.getPrefs().edit().remove("auth_token").apply(); }
            setState(failure);
            return;
        }
        try {
            JSONObject nowLocal = buildLocalPayload();
            JSONObject merged = merge(nowLocal, serverPayload);
            boolean changed = !signature(merged).equals(signature(nowLocal));
            if (changed) { applyToArrays(merged); }
            lastSyncAt = System.currentTimeMillis();
            setState("ok");
            if (changed && dataListener != null) { dataListener.run(); }
        } catch (Exception e) {
            setState("offline");
        }
        if (dirty) { dirty = false; runSync(); }
    }

    // ===============================================================
    // PAYLOAD JSON v2 + PENGGABUNGAN (salinan server/src/merge.ts)
    // ===============================================================
    private static JSONObject emptyPayload() {
        try {
            JSONObject o = new JSONObject();
            o.put("v", 2); o.put("products", new JSONArray()); o.put("movements", new JSONArray()); o.put("transactions", new JSONArray());
            o.put("counters", new JSONObject().put("nextSku", 1001));
            return o;
        } catch (Exception e) { return new JSONObject(); }
    }

    // Kunci produk: nama, huruf kecil, spasi ganda dirapikan
    public static String keyOf(String name) { return name.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " "); }

    // "22/11/2026, 17.33.05" -> milidetik (detik dibulatkan ke bawah)
    private static long parseTime(String t) {
        try {
            Calendar c = Calendar.getInstance();
            c.set(Integer.parseInt(t.substring(6, 10)), Integer.parseInt(t.substring(3, 5)) - 1, Integer.parseInt(t.substring(0, 2)),
                    Integer.parseInt(t.substring(12, 14)), Integer.parseInt(t.substring(15, 17)), Integer.parseInt(t.substring(18, 20)));
            c.set(Calendar.MILLISECOND, 0);
            return c.getTimeInMillis();
        } catch (Exception e) { return 0; }
    }

    // APA FUNGSI : menggabungkan dua payload (aturan identik dengan server). Hasil selalu berurutan tetap.
    private static JSONObject merge(JSONObject a, JSONObject b) {
        try {
            TreeMap<String, JSONObject> products = new TreeMap<String, JSONObject>();
            TreeMap<String, JSONObject> movements = new TreeMap<String, JSONObject>();
            TreeMap<String, JSONObject> trx = new TreeMap<String, JSONObject>();
            JSONObject[] both = {a, b};
            for (int s = 0; s < 2; s++) {
                JSONArray ps = both[s].optJSONArray("products");
                for (int i = 0; ps != null && i < ps.length(); i++) {
                    JSONObject p = ps.getJSONObject(i), old = products.get(p.getString("id"));
                    if (old == null || p.optLong("updatedAt") > old.optLong("updatedAt")
                            || (p.optLong("updatedAt") == old.optLong("updatedAt") && p.optBoolean("deleted") && !old.optBoolean("deleted"))) { products.put(p.getString("id"), p); }
                }
                JSONArray ms = both[s].optJSONArray("movements");
                for (int i = 0; ms != null && i < ms.length(); i++) { JSONObject m = ms.getJSONObject(i); if (!movements.containsKey(m.getString("id"))) { movements.put(m.getString("id"), m); } }
                JSONArray ts = both[s].optJSONArray("transactions");
                for (int i = 0; ts != null && i < ts.length(); i++) { JSONObject t = ts.getJSONObject(i); if (!trx.containsKey(t.getString("id"))) { trx.put(t.getString("id"), t); } }
            }
            JSONObject out = emptyPayload();
            for (JSONObject p : products.values()) { out.getJSONArray("products").put(p); }
            out.put("movements", sortedByTs(movements));
            out.put("transactions", sortedByTs(trx));
            out.put("counters", new JSONObject().put("nextSku", Math.max(
                    a.optJSONObject("counters") == null ? 1001 : a.getJSONObject("counters").optInt("nextSku", 1001),
                    b.optJSONObject("counters") == null ? 1001 : b.getJSONObject("counters").optInt("nextSku", 1001))));
            return out;
        } catch (Exception e) { return emptyPayload(); }
    }

    // Urut berdasarkan ts lalu id (sama dengan server)
    private static JSONArray sortedByTs(TreeMap<String, JSONObject> map) {
        ArrayList<JSONObject> list = new ArrayList<JSONObject>(map.values());
        Collections.sort(list, new Comparator<JSONObject>() {
            public int compare(JSONObject x, JSONObject y) {
                long d = x.optLong("ts") - y.optLong("ts");
                if (d != 0) { return d < 0 ? -1 : 1; }
                return x.optString("id").compareTo(y.optString("id"));
            }
        });
        JSONArray arr = new JSONArray();
        for (JSONObject o : list) { arr.put(o); }
        return arr;
    }

    // Tanda tangan ringkas untuk membandingkan dua payload
    private static String signature(JSONObject pl) {
        StringBuilder sb = new StringBuilder();
        try {
            JSONArray ps = pl.getJSONArray("products");
            for (int i = 0; i < ps.length(); i++) {
                JSONObject p = ps.getJSONObject(i);
                sb.append(p.getString("id")).append(':').append(p.optLong("updatedAt")).append(':').append(p.optBoolean("deleted") ? 1 : 0).append(':').append(p.optLong("baseStock")).append(':').append(p.optLong("baseAt")).append(';');
            }
            sb.append('|');
            JSONArray ms = pl.getJSONArray("movements");
            for (int i = 0; i < ms.length(); i++) { sb.append(ms.getJSONObject(i).getString("id")).append(';'); }
            sb.append('|');
            JSONArray ts = pl.getJSONArray("transactions");
            for (int i = 0; i < ts.length(); i++) { sb.append(ts.getJSONObject(i).getString("id")).append(';'); }
            sb.append('|').append(pl.getJSONObject("counters").optInt("nextSku", 1001));
        } catch (Exception e) { sb.append("?"); }
        return sb.toString();
    }

    // Stok = baseStock + delta log (produk ini) setelah baseAt
    private static long computeStock(JSONObject p, JSONArray moves) throws Exception {
        long s = p.getLong("baseStock");
        for (int i = 0; i < moves.length(); i++) {
            JSONObject m = moves.getJSONObject(i);
            if (m.getString("pid").equals(p.getString("id")) && m.getLong("ts") > p.getLong("baseAt")) { s += m.getLong("delta"); }
        }
        return s;
    }

    // ===============================================================
    // METADATA SINKRON (updatedAt, baseStock, baseAt, tombstone) per akun
    // ===============================================================
    private static String metaKey() { return "sync_meta_" + DataStore.loggedInUser; }
    private static JSONObject loadMeta() {
        try { return new JSONObject(DataStore.getPrefs().getString(metaKey(), "{\"prod\":{},\"tomb\":{}}")); }
        catch (Exception e) { try { return new JSONObject("{\"prod\":{},\"tomb\":{}}"); } catch (Exception e2) { return new JSONObject(); } }
    }
    private static void saveMeta(JSONObject meta) { DataStore.getPrefs().edit().putString(metaKey(), meta.toString()).apply(); }

    private static JSONObject productJson(String key, JSONObject m, boolean deleted, long updatedAt) throws Exception {
        JSONObject p = new JSONObject();
        p.put("id", key); p.put("name", m.optString("name")); p.put("category", m.optString("category")); p.put("emoji", m.optString("emoji"));
        p.put("sku", m.optInt("sku")); p.put("cost", m.optLong("cost")); p.put("sell", m.optLong("sell"));
        p.put("baseStock", m.optLong("baseStock")); p.put("baseAt", m.optLong("baseAt")); p.put("updatedAt", updatedAt); p.put("deleted", deleted);
        return p;
    }

    // ===============================================================
    // DATA LOKAL (array DataStore) -> PAYLOAD
    //  Cara mendeteksi perubahan: bandingkan dengan metadata terakhir.
    //   - produk baru            -> updatedAt = sekarang, baseStock = stok sekarang
    //   - data produk berubah    -> updatedAt = sekarang
    //   - stok != hitungan log   -> dianggap edit stok manual: baseStock = stok sekarang, baseAt = sekarang
    //   - produk hilang          -> tombstone (dihapus) dengan waktu sekarang
    // ===============================================================
    private static JSONObject buildLocalPayload() throws Exception {
        JSONObject meta = loadMeta(), prod = meta.getJSONObject("prod"), tomb = meta.getJSONObject("tomb");
        long now = System.currentTimeMillis();
        JSONArray moves = new JSONArray();
        for (int i = 0; i < DataStore.movementCount; i++) {
            JSONObject m = new JSONObject();
            String key = keyOf(DataStore.moveProductNames[i]);
            long qty = DataStore.moveQuantities[i];
            m.put("id", DataStore.moveTimes[i] + "|" + key + "|" + DataStore.moveTypes[i] + "|" + qty + "|" + DataStore.moveNotes[i]);
            m.put("ts", parseTime(DataStore.moveTimes[i])); m.put("time", DataStore.moveTimes[i]); m.put("pid", key);
            m.put("name", DataStore.moveProductNames[i]); m.put("type", DataStore.moveTypes[i]); m.put("qty", qty);
            m.put("delta", DataStore.moveTypes[i].equals("Masuk") ? qty : -qty); m.put("note", DataStore.moveNotes[i]);
            moves.put(m);
        }
        JSONArray prods = new JSONArray();
        ArrayList<String> seen = new ArrayList<String>();
        for (int i = 0; i < DataStore.productCount; i++) {
            String key = keyOf(DataStore.productNames[i]);
            seen.add(key);
            JSONObject m = prod.optJSONObject(key);
            boolean isNew = (m == null);
            if (isNew) { m = new JSONObject(); }
            boolean changed = isNew || !m.optString("name").equals(DataStore.productNames[i]) || !m.optString("category").equals(DataStore.productCategories[i])
                    || !m.optString("emoji").equals(DataStore.productEmojis[i]) || m.optLong("cost") != DataStore.costPrices[i]
                    || m.optLong("sell") != DataStore.sellPrices[i] || m.optInt("sku") != DataStore.productSkus[i];
            if (changed) {
                m.put("name", DataStore.productNames[i]); m.put("category", DataStore.productCategories[i]); m.put("emoji", DataStore.productEmojis[i]);
                m.put("cost", DataStore.costPrices[i]); m.put("sell", DataStore.sellPrices[i]); m.put("sku", DataStore.productSkus[i]);
                m.put("updatedAt", now);
            }
            if (isNew) { m.put("baseStock", DataStore.stocks[i]); m.put("baseAt", now); }
            else {
                JSONObject probe = productJson(key, m, false, 0);
                if (computeStock(probe, moves) != DataStore.stocks[i]) { m.put("baseStock", DataStore.stocks[i]); m.put("baseAt", now); m.put("updatedAt", now); }
            }
            prod.put(key, m);
            tomb.remove(key);
            prods.put(productJson(key, m, false, m.optLong("updatedAt")));
        }
        // produk yang ada di catatan tetapi sudah tidak ada di array = dihapus pengguna
        ArrayList<String> gone = new ArrayList<String>();
        Iterator<String> it = prod.keys();
        while (it.hasNext()) { String k = it.next(); if (!seen.contains(k)) { gone.add(k); } }
        for (String k : gone) {
            JSONObject m = prod.getJSONObject(k);
            m.put("updatedAt", now); tomb.put(k, m); prod.remove(k);
        }
        Iterator<String> tk = tomb.keys();
        while (tk.hasNext()) { String k = tk.next(); JSONObject m = tomb.getJSONObject(k); prods.put(productJson(k, m, true, m.optLong("updatedAt"))); }
        saveMeta(meta);

        JSONArray trx = new JSONArray();
        for (int i = 0; i < DataStore.transactionCount; i++) {
            JSONObject t = new JSONObject();
            String key = keyOf(DataStore.trxProductNames[i]);
            t.put("id", DataStore.trxNotaIds[i] + "|" + key + "|" + DataStore.trxQuantities[i] + "|" + DataStore.trxMethods[i]);
            t.put("notaId", DataStore.trxNotaIds[i]); t.put("trxNo", DataStore.trxNumbers[i]); t.put("ts", parseTime(DataStore.trxDateTimes[i]));
            t.put("time", DataStore.trxDateTimes[i]); t.put("day", DataStore.trxDayNumbers[i]); t.put("month", DataStore.trxMonthKeys[i]);
            t.put("pid", key); t.put("name", DataStore.trxProductNames[i]); t.put("qty", DataStore.trxQuantities[i]);
            t.put("revenue", DataStore.trxRevenues[i]); t.put("profit", DataStore.trxProfits[i]); t.put("method", DataStore.trxMethods[i]); t.put("paid", DataStore.trxPaidAmounts[i]);
            trx.put(t);
        }
        JSONObject raw = emptyPayload();
        raw.put("products", prods); raw.put("movements", moves); raw.put("transactions", trx);
        raw.put("counters", new JSONObject().put("nextSku", DataStore.nextSku));
        return merge(raw, emptyPayload());   // merge = merapikan + mengurutkan
    }

    // ===============================================================
    // PAYLOAD GABUNGAN -> ARRAY DataStore (+ perbarui metadata)
    // ===============================================================
    private static void applyToArrays(JSONObject merged) throws Exception {
        // foto produk hanya ada di HP ini: ingat berdasarkan kunci produk, kembalikan setelah array ditulis ulang
        ArrayList<String> oldKeys = new ArrayList<String>(), oldUris = new ArrayList<String>();
        for (int i = 0; i < DataStore.productCount; i++) { oldKeys.add(keyOf(DataStore.productNames[i])); oldUris.add(DataStore.productImageUris[i]); }
        JSONObject meta = new JSONObject("{\"prod\":{},\"tomb\":{}}"), prod = meta.getJSONObject("prod"), tomb = meta.getJSONObject("tomb");
        JSONArray moves = merged.getJSONArray("movements");
        DataStore.beginBulk();
        JSONArray ps = merged.getJSONArray("products");
        for (int i = 0; i < ps.length(); i++) {
            JSONObject p = ps.getJSONObject(i);
            if (p.optBoolean("deleted")) { tomb.put(p.getString("id"), p); continue; }
            int at = oldKeys.indexOf(p.getString("id"));
            DataStore.bulkAddProduct(p.getString("name"), p.optString("category", "Lainnya"), p.optString("emoji", "📦"), at >= 0 ? oldUris.get(at) : "",
                    p.optInt("sku"), p.optLong("cost"), p.optLong("sell"), computeStock(p, moves));
            prod.put(p.getString("id"), p);
        }
        for (int i = 0; i < moves.length(); i++) {
            JSONObject m = moves.getJSONObject(i);
            DataStore.bulkAddMovement(m.getString("time"), m.getString("name"), m.getString("type"), m.getLong("qty"), m.optString("note"));
        }
        JSONArray ts = merged.getJSONArray("transactions");
        ArrayList<String> notas = new ArrayList<String>();   // nomor transaksi = urutan nota unik
        for (int i = 0; i < ts.length(); i++) {
            JSONObject t = ts.getJSONObject(i);
            if (!notas.contains(t.getString("notaId"))) { notas.add(t.getString("notaId")); }
            DataStore.bulkAddTransaction(notas.indexOf(t.getString("notaId")) + 1, t.getString("notaId"), t.getString("time"), t.getInt("day"), t.getInt("month"),
                    t.getString("name"), t.getLong("qty"), t.getLong("revenue"), t.getLong("profit"), t.getString("method"), t.getLong("paid"));
        }
        DataStore.endBulk(merged.getJSONObject("counters").optInt("nextSku", 1001), notas.size());
        saveMeta(meta);
    }

    // ===============================================================
    // CADANGAN FILE JSON (format sama dengan web)
    // ===============================================================
    public static String exportJson() {
        try { return new JSONObject().put("app", "WarungPintar").put("payload", buildLocalPayload()).toString(1); }
        catch (Exception e) { return "{}"; }
    }
    // Impor = digabung ke data yang ada (tidak menghapus). Hasil "" = sukses.
    public static String importJson(String text) {
        try {
            JSONObject o = new JSONObject(text);
            if (!"WarungPintar".equals(o.optString("app")) || o.getJSONObject("payload").optInt("v") != 2) { return "File bukan backup WarungPintar."; }
            applyToArrays(merge(buildLocalPayload(), o.getJSONObject("payload")));
            requestSync();
            return "";
        } catch (Exception e) {
            return "File bukan JSON yang valid.";
        }
    }
}
