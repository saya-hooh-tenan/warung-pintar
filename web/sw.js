/* sw.js : service worker ringan supaya WarungPintar bisa dipasang (Install) dan tetap terbuka saat offline.
   Strategi "jaringan dulu": file selalu diambil terbaru, salinan lama dipakai hanya bila internet mati.
   Naikkan angka VERSI bila Anda mengubah daftar file di SHELL. */
var VERSI = "warungpintar-v1";
var SHELL = ["./", "index.html", "login.html", "css/style.css", "manifest.json",
    "js/auth.js", "js/loginPage.js", "js/dataStore.js", "js/productHelper.js", "js/trendChart.js", "js/uiHelper.js", "js/app.js", "icons/icon.svg", "icons/icon-192.png"];

self.addEventListener("install", function (e) {
    e.waitUntil(caches.open(VERSI).then(function (c) {
        return Promise.all(SHELL.map(function (u) { return c.add(u).catch(function () { }); }));
    }).then(function () { return self.skipWaiting(); }));
});
self.addEventListener("activate", function (e) {
    e.waitUntil(caches.keys().then(function (keys) {
        return Promise.all(keys.filter(function (k) { return k != VERSI; }).map(function (k) { return caches.delete(k); }));
    }).then(function () { return self.clients.claim(); }));
});
self.addEventListener("fetch", function (e) {
    var req = e.request, url = new URL(req.url);
    if (req.method != "GET" || url.origin != self.location.origin) { return; }   /* API server tidak pernah di-cache */
    e.respondWith(fetch(req).then(function (res) {
        if (res && res.ok) { var copy = res.clone(); caches.open(VERSI).then(function (c) { c.put(req, copy); }); }
        return res;
    }).catch(function () {
        return caches.match(req).then(function (hit) { return hit || caches.match("index.html"); });
    }));
});
