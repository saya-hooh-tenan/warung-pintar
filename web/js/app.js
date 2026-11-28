/* ===================================================================
   app.js  : menghubungkan tombol (event) dengan tampilan layar:
             Login, Kasir, Riwayat, Stok, Laporan, Sinkronisasi.
   =================================================================== */
var authMode = "masuk", payMethod = "Tunai", search = "", filt = "Semua", stokTab = "daftar", period = "hari", gridMode = true;
var editIdx = -1, pickEmoji = "📦", pickImg = "";
var PRESET = ["🍜", "💧", "🍞", "🥚", "🍬", "🧼", "📦"];

/* ===== LOGIN / DAFTAR: username dicek tanpa membedakan huruf besar-kecil ===== */
function setAuth(m) {
    authMode = m; setActiveTab(["tM", "tD"], m == "masuk" ? "tM" : "tD");
    $("authBtn").textContent = m == "masuk" ? "Masuk" : "Buat Akun"; $("authErr").textContent = "";
}
function setBusy(busy) {
    $("authBtn").disabled = busy;
    if (busy) { $("authErr").textContent = "Menghubungkan ke server..."; }
}
/* Tombol utama: username diubah huruf kecil & harus [a-z0-9_-]; lalu login/daftar lintas perangkat */
function doAuth() {
    var u = $("uName").value.trim().toLowerCase(), p = $("uPass").value, err = $("authErr");
    if (u == "" || p == "") { err.textContent = "Username dan kata sandi wajib diisi."; return; }
    if (!/^[a-z0-9_-]{3,20}$/.test(u)) { err.textContent = "Username 3-20 karakter: huruf kecil, angka, _ atau -"; return; }
    setBusy(true);
    if (authMode == "daftar") {
        authRegister(u, p, function (error) { setBusy(false); if (error == "") { showApp(u); } else { err.textContent = error; } });
    } else {
        authLogin(u, p, function (error) { setBusy(false); if (error == "") { showApp(u); } else { err.textContent = error; } });
    }
}
/* Menampilkan aplikasi setelah sesi dibuka oleh dataStore */
function showApp(u) {
    $("auth").hidden = true; $("app").hidden = false;
    $("userBadge").textContent = "👤 " + u; $("userBadgeM").textContent = "👤 " + u; go("kasir");
}
/* Auto-login (sesi tersimpan di browser): muat data lokal lalu samakan dengan server */
function startUser(u) {
    loggedInUser = u; currentPasswordHash = getStoredHash(u); loadUserData();
    showApp(u);
    cloudPull(function () { go("kasir"); });
}
function logout() { localStorage.removeItem("wp_active_user"); location.reload(); }

/* ===== NAVIGASI antar layar ===== */
function go(v) {
    var vs = ["kasir", "riwayat", "stok", "laporan"], i, bs = document.querySelectorAll("nav button[data-v]");
    for (i = 0; i < vs.length; i++) { $("v-" + vs[i]).className = "view" + (vs[i] == v ? "" : " hide"); }
    for (i = 0; i < bs.length; i++) { bs[i].className = bs[i].getAttribute("data-v") == v ? "on" : ""; }
    if (v == "kasir") { renderKasir(); } if (v == "riwayat") { renderRiwayat(); }
    if (v == "stok") { renderStok(); } if (v == "laporan") { renderLaporan(); }
    window.scrollTo(0, 0);
}
function thumb(i) { return productImages[i] ? '<img src="' + productImages[i] + '">' : (productEmojis[i] || "📦"); }

