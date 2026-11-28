package com.warungpintar.desktop;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Arrays;
import javax.swing.SwingUtilities;

/*
 * DataStoreDesktop (cermin DataStore.java Android)
 * APA FUNGSI : menyimpan data toko di array paralel 1D, menyimpan ke file di komputer,
 *              dan sinkron otomatis ke Firebase dengan format teks WARUNGPINTAR_SYNC_V1 yang sama.
 */
public class DataStoreDesktop {

    // Alamat server Firebase (tertanam di kode, pengguna tidak perlu mengetik apa pun)
    public static final String FIREBASE_BASE_URL = "https://warungpintar5-default-rtdb.asia-southeast1.firebasedatabase.app/";

    // ----- Data global: produk -----
    public static String loggedInUser = "";
    public static String[] productNames = new String[500];
    public static String[] productCategories = new String[500];
    public static String[] productEmojis = new String[500];
    public static int[] productSkus = new int[500];
    public static long[] costPrices = new long[500];
    public static long[] sellPrices = new long[500];
    public static long[] stocks = new long[500];
    public static int productCount = 0;
    public static int nextSku = 1001;

    // ----- Data global: log pergerakan stok -----
    public static String[] moveTimes = new String[500];
    public static String[] moveProductNames = new String[500];
    public static String[] moveTypes = new String[500];
    public static long[] moveQuantities = new long[500];
    public static String[] moveNotes = new String[500];
    public static int movementCount = 0;

    // ----- Data global: transaksi (satu baris per barang) -----
    public static int[] trxNumbers = new int[500];
    public static String[] trxNotaIds = new String[500];
    public static String[] trxDateTimes = new String[500];
    public static int[] trxDayNumbers = new int[500];
    public static int[] trxMonthKeys = new int[500];
    public static String[] trxProductNames = new String[500];
    public static long[] trxQuantities = new long[500];
    public static long[] trxRevenues = new long[500];
    public static long[] trxProfits = new long[500];
    public static String[] trxMethods = new String[500];
    public static long[] trxPaidAmounts = new long[500];
    public static int transactionCount = 0;
    public static int lastTrxNumber = 0;

    // ----- Keranjang -----
    public static String[] cartNames = new String[100];
    public static long[] cartQuantities = new long[100];
    public static int cartCount = 0;

    // ----- Status sinkronisasi -----
    public static String syncStatus = "Mode Offline";
    public static Runnable onSyncDone = null;
    private static int uploadTicket = 0;
    private static boolean isImporting = false;

    // ===== Memperbesar array bila penuh (disalin ke array 2x lebih besar) =====
    private static void growProducts() {
        if (productCount < productNames.length) { return; }
        int n = productNames.length * 2;
        productNames = Arrays.copyOf(productNames, n); productCategories = Arrays.copyOf(productCategories, n);
        productEmojis = Arrays.copyOf(productEmojis, n); productSkus = Arrays.copyOf(productSkus, n);
        costPrices = Arrays.copyOf(costPrices, n); sellPrices = Arrays.copyOf(sellPrices, n); stocks = Arrays.copyOf(stocks, n);
    }
    private static void growMovements() {
        if (movementCount < moveTimes.length) { return; }
        int n = moveTimes.length * 2;
        moveTimes = Arrays.copyOf(moveTimes, n); moveProductNames = Arrays.copyOf(moveProductNames, n);
        moveTypes = Arrays.copyOf(moveTypes, n); moveQuantities = Arrays.copyOf(moveQuantities, n); moveNotes = Arrays.copyOf(moveNotes, n);
    }
    private static void growTransactions() {
        if (transactionCount < trxNotaIds.length) { return; }
        int n = trxNotaIds.length * 2;
        trxNumbers = Arrays.copyOf(trxNumbers, n); trxNotaIds = Arrays.copyOf(trxNotaIds, n); trxDateTimes = Arrays.copyOf(trxDateTimes, n);
        trxDayNumbers = Arrays.copyOf(trxDayNumbers, n); trxMonthKeys = Arrays.copyOf(trxMonthKeys, n);
        trxProductNames = Arrays.copyOf(trxProductNames, n); trxQuantities = Arrays.copyOf(trxQuantities, n);
        trxRevenues = Arrays.copyOf(trxRevenues, n); trxProfits = Arrays.copyOf(trxProfits, n);
        trxMethods = Arrays.copyOf(trxMethods, n); trxPaidAmounts = Arrays.copyOf(trxPaidAmounts, n);
    }

