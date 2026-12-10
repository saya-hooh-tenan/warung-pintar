/* ===================================================================
   app.js : menghubungkan tombol dengan tampilan: Kasir, Riwayat, Stok, Laporan.
   Semua perubahan data lewat fungsi di dataStore.js (otomatis simpan + sinkron).
   AKAR MASALAH TOMBOL HILANG yang diperbaiki di sini:
   - Tiap klik/sinkron dulu menulis ulang innerHTML (chip, grid, keranjang, daftar) -> tombol yang sedang
     ditekan dibuang & dibuat ulang. Sekarang: setHtml() melewati render yang hasilnya sama, chip hanya
     berganti kelas "on", keranjang memperbarui baris di tempat, tombol memakai satu pendengar klik (delegasi).
   - Render dari sinkronisasi ditunda selama jari/mouse masih menekan layar.
   - Boot dibungkus try/catch: kalau ada error, layar tetap tampil (tidak kosong).
   =================================================================== */
var CATS = ["Semua", "Makanan", "Minuman", "Dapur", "Lainnya"];
var PRESET = ["🍜", "💧", "🍞", "🥚", "🍬", "🧼", "📦"];
var view = "kasir", search = "", filt = "Semua", gridMode = true, payMethod = "Tunai";
var hSearchText = "", hMethod = "Semua", stokTab = "daftar", period = "hari";
var cart = [], lastCount = 0, editId = "", pickEmoji = "📦", pickImg = "";
var pressing = false, pendingRender = false, replayChart = true;

/* ===== AWAL: wajib login (atau Mode Lokal); sesi dicek ke server tapi tetap bisa dipakai saat offline ===== */
(function boot() {
    try {
        var user = getCachedUser();
        if (getToken() == "" || user == "") { clearSession(); location.replace("login.html"); return; }
        loadStore(user);
        $("app").hidden = false; $("boot").hidden = true;   /* tampil dulu, baru gambar isinya */
        $("userBadge").textContent = isLocalMode() ? "Mode Lokal" : "@" + user;
        onDataChanged = function () { if (pressing) { pendingRender = true; } else { renderCurrent(); } };
        watchSegs();
        wireEvents();
        setSeg("paySeg", 0); setSeg("stokSeg", 0);
        go("kasir");
        startAutoSync();
        if (!isLocalMode()) {
            getSession().then(function (u) { if (!u) { clearSession(); location.replace("login.html"); } })
                .catch(function (e) { if (e && e.status === 401) { clearSession(); location.replace("login.html"); } });
        }
    } catch (e) {
        if (window.console) { console.error(e); }
        if ($("app")) { $("app").hidden = false; }
        if ($("boot")) { $("boot").hidden = true; }
        showToast("Ada yang tidak beres saat membuka aplikasi. Coba muat ulang halaman.");
    }
})();

/* ===== Pendengar global: satu klik handler untuk semua tombol dinamis (data-act) ===== */
var ACTIONS = {
    add: function (el) { addCart(el.getAttribute("data-id")); },
    qty: function (el) { chg(el.getAttribute("data-id"), Number(el.getAttribute("data-d"))); },
    cat: function (el) { filt = el.getAttribute("data-v"); renderKasir(true); },
    hmeth: function (el) { hMethod = el.getAttribute("data-v"); renderRiwayat(true); },
    per: function (el) { period = el.getAttribute("data-v"); renderLaporan(true); },
    receipt: function (el) { showReceipt(el.getAttribute("data-id"), "Detail Transaksi"); },
    share: function (el) { shareReceipt(el.getAttribute("data-id")); },
    edit: function (el) { openProd(el.getAttribute("data-id")); },
    del: function (el) { askDelete(el.getAttribute("data-id")); },
    doDel: function (el) { doDelete(el.getAttribute("data-id")); },
    emoji: function (el) { pickEmoji = el.getAttribute("data-v"); pickImg = ""; drawEmoji(); },
    emojiMore: function () { $("fE").hidden = false; $("fE").focus(); },
    dropImg: function () { pickImg = ""; drawEmoji(); }
};
function wireEvents() {
    document.addEventListener("click", function (e) {
        var t = e.target.closest ? e.target.closest("[data-act]") : null;
        if (t && ACTIONS[t.getAttribute("data-act")]) { ACTIONS[t.getAttribute("data-act")](t, e); }
    });
    /* Kartu yang bukan <button> tetap bisa dioperasikan keyboard (Enter / Spasi) */
    document.addEventListener("keydown", function (e) {
        var t = e.target;
        if ((e.key == "Enter" || e.key == " ") && t && t.getAttribute && t.getAttribute("role") == "button" && t.getAttribute("data-act")) { e.preventDefault(); t.click(); }
        if (e.key == "Escape") { if (modalOpen()) { closeModal(); } else if ($("cart").classList.contains("open")) { closeCart(); } }
    });
    /* Jangan gambar ulang layar selama jari/mouse masih menekan: tombol tidak lenyap di tengah klik */
    document.addEventListener("pointerdown", function () { pressing = true; }, true);
    function release() { pressing = false; if (pendingRender) { pendingRender = false; renderCurrent(); } }
    document.addEventListener("pointerup", release, true);
    document.addEventListener("pointercancel", release, true);
    /* Kembali lewat tombol Back (halaman dari cache browser): segarkan tampilan */
    window.addEventListener("pageshow", function (e) { if (e.persisted) { loadStore(currentUser); renderCurrent(); placeAllSegs(); } });
    /* Tab lain mengubah data / keluar akun: ikuti */
    window.addEventListener("storage", function (e) {
        if (e.key == "wp_token" && !e.newValue) { location.replace("login.html"); }
        else if (e.key == "wp2_" + currentUser && e.newValue) { loadStore(currentUser); onDataChanged(); }
    });
    window.addEventListener("resize", function () { if (view == "laporan") { drawTrend(); } });
}

