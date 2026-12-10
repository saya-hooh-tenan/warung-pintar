/* ===================================================================
   uiHelper.js (cermin UiHelper.java)
   APA FUNGSI : modal, toast, indikator segmen yang meluncur, animasi singkat, unduh file.
   =================================================================== */
function $(id) { return document.getElementById(id); }
function esc(s) { return String(s).replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;").replace(/"/g, "&quot;"); }

/* Isi elemen HANYA bila HTML-nya berbeda. Return true bila berubah.
   Inilah pencegah tombol "hilang": render ulang yang hasilnya sama tidak menyentuh DOM sama sekali. */
function setHtml(box, html) {
    if (box._h === html) { return false; }
    box.innerHTML = html; box._h = html;
    return true;
}
function setText(node, text) { if (node.textContent !== text) { node.textContent = text; } }

/* Putar ulang animasi singkat (mis. "bump"). Kelas selalu dilepas lagi supaya tidak ada yang tersangkut. */
function playAnim(node, cls) {
    if (!node) { return; }
    node.classList.remove(cls); void node.offsetWidth; node.classList.add(cls);
    clearTimeout(node._animT);
    node._animT = setTimeout(function () { node.classList.remove(cls); }, 700);
}
function pulse(node) { playAnim(node, "bump"); }

/* Kartu muncul bertahap: tiap anak diberi --i (animation-delay). Kelas dilepas otomatis setelah selesai. */
function stagger(container) {
    var kids = container.children, i;
    for (i = 0; i < kids.length; i++) { kids[i].style.setProperty("--i", Math.min(i, 8)); kids[i].classList.add("enter"); }
    clearTimeout(container._stT);
    container._stT = setTimeout(function () {
        var k = container.children, j;
        for (j = 0; j < k.length; j++) { k[j].classList.remove("enter"); }
    }, 800);
}

/* ----- Modal: fade + naik halus; saat tertutup tidak bisa difokus (visibility di CSS) ----- */
var modalSticky = false, lastFocus = null;
function openModal(html, sticky) {
    var m = $("modal");
    lastFocus = document.activeElement; modalSticky = !!sticky;
    clearTimeout(openModal.t);
    $("modalBody").innerHTML = html;
    m.classList.add("show"); m.setAttribute("aria-hidden", "false");
    try { $("modalBody").focus({ preventScroll: true }); } catch (e) { }
}
function closeModal() {
    var m = $("modal");
    m.classList.remove("show"); m.setAttribute("aria-hidden", "true");
    if (lastFocus && lastFocus.focus) { try { lastFocus.focus({ preventScroll: true }); } catch (e) { } }
    openModal.t = setTimeout(function () { if (!m.classList.contains("show")) { $("modalBody").innerHTML = ""; } }, 400);
}
function modalOpen() { return $("modal") && $("modal").classList.contains("show"); }
if ($("modal")) {
    /* Ketuk latar gelap = tutup (kecuali formulir, agar isian tidak hilang tak sengaja) */
    $("modal").addEventListener("click", function (e) { if (e.target === this && !modalSticky) { closeModal(); } });
}

/* Toast 2,5 detik */
function showToast(text) {
    var t = $("toast"); t.textContent = text; t.classList.add("show");
    clearTimeout(showToast.timer);
    showToast.timer = setTimeout(function () { t.classList.remove("show"); }, 2500);
}

/* ----- Segmen: tombol aktif diberi "on", indikator hijau meluncur ke posisinya -----
   Bila segmen sedang tersembunyi (lebar 0) indikator tidak dipaksa; CSS memakai warna cadangan,
   lalu ResizeObserver menempatkannya begitu segmen tampil. */
function setSeg(segId, activeIndex) {
    var seg = $(segId), btns, i;
    if (!seg) { return; }
    btns = seg.querySelectorAll("button");
    for (i = 0; i < btns.length; i++) { btns[i].classList.toggle("on", i == activeIndex); btns[i].setAttribute("aria-pressed", i == activeIndex ? "true" : "false"); }
    seg.setAttribute("data-active", activeIndex);
    placeInd(seg);
}
function placeInd(seg) {
    var ind = seg.querySelector(".ind"), btn = seg.querySelectorAll("button")[Number(seg.getAttribute("data-active")) || 0], first;
    if (!ind || !btn) { return; }
    if (btn.offsetWidth == 0) { seg.classList.remove("ready"); return; }
    first = !seg.classList.contains("ready");
    if (first) { ind.style.transition = "none"; }          /* penempatan pertama tanpa meluncur dari 0 */
    ind.style.width = btn.offsetWidth + "px";
    ind.style.transform = "translateX(" + btn.offsetLeft + "px)";
    if (first) { void ind.offsetWidth; ind.style.transition = ""; seg.classList.add("ready"); }
}
function placeAllSegs() { var s = document.querySelectorAll(".seg"), i; for (i = 0; i < s.length; i++) { placeInd(s[i]); } }
function watchSegs() {
    var s = document.querySelectorAll(".seg"), i, ro;
    if (window.ResizeObserver) { ro = new ResizeObserver(placeAllSegs); for (i = 0; i < s.length; i++) { ro.observe(s[i]); } }
    window.addEventListener("resize", placeAllSegs);
    window.addEventListener("load", placeAllSegs);
    if (document.fonts && document.fonts.ready) { document.fonts.ready.then(placeAllSegs); }
}

/* Unduh teks sebagai file */
function downloadText(fileName, text) {
    var blob = new Blob([text], { type: "application/json" }), a = document.createElement("a");
    a.href = URL.createObjectURL(blob); a.download = fileName;
    document.body.appendChild(a); a.click(); document.body.removeChild(a);
    setTimeout(function () { URL.revokeObjectURL(a.href); }, 1000);
}
