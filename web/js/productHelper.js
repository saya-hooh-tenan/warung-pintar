/* ===================================================================
   productHelper.js (cermin ProductHelper.java)
   APA FUNGSI : format Rp, tanggal/nota, validasi, pengecil gambar, dan rekap laporan.
   =================================================================== */
/* Rp12.500 (titik ribuan gaya Indonesia). Angka negatif: -Rp12.500 */
function formatRupiah(n) {
    var v = Math.round(n), s = Math.abs(v).toString().replace(/\B(?=(\d{3})+(?!\d))/g, ".");
    return (v < 0 ? "-Rp" : "Rp") + s;
}
function pad2(n) { return n < 10 ? "0" + n : "" + n; }

/* Nomor hari (sama dengan Android) & kunci bulan 202611 */
function getDayNumber(d) { return Math.floor((d.getTime() - d.getTimezoneOffset() * 60000) / 86400000); }
function getMonthKey(d) { return d.getFullYear() * 100 + d.getMonth() + 1; }
/* Teks waktu "22/11/2026, 17.33.05" */
function getDateTimeText(d) {
    return pad2(d.getDate()) + "/" + pad2(d.getMonth() + 1) + "/" + d.getFullYear() + ", " + pad2(d.getHours()) + "." + pad2(d.getMinutes()) + "." + pad2(d.getSeconds());
}

/* Daftar nota unik (terbaru dulu) lewat loop + Linear Search */
function distinctNotas(onlyDay) {
    var out = [], i, k, found;
    for (i = store.transactions.length - 1; i >= 0; i--) {
        if (onlyDay !== undefined && store.transactions[i].day != onlyDay) { continue; }
        found = false;
        for (k = 0; k < out.length; k++) { if (out[k] == store.transactions[i].notaId) { found = true; } }
        if (!found) { out.push(store.transactions[i].notaId); }
    }
    return out;
}
function countNotas() { return distinctNotas().length; }
/* Nota: [urutan harian][HHmmssddMMyyyy] */
function makeNotaId(d) {
    return "" + (distinctNotas(getDayNumber(d)).length + 1) + pad2(d.getHours()) + pad2(d.getMinutes()) + pad2(d.getSeconds()) + pad2(d.getDate()) + pad2(d.getMonth() + 1) + d.getFullYear();
}
/* Baris-baris milik satu nota */
function linesOfNota(nota) {
    var out = [], i;
    for (i = 0; i < store.transactions.length; i++) { if (store.transactions[i].notaId == nota) { out.push(store.transactions[i]); } }
    return out;
}

function isValidNumber(text) { return text !== "" && !isNaN(Number(text)) && Number(text) >= 0; }
function isValidEmoji(text) { return text.trim() !== "" && !/[A-Za-z0-9]/.test(text); }
function stockStatus(stock) {
    if (stock <= 0) { return ["Habis", "r"]; }
    return stock <= 5 ? ["Menipis", "y"] : ["Aman", ""];
}

/* Rekap laporan per periode: KPI, titik grafik per jam/hari, total per metode */
function buildReport(period) {
    var now = new Date(), today = getDayNumber(now), mk = getMonthKey(now), hourly = (period == "hari" || period == "kemarin");
    var r = { omzet: 0, laba: 0, nota: 0, cash: 0, qris: 0, labels: [], om: [], lb: [] }, n, start, i, t, ok, slot, seen = [], k, found;
    if (hourly) { n = 24; start = period == "hari" ? today : today - 1; }
    else if (period == "minggu") { n = 7; start = today - 6; }
    else { n = now.getDate(); start = today - n + 1; }
    for (i = 0; i < n; i++) {
        r.om.push(0); r.lb.push(0);
        r.labels.push(hourly ? i + ":00" : new Date((start + i) * 86400000).getUTCDate() + "/" + (new Date((start + i) * 86400000).getUTCMonth() + 1));
    }
    for (i = 0; i < store.transactions.length; i++) {
        t = store.transactions[i];
        if (period == "bulan") { ok = t.month == mk; }
        else if (hourly) { ok = t.day == start; }
        else { ok = t.day >= start && t.day <= today; }
        if (!ok) { continue; }
        r.omzet += t.revenue; r.laba += t.profit;
        if (t.method == "QRIS") { r.qris += t.revenue; } else { r.cash += t.revenue; }
        slot = hourly ? new Date(t.ts).getHours() : t.day - start;
        if (slot >= 0 && slot < n) { r.om[slot] += t.revenue; r.lb[slot] += t.profit; }
        found = false;
        for (k = 0; k < seen.length; k++) { if (seen[k] == t.notaId) { found = true; } }
        if (!found) { seen.push(t.notaId); }
    }
    r.nota = seen.length;
    return r;
}

/* Perkecil gambar di canvas tersembunyi -> JPEG 0.75 */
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
        im.onerror = function () { showToast("Gambar ini tidak bisa dibuka. Coba foto lain."); };
        im.src = fr.result;
    };
    fr.readAsDataURL(file);
}
