/* ===================================================================
   auth.js : login/daftar ke server Better Auth + helper request ber-token.
   APA FUNGSI : dipakai login.html (masuk/daftar) dan index.html (cek sesi, logout, sinkronisasi).
   CARA KERJA : token Bearer (header "set-auth-token" dari server) disimpan di localStorage,
                lalu dikirim lagi lewat header "Authorization: Bearer <token>" di setiap request.
   =================================================================== */

/* Alamat server (ubah di sini atau lewat localStorage "wp_api_base"). Android memakai alamat yang sama. */
var API_BASE = localStorage.getItem("wp_api_base") || "http://localhost:3000";

function getToken() { return localStorage.getItem("wp_token") || ""; }
function getCachedUser() { return localStorage.getItem("wp_user") || ""; }
function saveSession(token, username) {
    localStorage.setItem("wp_token", token);
    localStorage.setItem("wp_user", username);
}
function clearSession() {
    localStorage.removeItem("wp_token");
    localStorage.removeItem("wp_user");
}

/* Memanggil server dengan token. Melempar error { status, message } jika gagal. */
function apiFetch(path, method, body) {
    var headers = { "Content-Type": "application/json" };
    if (getToken() != "") { headers["Authorization"] = "Bearer " + getToken(); }
    return fetch(API_BASE + path, { method: method || "GET", headers: headers, body: body ? JSON.stringify(body) : undefined })
        .then(function (res) {
            var newToken = res.headers.get("set-auth-token");
            return res.json().catch(function () { return null; }).then(function (data) {
                if (!res.ok) { throw { status: res.status, message: (data && data.message) || "Terjadi kesalahan", code: data && data.code }; }
                return { data: data, token: newToken };
            });
        });
}

/* Menerjemahkan pesan server menjadi kalimat Indonesia yang ramah */
function authMessage(err) {
    if (!err || err.status === undefined) { return "Tidak dapat terhubung ke server. Periksa internet / alamat server."; }
    var code = String(err.code || "");
    if (code.indexOf("USERNAME_IS_ALREADY_TAKEN") >= 0 || code.indexOf("USER_ALREADY_EXISTS") >= 0) { return "Username sudah terdaftar! Silakan gunakan tab Masuk untuk login."; }
    if (code.indexOf("INVALID_USERNAME_OR_PASSWORD") >= 0 || code.indexOf("INVALID_PASSWORD") >= 0) { return "Username atau kata sandi salah."; }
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

/* CEK SESI: GET /api/auth/get-session. Hasil null = belum login. */
function getSession() {
    if (getToken() == "") { return Promise.resolve(null); }
    return apiFetch("/api/auth/get-session", "GET").then(function (r) {
        return r.data && r.data.user ? r.data.user : null;
    });
}

/* KELUAR: POST /api/auth/sign-out lalu hapus token lokal */
function signOut() {
    return apiFetch("/api/auth/sign-out", "POST", {}).catch(function () { }).then(function () { clearSession(); });
}

/* ===== Logika halaman login.html (hanya jalan bila elemen formnya ada) ===== */
var authMode = "masuk";
function el(id) { return document.getElementById(id); }

function moveAuthIndicator() {
    var seg = el("authSeg"), btn = el(authMode == "masuk" ? "tabMasuk" : "tabDaftar"), ind = el("authInd");
    if (!seg || !btn) { return; }
    ind.style.width = btn.offsetWidth + "px";
    ind.style.transform = "translateX(" + btn.offsetLeft + "px)";
}
function setAuthMode(mode) {
    authMode = mode;
    el("tabMasuk").className = mode == "masuk" ? "on" : "";
    el("tabDaftar").className = mode == "daftar" ? "on" : "";
    el("emailRow").hidden = mode != "daftar";
    el("authBtnText").textContent = mode == "masuk" ? "Masuk" : "Buat Akun";
    el("authErr").textContent = "";
    moveAuthIndicator();
}
function setLoading(on) {
    el("authBtn").disabled = on;
    el("spinner").hidden = !on;
    el("authBtnText").hidden = on;
    if (on) { el("authErr").textContent = ""; }
}
function togglePass() {
    var f = el("pass"), show = f.type == "password";
    f.type = show ? "text" : "password";
    el("eye").textContent = show ? "🙈" : "👁";
}
function submitAuth() {
    var u = el("user").value.trim().toLowerCase(), p = el("pass").value, mail = el("email").value, err = el("authErr");
    if (u == "" || p == "") { err.textContent = "Username dan kata sandi wajib diisi."; return; }
    if (!/^[a-z0-9_.-]{3,20}$/.test(u)) { err.textContent = "Username 3-20 karakter: huruf kecil, angka, _ . atau -"; return; }
    if (p.length < 6) { err.textContent = "Kata sandi minimal 6 karakter."; return; }
    setLoading(true);
    var job = authMode == "daftar" ? signUp(u, p, mail) : signIn(u, p);
    job.then(function () { location.href = "index.html"; })
        .catch(function (e) { setLoading(false); err.textContent = authMessage(e); });
}
if (el("authBtn")) {
    /* Jika sudah punya sesi yang sah -> langsung ke aplikasi */
    getSession().then(function (user) { if (user) { location.href = "index.html"; } }).catch(function () { });
    el("pass").addEventListener("keydown", function (e) { if (e.key == "Enter") { submitAuth(); } });
    window.addEventListener("resize", moveAuthIndicator);
    setTimeout(moveAuthIndicator, 50);
}
