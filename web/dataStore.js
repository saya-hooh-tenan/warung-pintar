/* ===================================================================
   dataStore.js (cermin DataStore.java + SyncManager.java)
   APA FUNGSI : menyimpan data toko di localStorage, dan menyinkronkannya ke server
                dengan penggabungan per-record (tidak pernah menimpa seluruh data).
   CARA KERJA : produk (id = nama ternormalisasi), log stok (id = isi catatan), transaksi
                (id = nota|produk). Stok TIDAK disimpan langsung: stok = baseStock + total delta log
                setelah baseAt. Dengan begitu penjualan di dua perangkat saling menjumlah, tidak saling hapus.
   MODE LOKAL : tanpa token server -> sinkronisasi dilewati, semua data tetap aman di localStorage.
   =================================================================== */
var store = null, currentUser = "";
var onDataChanged = function () { };   /* diisi app.js: dipanggil bila data berubah karena sinkronisasi */

/* ----- Struktur kosong & memuat/menyimpan per akun ----- */
function emptyStore() {
    return { v: 2, products: [], movements: [], transactions: [], counters: { nextSku: 1001 }, images: {}, qris: "" };
}
function loadStore(user) {
    var raw;
    currentUser = user;
    try { raw = JSON.parse(lsGet("wp2_" + user)); } catch (e) { raw = null; }
    store = raw && raw.v === 2 ? raw : emptyStore();
    /* Lengkapi bagian yang mungkin hilang (data lama/impor) supaya layar tidak pernah gagal tampil */
    if (!store.products) { store.products = []; }
    if (!store.movements) { store.movements = []; }
    if (!store.transactions) { store.transactions = []; }
    if (!store.counters) { store.counters = { nextSku: 1001 }; }
    if (!store.images) { store.images = {}; }
    if (typeof store.qris !== "string") { store.qris = ""; }
}
function saveStore() {
    if (!lsSet("wp2_" + currentUser, JSON.stringify(store))) { showToast("Penyimpanan penuh, data belum tersimpan. Coba hapus foto produk yang besar."); }
}
/* Dipanggil setiap data berubah: simpan lokal lalu langsung sinkron (pull dulu, baru push) */
function touch() { saveStore(); requestSync(); }

/* ----- Identitas record (HARUS sama dengan Android: lihat SyncManager.java) ----- */
function keyOf(name) { return name.trim().toLowerCase().replace(/\s+/g, " "); }
function movementId(m) { return m.time + "|" + m.pid + "|" + m.type + "|" + m.qty + "|" + m.note; }
/* id transaksi = nota|produk|jumlah|metode (dua perangkat yang kebetulan membuat nota bernomor sama tidak saling hapus) */
function trxId(notaId, pid, qty, method) { return notaId + "|" + pid + "|" + qty + "|" + method; }

/* ----- Stok = baseStock + delta log setelah baseAt (Linear Search lewat loop) ----- */
function stockOf(p) {
    var s = p.baseStock, i;
    for (i = 0; i < store.movements.length; i++) {
        if (store.movements[i].pid == p.id && store.movements[i].ts > p.baseAt) { s += store.movements[i].delta; }
    }
    return s;
}
function activeProducts() {
    var out = [], i;
    for (i = 0; i < store.products.length; i++) { if (!store.products[i].deleted) { out.push(store.products[i]); } }
    return out;
}
function findProductById(id) {
    var i;
    for (i = 0; i < store.products.length; i++) { if (store.products[i].id == id) { return store.products[i]; } }
    return null;
}

/* ----- Perubahan data (setiap fungsi memanggil touch() = simpan + sinkron) ----- */
/* Tambah produk. Jika nama pernah dihapus, record lama dihidupkan kembali. Return pesan error atau "". */
function addProduct(f) {
    var now = Date.now(), id = keyOf(f.name), old = findProductById(id);
    if (old && !old.deleted) { return "Barang dengan nama itu sudah ada."; }
    var p = old || { id: id, sku: store.counters.nextSku++ };
    p.name = f.name; p.category = f.category; p.emoji = f.emoji; p.cost = f.cost; p.sell = f.sell;
    p.baseStock = f.stock; p.baseAt = now; p.updatedAt = now; p.deleted = false;
    if (!old) { store.products.push(p); }
    store.images[id] = f.image || "";
    touch();
    return "";
}
/* Ubah produk. Nama berubah = produk lama dihapus (tombstone) + produk baru dengan stok yang sama. */
function editProduct(p, f) {
    var now = Date.now(), cur = stockOf(p);
    if (keyOf(f.name) != p.id) {
        var img = store.images[p.id];
        removeProductQuiet(p);
        f.image = f.image || img;
        return addProduct(f);
    }
    p.name = f.name; p.category = f.category; p.emoji = f.emoji; p.cost = f.cost; p.sell = f.sell;
    if (f.stock !== cur) { p.baseStock = f.stock; p.baseAt = now; }
    p.updatedAt = now;
    store.images[p.id] = f.image || "";
    touch();
    return "";
}
function removeProductQuiet(p) { p.deleted = true; p.updatedAt = Date.now(); delete store.images[p.id]; }
function removeProduct(p) { removeProductQuiet(p); touch(); }