/* ===== NAVIGASI ===== */
function go(v) {
    var vs = ["kasir", "riwayat", "stok", "laporan"], i, bs = document.querySelectorAll("nav button[data-v]"), sec, changed = view != v;
    view = v;
    for (i = 0; i < vs.length; i++) { $("v-" + vs[i]).classList.toggle("hide", vs[i] != v); }
    for (i = 0; i < bs.length; i++) {
        var on = bs[i].getAttribute("data-v") == v;
        bs[i].classList.toggle("on", on);
        if (on) { bs[i].setAttribute("aria-current", "page"); } else { bs[i].removeAttribute("aria-current"); }
    }
    if (v == "laporan") { replayChart = true; }
    renderCurrent();
    sec = $("v-" + v);
    playAnim(sec, "viewin");   /* geser + pudar halus; hanya transform & opacity */
    if (changed || !sec._seen) { window.scrollTo(0, 0); }
    sec._seen = true;
    if (v == "stok") { setSeg("stokSeg", stokTab == "daftar" ? 0 : 1); }
    if (v == "kasir") { setSeg("paySeg", payMethod == "Tunai" ? 0 : 1); }
}
/* anim = true: kartu muncul bertahap (hanya saat pengguna mengganti filter, bukan saat sinkron 4 detik) */
function renderCurrent(anim) {
    try {
        if (view == "kasir") { renderKasir(anim); }
        if (view == "riwayat") { renderRiwayat(anim); }
        if (view == "stok") { renderStok(anim); }
        if (view == "laporan") { renderLaporan(anim); }
    } catch (e) { if (window.console) { console.error(e); } }
}
function doLogout() { signOut().then(function () { location.replace("login.html"); }); }

/* ===== Util tampilan ===== */
function thumbOf(p) { return store.images[p.id] ? '<img alt="" src="' + store.images[p.id] + '">' : esc(p.emoji || "📦"); }
function sortedActive() {
    var list = activeProducts();
    list.sort(function (a, b) { return a.name.toLowerCase() < b.name.toLowerCase() ? -1 : 1; });
    return list;
}
function statusPill(p) { var st = stockStatus(stockOf(p)); return '<span class="pill ' + st[1] + '">' + st[0] + '</span>'; }
/* Di kasir, label "Aman" tidak ditampilkan (cukup yang perlu perhatian: Menipis / Habis) */
function alertPill(p) { return stockOf(p) <= 5 ? statusPill(p) : ""; }
/* Chip filter: dibangun sekali; saat dipilih hanya kelas "on" yang berpindah (tombol tidak dibuang) */
function renderChips(box, items, active, act) {
    var key = "", h = "", i, btns, on;
    for (i = 0; i < items.length; i++) { key += items[i].v + "|" + items[i].t + ";"; }
    if (box.getAttribute("data-key") != key) {
        for (i = 0; i < items.length; i++) { h += '<button type="button" data-act="' + act + '" data-v="' + esc(items[i].v) + '">' + esc(items[i].t) + '</button>'; }
        box.innerHTML = h; box.setAttribute("data-key", key);
    }
    btns = box.children;
    for (i = 0; i < btns.length; i++) {
        on = items[i].v == active;
        btns[i].classList.toggle("on", on); btns[i].setAttribute("aria-pressed", on ? "true" : "false");
    }
}
function listItems(arr) { var out = [], i; for (i = 0; i < arr.length; i++) { out.push({ v: arr[i], t: arr[i] }); } return out; }

