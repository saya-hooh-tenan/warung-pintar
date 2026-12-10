/* ===================================================================
   uiHelper.js (cermin UiHelper.java)
   APA FUNGSI : modal, toast, indikator segmen yang meluncur, denyut angka, unduh file.
   =================================================================== */
function $(id) { return document.getElementById(id); }
function esc(s) { return String(s).replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;").replace(/"/g, "&quot;"); }

/* Modal: kelas "show" memicu transisi fade + scale di CSS */
function openModal(html) { $("modalBody").innerHTML = html; $("modal").classList.add("show"); }
function closeModal() { $("modal").classList.remove("show"); }

/* Toast 2,5 detik */
function showToast(text) {
    var t = $("toast"); t.textContent = text; t.classList.add("show");
    clearTimeout(showToast.timer);
    showToast.timer = setTimeout(function () { t.classList.remove("show"); }, 2500);
}

/* Segmen: tombol aktif diberi kelas "on", indikator hijau meluncur ke posisinya */
function setSeg(segId, activeIndex) {
    var seg = $(segId), btns = seg.querySelectorAll("button"), ind = seg.querySelector(".ind"), i;
    for (i = 0; i < btns.length; i++) { btns[i].className = i == activeIndex ? "on" : ""; }
    if (ind && btns[activeIndex]) {
        ind.style.width = btns[activeIndex].offsetWidth + "px";
        ind.style.transform = "translateX(" + btns[activeIndex].offsetLeft + "px)";
    }
}

/* Denyut singkat pada elemen (mis. total keranjang) */
function pulse(el) { el.classList.remove("pulse"); void el.offsetWidth; el.classList.add("pulse"); }

/* Tunda munculnya kartu satu per satu: tiap anak diberi variabel --i (dipakai animation-delay) */
function stagger(container) {
    var kids = container.children, i;
    for (i = 0; i < kids.length; i++) { kids[i].style.setProperty("--i", Math.min(i, 12)); kids[i].classList.add("rise"); }
}

/* Unduh teks sebagai file */
function downloadText(fileName, text) {
    var blob = new Blob([text], { type: "application/json" }), a = document.createElement("a");
    a.href = URL.createObjectURL(blob); a.download = fileName;
    document.body.appendChild(a); a.click(); document.body.removeChild(a); URL.revokeObjectURL(a.href);
}
