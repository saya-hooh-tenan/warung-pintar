/* ===================================================================
   app.js : menghubungkan tombol dengan tampilan: Kasir, Riwayat, Stok, Laporan.
   Semua perubahan data lewat fungsi di dataStore.js (otomatis simpan + sinkron).
   =================================================================== */
var CATS = ["Semua", "Makanan", "Minuman", "Dapur", "Lainnya"];
var PRESET = ["🍜", "💧", "🍞", "🥚", "🍬", "🧼", "📦"];
var view = "kasir", search = "", filt = "Semua", gridMode = true, payMethod = "Tunai";
var hSearchText = "", hMethod = "Semua", stokTab = "daftar", period = "hari";
var cart = [], lastAdded = "", editId = "", pickEmoji = "📦", pickImg = "";

/* ===== AWAL: wajib login; sesi dicek ke server tapi tetap bisa dipakai saat offline ===== */
(function boot() {
    if (getToken() == "") { location.href = "login.html"; return; }
    loadStore(getCachedUser());
    $("app").hidden = false;
    $("userBadge").textContent = "@" + getCachedUser();
    onDataChanged = function () { renderCurrent(); };
    go("kasir");
    startAutoSync();
    getSession().then(function (u) { if (!u) { clearSession(); location.href = "login.html"; } }).catch(function () { });
    window.addEventListener("resize", function () { setSeg("paySeg", payMethod == "Tunai" ? 0 : 1); setSeg("stokSeg", stokTab == "daftar" ? 0 : 1); });
})();

/* ===== NAVIGASI ===== */
function go(v) {
    var vs = ["kasir", "riwayat", "stok", "laporan"], i, bs = document.querySelectorAll("nav button[data-v]");
    view = v;
    for (i = 0; i < vs.length; i++) { $("v-" + vs[i]).className = "view" + (vs[i] == v ? "" : " hide"); }
    for (i = 0; i < bs.length; i++) { bs[i].className = bs[i].getAttribute("data-v") == v ? "on" : ""; }
    renderCurrent(true);
    window.scrollTo(0, 0);
}
/* anim = true: kartu muncul bertahap (hanya saat pindah layar, bukan saat sinkron 4 detik) */
function renderCurrent(anim) {
    if (view == "kasir") { renderKasir(anim); }
    if (view == "riwayat") { renderRiwayat(anim); }
    if (view == "stok") { renderStok(anim); }
    if (view == "laporan") { renderLaporan(anim); }
}
function doLogout() { signOut().then(function () { location.href = "login.html"; }); }

/* ===== Util tampilan ===== */
function thumbOf(p) { return store.images[p.id] ? '<img src="' + store.images[p.id] + '">' : esc(p.emoji || "📦"); }
function sortedActive() {
    var list = activeProducts();
    list.sort(function (a, b) { return a.name.toLowerCase() < b.name.toLowerCase() ? -1 : 1; });
    return list;
}
function statusPill(p) { var st = stockStatus(stockOf(p)); return '<span class="pill ' + st[1] + '">' + st[0] + '</span>'; }