/* ===== KASIR: cari + chip kategori + Grid/List ===== */
function renderKasir(anim) {
    var h = "", i, q = search.trim().toLowerCase(), list = sortedActive(), p, s, grid = $("grid"), mode = gridMode ? "grid" : "list", changed;
    renderChips($("chips"), listItems(CATS), filt, "cat");
    setHtml($("gridBtn"), gridMode ? "Tampilan List" : "Tampilan Grid");
    if (grid.getAttribute("data-mode") != mode) {
        grid.setAttribute("data-mode", mode); grid.classList.toggle("list", !gridMode);
        if (anim) { playAnim(grid, "swap"); }
    }
    for (i = 0; i < list.length; i++) {
        p = list[i]; s = stockOf(p);
        if (q != "" && p.name.toLowerCase().indexOf(q) < 0) { continue; }
        if (filt != "Semua" && p.category != filt) { continue; }
        h += '<div class="pcard' + (s <= 0 ? " off" : "") + '" role="button" tabindex="0" data-act="add" data-id="' + esc(p.id) + '"><div class="thumb">' + thumbOf(p) + '</div><div class="pinfo"><b>' + esc(p.name) + '</b><span class="meta"><span class="price">' + formatRupiah(p.sell) + '</span> · stok ' + s + '</span>' + alertPill(p) + '</div></div>';
    }
    if (h == "") {
        h = list.length == 0 ? '<div class="empty" style="grid-column:1/-1"><b>Belum ada barang</b>Tambahkan dulu di menu Stok, nanti muncul di sini.</div>'
            : '<div class="empty" style="grid-column:1/-1"><b>Barangnya belum ketemu</b>Coba kata lain, atau pilih kategori Semua.</div>';
    }
    changed = setHtml(grid, h);
    if (anim && changed) { stagger(grid); }
    renderCart();
}
function toggleGrid() { gridMode = !gridMode; renderKasir(true); }

