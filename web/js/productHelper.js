/* ===================================================================
   productHelper.js  (cermin ProductHelper.java)
   APA FUNGSI : fungsi bantu: format Rp, cari (Linear Search), urut (Selection Sort),
                nomor nota harian, tanggal, validasi, rekap laporan.
   =================================================================== */

/* ----- Format uang "Rp12.500" ----- */
function formatRupiah(n) { return "Rp" + Math.round(n).toLocaleString("id-ID"); }
function pad2(n) { return n < 10 ? "0" + n : "" + n; }

/* ----- Nomor hari sejak 1 Jan 1970 (sama dengan getTodayNumber Android) dan kunci bulan 202611 ----- */
function getDayNumber(date) { return Math.floor((date.getTime() - date.getTimezoneOffset() * 60000) / 86400000); }
function getTodayNumber() { return getDayNumber(new Date()); }
function getMonthKey(date) { return date.getFullYear() * 100 + date.getMonth() + 1; }

/* ----- Teks waktu "22/11/2026, 17.33.05" (format sama dengan Android) ----- */
function getDateTimeText(d) {
    return pad2(d.getDate()) + "/" + pad2(d.getMonth() + 1) + "/" + d.getFullYear() + ", " + pad2(d.getHours()) + "." + pad2(d.getMinutes()) + "." + pad2(d.getSeconds());
}

/* ----- Nomor nota: [urutan harian][HHmmssddMMyyyy] ----- */
function countNotasToday() {
    var seen = [], i, k, found, today = getTodayNumber();
    for (i = 0; i < trxNotaIds.length; i++) {
        if (trxDayNumbers[i] != today) { continue; }
        found = false;
        for (k = 0; k < seen.length; k++) { if (seen[k] == trxNotaIds[i]) { found = true; } }
        if (!found) { seen.push(trxNotaIds[i]); }
    }
    return seen.length;
}
function makeNotaId(d) {
    return "" + (countNotasToday() + 1) + pad2(d.getHours()) + pad2(d.getMinutes()) + pad2(d.getSeconds()) + pad2(d.getDate()) + pad2(d.getMonth() + 1) + d.getFullYear();
}

/* ----- Linear Search: cari indeks produk berdasarkan nama (-1 jika tidak ada) ----- */
function findProduct(name) {
    var i;
    for (i = 0; i < productNames.length; i++) { if (productNames[i] == name) { return i; } }
    return -1;
}
function findCartPosition(name) {
    var i;
    for (i = 0; i < cartNames.length; i++) { if (cartNames[i] == name) { return i; } }
    return -1;
}

/* ----- Selection Sort: urutan indeks produk berdasarkan nama A-Z ----- */
function sortedProductIndexes() {
    var idx = [], i, j, min, tmp;
    for (i = 0; i < productNames.length; i++) { idx.push(i); }
    for (i = 0; i < idx.length - 1; i++) {
        min = i;
        for (j = i + 1; j < idx.length; j++) {
            if (productNames[idx[j]].toLowerCase() < productNames[idx[min]].toLowerCase()) { min = j; }
        }
        tmp = idx[i]; idx[i] = idx[min]; idx[min] = tmp;
    }
    return idx;
}

/* ----- Validasi: angka bulat >= 0, emoji (tanpa huruf/angka) ----- */
function isValidNumber(text) { return text !== "" && !isNaN(Number(text)) && Number(text) >= 0; }
function isValidEmoji(text) { return text.trim() !== "" && !/[A-Za-z0-9]/.test(text); }
function stockStatus(i) {
    if (stocks[i] <= 0) { return ["Habis", "r"]; }
    return stocks[i] <= 5 ? ["Menipis", "y"] : ["Aman", ""];
}

