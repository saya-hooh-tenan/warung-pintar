/* ===================================================================
   dataStore.js  (cermin DataStore.java)
   APA FUNGSI : menyimpan semua data toko di array paralel 1D, menyimpan permanen ke
                localStorage per akun, dan mengubah data <-> teks WARUNGPINTAR_SYNC_V1.
   CARA KERJA : tiap jenis data = beberapa array sejajar (indeks sama = satu baris data).
   =================================================================== */

/* Alamat server Firebase (tertanam di kode, pengguna tidak perlu mengetik apa pun) */
const FIREBASE_BASE_URL = "https://warungpintar5-default-rtdb.asia-southeast1.firebasedatabase.app/";

/* ----- Data global: produk, log stok, transaksi, keranjang ----- */
var loggedInUser = "";
var productNames = [], productCategories = [], productEmojis = [], productImages = [];
var productSkus = [], costPrices = [], sellPrices = [], stocks = [];
var nextSku = 1001, lastTrxNumber = 0;
var moveTimes = [], moveProductNames = [], moveTypes = [], moveQuantities = [], moveNotes = [];
var trxNumbers = [], trxNotaIds = [], trxDateTimes = [], trxDayNumbers = [], trxMonthKeys = [];
var trxProductNames = [], trxQuantities = [], trxRevenues = [], trxProfits = [], trxMethods = [], trxPaidAmounts = [];
var qrisImage = "";
var currentPasswordHash = "";
var syncStatus = "Mode Offline", syncPaused = false, pushTimer = null;
var cartNames = [], cartQuantities = [];

/* ----- Baca/tulis localStorage dengan awalan nama akun (isolasi data per user) ----- */
function readKey(name, defaultValue) {
    try {
        var v = localStorage.getItem("wp_user_" + loggedInUser + "_" + name);
        return v === null ? defaultValue : JSON.parse(v);
    } catch (e) { return defaultValue; }
}
function writeKey(name, value) {
    try { localStorage.setItem("wp_user_" + loggedInUser + "_" + name, JSON.stringify(value)); }
    catch (e) { alert("Penyimpanan penuh, data tidak tersimpan."); }
}

/* ----- Membersihkan teks: "|" dan ";" dan enter diganti spasi (sama dengan cleanText Android) ----- */
function cleanText(text) {
    if (text === null || text === undefined) { return ""; }
    return String(text).replace(/\|/g, " ").replace(/;/g, " ").replace(/\n/g, " ").replace(/\r/g, " ");
}

/* ----- Serialisasi: array -> teks. Field dipisah "||", baris dipisah ";;" (foto selalu kosong) ----- */
function serializeProducts() {
    var t = "", i;
    for (i = 0; i < productNames.length; i++) {
        if (i > 0) { t += ";;"; }
        t += cleanText(productNames[i]) + "||" + cleanText(productCategories[i]) + "||" + cleanText(productEmojis[i]) + "||" + "" + "||" +
             productSkus[i] + "||" + costPrices[i] + "||" + sellPrices[i] + "||" + stocks[i];
    }
    return t;
}
function serializeMovements() {
    var t = "", i;
    for (i = 0; i < moveTimes.length; i++) {
        if (i > 0) { t += ";;"; }
        t += cleanText(moveTimes[i]) + "||" + cleanText(moveProductNames[i]) + "||" + moveTypes[i] + "||" + moveQuantities[i] + "||" + cleanText(moveNotes[i]);
    }
    return t;
}
function serializeTransactions() {
    var t = "", i;
    for (i = 0; i < trxNotaIds.length; i++) {
        if (i > 0) { t += ";;"; }
        t += trxNumbers[i] + "||" + trxNotaIds[i] + "||" + cleanText(trxDateTimes[i]) + "||" + trxDayNumbers[i] + "||" + trxMonthKeys[i] + "||" +
             cleanText(trxProductNames[i]) + "||" + trxQuantities[i] + "||" + trxRevenues[i] + "||" + trxProfits[i] + "||" + trxMethods[i] + "||" + trxPaidAmounts[i];
    }
    return t;
}