/* ===== KASIR: cari (Linear Search) + filter status + Grid/List ===== */
function renderKasir() {
    var cs = ["Semua", "Aman", "Menipis", "Habis"], h = "", i, q = search.toLowerCase(), st;
    for (i = 0; i < cs.length; i++) { h += '<button class="' + (filt == cs[i] ? "on" : "") + '" onclick="filt=\'' + cs[i] + '\';renderKasir()">' + cs[i] + '</button>'; }
    $("chips").innerHTML = h; $("grid").className = "grid" + (gridMode ? "" : " list"); $("gridBtn").textContent = gridMode ? "☰ List" : "▦ Grid";
    h = "";
    for (i = 0; i < productNames.length; i++) {
        if (q != "" && productNames[i].toLowerCase().indexOf(q) < 0) { continue; }
        st = stockStatus(i); if (filt != "Semua" && filt != st[0]) { continue; }
        h += '<div class="pcard' + (stocks[i] <= 0 ? " off" : "") + '" onclick="addCart(' + i + ')"><div class="thumb">' + thumb(i) + '</div><div><b>' + esc(productNames[i]) + '</b><span class="mut">' + formatRupiah(sellPrices[i]) + ' · stok ' + stocks[i] + '</span> <span class="pill ' + st[1] + '">' + st[0] + '</span></div></div>';
    }
    if (h == "") { h = '<p class="mut">' + (productNames.length == 0 ? "Belum ada produk. Tambahkan di menu Stok 📦" : "Produk tidak ditemukan.") + '</p>'; }
    $("grid").innerHTML = h; renderCart();
}
function toggleGrid() { gridMode = !gridMode; renderKasir(); }

/* ===== KERANJANG ===== */
function addCart(i) {
    if (stocks[i] <= 0) { showToast("Stok habis."); return; }
    var k = findCartPosition(productNames[i]);
    if (k < 0) { cartNames.push(productNames[i]); cartQuantities.push(1); }
    else if (cartQuantities[k] < stocks[i]) { cartQuantities[k]++; } else { showToast("Jumlah melebihi stok."); }
    renderCart();
}
function changeQty(k, d) {
    var p = findProduct(cartNames[k]);
    cartQuantities[k] += d;
    if (cartQuantities[k] > stocks[p]) { cartQuantities[k] = stocks[p]; }
    if (cartQuantities[k] <= 0) { cartNames.splice(k, 1); cartQuantities.splice(k, 1); }
    renderCart();
}
function cartTotal() {
    var t = 0, k;
    for (k = 0; k < cartNames.length; k++) { t += sellPrices[findProduct(cartNames[k])] * cartQuantities[k]; }
    return t;
}
function renderCart() {
    var h = "", k, n = 0, p, b = $("cartBar");
    for (k = 0; k < cartNames.length; k++) {
        p = findProduct(cartNames[k]); n += cartQuantities[k];
        h += '<div class="item"><div><b>' + esc(cartNames[k]) + '</b><br><span class="mut">' + formatRupiah(sellPrices[p]) + '</span></div><span class="qty"><button onclick="changeQty(' + k + ',-1)">−</button> ' + cartQuantities[k] + ' <button onclick="changeQty(' + k + ',1)">+</button></span></div>';
    }
    $("cartList").innerHTML = h || '<p class="mut">Keranjang kosong. Ketuk produk untuk menambah.</p>';
    $("cTotal").textContent = formatRupiah(cartTotal());
    b.style.display = n > 0 ? "block" : "none"; b.textContent = n + " item | " + formatRupiah(cartTotal()) + " >";
    calcChange();
}
function openCart() { $("cart").classList.add("open"); }
function closeCart() { $("cart").classList.remove("open"); }
function setPay(m) { payMethod = m; setActiveTab(["pT", "pQ"], m == "Tunai" ? "pT" : "pQ"); $("cashBox").style.display = m == "Tunai" ? "block" : "none"; }
function quick(v) { $("cash").value = v == 0 ? cartTotal() : v; calcChange(); }
function calcChange() { var c = Number($("cash").value) || 0, t = cartTotal(); $("kemb").textContent = c >= t ? formatRupiah(c - t) : "Rp0"; }