    // ===== Menambah data (dipakai layar & proses impor) =====
    public static void addProduct(String name, String category, String emoji, int sku, long cost, long sell, long stock) {
        growProducts();
        productNames[productCount] = name; productCategories[productCount] = category; productEmojis[productCount] = emoji;
        productSkus[productCount] = sku; costPrices[productCount] = cost; sellPrices[productCount] = sell; stocks[productCount] = stock;
        productCount++;
    }
    public static void addMovement(String time, String name, String type, long qty, String note) {
        growMovements();
        moveTimes[movementCount] = time; moveProductNames[movementCount] = name; moveTypes[movementCount] = type;
        moveQuantities[movementCount] = qty; moveNotes[movementCount] = note;
        movementCount++;
    }
    public static void addTransactionLine(int no, String nota, String time, int day, int month, String name, long qty, long rev, long profit, String method, long paid) {
        growTransactions();
        trxNumbers[transactionCount] = no; trxNotaIds[transactionCount] = nota; trxDateTimes[transactionCount] = time;
        trxDayNumbers[transactionCount] = day; trxMonthKeys[transactionCount] = month; trxProductNames[transactionCount] = name;
        trxQuantities[transactionCount] = qty; trxRevenues[transactionCount] = rev; trxProfits[transactionCount] = profit;
        trxMethods[transactionCount] = method; trxPaidAmounts[transactionCount] = paid;
        transactionCount++;
    }

    // ===== Membersihkan teks: "|" ";" dan enter diganti spasi (sama dengan Android) =====
    private static String cleanText(String text) {
        if (text == null) { return ""; }
        return text.replace("|", " ").replace(";", " ").replace("\n", " ").replace("\r", " ");
    }
    private static long toNumber(String text) {
        try { return Long.parseLong(text.trim()); } catch (Exception e) { return 0; }
    }

    // ===== Teks sinkronisasi WARUNGPINTAR_SYNC_V1 (HARUS sama dengan Android & Web) =====
    public static String buildSyncText() {
        StringBuilder t = new StringBuilder("WARUNGPINTAR_SYNC_V1\n===AUTH===\n" + currentPasswordHash + "\n===PRODUCTS===\n");
        for (int i = 0; i < productCount; i++) {
            if (i > 0) { t.append(";;"); }
            t.append(cleanText(productNames[i])).append("||").append(cleanText(productCategories[i])).append("||")
                    .append(cleanText(productEmojis[i])).append("||").append("").append("||").append(productSkus[i]).append("||")
                    .append(costPrices[i]).append("||").append(sellPrices[i]).append("||").append(stocks[i]);
        }
        t.append("\n===MOVEMENTS===\n");
        for (int i = 0; i < movementCount; i++) {
            if (i > 0) { t.append(";;"); }
            t.append(cleanText(moveTimes[i])).append("||").append(cleanText(moveProductNames[i])).append("||").append(moveTypes[i]).append("||")
                    .append(moveQuantities[i]).append("||").append(cleanText(moveNotes[i]));
        }
        t.append("\n===TRANSACTIONS===\n");
        for (int i = 0; i < transactionCount; i++) {
            if (i > 0) { t.append(";;"); }
            t.append(trxNumbers[i]).append("||").append(trxNotaIds[i]).append("||").append(cleanText(trxDateTimes[i])).append("||")
                    .append(trxDayNumbers[i]).append("||").append(trxMonthKeys[i]).append("||").append(cleanText(trxProductNames[i])).append("||")
                    .append(trxQuantities[i]).append("||").append(trxRevenues[i]).append("||").append(trxProfits[i]).append("||")
                    .append(trxMethods[i]).append("||").append(trxPaidAmounts[i]);
        }
        t.append("\n===COUNTERS===\n").append(nextSku).append("||").append(lastTrxNumber).append("\n");
        return t.toString();
    }