/* ----- Parsing: teks -> array (split ";;" lalu split "||", loop for) ----- */
function toNumber(text) { var n = Number(text); return isNaN(n) ? 0 : n; }
function parseProducts(text) {
    var r, f, i;
    if (text === "") { return; }
    r = text.split(";;");
    for (i = 0; i < r.length; i++) {
        f = r[i].split("||");
        if (f.length >= 8) {
            productNames.push(f[0]); productCategories.push(f[1]); productEmojis.push(f[2]); productImages.push("");
            productSkus.push(toNumber(f[4])); costPrices.push(toNumber(f[5])); sellPrices.push(toNumber(f[6])); stocks.push(toNumber(f[7]));
        }
    }
}
function parseMovements(text) {
    var r, f, i;
    if (text === "") { return; }
    r = text.split(";;");
    for (i = 0; i < r.length; i++) {
        f = r[i].split("||");
        if (f.length >= 5) {
            moveTimes.push(f[0]); moveProductNames.push(f[1]); moveTypes.push(f[2]); moveQuantities.push(toNumber(f[3])); moveNotes.push(f[4]);
        }
    }
}
function parseTransactions(text) {
    var r, f, i;
    if (text === "") { return; }
    r = text.split(";;");
    for (i = 0; i < r.length; i++) {
        f = r[i].split("||");
        if (f.length >= 11) {
            trxNumbers.push(toNumber(f[0])); trxNotaIds.push(f[1]); trxDateTimes.push(f[2]); trxDayNumbers.push(toNumber(f[3]));
            trxMonthKeys.push(toNumber(f[4])); trxProductNames.push(f[5]); trxQuantities.push(toNumber(f[6])); trxRevenues.push(toNumber(f[7]));
            trxProfits.push(toNumber(f[8])); trxMethods.push(f[9]); trxPaidAmounts.push(toNumber(f[10]));
        }
    }
}

/* ----- Simpan: tiap jenis data ditulis sebagai teks format sinkronisasi ----- */
function saveAll() {
    writeKey("products", serializeProducts());
    writeKey("images", productImages);
    writeKey("movements", serializeMovements());
    writeKey("transactions", serializeTransactions());
    writeKey("counters", nextSku + "||" + lastTrxNumber);
    writeKey("qris", qrisImage);
    if (!syncPaused) { cloudPushLater(); }   /* data berubah -> kirim ke server */
}

/* ----- Muat: kosongkan semua array lalu isi dari localStorage ----- */
function loadUserData() {
    productNames = []; productCategories = []; productEmojis = []; productImages = []; productSkus = []; costPrices = []; sellPrices = []; stocks = [];
    moveTimes = []; moveProductNames = []; moveTypes = []; moveQuantities = []; moveNotes = [];
    trxNumbers = []; trxNotaIds = []; trxDateTimes = []; trxDayNumbers = []; trxMonthKeys = [];
    trxProductNames = []; trxQuantities = []; trxRevenues = []; trxProfits = []; trxMethods = []; trxPaidAmounts = [];
    cartNames = []; cartQuantities = [];
    parseProducts(readKey("products", ""));
    var imgs = readKey("images", []), i;
    for (i = 0; i < productImages.length; i++) { productImages[i] = imgs[i] || ""; }
    parseMovements(readKey("movements", ""));
    parseTransactions(readKey("transactions", ""));
    var c = String(readKey("counters", "1001||0")).split("||");
    nextSku = toNumber(c[0]) || 1001; lastTrxNumber = toNumber(c[1]);
    qrisImage = readKey("qris", "");
}