/* ===== KERANJANG: baris diperbarui di tempat (tombol +/- tidak pernah dibuang saat ditekan) ===== */
function cartPos(id) { var k; for (k = 0; k < cart.length; k++) { if (cart[k].id == id) { return k; } } return -1; }
function addCart(id) {
    var p = findProductById(id), k = cartPos(id);
    if (!p || stockOf(p) <= 0) { showToast("Yah, stok barang ini sudah habis."); return; }
    if (k < 0) { cart.push({ id: id, qty: 1 }); }
    else if (cart[k].qty < stockOf(p)) { cart[k].qty++; } else { showToast("Stok tinggal " + stockOf(p) + ", sudah mentok."); return; }
    renderCart(true);
}
function chg(id, d) {
    var k = cartPos(id), p = findProductById(id);
    if (k < 0 || !p) { return; }
    cart[k].qty += d;
    if (cart[k].qty > stockOf(p)) { cart[k].qty = stockOf(p); showToast("Stok tinggal " + stockOf(p) + ", sudah mentok."); }
    if (cart[k].qty <= 0) { cart.splice(k, 1); }
    renderCart(true);
}
function cartTotal() {
    var t = 0, k, p;
    for (k = 0; k < cart.length; k++) { p = findProductById(cart[k].id); if (p) { t += p.sell * cart[k].qty; } }
    return t;
}
function cartRowHtml(p, qty) {
    var id = esc(p.id);
    return '<div class="item slidein" data-id="' + id + '"><div><b>' + esc(p.name) + '</b><br><span class="mut"><span class="lp">' + formatRupiah(p.sell * qty) + '</span> · @' + formatRupiah(p.sell) + '</span></div>' +
        '<span class="qty"><button type="button" data-act="qty" data-d="-1" data-id="' + id + '" aria-label="Kurangi ' + esc(p.name) + '">−</button><b class="q num">' + qty + '</b><button type="button" data-act="qty" data-d="1" data-id="' + id + '" aria-label="Tambah ' + esc(p.name) + '">+</button></span></div>';
}
function renderCart(changed) {
    var list = $("cartList"), rows = list.querySelectorAll(".item"), k, i, n = 0, p, row, tmp, qEl, lEl, total, bar = $("cartBar"), shown;
    for (k = cart.length - 1; k >= 0; k--) { p = findProductById(cart[k].id); if (!p || p.deleted) { cart.splice(k, 1); } }
    for (i = 0; i < rows.length; i++) { if (cartPos(rows[i].getAttribute("data-id")) < 0) { list.removeChild(rows[i]); } }   /* buang baris yang sudah tidak ada */
    for (k = 0; k < cart.length; k++) {
        p = findProductById(cart[k].id); n += cart[k].qty; row = null; rows = list.querySelectorAll(".item");
        for (i = 0; i < rows.length; i++) { if (rows[i].getAttribute("data-id") == cart[k].id) { row = rows[i]; } }
        if (!row) { tmp = document.createElement("div"); tmp.innerHTML = cartRowHtml(p, cart[k].qty); list.appendChild(tmp.firstChild); continue; }
        qEl = row.querySelector(".q"); lEl = row.querySelector(".lp");
        if (qEl.textContent !== String(cart[k].qty)) { qEl.textContent = cart[k].qty; playAnim(qEl, "bump"); }
        setText(lEl, formatRupiah(p.sell * cart[k].qty));
    }
    $("cartEmpty").hidden = cart.length > 0;
    total = cartTotal();
    if ($("cTotal").textContent !== formatRupiah(total)) { setText($("cTotal"), formatRupiah(total)); if (changed) { playAnim($("cTotal"), "bump"); } }
    setText($("cbCount"), String(n)); setText($("cbTotal"), formatRupiah(total));
    shown = n > 0;
    bar.classList.toggle("show", shown);
    bar.setAttribute("aria-label", "Buka keranjang, " + n + " barang, total " + formatRupiah(total));
    if (changed && n != lastCount) { playAnim($("cbCount"), "bump"); }   /* lencana jumlah "berdenyut" saat berubah */
    lastCount = n;
    calcChange();
}
function openCart() {
    $("cart").classList.add("open"); document.body.classList.add("cart-open");
    setSeg("paySeg", payMethod == "Tunai" ? 0 : 1);
}
function closeCart() { $("cart").classList.remove("open"); document.body.classList.remove("cart-open"); }
function setPay(m) {
    payMethod = m; setSeg("paySeg", m == "Tunai" ? 0 : 1);
    $("cashBox").classList.toggle("off", m != "Tunai");   /* menutup dengan transisi, bukan display:none */
}
function quick(v) { $("cash").value = v == 0 ? cartTotal() : v; calcChange(); }
function calcChange() {
    var c = Number($("cash").value) || 0, t = cartTotal(), short = c > 0 && c < t, k = $("kemb");
    setText($("kembLbl"), short ? "Masih kurang" : "Kembalian");
    setText(k, short ? formatRupiah(t - c) : (c >= t ? formatRupiah(c - t) : "Rp0"));
    k.className = short ? "neg" : "";
}

/* ===== PEMBAYARAN: validasi -> konfirmasi -> simpan -> struk ===== */
function pay() {
    var t = cartTotal(), cash, ghost = '<button type="button" class="btn ghost" style="width:100%;margin-top:8px" onclick="closeModal()">Batal</button>';
    if (cart.length == 0) { showToast("Keranjang masih kosong. Ketuk barang dulu ya."); return; }
    if (payMethod == "Tunai") {
        cash = Number($("cash").value) || 0;
        if (cash < t) { showToast("Uang dari pembeli masih kurang " + formatRupiah(t - cash) + "."); return; }
        openModal('<h3>Terima uang tunai?</h3><div class="row"><span>Total</span><b>' + formatRupiah(t) + '</b></div><div class="row"><span>Kembalian</span><b>' + formatRupiah(cash - t) + '</b></div><button type="button" class="btn pri" onclick="finalize()">Ya, Selesaikan</button>' + ghost);
    } else if (store.qris == "") {
        openModal('<h3>QRIS belum dipasang</h3><p class="mut">Unggah gambar QRIS toko Anda dulu supaya pembeli bisa scan.</p><button type="button" class="btn pri" onclick="closeModal();closeCart();go(\'laporan\')">Pasang QRIS Sekarang</button>' + ghost);
    } else {
        openModal('<h3>Bayar dengan QRIS</h3><img class="qimg" alt="QRIS toko" style="width:100%;height:auto" src="' + store.qris + '"><div class="row" style="margin-top:8px"><span>Total</span><b>' + formatRupiah(t) + '</b></div><button type="button" class="btn pri" onclick="finalize()">Pembayaran Sudah Masuk</button>' + ghost);
    }
}
function finalize() {
    var method = payMethod == "Tunai" ? "Cash" : "QRIS", paid = method == "Cash" ? (Number($("cash").value) || 0) : cartTotal();
    var nota = recordSale(cart, method, paid);
    cart = []; $("cash").value = ""; closeCart();
    showReceipt(nota, "Transaksi selesai");
    renderKasir();
}

