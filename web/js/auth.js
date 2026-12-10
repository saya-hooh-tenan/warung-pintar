/* ===================================================================
   auth.js : login/daftar ke server Better Auth + helper request ber-token + MODE LOKAL.
   APA FUNGSI : dipakai login.html dan index.html (cek sesi, logout, sinkronisasi).
   CARA KERJA : token Bearer (header "set-auth-token" dari server) disimpan di localStorage,
                lalu dikirim lagi lewat header "Authorization: Bearer <token>" di setiap request.
   MODE LOKAL : token khusus "mode-lokal" = pakai aplikasi tanpa server (aman dibuka dari file://).
   =================================================================== */

/* ----- Penyimpanan aman: bila localStorage diblokir browser (mis. file:// tertentu), pakai memori ----- */
var memStore = {};
function lsGet(key) {
    try { var v = localStorage.getItem(key); if (v !== null) { return v; } } catch (e) { }
    return memStore[key] === undefined ? null : memStore[key];
}
/* Return true bila tersimpan permanen, false bila hanya di memori / penuh */
function lsSet(key, value) {
    try { localStorage.setItem(key, value); delete memStore[key]; return true; }
    catch (e) { memStore[key] = String(value); return false; }
}
function lsDel(key) { try { localStorage.removeItem(key); } catch (e) { } delete memStore[key]; }

/* Alamat server (ubah di sini atau lewat localStorage "wp_api_base"). Android memakai alamat yang sama. */
var API_BASE = lsGet("wp_api_base") || "http://localhost:3000";
var OFFLINE_TOKEN = "mode-lokal", OFFLINE_USER = "toko_lokal";

function getToken() { return lsGet("wp_token") || ""; }
function getCachedUser() { return lsGet("wp_user") || ""; }
function isLocalMode() { return getToken() == OFFLINE_TOKEN; }
function saveSession(token, username) {
    lsSet("wp_token", token);
    lsSet("wp_user", username);
    if (token != OFFLINE_TOKEN) { lsSet("wp_last_user", username); }   /* untuk mengisi otomatis kolom username */
}
function clearSession() { lsDel("wp_token"); lsDel("wp_user"); }

/* Memanggil server dengan token. Melempar error { status, message } jika gagal.
   Error TANPA status = server tidak terjangkau (offline / timeout 8 detik). */
function apiFetch(path, method, body) {
    var headers = { "Content-Type": "application/json" }, ctrl = window.AbortController ? new AbortController() : null, timer;
    if (isLocalMode()) { return Promise.reject({ local: true }); }
    if (getToken() != "") { headers["Authorization"] = "Bearer " + getToken(); }
    if (ctrl) { timer = setTimeout(function () { ctrl.abort(); }, 8000); }
    return fetch(API_BASE + path, { method: method || "GET", headers: headers, body: body ? JSON.stringify(body) : undefined, signal: ctrl ? ctrl.signal : undefined })
        .then(function (res) {
            clearTimeout(timer);
            var newToken = res.headers.get("set-auth-token");
            return res.json().catch(function () { return null; }).then(function (data) {
                if (!res.ok) { throw { status: res.status, message: (data && data.message) || "Terjadi kesalahan", code: data && data.code }; }
                return { data: data, token: newToken };
            });
        }, function (e) { clearTimeout(timer); throw e; });
}

/* Menerjemahkan pesan server menjadi kalimat Indonesia yang ramah */
function authMessage(err) {
    if (!err || err.status === undefined) { return "Belum bisa terhubung ke server. Cek internet Anda, atau pakai Masuk Cepat (Mode Lokal) di bawah."; }
    var code = String(err.code || "");
    if (code.indexOf("USERNAME_IS_ALREADY_TAKEN") >= 0 || code.indexOf("USER_ALREADY_EXISTS") >= 0) { return "Username ini sudah dipakai. Kalau itu akun Anda, pindah ke tab Masuk."; }
    if (code.indexOf("INVALID_USERNAME_OR_PASSWORD") >= 0 || code.indexOf("INVALID_PASSWORD") >= 0) { return "Username atau kata sandi belum cocok. Coba cek lagi."; }
    if (code.indexOf("PASSWORD_TOO_SHORT") >= 0) { return "Kata sandi minimal 6 karakter."; }
    if (code.indexOf("USERNAME_IS_INVALID") >= 0 || code.indexOf("USERNAME_TOO") >= 0) { return "Username 3-20 karakter: huruf kecil, angka, _ . atau -"; }
    return err.message;
}

/* MASUK: POST /api/auth/sign-in/username */
function signIn(username, password) {
    return apiFetch("/api/auth/sign-in/username", "POST", { username: username, password: password }).then(function (r) {
        var token = r.token || (r.data && r.data.token);
        if (!token) { throw { status: 500, message: "Server tidak mengirim token." }; }
        saveSession(token, username);
        return username;
    });
}

/* DAFTAR: POST /api/auth/sign-up/email (email diturunkan dari username bila kosong) */
function signUp(username, password, email) {
    var mail = email && email.trim() != "" ? email.trim() : username + "@warungpintar.local";
    return apiFetch("/api/auth/sign-up/email", "POST", { email: mail, password: password, name: username, username: username }).then(function (r) {
        var token = r.token || (r.data && r.data.token);
        if (!token) { throw { status: 500, message: "Server tidak mengirim token." }; }
        saveSession(token, username);
        return username;
    });
}

/* CEK SESI: GET /api/auth/get-session. Hasil null = belum login. Mode lokal selalu dianggap sah. */
function getSession() {
    if (getToken() == "") { return Promise.resolve(null); }
    if (isLocalMode()) { return Promise.resolve({ username: OFFLINE_USER }); }
    return apiFetch("/api/auth/get-session", "GET").then(function (r) {
        return r.data && r.data.user ? r.data.user : null;
    });
}

/* KELUAR: POST /api/auth/sign-out lalu hapus token lokal (data toko di perangkat TIDAK dihapus) */
function signOut() {
    return apiFetch("/api/auth/sign-out", "POST", {}).catch(function () { }).then(function () { clearSession(); });
}

/* ----- PWA: daftarkan service worker hanya di http(s) (tidak di file://) ----- */
if ("serviceWorker" in navigator && (location.protocol == "http:" || location.protocol == "https:")) {
    window.addEventListener("load", function () { navigator.serviceWorker.register("sw.js").catch(function () { }); });
}