/* ===== PEMBAYARAN: validasi -> konfirmasi -> simpan -> struk ===== */
function pay() {
    var t = cartTotal(), ghost = '<button class="btn ghost" style="width:100%;margin-top:8px" onclick="closeModal()">Batal</button>';
    if (cartNames.length == 0) { showToast("Keranjang masih kosong."); return; }
    if (payMethod == "Tunai") {
        if ((Number($("cash").value) || 0) < t) { showToast("Uang diterima kurang dari total."); return; }
        openModal('<h3>Konfirmasi Pembayaran Tunai</h3><p>Total ' + formatRupiah(t) + '<br>Kembalian ' + $("kemb").textContent + '</p><button class="btn pri" onclick="finalize()">Konfirmasi</button>' + ghost);
    } else if (qrisImage == "") {
        openModal('<h3>QRIS Belum Diatur</h3><p class="mut">Tambahkan gambar QRIS toko Anda terlebih dahulu.</p><button class="btn pri" onclick="closeModal();closeCart();go(\'laporan\')">Tambah QRIS Sekarang</button>' + ghost);
    } else {
        openModal('<h3>Pembayaran QRIS</h3><img class="qimg" style="width:100%;height:auto" src="' + qrisImage + '"><p>Total ' + formatRupiah(t) + '</p><button class="btn pri" onclick="finalize()">Pembayaran Diterima</button>' + ghost);
    }
}
/* Menyimpan satu baris transaksi per barang (sama seperti Android), kurangi stok, catat log "Keluar" */
function finalize() {
    var now = new Date(), total = cartTotal(), nota = makeNotaId(now), dt = getDateTimeText(now), k, p, q, rev, struk = "";
    var method = payMethod == "Tunai" ? "Cash" : "QRIS", cash = Number($("cash").value) || 0, paid = method == "Cash" ? cash : total;
    lastTrxNumber++;
    for (k = 0; k < cartNames.length; k++) {
        p = findProduct(cartNames[k]); q = cartQuantities[k]; rev = sellPrices[p] * q;
        stocks[p] -= q;
        trxNumbers.push(lastTrxNumber); trxNotaIds.push(nota); trxDateTimes.push(dt); trxDayNumbers.push(getDayNumber(now)); trxMonthKeys.push(getMonthKey(now));
        trxProductNames.push(productNames[p]); trxQuantities.push(q); trxRevenues.push(rev); trxProfits.push((sellPrices[p] - costPrices[p]) * q);
        trxMethods.push(method); trxPaidAmounts.push(paid);
        moveTimes.push(dt); moveProductNames.push(productNames[p]); moveTypes.push("Keluar"); moveQuantities.push(q); moveNotes.push("Penjualan #" + nota);
        struk += '<div class="row"><span>' + esc(productNames[p]) + ' x' + q + '</span><span>' + formatRupiah(rev) + '</span></div>';
    }
    var extra = method == "Cash" ? '<div class="row"><span>Tunai</span><span>' + formatRupiah(cash) + '</span></div><div class="row"><span>Kembalian</span><span>' + formatRupiah(cash - total) + '</span></div>' : '<div class="row"><span>Metode</span><span>QRIS</span></div>';
    cartNames = []; cartQuantities = []; $("cash").value = ""; saveAll(); closeCart();
    openModal('<h2 style="color:var(--g)">✔ Transaksi Berhasil!</h2><p class="mut">Nota ' + nota + '<br>' + dt + '</p>' + struk + '<hr><div class="row"><b>Total</b><b>' + formatRupiah(total) + '</b></div>' + extra + '<button class="btn pri" onclick="closeModal()">Selesai</button>');
    renderKasir();
}

/* ===== RIWAYAT: kelompokkan baris per nota, terbaru di atas ===== */
function renderRiwayat() {
    var notas = [], i, k, found, h = "", items, total, last;
    for (i = trxNotaIds.length - 1; i >= 0; i--) {
        found = false;
        for (k = 0; k < notas.length; k++) { if (notas[k] == trxNotaIds[i]) { found = true; } }
        if (!found) { notas.push(trxNotaIds[i]); }
    }
    for (k = 0; k < notas.length; k++) {
        items = ""; total = 0;
        for (i = 0; i < trxNotaIds.length; i++) {
            if (trxNotaIds[i] == notas[k]) { items += (items == "" ? "" : ", ") + trxProductNames[i] + " x" + trxQuantities[i]; total += trxRevenues[i]; last = i; }
        }
        h += '<div class="card"><div class="row"><b>Nota ' + notas[k] + '</b><span class="pill">' + trxMethods[last] + '</span></div><div class="mut">' + trxDateTimes[last] + '<br>' + esc(items) + '</div><b>' + formatRupiah(total) + '</b></div>';
    }
    $("histList").innerHTML = h || '<p class="mut">Belum ada transaksi. Mulai berjualan di menu Kasir 🧾</p>';
}