/* ===== STRUK: isi, cetak, bagikan ===== */
function receiptText(nota) {
    var ls = linesOfNota(nota), i, t = 0, s = "WarungPintar\nNota " + nota + "\n" + (ls[0] ? ls[0].time : "") + "\n";
    for (i = 0; i < ls.length; i++) { s += ls[i].name + " x" + ls[i].qty + "  " + formatRupiah(ls[i].revenue) + "\n"; t += ls[i].revenue; }
    return s + "Total " + formatRupiah(t) + "\nMetode " + (ls[0] && ls[0].method == "Cash" ? "Tunai" : (ls[0] ? ls[0].method : ""));
}
function showReceipt(nota, title) {
    var ls = linesOfNota(nota), i, t = 0, h = '<h2 style="color:var(--g)">✔ ' + esc(title) + '</h2><p class="mut">Nota ' + esc(nota) + '<br>' + (ls[0] ? ls[0].time : "") + '</p><hr>';
    for (i = 0; i < ls.length; i++) { h += '<div class="row" style="margin:4px 0"><span>' + esc(ls[i].name) + ' × ' + ls[i].qty + '</span><span>' + formatRupiah(ls[i].revenue) + '</span></div>'; t += ls[i].revenue; }
    h += '<hr><div class="row"><b>Total</b><b>' + formatRupiah(t) + '</b></div>';
    if (ls[0] && ls[0].method == "Cash") { h += '<div class="row"><span>Tunai</span><span>' + formatRupiah(ls[0].paid) + '</span></div><div class="row"><span>Kembalian</span><span>' + formatRupiah(ls[0].paid - t) + '</span></div>'; }
    else if (ls[0]) { h += '<div class="row"><span>Metode</span><span>' + esc(ls[0].method) + '</span></div>'; }
    h += '<div class="gap noprint" style="margin:12px 0 0"><button type="button" class="btn out" style="flex:1" onclick="window.print()">Cetak</button><button type="button" class="btn out" style="flex:1" data-act="share" data-id="' + esc(nota) + '">Bagikan</button></div><button type="button" class="btn pri noprint" onclick="closeModal()">Selesai</button>';
    openModal(h);
}
function shareReceipt(nota) {
    var text = receiptText(nota);
    if (navigator.share) { navigator.share({ title: "Struk WarungPintar", text: text }).catch(function () { }); }
    else if (navigator.clipboard && navigator.clipboard.writeText) { navigator.clipboard.writeText(text).then(function () { showToast("Struk sudah disalin."); }, function () { showToast("Struk tidak bisa disalin di sini."); }); }
    else { showToast("Browser ini belum mendukung fitur bagikan."); }
}

/* ===== RIWAYAT: cari nota/produk + filter metode + ringkasan + detail ===== */
function renderRiwayat(anim) {
    var notas = distinctNotas(), q = hSearchText.trim().toLowerCase(), h = "", k, i, ls, total, show, count = 0, omzet = 0, items, mname, changed;
    renderChips($("hChips"), [{ v: "Semua", t: "Semua" }, { v: "Tunai", t: "Tunai" }, { v: "QRIS", t: "QRIS" }], hMethod, "hmeth");
    for (k = 0; k < notas.length; k++) {
        ls = linesOfNota(notas[k]); total = 0; items = ""; show = q == "" || notas[k].toLowerCase().indexOf(q) >= 0;
        for (i = 0; i < ls.length; i++) {
            total += ls[i].revenue; items += (items == "" ? "" : ", ") + ls[i].name + " x" + ls[i].qty;
            if (ls[i].name.toLowerCase().indexOf(q) >= 0) { show = true; }
        }
        mname = ls[0].method == "Cash" ? "Tunai" : ls[0].method;
        if (hMethod != "Semua" && hMethod != mname) { show = false; }
        if (!show) { continue; }
        count++; omzet += total;
        h += '<div class="card hcard" role="button" tabindex="0" data-act="receipt" data-id="' + esc(notas[k]) + '"><div class="row"><b>Nota ' + esc(notas[k]) + '</b><span class="pill ' + (mname == "QRIS" ? "b" : "") + '">' + esc(mname) + '</span></div><div class="mut">' + ls[0].time + '<br>' + esc(items) + '</div><b>' + formatRupiah(total) + '</b></div>';
    }
    setHtml($("hSummary"), '<div class="card"><span class="klbl">Transaksi</span><b>' + count + '</b></div><div class="card main"><span class="klbl">Omzet</span><b>' + formatRupiah(omzet) + '</b></div>');
    changed = setHtml($("histList"), h || '<div class="empty"><b>Belum ada transaksi yang cocok</b>Yuk, mulai jualan dari menu Kasir.</div>');
    if (anim && changed) { stagger($("histList")); }
}

