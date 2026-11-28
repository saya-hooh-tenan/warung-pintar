/* ===================================================================
   uiHelper.js  (cermin UiHelper.java)
   APA FUNGSI : kontrol modal, toast, pergantian tab, dan unduh file.
   =================================================================== */
function $(id) { return document.getElementById(id); }
function esc(s) { return String(s).replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;").replace(/"/g, "&quot;"); }

/* ----- Modal: isi diganti HTML, kelas "show" memicu transisi halus di CSS ----- */
function openModal(html) { $("modalBody").innerHTML = html; $("modal").classList.add("show"); }
function closeModal() { $("modal").classList.remove("show"); }

/* ----- Toast: pesan singkat 2,5 detik ----- */
function showToast(text) {
    var t = $("toast"); t.textContent = text; t.classList.add("show");
    setTimeout(function () { t.classList.remove("show"); }, 2500);
}

/* ----- Tab: beri kelas "on" pada tombol aktif saja ----- */
function setActiveTab(ids, activeId) {
    var i;
    for (i = 0; i < ids.length; i++) { $(ids[i]).className = ids[i] == activeId ? "on" : ""; }
}

/* ----- Unduh teks sebagai file memakai Blob + URL.createObjectURL ----- */
function downloadText(fileName, text) {
    var blob = new Blob([text], { type: "text/plain" }), a = document.createElement("a");
    a.href = URL.createObjectURL(blob); a.download = fileName;
    document.body.appendChild(a); a.click(); document.body.removeChild(a);
    URL.revokeObjectURL(a.href);
}
/* Animasi tekan (scale 0.97) & kartu muncul bertahap diatur di css/style.css (:active & animation-delay) */