/* ===== STOK: daftar (urut A-Z) + log pergerakan ===== */
function setStok(t) { stokTab = t; setActiveTab(["sD", "sL"], t == "daftar" ? "sD" : "sL"); renderStok(); }
function renderStok() {
    var h = "", i, k, o, st;
    if (stokTab == "daftar") {
        o = sortedProductIndexes();
        for (k = 0; k < o.length; k++) {
            i = o[k]; st = stockStatus(i);
            h += '<div class="item"><div class="thumb">' + thumb(i) + '</div><div><b>' + esc(productNames[i]) + '</b><br><span class="mut">Jual ' + formatRupiah(sellPrices[i]) + ' · Modal ' + formatRupiah(costPrices[i]) + ' · Stok ' + stocks[i] + '</span></div><span class="pill ' + st[1] + '">' + st[0] + '</span><button class="btn out" onclick="openProd(' + i + ')">Edit</button></div>';
        }
        if (h == "") { h = '<p class="mut">Belum ada produk. Ketuk "+ Tambah Produk".</p>'; }
    } else {
        for (i = moveTimes.length - 1; i >= 0; i--) {
            h += '<div class="item"><div><b>' + esc(moveProductNames[i]) + '</b><br><span class="mut">' + moveTimes[i] + ' · ' + esc(moveNotes[i]) + '</span></div><span class="pill ' + (moveTypes[i] == "Keluar" ? "r" : "") + '">' + moveTypes[i] + '</span><b>' + moveQuantities[i] + '</b></div>';
        }
        if (h == "") { h = '<p class="mut">Belum ada pergerakan stok.</p>'; }
    }
    $("stokList").innerHTML = h;
}

/* ===== MODAL TAMBAH/EDIT PRODUK: 7 emoji + "+" kustom + foto galeri ===== */
function openProd(i) {
    editIdx = i; pickEmoji = i >= 0 ? productEmojis[i] : "📦"; pickImg = i >= 0 ? productImages[i] : "";
    openModal('<h3>' + (i >= 0 ? "Edit" : "Tambah") + ' Produk</h3><input id="fN" placeholder="Nama produk" value="' + (i >= 0 ? esc(productNames[i]) : "") + '"><input id="fC" type="number" min="0" placeholder="Harga modal" value="' + (i >= 0 ? costPrices[i] : "") + '"><input id="fP" type="number" min="0" placeholder="Harga jual" value="' + (i >= 0 ? sellPrices[i] : "") + '"><input id="fS" type="number" min="0" placeholder="Stok" value="' + (i >= 0 ? stocks[i] : "") + '"><p class="mut">Ikon produk</p><div class="emo" id="emo"></div><input id="fE" placeholder="Ketik emoji" style="display:none" oninput="customEmoji(this.value)"><p class="mut">Atau foto dari galeri/PC</p><input type="file" accept="image/*" onchange="if(this.files[0])readImage(this.files[0],240,function(d){pickImg=d;drawEmoji();})"><div id="prev"></div><div class="err" id="pErr"></div><button class="btn pri" onclick="saveProd()">Simpan</button><button class="btn ghost" style="width:100%;margin-top:8px" onclick="closeModal()">Batal</button>');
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
    var n = cleanText($("fN").value).trim(), c = $("fC").value, p = $("fP").value, s = $("fS").value;
    if (n == "" || !isValidNumber(c) || !isValidNumber(p) || !isValidNumber(s)) { $("pErr").textContent = "Lengkapi semua kolom dengan angka yang valid."; return; }
    if (editIdx >= 0) {
        productNames[editIdx] = n; costPrices[editIdx] = Number(c); sellPrices[editIdx] = Number(p); stocks[editIdx] = Number(s);
        productEmojis[editIdx] = cleanText(pickEmoji); productImages[editIdx] = pickImg;
    } else {
        productNames.push(n); productCategories.push("Lainnya"); productEmojis.push(cleanText(pickEmoji)); productImages.push(pickImg);
        productSkus.push(nextSku); nextSku++; costPrices.push(Number(c)); sellPrices.push(Number(p)); stocks.push(Number(s));
    }
    saveAll(); closeModal(); renderStok();
}