/* Catatan pergerakan stok (Masuk/Keluar) */
function makeMovement(p, type, qty, note, ts) {
    return { id: "", ts: ts, time: getDateTimeText(new Date(ts)), pid: p.id, name: p.name, type: type, qty: qty, delta: type == "Masuk" ? qty : -qty, note: note };
}
function addMovementRecord(m) { m.id = movementId(m); store.movements.push(m); }
function stockMove(p, type, qty, note) {
    addMovementRecord(makeMovement(p, type, qty, note, Date.now()));
    touch();
}

/* Penjualan: satu baris transaksi + satu log "Keluar" per barang di keranjang */
function recordSale(cart, method, paid) {
    var now = new Date(), ts = now.getTime(), nota = makeNotaId(now), trxNo = countNotas() + 1, i, p, q, line;
    for (i = 0; i < cart.length; i++) {
        p = findProductById(cart[i].id); q = cart[i].qty;
        line = { id: trxId(nota, p.id, q, method), notaId: nota, trxNo: trxNo, ts: ts, time: getDateTimeText(now), day: getDayNumber(now), month: getMonthKey(now),
                 pid: p.id, name: p.name, qty: q, revenue: p.sell * q, profit: (p.sell - p.cost) * q, method: method, paid: paid };
        store.transactions.push(line);
        addMovementRecord(makeMovement(p, "Keluar", q, "Penjualan #" + nota, ts));
    }
    touch();
    return nota;
}

/* ===================================================================
   PENGGABUNGAN (salinan persis server/src/merge.ts)
   =================================================================== */
function byIdAsc(a, b) { return a.id < b.id ? -1 : (a.id > b.id ? 1 : 0); }
function mergePayloads(a, b) {
    var products = {}, movements = {}, trx = {}, all, i, p, old, out = { v: 2, products: [], movements: [], transactions: [], counters: {} }, k;
    all = (a.products || []).concat(b.products || []);
    for (i = 0; i < all.length; i++) {
        p = all[i]; old = products[p.id];
        if (!old || p.updatedAt > old.updatedAt || (p.updatedAt == old.updatedAt && p.deleted && !old.deleted)) { products[p.id] = p; }
    }
    all = (a.movements || []).concat(b.movements || []);
    for (i = 0; i < all.length; i++) { if (!movements[all[i].id]) { movements[all[i].id] = all[i]; } }
    all = (a.transactions || []).concat(b.transactions || []);
    for (i = 0; i < all.length; i++) { if (!trx[all[i].id]) { trx[all[i].id] = all[i]; } }
    for (k in products) { out.products.push(products[k]); }
    for (k in movements) { out.movements.push(movements[k]); }
    for (k in trx) { out.transactions.push(trx[k]); }
    out.products.sort(byIdAsc);
    out.movements.sort(function (x, y) { return (x.ts - y.ts) || byIdAsc(x, y); });
    out.transactions.sort(function (x, y) { return (x.ts - y.ts) || byIdAsc(x, y); });
    out.counters.nextSku = Math.max((a.counters && a.counters.nextSku) || 1001, (b.counters && b.counters.nextSku) || 1001);
    return out;
}
/* Tanda tangan ringkas untuk membandingkan dua payload tanpa membandingkan teks panjang */
function signature(pl) {
    var s = "", i;
    for (i = 0; i < pl.products.length; i++) { var p = pl.products[i]; s += p.id + ":" + p.updatedAt + ":" + (p.deleted ? 1 : 0) + ":" + p.baseStock + ":" + p.baseAt + ";"; }
    s += "|";
    for (i = 0; i < pl.movements.length; i++) { s += pl.movements[i].id + ";"; }
    s += "|";
    for (i = 0; i < pl.transactions.length; i++) { s += pl.transactions[i].id + ";"; }
    return s + "|" + pl.counters.nextSku;
}
/* Payload lokal (tanpa foto & QRIS: itu hanya tersimpan di perangkat ini) */
function buildPayload() {
    return mergePayloads({ products: store.products, movements: store.movements, transactions: store.transactions, counters: store.counters }, { counters: { nextSku: 1001 } });
}
/* Terapkan hasil gabungan ke data lokal. Return true bila ada yang berubah. */
function applyPayload(serverPayload) {
    var before = signature(buildPayload()), merged = mergePayloads(buildPayload(), serverPayload);
    if (signature(merged) == before) { return false; }
    store.products = merged.products; store.movements = merged.movements; store.transactions = merged.transactions;
    store.counters.nextSku = merged.counters.nextSku;
    saveStore();
    return true;
}

