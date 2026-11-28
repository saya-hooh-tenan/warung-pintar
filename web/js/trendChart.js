/* ===================================================================
   trendChart.js  (cermin TrendChartView.java)
   APA FUNGSI : menggambar grafik garis Omzet (hijau) & Laba (emas) di <canvas>, beranimasi,
                dan bisa diklik/diketuk untuk melihat nilai titik.
   CARA KERJA : data disimpan di variabel chart*; animasi menaikkan chartProgress 0 -> 1.
   =================================================================== */
var chartLabels = [], chartOmzet = [], chartLaba = [], chartProgress = 1, chartSelected = -1, chartInfoId = "chartInfo";

/* ----- Posisi x titik ke-i ----- */
function chartX(i, w) { return 40 + (w - 50) * i / Math.max(chartLabels.length - 1, 1); }
function chartShort(v) { return v >= 1000000 ? (v / 1000000).toFixed(1) + "jt" : (v >= 1000 ? Math.round(v / 1000) + "rb" : Math.round(v) + ""); }

/* ----- Mulai grafik baru dengan data baru + animasi ----- */
function showTrend(labels, omzet, laba) {
    chartLabels = labels; chartOmzet = omzet; chartLaba = laba; chartSelected = -1; chartProgress = 0;
    document.getElementById(chartInfoId).textContent = "Ketuk titik pada grafik untuk melihat nilainya.";
    animateTrend();
}
function animateTrend() {
    chartProgress += 0.07; if (chartProgress > 1) { chartProgress = 1; }
    drawTrend();
    if (chartProgress < 1) { requestAnimationFrame(animateTrend); }
}

/* ----- Menggambar: garis bantu, label, dua garis data, titik ----- */
function drawTrend() {
    var cv = document.getElementById("chart"), w = cv.clientWidth, h = cv.clientHeight, r = window.devicePixelRatio || 1;
    if (w == 0) { return; }
    cv.width = w * r; cv.height = h * r;
    var g = cv.getContext("2d"), T = 10, B = 24, n = chartOmzet.length, mx = 1, i, s, y, v;
    g.scale(r, r);
    for (i = 0; i < n; i++) { if (chartOmzet[i] > mx) { mx = chartOmzet[i]; } }
    g.font = "11px sans-serif"; g.strokeStyle = "#E5E8E2"; g.fillStyle = "#6B7280";
    for (i = 0; i <= 4; i++) {
        y = T + (h - T - B) * i / 4;
        g.beginPath(); g.moveTo(40, y); g.lineTo(w - 10, y); g.stroke(); g.fillText(chartShort(mx * (4 - i) / 4), 0, y + 4);
    }
    var step = Math.ceil(n / 6);
    for (i = 0; i < n; i += step) { g.fillText(chartLabels[i], chartX(i, w) - 8, h - 6); }
    var series = [chartOmzet, chartLaba], colors = ["#1E8E5A", "#F4B400"];
    for (s = 0; s < 2; s++) {
        g.strokeStyle = colors[s]; g.fillStyle = colors[s]; g.lineWidth = 2; g.beginPath();
        for (i = 0; i < n; i++) {
            v = Math.max(0, series[s][i]); y = (h - B) - ((h - B) - (T + (h - T - B) * (1 - v / mx))) * chartProgress;
            if (i == 0) { g.moveTo(chartX(i, w), y); } else { g.lineTo(chartX(i, w), y); }
        }
        g.stroke();
        for (i = 0; i < n; i++) {
            v = Math.max(0, series[s][i]); y = (h - B) - ((h - B) - (T + (h - T - B) * (1 - v / mx))) * chartProgress;
            g.beginPath(); g.arc(chartX(i, w), y, i == chartSelected ? 6 : 3, 0, 7); g.fill();
        }
    }
    /* Klik/ketuk: cari titik terdekat (Linear Search jarak) lalu tampilkan nilainya */
    cv.onclick = function (e) {
        var x = e.clientX - cv.getBoundingClientRect().left, best = 0, d = 1e9, j;
        for (j = 0; j < n; j++) { if (Math.abs(chartX(j, w) - x) < d) { d = Math.abs(chartX(j, w) - x); best = j; } }
        chartSelected = best;
        document.getElementById(chartInfoId).textContent = chartLabels[best] + " → Omzet " + formatRupiah(chartOmzet[best]) + " | Laba " + formatRupiah(chartLaba[best]);
        drawTrend();
    };
}