/* ----- Rekap laporan per periode: isi array titik grafik + total KPI ----- */
function buildReport(period) {
    var today = getTodayNumber(), monthKey = getMonthKey(new Date()), r = { omzet: 0, laba: 0, nota: 0, cash: 0, qris: 0, transfer: 0, labels: [], om: [], lb: [] };
    var i, k, n, slot, ok, seen = [], found, hourly = (period == "hari" || period == "kemarin"), start;
    if (hourly) { n = 24; start = period == "hari" ? today : today - 1; }
    else if (period == "minggu") { n = 7; start = today - 6; }
    else { n = new Date().getDate(); start = today - n + 1; }
    for (k = 0; k < n; k++) {
        r.om.push(0); r.lb.push(0);
        r.labels.push(hourly ? k + ":00" : new Date((start + k) * 86400000).getUTCDate() + "/" + (new Date((start + k) * 86400000).getUTCMonth() + 1));
    }
    for (i = 0; i < trxNotaIds.length; i++) {
        if (period == "bulan") { ok = trxMonthKeys[i] == monthKey; }
        else if (hourly) { ok = trxDayNumbers[i] == start; }
        else { ok = trxDayNumbers[i] >= start && trxDayNumbers[i] <= today; }
        if (!ok) { continue; }
        r.omzet += trxRevenues[i]; r.laba += trxProfits[i];
        if (trxMethods[i] == "QRIS") { r.qris += trxRevenues[i]; } else if (trxMethods[i] == "Transfer") { r.transfer += trxRevenues[i]; } else { r.cash += trxRevenues[i]; }
        slot = hourly ? parseInt(trxDateTimes[i].substring(12, 14), 10) : trxDayNumbers[i] - start;
        if (slot >= 0 && slot < n) { r.om[slot] += trxRevenues[i]; r.lb[slot] += trxProfits[i]; }
        found = false;
        for (k = 0; k < seen.length; k++) { if (seen[k] == trxNotaIds[i]) { found = true; } }
        if (!found) { seen.push(trxNotaIds[i]); }
    }
    r.nota = seen.length;
    return r;
}

/* ----- Perkecil gambar di canvas tersembunyi -> JPEG 0.75 (dipakai foto produk & QRIS) ----- */
function readImage(file, max, callback) {
    var fr = new FileReader();
    fr.onload = function () {
        var im = new Image();
        im.onload = function () {
            var r = Math.min(1, max / Math.max(im.width, im.height)), cv = document.createElement("canvas");
            cv.width = Math.round(im.width * r); cv.height = Math.round(im.height * r);
            var g = cv.getContext("2d"); g.fillStyle = "#fff"; g.fillRect(0, 0, cv.width, cv.height); g.drawImage(im, 0, 0, cv.width, cv.height);
            callback(cv.toDataURL("image/jpeg", 0.75));
        };
        im.src = fr.result;
    };
    fr.readAsDataURL(file);
}

/* ===================================================================
   SHA-256 murni JavaScript (tanpa crypto.subtle, aman dipakai di file:///)
   APA FUNGSI : sha256Hex("abc") -> 64 karakter hex huruf kecil, SAMA dengan MessageDigest Java.
   CARA KERJA : 1) teks diubah ke byte UTF-8, 2) byte diberi padding hingga kelipatan 64,
                3) tiap blok 64 byte diproses 64 putaran dengan konstanta K, 4) 8 nilai hasil ditulis hex.
   =================================================================== */