/* ===== STOK: Daftar + Log; peringatan stok menipis ===== */
function setStok(t) { stokTab = t; setSeg("stokSeg", t == "daftar" ? 0 : 1); renderStok(true); }
function renderStok(anim) {
    var h = "", i, list, p, s, low = 0, ms, id, changed;
    if (stokTab == "daftar") {
        list = sortedActive();
        for (i = 0; i < list.length; i++) { if (stockOf(list[i]) <= 5) { low++; } }
        if (low > 0) { h += '<div class="card warn"><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 4l9 16H3zM12 10v4M12 17.5v.5"/></svg><span><b>' + low + ' barang</b> stoknya tinggal sedikit atau sudah habis.</span></div>'; }
        for (i = 0; i < list.length; i++) {
            p = list[i]; s = stockOf(p); id = esc(p.id);
            h += '<div class="item"><div class="thumb">' + thumbOf(p) + '</div><div><b>' + esc(p.name) + '</b> <span class="mut">· ' + esc(p.category) + '</span><br><span class="mut">Jual ' + formatRupiah(p.sell) + ' · Modal ' + formatRupiah(p.cost) + ' · Stok ' + s + '</span><br>' + statusPill(p) + '</div>' +
                 '<div class="acts"><button type="button" class="btn out sm" data-act="edit" data-id="' + id + '">Edit</button><button type="button" class="btn dng sm" data-act="del" data-id="' + id + '">Hapus</button></div></div>';
        }
        if (list.length == 0) { h += '<div class="empty"><b>Belum ada barang</b>Ketuk “+ Tambah Produk” untuk mulai.</div>'; }
    } else {
        ms = store.movements.slice().reverse();
        for (i = 0; i < ms.length; i++) {
            h += '<div class="item"><div><b>' + esc(ms[i].name) + '</b><br><span class="mut">' + ms[i].time + ' · ' + esc(ms[i].note) + '</span></div><span class="pill ' + (ms[i].type == "Keluar" ? "r" : "") + '">' + esc(ms[i].type) + '</span><b class="mv ' + (ms[i].type == "Keluar" ? "mv-out" : "mv-in") + '">' + (ms[i].type == "Keluar" ? "−" : "+") + ms[i].qty + '</b></div>';
        }
        if (h == "") { h = '<div class="empty"><b>Belum ada pergerakan stok</b>Catatan barang masuk dan keluar akan muncul di sini.</div>'; }
    }
    changed = setHtml($("stokList"), h);
    if (anim && changed) { stagger($("stokList")); }
}

/* ----- Hapus produk (dengan konfirmasi) ----- */
function askDelete(id) {
    var p = findProductById(id);
    if (!p) { return; }
    openModal('<h3>Hapus barang ini?</h3><p>“' + esc(p.name) + '” akan hilang dari semua perangkat. Riwayat penjualannya tetap aman.</p><button type="button" class="btn dng" style="width:100%" data-act="doDel" data-id="' + esc(id) + '">Ya, Hapus</button><button type="button" class="btn ghost" style="width:100%;margin-top:8px" onclick="closeModal()">Batal</button>');
}
function doDelete(id) {
    var k = cartPos(id), p = findProductById(id);
    if (k >= 0) { cart.splice(k, 1); }
    if (p) { removeProduct(p); }
    closeModal(); renderStok(); renderCart(); showToast("Barang sudah dihapus.");
}