/* ===== KASIR: cari + chip kategori + Grid/List ===== */
function renderKasir(anim) {
    var h = "", i, q = search.toLowerCase(), list = sortedActive(), p;
    for (i = 0; i < CATS.length; i++) { h += '<button class="' + (filt == CATS[i] ? "on" : "") + '" onclick="filt=\'' + CATS[i] + '\';renderKasir(true)">' + CATS[i] + '</button>'; }
    $("chips").innerHTML = h; $("grid").className = "grid" + (gridMode ? "" : " list"); $("gridBtn").textContent = gridMode ? "☰ List" : "▦ Grid";
    h = "";
    for (i = 0; i < list.length; i++) {
        p = list[i];
        if (q != "" && p.name.toLowerCase().indexOf(q) < 0) { continue; }
        if (filt != "Semua" && p.category != filt) { continue; }
        h += '<div class="pcard' + (stockOf(p) <= 0 ? " off" : "") + '" onclick="addCart(\'' + esc(p.id).replace(/'/g, "\\'") + '\')"><div class="thumb">' + thumbOf(p) + '</div><div><b>' + esc(p.name) + '</b><span class="mut">' + formatRupiah(p.sell) + ' · stok ' + stockOf(p) + '</span> ' + statusPill(p) + '</div></div>';
    }
    if (h == "") { h = '<p class="mut">' + (list.length == 0 ? "Belum ada produk. Tambahkan di menu Stok 📦" : "Produk tidak ditemukan.") + '</p>'; }
    $("grid").innerHTML = h;
    if (anim) { stagger($("grid")); }
    renderCart();
}
function toggleGrid() { gridMode = !gridMode; renderKasir(true); }

/* ===== KERANJANG ===== */
function cartPos(id) { var k; for (k = 0; k < cart.length; k++) { if (cart[k].id == id) { return k; } } return -1; }
function addCart(id) {
    var p = findProductById(id), k = cartPos(id);
    if (!p || stockOf(p) <= 0) { showToast("Stok habis."); return; }
    if (k < 0) { cart.push({ id: id, qty: 1 }); lastAdded = id; }
    else if (cart[k].qty < stockOf(p)) { cart[k].qty++; } else { showToast("Jumlah melebihi stok."); return; }
    renderCart(true);
}
function chg(k, d) {
    var p = findProductById(cart[k].id);
    cart[k].qty += d;
    if (cart[k].qty > stockOf(p)) { cart[k].qty = stockOf(p); }
    if (cart[k].qty <= 0) { cart.splice(k, 1); }
    renderCart(true);
}
function cartTotal() {
    var t = 0, k, p;
    for (k = 0; k < cart.length; k++) { p = findProductById(cart[k].id); if (p) { t += p.sell * cart[k].qty; } }
    return t;
}
function renderCart(changed) {
    var h = "", k, n = 0, p, b = $("cartBar"), before = b.textContent;
    for (k = cart.length - 1; k >= 0; k--) { if (!findProductById(cart[k].id) || findProductById(cart[k].id).deleted) { cart.splice(k, 1); } }
    for (k = 0; k < cart.length; k++) {
        p = findProductById(cart[k].id); n += cart[k].qty;
        h += '<div class="item' + (cart[k].id == lastAdded ? " slidein" : "") + '"><div><b>' + esc(p.name) + '</b><br><span class="mut">' + formatRupiah(p.sell) + '</span></div><span class="qty"><button onclick="chg(' + k + ',-1)">−</button> ' + cart[k].qty + ' <button onclick="chg(' + k + ',1)">+</button></span></div>';
    }
    lastAdded = "";
    $("cartList").innerHTML = h || '<p class="mut">Keranjang kosong. Ketuk produk untuk menambah.</p>';
    $("cTotal").textContent = formatRupiah(cartTotal());
    b.style.display = n > 0 ? "block" : "none"; b.textContent = n + " item | " + formatRupiah(cartTotal()) + " >";
    if (changed) { pulse($("cTotal")); if (before == "" || b.style.display == "block") { b.classList.remove("pop"); void b.offsetWidth; b.classList.add("pop"); } }
    calcChange();
}
function openCart() { $("cart").classList.add("open"); setSeg("paySeg", payMethod == "Tunai" ? 0 : 1); }
function closeCart() { $("cart").classList.remove("open"); }
function setPay(m) { payMethod = m; setSeg("paySeg", m == "Tunai" ? 0 : 1); $("cashBox").style.display = m == "Tunai" ? "block" : "none"; }
function quick(v) { $("cash").value = v == 0 ? cartTotal() : v; calcChange(); }
function calcChange() { var c = Number($("cash").value) || 0, t = cartTotal(); $("kemb").textContent = c >= t ? formatRupiah(c - t) : "Rp0"; }

/* ===== PEMBAYARAN: validasi -> konfirmasi -> simpan -> struk ===== */
function pay() {
    var t = cartTotal(), ghost = '<button class="btn ghost" style="width:100%;margin-top:8px" onclick="closeModal()">Batal</button>';
    if (cart.length == 0) { showToast("Keranjang masih kosong."); return; }
    if (payMethod == "Tunai") {
        if ((Number($("cash").value) || 0) < t) { showToast("Uang diterima kurang dari total."); return; }
        openModal('<h3>Konfirmasi Pembayaran Tunai</h3><p>Total ' + formatRupiah(t) + '<br>Kembalian ' + $("kemb").textContent + '</p><button class="btn pri" onclick="finalize()">Konfirmasi</button>' + ghost);
    } else if (store.qris == "") {
        openModal('<h3>QRIS Belum Diatur</h3><p class="mut">Tambahkan gambar QRIS toko Anda terlebih dahulu.</p><button class="btn pri" onclick="closeModal();closeCart();go(\'laporan\')">Tambah QRIS Sekarang</button>' + ghost);
    } else {
        openModal('<h3>Pembayaran QRIS</h3><img class="qimg" style="width:100%;height:auto" src="' + store.qris + '"><p>Total ' + formatRupiah(t) + '</p><button class="btn pri" onclick="finalize()">Pembayaran Diterima</button>' + ghost);
    }
}
function finalize() {
    var method = payMethod == "Tunai" ? "Cash" : "QRIS", paid = method == "Cash" ? (Number($("cash").value) || 0) : cartTotal();
    var nota = recordSale(cart, method, paid);
    cart = []; $("cash").value = ""; closeCart();
    showReceipt(nota, "Transaksi Berhasil!");
    renderKasir();
}

/* ===== STRUK: isi, cetak, bagikan ===== */
function receiptText(nota) {
    var ls = linesOfNota(nota), i, t = 0, s = "WarungPintar\nNota " + nota + "\n" + (ls[0] ? ls[0].time : "") + "\n";
    for (i = 0; i < ls.length; i++) { s += ls[i].name + " x" + ls[i].qty + "  " + formatRupiah(ls[i].revenue) + "\n"; t += ls[i].revenue; }
    return s + "Total " + formatRupiah(t) + "\nMetode " + (ls[0] && ls[0].method == "Cash" ? "Tunai" : (ls[0] ? ls[0].method : ""));
}
function showReceipt(nota, title) {
    var ls = linesOfNota(nota), i, t = 0, h = '<h2 style="color:var(--g)">✔ ' + title + '</h2><p class="mut">Nota ' + nota + '<br>' + (ls[0] ? ls[0].time : "") + '</p>';
    for (i = 0; i < ls.length; i++) { h += '<div class="row"><span>' + esc(ls[i].name) + ' x' + ls[i].qty + '</span><span>' + formatRupiah(ls[i].revenue) + '</span></div>'; t += ls[i].revenue; }
    h += '<hr><div class="row"><b>Total</b><b>' + formatRupiah(t) + '</b></div>';
    if (ls[0] && ls[0].method == "Cash") { h += '<div class="row"><span>Tunai</span><span>' + formatRupiah(ls[0].paid) + '</span></div><div class="row"><span>Kembalian</span><span>' + formatRupiah(ls[0].paid - t) + '</span></div>'; }
    else if (ls[0]) { h += '<div class="row"><span>Metode</span><span>' + ls[0].method + '</span></div>'; }
    h += '<div class="gap noprint" style="margin-top:12px"><button class="btn out" style="flex:1" onclick="window.print()">🖨 Cetak</button><button class="btn out" style="flex:1" onclick="shareReceipt(\'' + nota + '\')">↗ Bagikan</button></div><button class="btn pri noprint" onclick="closeModal()">Selesai</button>';
    openModal(h);
}
function shareReceipt(nota) {
    var text = receiptText(nota);
    if (navigator.share) { navigator.share({ title: "Struk WarungPintar", text: text }).catch(function () { }); }
    else if (navigator.clipboard) { navigator.clipboard.writeText(text).then(function () { showToast("Struk disalin ke papan klip."); }); }
    else { showToast("Fitur bagikan tidak tersedia di browser ini."); }
}

/* ===== RIWAYAT: cari nota/produk + filter metode + ringkasan + detail ===== */
function renderRiwayat(anim) {
    var notas = distinctNotas(), q = hSearchText.trim().toLowerCase(), ms = ["Semua", "Tunai", "QRIS"], h = "", k, i, ls, total, show, count = 0, omzet = 0, items;
    for (i = 0; i < ms.length; i++) { h += '<button class="' + (hMethod == ms[i] ? "on" : "") + '" onclick="hMethod=\'' + ms[i] + '\';renderRiwayat(true)">' + ms[i] + '</button>'; }
    $("hChips").innerHTML = h; h = "";
    for (k = 0; k < notas.length; k++) {
        ls = linesOfNota(notas[k]); total = 0; items = ""; show = q == "" || notas[k].toLowerCase().indexOf(q) >= 0;
        for (i = 0; i < ls.length; i++) {
            total += ls[i].revenue; items += (items == "" ? "" : ", ") + ls[i].name + " x" + ls[i].qty;
            if (ls[i].name.toLowerCase().indexOf(q) >= 0) { show = true; }
        }
        var mname = ls[0].method == "Cash" ? "Tunai" : ls[0].method;
        if (hMethod != "Semua" && hMethod != mname) { show = false; }
        if (!show) { continue; }
        count++; omzet += total;
        h += '<div class="card hcard" onclick="showReceipt(\'' + notas[k] + '\',\'Detail Transaksi\')"><div class="row"><b>Nota ' + notas[k] + '</b><span class="pill">' + mname + '</span></div><div class="mut">' + ls[0].time + '<br>' + esc(items) + '</div><b>' + formatRupiah(total) + '</b></div>';
    }
    $("hSummary").innerHTML = '<div class="card">Transaksi<b>' + count + '</b></div><div class="card">Omzet<b>' + formatRupiah(omzet) + '</b></div>';
    $("histList").innerHTML = h || '<p class="mut">Belum ada transaksi yang cocok. Mulai berjualan di menu Kasir 🧾</p>';
    if (anim) { stagger($("histList")); }
}

/* ===== STOK: Daftar + Log; peringatan stok menipis ===== */
function setStok(t) { stokTab = t; setSeg("stokSeg", t == "daftar" ? 0 : 1); renderStok(true); }
function renderStok(anim) {
    var h = "", i, list, p, s, low = 0, ms;
    setSeg("stokSeg", stokTab == "daftar" ? 0 : 1);
    if (stokTab == "daftar") {
        list = sortedActive();
        for (i = 0; i < list.length; i++) { if (stockOf(list[i]) <= 5) { low++; } }
        if (low > 0) { h += '<div class="card" style="border-color:#f3dd9a;background:#fffaf0">⚠ <b>' + low + ' produk</b> stoknya menipis / habis.</div>'; }
        for (i = 0; i < list.length; i++) {
            p = list[i]; s = stockOf(p);
            h += '<div class="item"><div class="thumb">' + thumbOf(p) + '</div><div><b>' + esc(p.name) + '</b> <span class="mut">· ' + esc(p.category) + '</span><br><span class="mut">Jual ' + formatRupiah(p.sell) + ' · Modal ' + formatRupiah(p.cost) + ' · Stok ' + s + '</span></div>' + statusPill(p) +
                 '<button class="btn out" onclick="openProd(\'' + p.id.replace(/'/g, "\\'") + '\')">Edit</button><button class="btn dng" onclick="askDelete(\'' + p.id.replace(/'/g, "\\'") + '\')">Hapus</button></div>';
        }
        if (list.length == 0) { h += '<p class="mut">Belum ada produk. Ketuk "+ Tambah Produk".</p>'; }
    } else {
        ms = store.movements.slice().reverse();
        for (i = 0; i < ms.length; i++) {
            h += '<div class="item"><div><b>' + esc(ms[i].name) + '</b><br><span class="mut">' + ms[i].time + ' · ' + esc(ms[i].note) + '</span></div><span class="pill ' + (ms[i].type == "Keluar" ? "r" : "") + '">' + ms[i].type + '</span><b>' + ms[i].qty + '</b></div>';
        }
        if (h == "") { h = '<p class="mut">Belum ada pergerakan stok.</p>'; }
    }
    $("stokList").innerHTML = h;
    if (anim) { stagger($("stokList")); }
}

/* ----- Hapus produk (dengan konfirmasi) ----- */
function askDelete(id) {
    var p = findProductById(id);
    openModal('<h3>Hapus Produk?</h3><p>"' + esc(p.name) + '" akan dihapus dari semua perangkat. Riwayat transaksi tetap tersimpan.</p><button class="btn dng" style="width:100%" onclick="doDelete(\'' + id.replace(/'/g, "\\'") + '\')">Ya, Hapus</button><button class="btn ghost" style="width:100%;margin-top:8px" onclick="closeModal()">Batal</button>');
}
function doDelete(id) {
    var k = cartPos(id);
    if (k >= 0) { cart.splice(k, 1); }
    removeProduct(findProductById(id)); closeModal(); renderStok(); showToast("Produk dihapus.");
}

/* ----- Modal Tambah/Edit Produk: nama, kategori, harga, stok, 7 emoji + "+", foto ----- */
function openProd(id) {
    var p = id === -1 ? null : findProductById(id), i, cats = "";
    editId = p ? p.id : ""; pickEmoji = p ? p.emoji : "📦"; pickImg = p ? (store.images[p.id] || "") : "";
    for (i = 1; i < CATS.length; i++) { cats += '<option' + (p && p.category == CATS[i] ? " selected" : "") + '>' + CATS[i] + '</option>'; }
    openModal('<h3>' + (p ? "Edit" : "Tambah") + ' Produk</h3><input id="fN" placeholder="Nama produk" value="' + (p ? esc(p.name) : "") + '"><select id="fK">' + cats + '</select><input id="fC" type="number" min="0" placeholder="Harga modal (beli)" value="' + (p ? p.cost : "") + '"><input id="fP" type="number" min="0" placeholder="Harga jual" value="' + (p ? p.sell : "") + '"><input id="fS" type="number" min="0" placeholder="Stok" value="' + (p ? stockOf(p) : "") + '"><p class="mut">Ikon produk</p><div class="emo" id="emo"></div><input id="fE" placeholder="Ketik emoji" style="display:none" oninput="customEmoji(this.value)"><p class="mut">Atau foto dari galeri/PC</p><input type="file" accept="image/*" onchange="if(this.files[0])readImage(this.files[0],240,function(d){pickImg=d;drawEmoji();})"><div id="prev"></div><div class="err" id="pErr"></div><button class="btn pri" onclick="saveProd()">Simpan</button><button class="btn ghost" style="width:100%;margin-top:8px" onclick="closeModal()">Batal</button>');
    drawEmoji();
}
function drawEmoji() {
    var h = "", k;
    for (k = 0; k < PRESET.length; k++) { h += '<button class="' + (pickEmoji == PRESET[k] && !pickImg ? "on" : "") + '" onclick="pickEmoji=\'' + PRESET[k] + '\';pickImg=\'\';drawEmoji()">' + PRESET[k] + '</button>'; }
    $("emo").innerHTML = h + '<button onclick="$(\'fE\').style.display=\'block\'">+</button>';
    $("prev").innerHTML = pickImg ? '<div class="item"><div class="thumb"><img src="' + pickImg + '"></div><button class="btn ghost" onclick="pickImg=\'\';drawEmoji()">Hapus foto</button></div>' : "";
}
function customEmoji(v) {
    if (!isValidEmoji(v)) { $("pErr").textContent = "Masukkan emoji saja (bukan huruf/angka)."; return; }
    $("pErr").textContent = ""; pickEmoji = v.trim(); pickImg = "";
}
function saveProd() {
    var n = $("fN").value.trim(), c = $("fC").value, pr = $("fP").value, s = $("fS").value, err;
    if (n == "" || !isValidNumber(c) || !isValidNumber(pr) || !isValidNumber(s)) { $("pErr").textContent = "Lengkapi semua kolom dengan angka yang valid."; return; }
    var f = { name: n, category: $("fK").value, emoji: pickEmoji, cost: Number(c), sell: Number(pr), stock: Number(s), image: pickImg };
    err = editId != "" ? editProduct(findProductById(editId), f) : addProduct(f);
    if (err != "") { $("pErr").textContent = err; return; }
    closeModal(); renderStok(); showToast("Produk tersimpan.");
}

/* ----- Barang Masuk / Keluar dengan alasan ----- */
function openMove() {
    var list = sortedActive(), o = "", i;
    if (list.length == 0) { showToast("Tambahkan produk dulu."); return; }
    for (i = 0; i < list.length; i++) { o += '<option value="' + esc(list[i].id) + '">' + esc(list[i].name) + ' (stok ' + stockOf(list[i]) + ')</option>'; }
    openModal('<h3>Barang Masuk / Keluar</h3><select id="mP">' + o + '</select><select id="mJ"><option>Masuk</option><option>Keluar</option></select><input id="mQty" type="number" min="1" placeholder="Jumlah"><input id="mNote" placeholder="Alasan / catatan (mis. Restock dari supplier)"><div class="err" id="mErr"></div><button class="btn pri" onclick="saveMove()">Simpan</button><button class="btn ghost" style="width:100%;margin-top:8px" onclick="closeModal()">Batal</button>');
}
function saveMove() {
    var p = findProductById($("mP").value), j = $("mJ").value, q = Number($("mQty").value), note = $("mNote").value.trim().replace(/\|/g, " ");
    if (!(q > 0) || q != Math.floor(q)) { $("mErr").textContent = "Jumlah harus bilangan bulat > 0."; return; }
    if (j == "Keluar" && q > stockOf(p)) { $("mErr").textContent = "Stok tidak cukup."; return; }
    stockMove(p, j, q, note == "" ? "Penyesuaian stok" : note);
    closeModal(); renderStok(); showToast("Stok diperbarui.");
}

/* ===== LAPORAN & PENGATURAN ===== */
function renderLaporan(anim) {
    var ps = ["hari", "kemarin", "minggu", "bulan"], pl = ["Hari ini", "Kemarin", "Minggu ini", "Bulan ini"], h = "", i, r = buildReport(period);
    for (i = 0; i < 4; i++) { h += '<button class="' + (period == ps[i] ? "on" : "") + '" onclick="period=\'' + ps[i] + '\';renderLaporan(true)">' + pl[i] + '</button>'; }
    $("perChips").innerHTML = h;
    $("kpis").innerHTML = '<div class="card">Omzet<b>' + formatRupiah(r.omzet) + '</b></div><div class="card">Laba Bersih<b>' + formatRupiah(r.laba) + '</b></div><div class="card">Transaksi<b>' + r.nota + '</b></div><div class="card">Rata-rata<b>' + formatRupiah(r.nota ? r.omzet / r.nota : 0) + '</b></div>';
    if (anim) { stagger($("kpis")); }
    var names = ["Tunai", "QRIS"], vals = [r.cash, r.qris];
    h = "";
    for (i = 0; i < 2; i++) { h += '<div class="row"><span>' + names[i] + '</span><span>' + formatRupiah(vals[i]) + '</span></div><div class="bar"><i style="width:' + (r.omzet ? vals[i] / r.omzet * 100 : 0) + '%"></i></div>'; }
    $("payBars").innerHTML = h;
    $("qrisBox").innerHTML = (store.qris ? '<img class="qimg" src="' + store.qris + '"><br>' : '<p class="mut">QRIS belum diatur.</p>') + '<input type="file" accept="image/*" onchange="if(this.files[0])readImage(this.files[0],360,function(d){store.qris=d;saveStore();renderLaporan();showToast(\'QRIS tersimpan.\')})">';
    renderSyncBadge();
    if (anim || !chartLabels.length || chartLabels.length != r.labels.length) { showTrend(r.labels, r.om, r.lb); }
    else { chartLabels = r.labels; chartOmzet = r.om; chartLaba = r.lb; drawTrend(); }
}
window.onresize = function () { if (view == "laporan") { drawTrend(); } };

/* ----- Ekspor / Impor JSON ----- */
function doExport() { downloadText("WarungPintar_" + currentUser + "_backup.json", exportJson()); showToast("Data diekspor."); }
function doImport(input) {
    var fr = new FileReader();
    if (!input.files[0]) { return; }
    fr.onload = function () {
        var err = importJson(fr.result); input.value = "";
        if (err != "") { showToast(err); return; }
        showToast("Impor berhasil (digabung dengan data yang ada)."); renderCurrent(true);
    };
    fr.readAsText(input.files[0]);
}
