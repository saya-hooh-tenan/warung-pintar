/* ===================================================================
   loginPage.js : logika halaman login.html (tab Masuk/Daftar, sandi, Masuk Cepat Lokal, auto-login).
   Butuh auth.js dan uiHelper.js (setSeg, watchSegs) yang dimuat lebih dulu.
   =================================================================== */
var authMode = "masuk";
function el(id) { return document.getElementById(id); }
/* location.replace: halaman login tidak menumpuk di tombol Kembali -> tidak ada putaran redirect */
function goApp() { location.replace("index.html"); }

function setAuthMode(mode) {
    authMode = mode;
    el("emailRow").hidden = mode != "daftar";
    el("authBtnText").textContent = mode == "masuk" ? "Masuk" : "Buat Akun";
    el("pass").setAttribute("autocomplete", mode == "masuk" ? "current-password" : "new-password");
    el("authErr").textContent = "";
    setSeg("authSeg", mode == "masuk" ? 0 : 1);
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
    el("eye").setAttribute("aria-pressed", show ? "true" : "false");
    el("eye").setAttribute("aria-label", show ? "Sembunyikan sandi" : "Tampilkan sandi");
}
function submitAuth() {
    var u = el("user").value.trim().toLowerCase(), p = el("pass").value, mail = el("email").value, err = el("authErr");
    if (u == "" || p == "") { err.textContent = "Isi username dan kata sandi dulu ya."; return; }
    if (!/^[a-z0-9_.-]{3,20}$/.test(u)) { err.textContent = "Username 3-20 karakter: huruf kecil, angka, _ . atau -"; return; }
    if (p.length < 6) { err.textContent = "Kata sandi minimal 6 karakter."; return; }
    setLoading(true);
    var job = authMode == "daftar" ? signUp(u, p, mail) : signIn(u, p);
    job.then(goApp).catch(function (e) { setLoading(false); err.textContent = authMessage(e); });
}
/* MASUK CEPAT: tanpa akun & tanpa server. Data tersimpan di perangkat ini (localStorage). */
function quickLocal() { saveSession(OFFLINE_TOKEN, OFFLINE_USER); goApp(); }

/* ----- AUTO-LOGIN: ingat sesi sebelumnya ----- */
function rememberedLogin() {
    var last = lsGet("wp_last_user"), hint = el("authHint");
    if (last && el("user")) { el("user").value = last; }
    if (getToken() == "") { return; }
    if (isLocalMode()) { goApp(); return; }
    hint.textContent = "Membuka sesi tersimpan…";
    getSession().then(function (user) {
        if (user) { goApp(); } else { clearSession(); hint.textContent = "Sesi berakhir, silakan masuk lagi."; }
    }).catch(function (e) {
        if (e && e.status === 401) { clearSession(); hint.textContent = "Sesi berakhir, silakan masuk lagi."; }
        else { goApp(); }   /* server tidak terjangkau: tetap masuk memakai data yang tersimpan di perangkat */
    });
}

el("pass").addEventListener("keydown", function (e) { if (e.key == "Enter") { submitAuth(); } });
el("user").addEventListener("keydown", function (e) { if (e.key == "Enter") { el("pass").focus(); } });
watchSegs();
setSeg("authSeg", 0);
rememberedLogin();