/* ===== BARANG MASUK / KELUAR ===== */
function openMove() {
    if (productNames.length == 0) { showToast("Tambahkan produk dulu."); return; }
    var o = "", i;
    for (i = 0; i < productNames.length; i++) { o += '<option value="' + i + '">' + esc(productNames[i]) + ' (stok ' + stocks[i] + ')</option>'; }
    openModal('<h3>Barang Masuk / Keluar</h3><select id="mP">' + o + '</select><select id="mJ"><option>Masuk</option><option>Keluar</option></select><input id="mQty" type="number" min="1" placeholder="Jumlah"><div class="err" id="mErr"></div><button class="btn pri" onclick="saveMove()">Simpan</button><button class="btn ghost" style="width:100%;margin-top:8px" onclick="closeModal()">Batal</button>');
}
function saveMove() {
    var i = Number($("mP").value), j = $("mJ").value, q = Number($("mQty").value);
    if (!(q > 0) || q != Math.floor(q)) { $("mErr").textContent = "Jumlah harus bilangan bulat > 0."; return; }
    if (j == "Keluar" && q > stocks[i]) { $("mErr").textContent = "Stok tidak cukup."; return; }
    stocks[i] += (j == "Masuk" ? q : -q);
    moveTimes.push(getDateTimeText(new Date())); moveProductNames.push(productNames[i]); moveTypes.push(j); moveQuantities.push(q); moveNotes.push("Penyesuaian stok");
    saveAll(); closeModal(); renderStok();
}

/* ===== LAPORAN: KPI, grafik, metode bayar, QRIS ===== */
function renderLaporan() {
    var ps = ["hari", "kemarin", "minggu", "bulan"], pl = ["Hari ini", "Kemarin", "Minggu ini", "Bulan ini"], h = "", i, r = buildReport(period);
    for (i = 0; i < 4; i++) { h += '<button class="' + (period == ps[i] ? "on" : "") + '" onclick="period=\'' + ps[i] + '\';renderLaporan()">' + pl[i] + '</button>'; }
    $("perChips").innerHTML = h;
    $("kpis").innerHTML = '<div class="card">Omzet<b>' + formatRupiah(r.omzet) + '</b></div><div class="card">Laba kotor<b>' + formatRupiah(r.laba) + '</b></div><div class="card">Transaksi<b>' + r.nota + '</b></div><div class="card">Rata-rata nota<b>' + formatRupiah(r.nota ? r.omzet / r.nota : 0) + '</b></div>';
    var names = ["Tunai", "QRIS", "Transfer"], vals = [r.cash, r.qris, r.transfer];
    h = "";
    for (i = 0; i < 3; i++) { h += '<div class="row"><span>' + names[i] + '</span><span>' + formatRupiah(vals[i]) + '</span></div><div class="bar"><i style="width:' + (r.omzet ? vals[i] / r.omzet * 100 : 0) + '%"></i></div>'; }
    $("payBars").innerHTML = h;
    $("qrisBox").innerHTML = (qrisImage ? '<img class="qimg" src="' + qrisImage + '"><br>' : '<p class="mut">QRIS belum diatur.</p>') + '<input type="file" accept="image/*" onchange="if(this.files[0])readImage(this.files[0],360,function(d){qrisImage=d;saveAll();renderLaporan();})">';
    setSyncStatus(syncStatus);
    showTrend(r.labels, r.om, r.lb);
}
window.onresize = function () { if (!$("v-laporan").classList.contains("hide")) { drawTrend(); } };

/* ===== EKSPOR/IMPOR FILE (cadangan manual; sinkron server berjalan otomatis) ===== */
function exportData() { downloadText("WarungPintar_" + loggedInUser + "_backup.txt", buildSyncText()); showToast("Data diekspor."); }
function applyImport(text) {
    var err = importSyncText(text);
    if (err != "") { showToast(err); return; }
    showToast("Impor berhasil."); go("laporan");
}
function importData(input) {
    var fr = new FileReader();
    if (!input.files[0]) { return; }
    fr.onload = function () { applyImport(fr.result); input.value = ""; };
    fr.readAsText(input.files[0]);
}
/* ===== AWAL: login otomatis bila sesi tersimpan ===== */
(function () { var a = localStorage.getItem("wp_active_user"); if (a) { startUser(a); } })();