/* ----- Modal Tambah/Edit Produk: nama, kategori, harga, stok, 7 emoji + "+", foto ----- */
function openProd(id) {
    var p = id === -1 ? null : findProductById(id), i, cats = "";
    if (id !== -1 && !p) { return; }
    editId = p ? p.id : ""; pickEmoji = p ? p.emoji : "📦"; pickImg = p ? (store.images[p.id] || "") : "";
    for (i = 1; i < CATS.length; i++) { cats += '<option' + (p && p.category == CATS[i] ? " selected" : "") + '>' + CATS[i] + '</option>'; }
    openModal('<h3>' + (p ? "Edit" : "Tambah") + ' Barang</h3>' +
        '<label class="lbl" for="fN">Nama barang</label><input id="fN" placeholder="mis. Indomie Goreng" value="' + (p ? esc(p.name) : "") + '">' +
        '<label class="lbl" for="fK">Kategori</label><select id="fK">' + cats + '</select>' +
        '<label class="lbl" for="fC">Harga modal (beli)</label><input id="fC" type="number" min="0" inputmode="numeric" placeholder="0" value="' + (p ? p.cost : "") + '">' +
        '<label class="lbl" for="fP">Harga jual</label><input id="fP" type="number" min="0" inputmode="numeric" placeholder="0" value="' + (p ? p.sell : "") + '">' +
        '<label class="lbl" for="fS">Stok</label><input id="fS" type="number" min="0" inputmode="numeric" placeholder="0" value="' + (p ? stockOf(p) : "") + '">' +
        '<p class="lbl">Ikon barang</p><div class="emo" id="emo"></div><input id="fE" placeholder="Ketik emoji" hidden oninput="customEmoji(this.value)">' +
        '<label class="lbl" for="fF">Atau pakai foto dari galeri / komputer</label><input id="fF" type="file" accept="image/*" onchange="onPickPhoto(this)"><div id="prev"></div>' +
        '<div class="err" id="pErr" role="alert"></div><button type="button" class="btn pri" onclick="saveProd()">Simpan</button><button type="button" class="btn ghost" style="width:100%;margin-top:8px" onclick="closeModal()">Batal</button>', true);
    drawEmoji();
}
function onPickPhoto(input) { if (input.files[0]) { readImage(input.files[0], 240, function (d) { pickImg = d; drawEmoji(); }); } }
/* Tombol emoji dibangun sekali; selanjutnya hanya kelas "on" yang berpindah */
function drawEmoji() {
    var box = $("emo"), k, btns, h = "";
    if (!box.children.length) {
        for (k = 0; k < PRESET.length; k++) { h += '<button type="button" data-act="emoji" data-v="' + PRESET[k] + '" aria-label="Ikon ' + PRESET[k] + '">' + PRESET[k] + '</button>'; }
        box.innerHTML = h + '<button type="button" data-act="emojiMore" aria-label="Emoji lain">+</button>';
    }
    btns = box.children;
    for (k = 0; k < PRESET.length; k++) { btns[k].classList.toggle("on", pickEmoji == PRESET[k] && !pickImg); }
    setHtml($("prev"), pickImg ? '<div class="item"><div class="thumb"><img alt="" src="' + pickImg + '"></div><button type="button" class="btn ghost sm" data-act="dropImg">Hapus foto</button></div>' : "");
}
function customEmoji(v) {
    if (!isValidEmoji(v)) { $("pErr").textContent = "Isi dengan emoji saja (bukan huruf atau angka)."; return; }
    $("pErr").textContent = ""; pickEmoji = v.trim(); pickImg = ""; drawEmoji();
}
function saveProd() {
    var n = $("fN").value.trim(), c = $("fC").value, pr = $("fP").value, s = $("fS").value, err, f;
    if (n == "" || !isValidNumber(c) || !isValidNumber(pr) || !isValidNumber(s)) { $("pErr").textContent = "Lengkapi dulu semua kolom, harga dan stok diisi angka."; return; }
    f = { name: n, category: $("fK").value, emoji: pickEmoji, cost: Number(c), sell: Number(pr), stock: Number(s), image: pickImg };
    err = editId != "" ? editProduct(findProductById(editId), f) : addProduct(f);
    if (err != "") { $("pErr").textContent = err; return; }
    closeModal(); renderStok(); showToast("Barang tersimpan.");
}