var SHA_K = [
    0x428a2f98, 0x71374491, 0xb5c0fbcf, 0xe9b5dba5, 0x3956c25b, 0x59f111f1, 0x923f82a4, 0xab1c5ed5,
    0xd807aa98, 0x12835b01, 0x243185be, 0x550c7dc3, 0x72be5d74, 0x80deb1fe, 0x9bdc06a7, 0xc19bf174,
    0xe49b69c1, 0xefbe4786, 0x0fc19dc6, 0x240ca1cc, 0x2de92c6f, 0x4a7484aa, 0x5cb0a9dc, 0x76f988da,
    0x983e5152, 0xa831c66d, 0xb00327c8, 0xbf597fc7, 0xc6e00bf3, 0xd5a79147, 0x06ca6351, 0x14292967,
    0x27b70a85, 0x2e1b2138, 0x4d2c6dfc, 0x53380d13, 0x650a7354, 0x766a0abb, 0x81c2c92e, 0x92722c85,
    0xa2bfe8a1, 0xa81a664b, 0xc24b8b70, 0xc76c51a3, 0xd192e819, 0xd6990624, 0xf40e3585, 0x106aa070,
    0x19a4c116, 0x1e376c08, 0x2748774c, 0x34b0bcb5, 0x391c0cb3, 0x4ed8aa4a, 0x5b9cca4f, 0x682e6ff3,
    0x748f82ee, 0x78a5636f, 0x84c87814, 0x8cc70208, 0x90befffa, 0xa4506ceb, 0xbef9a3f7, 0xc67178f2];

/* Putar bit ke kanan sebanyak n (operasi dasar SHA-256) */
function rotr(x, n) { return (x >>> n) | (x << (32 - n)); }

function sha256Hex(text) {
    var bin = unescape(encodeURIComponent(text)), bytes = [], i, j, t;
    for (i = 0; i < bin.length; i++) { bytes.push(bin.charCodeAt(i)); }
    var bitLen = bytes.length * 8;
    bytes.push(0x80);
    while (bytes.length % 64 != 56) { bytes.push(0); }
    for (i = 7; i >= 0; i--) { bytes.push(i >= 4 ? 0 : (bitLen >>> (i * 8)) & 0xff); }   /* panjang 64-bit (teks pendek: 32-bit cukup) */
    var h = [0x6a09e667, 0xbb67ae85, 0x3c6ef372, 0xa54ff53a, 0x510e527f, 0x9b05688c, 0x1f83d9ab, 0x5be0cd19];
    var w = [], a, b, c, d, e, f, g, hh, s0, s1, ch, maj, t1, t2;
    for (i = 0; i < bytes.length; i += 64) {
        for (j = 0; j < 16; j++) { w[j] = (bytes[i + j * 4] << 24) | (bytes[i + j * 4 + 1] << 16) | (bytes[i + j * 4 + 2] << 8) | bytes[i + j * 4 + 3]; }
        for (j = 16; j < 64; j++) {
            s0 = rotr(w[j - 15], 7) ^ rotr(w[j - 15], 18) ^ (w[j - 15] >>> 3);
            s1 = rotr(w[j - 2], 17) ^ rotr(w[j - 2], 19) ^ (w[j - 2] >>> 10);
            w[j] = (w[j - 16] + s0 + w[j - 7] + s1) | 0;
        }
        a = h[0]; b = h[1]; c = h[2]; d = h[3]; e = h[4]; f = h[5]; g = h[6]; hh = h[7];
        for (j = 0; j < 64; j++) {
            s1 = rotr(e, 6) ^ rotr(e, 11) ^ rotr(e, 25);
            ch = (e & f) ^ (~e & g);
            t1 = (hh + s1 + ch + SHA_K[j] + w[j]) | 0;
            s0 = rotr(a, 2) ^ rotr(a, 13) ^ rotr(a, 22);
            maj = (a & b) ^ (a & c) ^ (b & c);
            t2 = (s0 + maj) | 0;
            hh = g; g = f; f = e; e = (d + t1) | 0; d = c; c = b; b = a; a = (t1 + t2) | 0;
        }
        h[0] = (h[0] + a) | 0; h[1] = (h[1] + b) | 0; h[2] = (h[2] + c) | 0; h[3] = (h[3] + d) | 0;
        h[4] = (h[4] + e) | 0; h[5] = (h[5] + f) | 0; h[6] = (h[6] + g) | 0; h[7] = (h[7] + hh) | 0;
    }
    var hex = "";
    for (i = 0; i < 8; i++) {
        t = (h[i] >>> 0).toString(16);
        while (t.length < 8) { t = "0" + t; }
        hex += t;
    }
    return hex;
}