/* ----- Akun lokal: "wp_users" berisi {u: username, p: hash SHA-256} ----- */
function getAccounts() { return JSON.parse(localStorage.getItem("wp_users") || "[]"); }
function findAccountIndex(username) {
    var us = getAccounts(), i;
    for (i = 0; i < us.length; i++) { if (us[i].u.toLowerCase() == username.toLowerCase()) { return i; } }
    return -1;
}
/* Hash tersimpan; akun lama (sandi polos, bukan 64 hex) otomatis dihitung hash-nya */
function getStoredHash(username) {
    var i = findAccountIndex(username), p;
    if (i < 0) { return ""; }
    p = getAccounts()[i].p;
    return /^[0-9a-f]{64}$/.test(p) ? p : sha256Hex(p);
}
/* Simpan/perbarui akun lokal (loop: ganti jika nama sama, kalau tidak tambah) */
function saveAccountHash(username, hash) {
    var us = getAccounts(), i = findAccountIndex(username);
    if (i >= 0) { us[i].p = hash; } else { us.push({ u: username, p: hash }); }
    localStorage.setItem("wp_users", JSON.stringify(us));
}
/* Ambil baris setelah ===AUTH=== dari teks sinkronisasi ("" jika tidak ada) */
function extractAuthHash(text) {
    var lines = String(text).replace(/\r/g, "").split("\n"), i;
    for (i = 0; i < lines.length - 1; i++) { if (lines[i].trim() == "===AUTH===") { return lines[i + 1].trim(); } }
    return "";
}

/* ===== SINKRONISASI: susunan teks HARUS sama dengan DataStore.java =====
   WARUNGPINTAR_SYNC_V1 / ===PRODUCTS=== / ===MOVEMENTS=== / ===TRANSACTIONS=== / ===COUNTERS=== */
function buildSyncText() {
    return "WARUNGPINTAR_SYNC_V1\n===AUTH===\n" + currentPasswordHash + "\n===PRODUCTS===\n" + serializeProducts() + "\n===MOVEMENTS===\n" + serializeMovements() +
           "\n===TRANSACTIONS===\n" + serializeTransactions() + "\n===COUNTERS===\n" + nextSku + "||" + lastTrxNumber + "\n";
}

/* Membaca teks sinkronisasi dan MENGGANTI data akun aktif. Return "" = sukses, selain itu pesan error. */
function importSyncText(text) {
    var lines = text.replace(/\r/g, "").split("\n");
    if (lines[0].trim() != "WARUNGPINTAR_SYNC_V1") { return "File bukan backup WarungPintar (header WARUNGPINTAR_SYNC_V1 tidak ada)."; }
    var products = "", moves = "", trx = "", counters = "", section = "", i, j, line;
    for (i = 1; i < lines.length; i++) {
        line = lines[i].trim();
        if (line == "") { continue; }   /* baris kosong dilewati agar data tidak tertimpa */
        if (line.indexOf("===") == 0) { section = line; }
        else if (section == "===PRODUCTS===") { products = line; }
        else if (section == "===MOVEMENTS===") { moves = line; }
        else if (section == "===TRANSACTIONS===") { trx = line; }
        else if (section == "===COUNTERS===") { counters = line; }
    }
    var oldNames = productNames.slice(), oldImages = productImages.slice(), oldQris = qrisImage;
    writeKey("products", products); writeKey("movements", moves); writeKey("transactions", trx); writeKey("counters", counters);
    writeKey("images", []);
    loadUserData();
    /* Foto produk lama dikembalikan dengan Linear Search nama yang sama */
    for (i = 0; i < productNames.length; i++) {
        for (j = 0; j < oldNames.length; j++) { if (oldNames[j] == productNames[i]) { productImages[i] = oldImages[j]; } }
    }
    qrisImage = oldQris;
    saveAll();
    return "";
}

/* ===================================================================
   SINKRONISASI OTOMATIS KE FIREBASE (alamat: BASE + "/users/" + username + ".json")
   =================================================================== */