/* ===================================================================
   SINKRONISASI: tarik dulu -> gabung -> dorong -> perbarui layar
   Gagal / server mati / dibuka lewat file:// = tidak masalah: data lokal tetap jalan (status Offline).
   =================================================================== */
var sync = { busy: false, dirty: false, last: 0, state: "idle", timer: null };

function setSyncState(state) {
    sync.state = state;
    renderSyncBadge();
}
/* Teks lencana (singkat, supaya tidak mendorong tombol di header HP) */
function syncText() {
    if (sync.state == "local") { return "Mode lokal"; }
    if (sync.state == "busy") { return "Menyinkronkan…"; }
    if (sync.state == "offline") { return "Offline · tersimpan lokal"; }
    if (sync.last == 0) { return "Belum disinkron"; }
    var d = Math.floor((Date.now() - sync.last) / 1000);
    return "Tersinkron · " + (d < 10 ? "baru saja" : (d < 60 ? d + " detik lalu" : Math.floor(d / 60) + " menit lalu"));
}
function renderSyncBadge() {
    var list = document.querySelectorAll(".sync-badge"), i, text = syncText(), cls = "sync-badge pill " + (sync.state == "offline" ? "r" : (sync.state == "busy" ? "y" : (sync.state == "local" ? "b" : "")));
    for (i = 0; i < list.length; i++) {
        if (list[i].textContent !== text) { list[i].textContent = text; }
        if (list[i].className !== cls) { list[i].className = cls; }
    }
}

function runSync() {
    if (getToken() == "") { return; }
    if (isLocalMode()) { sync.busy = false; setSyncState("local"); return; }
    sync.busy = true; setSyncState("busy");
    var local;
    try { local = buildPayload(); } catch (e) { sync.busy = false; setSyncState("offline"); return; }
    apiFetch("/api/store/sync", "GET").then(function (r) {
        var server = r.data.payload, merged = mergePayloads(local, server);
        if (signature(merged) != signature(mergePayloads(server, { counters: { nextSku: 1001 } }))) {
            return apiFetch("/api/store/sync", "POST", { payload: merged });
        }
        return r;
    }).then(function (r) {
        sync.last = Date.now();
        if (applyPayload(r.data.payload)) { onDataChanged(); }
        setSyncState("ok");
    }).catch(function (e) {
        if (e && e.status == 401) { clearSession(); location.replace("login.html"); return; }
        setSyncState("offline");
    }).then(function () {
        sync.busy = false;
        if (sync.dirty) { sync.dirty = false; runSync(); }
    });
}
function requestSync() {
    if (sync.busy) { sync.dirty = true; return; }
    runSync();
}
/* Polling 4 detik selama tab aktif + sinkron saat tab kembali terlihat. Mode lokal: tidak ada polling. */
function startAutoSync() {
    clearInterval(sync.timer);
    if (isLocalMode()) { setSyncState("local"); return; }
    sync.timer = setInterval(function () { if (!document.hidden) { requestSync(); } renderSyncBadge(); }, 4000);
    document.addEventListener("visibilitychange", function () { if (!document.hidden) { requestSync(); } });
    window.addEventListener("online", requestSync);
    requestSync();
}

/* ===================================================================
   CADANGAN FILE JSON (format sama dengan payload sinkronisasi Android)
   =================================================================== */
function exportJson() { return JSON.stringify({ app: "WarungPintar", payload: buildPayload() }, null, 1); }
/* Impor = digabung ke data yang ada (tidak menghapus). Return pesan error atau "". */
function importJson(text) {
    var obj;
    try { obj = JSON.parse(text); } catch (e) { return "File ini bukan JSON yang valid."; }
    if (!obj || obj.app != "WarungPintar" || !obj.payload || obj.payload.v != 2) { return "File ini bukan cadangan WarungPintar."; }
    applyPayload(obj.payload);
    touch();
    return "";
}