/* ----- Barang Masuk / Keluar dengan alasan ----- */
function openMove() {
    var list = sortedActive(), o = "", i;
    if (list.length == 0) { showToast("Tambahkan barang dulu di daftar stok."); return; }
    for (i = 0; i < list.length; i++) { o += '<option value="' + esc(list[i].id) + '">' + esc(list[i].name) + ' (stok ' + stockOf(list[i]) + ')</option>'; }
    openModal('<h3>Barang Masuk / Keluar</h3><label class="lbl" for="mP">Barang</label><select id="mP">' + o + '</select><label class="lbl" for="mJ">Jenis</label><select id="mJ"><option>Masuk</option><option>Keluar</option></select>' +
        '<label class="lbl" for="mQty">Jumlah</label><input id="mQty" type="number" min="1" inputmode="numeric" placeholder="0"><label class="lbl" for="mNote">Catatan</label><input id="mNote" placeholder="mis. Restock dari supplier"><div class="err" id="mErr" role="alert"></div>' +
        '<button type="button" class="btn pri" onclick="saveMove()">Simpan</button><button type="button" class="btn ghost" style="width:100%;margin-top:8px" onclick="closeModal()">Batal</button>', true);
}
function saveMove() {
    var p = findProductById($("mP").value), j = $("mJ").value, q = Number($("mQty").value), note = $("mNote").value.trim().replace(/\|/g, " ");
    if (!(q > 0) || q != Math.floor(q)) { $("mErr").textContent = "Jumlah harus bilangan bulat lebih dari 0."; return; }
    if (j == "Keluar" && q > stockOf(p)) { $("mErr").textContent = "Stoknya tidak cukup, sisa " + stockOf(p) + "."; return; }
    stockMove(p, j, q, note == "" ? "Penyesuaian stok" : note);
    closeModal(); renderStok(); showToast("Stok sudah diperbarui.");
}

/* ===== LAPORAN & PENGATURAN ===== */
function laba(v) { return v < 0 ? "neg" : (v > 0 ? "pos" : ""); }
function renderLaporan(anim) {
    var items = [{ v: "hari", t: "Hari ini" }, { v: "kemarin", t: "Kemarin" }, { v: "minggu", t: "Minggu ini" }, { v: "bulan", t: "Bulan ini" }], r = buildReport(period), h, i, names = ["Tunai", "QRIS"], vals = [r.cash, r.qris];
    renderChips($("perChips"), items, period, "per");
    h = '<div class="card main"><span class="klbl">Omzet</span><b>' + formatRupiah(r.omzet) + '</b></div><div class="card"><span class="klbl">Laba</span><b class="' + laba(r.laba) + '">' + formatRupiah(r.laba) + '</b></div><div class="card"><span class="klbl">Transaksi</span><b>' + r.nota + '</b></div><div class="card"><span class="klbl">Rata-rata per nota</span><b>' + formatRupiah(r.nota ? r.omzet / r.nota : 0) + '</b></div>';
    if (setHtml($("kpis"), h) && anim) { stagger($("kpis")); }
    h = "";
    for (i = 0; i < 2; i++) { h += '<div class="row"><span>' + names[i] + '</span><span>' + formatRupiah(vals[i]) + '</span></div><div class="bar"><i style="width:' + (r.omzet ? vals[i] / r.omzet * 100 : 0) + '%"></i></div>'; }
    setHtml($("payBars"), h);
    /* Kotak QRIS hanya digambar ulang bila gambarnya berubah (input file tidak hilang saat sinkron) */
    setHtml($("qrisBox"), (store.qris ? '<img class="qimg" alt="QRIS toko" src="' + store.qris + '"><br>' : '<p class="mut">QRIS belum dipasang.</p>') + '<label class="lbl" for="qFile">' + (store.qris ? "Ganti gambar QRIS" : "Unggah gambar QRIS") + '</label><input id="qFile" type="file" accept="image/*" onchange="onPickQris(this)">');
    setText($("syncNote"), isLocalMode() ? "Anda memakai Mode Lokal: data tersimpan di perangkat ini saja. Keluar lalu masuk dengan akun kalau ingin tersinkron." : "");
    renderSyncBadge();
    if (replayChart || anim || !chartLabels.length || chartLabels.length != r.labels.length) { replayChart = false; showTrend(r.labels, r.om, r.lb); }
    else { chartLabels = r.labels; chartOmzet = r.om; chartLaba = r.lb; drawTrend(); }
}
function onPickQris(input) {
    if (input.files[0]) { readImage(input.files[0], 360, function (d) { store.qris = d; saveStore(); renderLaporan(); showToast("QRIS sudah tersimpan."); }); }
}
function doSyncNow() {
    if (isLocalMode()) { showToast("Mode Lokal: data tersimpan di perangkat ini. Masuk dengan akun untuk sinkron."); return; }
    requestSync(); showToast("Menyinkronkan…");
}

/* ----- Ekspor / Impor JSON ----- */
function doExport() { downloadText("WarungPintar_" + currentUser + "_backup.json", exportJson()); showToast("Cadangan data sudah diunduh."); }
function doImport(input) {
    var fr = new FileReader();
    if (!input.files[0]) { return; }
    fr.onload = function () {
        var err = importJson(fr.result); input.value = "";
        if (err != "") { showToast(err); return; }
        showToast("Impor berhasil, digabung dengan data yang ada."); renderCurrent(true);
    };
    fr.readAsText(input.files[0]);
}