/* Membuat alamat data toko: garis miring ujung BASE dibuang, username dibersihkan (huruf kecil, angka, _ dan -) */
function cloudAddress() { return cloudAddressFor(loggedInUser); }
function cloudAddressFor(user) {
    var base = FIREBASE_BASE_URL, name = user.toLowerCase(), key = "", i, c;
    if (base.charAt(base.length - 1) == "/") { base = base.substring(0, base.length - 1); }
    for (i = 0; i < name.length; i++) {
        c = name.charAt(i);
        key += /[a-z0-9_-]/.test(c) ? c : "_";
    }
    return base + "/users/" + key + ".json";
}
function setSyncStatus(text) {
    syncStatus = text;
    var el = document.getElementById("syncStatus");
    if (el) { el.textContent = text; }
}
/* Upload (PUT) ditunda 1 detik; kalau ada simpan baru, timer diulang (upload beruntun digabung) */
function cloudPushLater() {
    if (loggedInUser == "") { return; }
    clearTimeout(pushTimer);
    pushTimer = setTimeout(function () {
        fetch(cloudAddress(), { method: "PUT", body: JSON.stringify(buildSyncText()) })
            .then(function (res) { setSyncStatus(res.ok ? "Terhubung ke Server" : "Mode Offline"); })
            .catch(function () { setSyncStatus("Mode Offline"); });
    }, 1000);
}
/* Dipanggil saat login/daftar: ambil data server; "null" = belum ada -> unggah data lokal; ada -> dipakai */
function cloudPull(whenDone) {
    setSyncStatus("Menyinkronkan...");
    fetch(cloudAddress()).then(function (res) { return res.json(); }).then(function (text) {
        if (text === null) { cloudPushLater(); }
        else {
            syncPaused = true;
            var err = importSyncText(text);
            syncPaused = false;
            setSyncStatus(err == "" ? "Terhubung ke Server" : "Mode Offline");
            if (err == "") { whenDone(); }
        }
    }).catch(function () { setSyncStatus("Mode Offline"); });
}

/* ===================================================================
   LOGIN & DAFTAR LINTAS PERANGKAT (hash SHA-256 + Firebase)
   callback(error, memakaiDataCloud) : error "" = berhasil
   =================================================================== */
/* Membuka sesi: simpan akun lokal, catat user aktif, muat data lokal */
function openSession(user, hash) {
    saveAccountHash(user, hash);
    loggedInUser = user; currentPasswordHash = hash;
    localStorage.setItem("wp_active_user", user);
    loadUserData();
}

/* LOGIN: cek Firebase dulu. Cocok -> pakai data cloud; beda -> "Kata sandi salah.";
   kosong/offline -> cek akun lokal ("Username tidak ditemukan." jika tidak ada) */
function authLogin(user, password, callback) {
    var hash = sha256Hex(password);
    function proses(cloudText) {
        var cloudHash = cloudText === "" ? "" : extractAuthHash(cloudText), error = "", useCloud = false;
        if (cloudHash != "") {
            if (cloudHash == hash) { useCloud = true; } else { error = "Kata sandi salah."; }
        } else if (findAccountIndex(user) < 0) { error = "Username tidak ditemukan."; }
        else if (getStoredHash(user) != hash) { error = "Kata sandi salah."; }
        if (error == "") {
            openSession(user, hash);
            if (useCloud) { syncPaused = true; importSyncText(cloudText); syncPaused = false; setSyncStatus("Terhubung ke Server"); }
            else { cloudPushLater(); }
        }
        callback(error, useCloud);
    }
    fetch(cloudAddressFor(user)).then(function (res) { return res.json(); })
        .then(function (text) { proses(typeof text == "string" ? text : ""); })
        .catch(function () { proses(""); });   /* offline dianggap tidak ada di cloud */
}

/* DAFTAR: ditolak jika username sudah ada di perangkat ATAU di Firebase; offline juga ditolak */
function authRegister(user, password, callback) {
    var hash = sha256Hex(password), taken = "Username sudah terdaftar! Silakan gunakan tab Masuk untuk login.";
    if (findAccountIndex(user) >= 0) { callback(taken); return; }
    fetch(cloudAddressFor(user)).then(function (res) { return res.json(); }).then(function (text) {
        if (text !== null) { callback(taken); return; }
        openSession(user, hash);
        saveAll();   /* memicu PUT data awal + ===AUTH=== ke /users/<username>.json */
        callback("");
    }).catch(function () { callback("Tidak dapat terhubung ke server. Periksa internet lalu coba lagi."); });
}