    // Membaca teks sinkronisasi dan MENGGANTI data di memori. Hasil "" = sukses, selain itu pesan error.
    public static String importSyncText(String text) {
        String[] lines = text.replace("\r", "").split("\n", -1);
        if (!lines[0].trim().equals("WARUNGPINTAR_SYNC_V1")) { return "Header WARUNGPINTAR_SYNC_V1 tidak ada."; }
        String products = "", moves = "", trx = "", counters = "", section = "";
        for (int i = 1; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty()) { continue; }
            if (line.startsWith("===")) { section = line; }
            else if (section.equals("===PRODUCTS===")) { products = line; }
            else if (section.equals("===MOVEMENTS===")) { moves = line; }
            else if (section.equals("===TRANSACTIONS===")) { trx = line; }
            else if (section.equals("===COUNTERS===")) { counters = line; }
        }
        productCount = 0; movementCount = 0; transactionCount = 0; cartCount = 0; nextSku = 1001; lastTrxNumber = 0;
        String[] records;
        String[] f;
        if (!products.isEmpty()) {
            records = products.split(";;", -1);
            for (int i = 0; i < records.length; i++) {
                f = records[i].split("\\|\\|", -1);
                if (f.length >= 8) { addProduct(f[0], f[1], f[2], (int) toNumber(f[4]), toNumber(f[5]), toNumber(f[6]), toNumber(f[7])); }
            }
        }
        if (!moves.isEmpty()) {
            records = moves.split(";;", -1);
            for (int i = 0; i < records.length; i++) {
                f = records[i].split("\\|\\|", -1);
                if (f.length >= 5) { addMovement(f[0], f[1], f[2], toNumber(f[3]), f[4]); }
            }
        }
        if (!trx.isEmpty()) {
            records = trx.split(";;", -1);
            for (int i = 0; i < records.length; i++) {
                f = records[i].split("\\|\\|", -1);
                if (f.length >= 11) {
                    addTransactionLine((int) toNumber(f[0]), f[1], f[2], (int) toNumber(f[3]), (int) toNumber(f[4]), f[5],
                            toNumber(f[6]), toNumber(f[7]), toNumber(f[8]), f[9], toNumber(f[10]));
                }
            }
        }
        f = counters.split("\\|\\|", -1);
        if (f.length >= 2) { nextSku = (int) toNumber(f[0]); lastTrxNumber = (int) toNumber(f[1]); }
        return "";
    }

    // ===== File di komputer: folder <home>/WarungPintar =====
    private static File folder() {
        File dir = new File(System.getProperty("user.home"), "WarungPintar");
        if (!dir.exists()) { dir.mkdirs(); }
        return dir;
    }
    private static void writeFile(File file, String text) {
        try {
            Writer w = new OutputStreamWriter(new FileOutputStream(file), "UTF-8");
            w.write(text);
            w.close();
        } catch (Exception e) { System.out.println("Gagal menulis file: " + e.getMessage()); }
    }
    private static String readFile(File file) {
        StringBuilder sb = new StringBuilder();
        try {
            if (!file.exists()) { return ""; }
            BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(file), "UTF-8"));
            String line;
            while ((line = r.readLine()) != null) { sb.append(line).append("\n"); }
            r.close();
        } catch (Exception e) { return ""; }
        return sb.toString();
    }

    // ===== Akun lokal: file accounts.txt, satu baris "username||hashSHA256" =====
    public static String currentPasswordHash = "";

    public static int findAccountIndex(String username) {
        String[] lines = readFile(new File(folder(), "accounts.txt")).split("\n");
        for (int i = 0; i < lines.length; i++) {
            String[] f = lines[i].split("\\|\\|", -1);
            if (f.length >= 2 && f[0].equalsIgnoreCase(username.trim())) { return i; }
        }
        return -1;
    }
    // Hash tersimpan; akun lama (sandi polos, bukan 64 karakter) otomatis dihitung hash-nya
    public static String getStoredHash(String username) {
        int i = findAccountIndex(username);
        if (i < 0) { return ""; }
        String stored = readFile(new File(folder(), "accounts.txt")).split("\n")[i].split("\\|\\|", -1)[1];
        return stored.length() == 64 ? stored : hashPassword(stored);
    }
    // Simpan/perbarui akun: salin semua baris, ganti yang namanya sama, atau tambah di akhir
    public static void saveAccountHash(String username, String hash) {
        String[] lines = readFile(new File(folder(), "accounts.txt")).split("\n");
        StringBuilder sb = new StringBuilder();
        boolean replaced = false;
        for (int i = 0; i < lines.length; i++) {
            if (lines[i].trim().isEmpty()) { continue; }
            String[] f = lines[i].split("\\|\\|", -1);
            if (f[0].equalsIgnoreCase(username)) { sb.append(username).append("||").append(hash).append("\n"); replaced = true; }
            else { sb.append(lines[i]).append("\n"); }
        }
        if (!replaced) { sb.append(username).append("||").append(hash).append("\n"); }
        writeFile(new File(folder(), "accounts.txt"), sb.toString());
    }

    // ===== SHA-256 (java.security.MessageDigest): 32 byte -> 64 karakter hex huruf kecil =====
    public static String hashPassword(String password) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] bytes = md.digest(password.getBytes("UTF-8"));
            StringBuilder hex = new StringBuilder();
            for (int i = 0; i < bytes.length; i++) {
                int v = bytes[i] & 0xff;
                if (v < 16) { hex.append("0"); }
                hex.append(Integer.toHexString(v));
            }
            return hex.toString();
        } catch (Exception e) { return ""; }
    }

    // Baris setelah ===AUTH=== pada teks sinkronisasi ("" jika tidak ada)
    private static String extractAuthHash(String text) {
        String[] lines = text.replace("\r", "").split("\n", -1);
        for (int i = 0; i < lines.length - 1; i++) { if (lines[i].trim().equals("===AUTH===")) { return lines[i + 1].trim(); } }
        return "";
    }

    // Pendengar hasil login/daftar (dipanggil di thread tampilan Swing). error "" = berhasil.
    public interface AuthCallback { void onResult(String error); }

    // GET satu alamat Firebase; "null" = belum ada. Melempar error jika offline.
    private static String cloudGet(String address) throws Exception {
        HttpURLConnection con = (HttpURLConnection) new URL(address).openConnection();
        con.setConnectTimeout(15000); con.setReadTimeout(15000);
        BufferedReader r = new BufferedReader(new InputStreamReader(con.getInputStream(), "UTF-8"));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = r.readLine()) != null) { sb.append(line); }
        r.close();
        return sb.toString().trim();
    }

    // Buka sesi (tanpa sinkron otomatis): simpan akun, muat data file lokal
    private static void openSession(String user, String hash) {
        saveAccountHash(user, hash);
        loggedInUser = user; currentPasswordHash = hash;
        isImporting = true;
        String text = readFile(new File(folder(), "data_" + cloudKey() + ".txt"));
        importSyncText(text.isEmpty() ? "WARUNGPINTAR_SYNC_V1\n" : text);
        isImporting = false;
    }

    // LOGIN lintas perangkat: Firebase dicek dulu; cocok -> pakai data cloud; beda -> "Kata sandi salah.";
    // kosong/offline -> cek akun lokal ("Username tidak ditemukan." bila tidak ada)
    public static void authLogin(String rawUser, String password, final AuthCallback callback) {
        final String user = rawUser.trim().toLowerCase();
        final String hash = hashPassword(password);
        final String address = cloudUrlFor(user);
        new Thread(new Runnable() {
            public void run() {
                String answer;
                try { answer = cloudGet(address); } catch (Exception e) { answer = "null"; }
                final String cloudText = answer.equals("null") ? "" : jsonUnescape(answer);
                SwingUtilities.invokeLater(new Runnable() {
                    public void run() {
                        String cloudHash = extractAuthHash(cloudText), error = "";
                        boolean useCloud = false;
                        if (!cloudHash.isEmpty()) {
                            if (cloudHash.equals(hash)) { useCloud = true; } else { error = "Kata sandi salah."; }
                        } else if (findAccountIndex(user) < 0) { error = "Username tidak ditemukan."; }
                        else if (!getStoredHash(user).equals(hash)) { error = "Kata sandi salah."; }
                        if (error.isEmpty()) {
                            openSession(user, hash);
                            if (useCloud) {
                                isImporting = true; importSyncText(cloudText); isImporting = false;
                                writeFile(new File(folder(), "data_" + cloudKey() + ".txt"), buildSyncText());
                                syncStatus = "Terhubung ke Server";
                            } else { requestCloudUpload(); }
                        }
                        callback.onResult(error);
                    }
                });
            }
        }).start();
    }

    // DAFTAR: ditolak jika username sudah ada di komputer ATAU Firebase; offline juga ditolak
    public static void authRegister(String rawUser, String password, final AuthCallback callback) {
        final String user = rawUser.trim().toLowerCase();
        final String hash = hashPassword(password);
        final String taken = "Username sudah terdaftar! Silakan gunakan tab Masuk untuk login.";
        if (findAccountIndex(user) >= 0) { callback.onResult(taken); return; }
        final String address = cloudUrlFor(user);
        new Thread(new Runnable() {
            public void run() {
                String answer = "", netError = "";
                try { answer = cloudGet(address); } catch (Exception e) { netError = "Tidak dapat terhubung ke server. Periksa internet lalu coba lagi."; }
                final String fAnswer = answer, fNetError = netError;
                SwingUtilities.invokeLater(new Runnable() {
                    public void run() {
                        if (!fNetError.isEmpty()) { callback.onResult(fNetError); return; }
                        if (!fAnswer.equals("null")) { callback.onResult(taken); return; }
                        openSession(user, hash);
                        save();   // simpan file + PUT data awal & ===AUTH=== ke /users/<username>.json
                        callback.onResult("");
                    }
                });
            }
        }).start();
    }

    public static void logoutUser() { loggedInUser = ""; productCount = 0; movementCount = 0; transactionCount = 0; cartCount = 0; }

    // Dipanggil setiap data berubah: simpan ke file lalu jadwalkan upload
    public static void save() {
        if (loggedInUser.isEmpty()) { return; }
        writeFile(new File(folder(), "data_" + cloudKey() + ".txt"), buildSyncText());
        requestCloudUpload();
    }

    // ===== Firebase =====
    private static String cloudKey() { return keyOf(loggedInUser); }
    // Kunci Firebase: hanya huruf kecil, angka, _ dan - (lainnya diganti _)
    private static String keyOf(String user) {
        String key = "";
        for (int i = 0; i < user.length(); i++) {
            char c = user.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_' || c == '-';
            key += ok ? c : '_';
        }
        return key;
    }
    private static String cloudUrl() { return cloudUrlFor(loggedInUser); }
    private static String cloudUrlFor(String user) {
        String base = FIREBASE_BASE_URL;
        if (base.endsWith("/")) { base = base.substring(0, base.length() - 1); }
        return base + "/users/" + keyOf(user) + ".json";
    }
    private static void postStatus(final String status) {
        SwingUtilities.invokeLater(new Runnable() {
            public void run() { syncStatus = status; if (onSyncDone != null) { onSyncDone.run(); } }
        });
    }
    private static String jsonEscape(String text) {
        StringBuilder sb = new StringBuilder("\"");
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\\') { sb.append("\\\\"); }
            else if (c == '"') { sb.append("\\\""); }
            else if (c == '\n') { sb.append("\\n"); }
            else if (c == '\r') { sb.append("\\r"); }
            else if (c == '\t') { sb.append("\\t"); }
            else { sb.append(c); }
        }
        return sb.append("\"").toString();
    }
    private static String jsonUnescape(String raw) {
        raw = raw.trim();
        if (raw.length() < 2) { return ""; }
        raw = raw.substring(1, raw.length() - 1);
        StringBuilder sb = new StringBuilder();
        int i = 0;
        while (i < raw.length()) {
            char c = raw.charAt(i);
            if (c == '\\' && i + 1 < raw.length()) {
                char n = raw.charAt(i + 1);
                if (n == 'n') { sb.append('\n'); i += 2; }
                else if (n == 'r') { sb.append('\r'); i += 2; }
                else if (n == 't') { sb.append('\t'); i += 2; }
                else if (n == 'u' && i + 5 < raw.length()) { sb.append((char) Integer.parseInt(raw.substring(i + 2, i + 6), 16)); i += 6; }
                else { sb.append(n); i += 2; }
            } else { sb.append(c); i++; }
        }
        return sb.toString();
    }

    // Upload (PUT) di Thread, ditunda 1,5 detik agar simpan beruntun digabung
    public static void requestCloudUpload() {
        if (isImporting || loggedInUser.isEmpty()) { return; }
        final String payload = buildSyncText();
        final String address = cloudUrl();
        uploadTicket++;
        final int myTicket = uploadTicket;
        new Thread(new Runnable() {
            public void run() {
                try {
                    Thread.sleep(1500);
                    if (myTicket != uploadTicket) { return; }
                    HttpURLConnection con = (HttpURLConnection) new URL(address).openConnection();
                    con.setRequestMethod("PUT"); con.setConnectTimeout(15000); con.setReadTimeout(15000); con.setDoOutput(true);
                    con.setRequestProperty("Content-Type", "application/json");
                    OutputStream out = con.getOutputStream();
                    out.write(jsonEscape(payload).getBytes("UTF-8"));
                    out.close();
                    postStatus(con.getResponseCode() == 200 ? "Terhubung ke Server" : "Mode Offline");
                } catch (Exception e) { postStatus("Mode Offline"); }
            }
        }).start();
    }

    // Saat login: GET data server. Ada -> dipakai (lalu disimpan ke file); "null" -> unggah data lokal.
    public static void cloudLogin() {
        final String address = cloudUrl();
        new Thread(new Runnable() {
            public void run() {
                try {
                    HttpURLConnection con = (HttpURLConnection) new URL(address).openConnection();
                    con.setConnectTimeout(15000); con.setReadTimeout(15000);
                    BufferedReader r = new BufferedReader(new InputStreamReader(con.getInputStream(), "UTF-8"));
                    StringBuilder sb = new StringBuilder();
                    String line;
                    while ((line = r.readLine()) != null) { sb.append(line); }
                    r.close();
                    final String answer = sb.toString().trim();
                    SwingUtilities.invokeLater(new Runnable() {
                        public void run() {
                            if (answer.equals("null") || answer.isEmpty()) { requestCloudUpload(); }
                            else {
                                isImporting = true;
                                importSyncText(jsonUnescape(answer));
                                isImporting = false;
                                writeFile(new File(folder(), "data_" + cloudKey() + ".txt"), buildSyncText());
                                syncStatus = "Terhubung ke Server";
                                if (onSyncDone != null) { onSyncDone.run(); }
                            }
                        }
                    });
                } catch (Exception e) { postStatus("Mode Offline"); }
            }
        }).start();
    }

    // ===== Hapus produk: geser semua array ke kiri (perulangan), lalu kurangi jumlah =====
    public static void deleteProduct(int index) {
        for (int i = index; i < productCount - 1; i++) {
            productNames[i] = productNames[i + 1]; productCategories[i] = productCategories[i + 1]; productEmojis[i] = productEmojis[i + 1];
            productSkus[i] = productSkus[i + 1]; costPrices[i] = costPrices[i + 1]; sellPrices[i] = sellPrices[i + 1]; stocks[i] = stocks[i + 1];
        }
        productCount--;
    }

    // ===== Keranjang =====
    public static int findCartPosition(String name) {
        for (int i = 0; i < cartCount; i++) { if (cartNames[i].equals(name)) { return i; } }
        return -1;
    }
    public static void addCartItem(String name) {
        int k = findCartPosition(name);
        if (k >= 0) { cartQuantities[k]++; return; }
        if (cartCount == cartNames.length) { cartNames = Arrays.copyOf(cartNames, cartCount * 2); cartQuantities = Arrays.copyOf(cartQuantities, cartCount * 2); }
        cartNames[cartCount] = name; cartQuantities[cartCount] = 1; cartCount++;
    }
    public static void removeCartItem(int k) {
        for (int i = k; i < cartCount - 1; i++) { cartNames[i] = cartNames[i + 1]; cartQuantities[i] = cartQuantities[i + 1]; }
        cartCount--;
    }
}
