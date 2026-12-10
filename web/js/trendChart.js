/* ===================================================================
   trendChart.js (cermin TrendChartView.java)
   APA FUNGSI : grafik garis Omzet (hijau) & Laba (emas) di <canvas>: garis tergambar halus,
                klik/ketuk titik untuk melihat nilai (dengan lingkaran riak).
   CARA KERJA : progress 0->1 dengan easing "ease-out"; selected = titik terpilih.
   Bila pengguna memilih "kurangi gerakan" di sistem, grafik langsung tampil tanpa animasi.
   =================================================================== */
var chartLabels = [], chartOmzet = [], chartLaba = [], chartProgress = 1, chartSelected = -1, chartRipple = 0, chartRun = 0;

function reducedMotion() { return window.matchMedia && window.matchMedia("(prefers-reduced-motion: reduce)").matches; }
function chartX(i, w) { return 40 + (w - 50) * i / Math.max(chartLabels.length - 1, 1); }
function chartShort(v) { return v >= 1000000 ? (v / 1000000).toFixed(1) + "jt" : (v >= 1000 ? Math.round(v / 1000) + "rb" : Math.round(v) + ""); }

function showTrend(labels, omzet, laba) {
    chartLabels = labels; chartOmzet = omzet; chartLaba = laba; chartSelected = -1; chartProgress = 0;
    $("chartInfo").textContent = "Ketuk titik di grafik untuk melihat angkanya.";
    var start = null, run = ++chartRun;   /* run: animasi lama berhenti bila ada animasi baru */
    if (reducedMotion()) { chartProgress = 1; drawTrend(); return; }
    function frame(t) {
        if (run != chartRun) { return; }
        if (start === null) { start = t; }
        chartProgress = Math.min(1, (t - start) / 700);
        drawTrend();
        if (chartProgress < 1) { requestAnimationFrame(frame); }
    }
    requestAnimationFrame(frame);
}
function drawTrend() {
    var cv = $("chart"), w = cv.clientWidth, h = cv.clientHeight, r = window.devicePixelRatio || 1;
    if (w == 0) { return; }
    cv.width = w * r; cv.height = h * r;
    var g = cv.getContext("2d"), T = 10, B = 24, n = chartOmzet.length, mx = 1, i, s, y, v, e = 1 - Math.pow(1 - chartProgress, 3);
    g.scale(r, r);
    for (i = 0; i < n; i++) { if (chartOmzet[i] > mx) { mx = chartOmzet[i]; } }
    g.font = "11px system-ui, sans-serif"; g.strokeStyle = "#E3E5DC"; g.fillStyle = "#5A645E"; g.lineWidth = 1;
    for (i = 0; i <= 4; i++) {
        y = T + (h - T - B) * i / 4;
        g.beginPath(); g.moveTo(40, y); g.lineTo(w - 10, y); g.stroke(); g.fillText(chartShort(mx * (4 - i) / 4), 0, y + 4);
    }
    var step = Math.ceil(n / 6);
    for (i = 0; i < n; i += step) { g.fillText(chartLabels[i], chartX(i, w) - 8, h - 6); }
    var series = [chartOmzet, chartLaba], colors = ["#17794D", "#B58500"];
    for (s = 0; s < 2; s++) {
        g.strokeStyle = colors[s]; g.fillStyle = colors[s]; g.lineWidth = 2.5; g.lineJoin = "round"; g.beginPath();
        for (i = 0; i < n; i++) {
            v = Math.max(0, series[s][i]); y = (h - B) - ((h - B) - (T + (h - T - B) * (1 - v / mx))) * e;
            if (i == 0) { g.moveTo(chartX(i, w), y); } else { g.lineTo(chartX(i, w), y); }
        }
        g.stroke();
        for (i = 0; i < n; i++) {
            v = Math.max(0, series[s][i]); y = (h - B) - ((h - B) - (T + (h - T - B) * (1 - v / mx))) * e;
            g.beginPath(); g.arc(chartX(i, w), y, i == chartSelected ? 6 : 3, 0, 7); g.fill();
            if (i == chartSelected) {   /* riak: lingkaran pudar yang melebar */
                g.globalAlpha = 0.25 * (1 - chartRipple); g.beginPath(); g.arc(chartX(i, w), y, 6 + 14 * chartRipple, 0, 7); g.fill(); g.globalAlpha = 1;
            }
        }
    }
    cv.onclick = function (ev) {
        var x = ev.clientX - cv.getBoundingClientRect().left, best = 0, d = 1e9, j;
        for (j = 0; j < n; j++) { if (Math.abs(chartX(j, w) - x) < d) { d = Math.abs(chartX(j, w) - x); best = j; } }
        chartSelected = best; chartRipple = 0;
        $("chartInfo").textContent = chartLabels[best] + " → Omzet " + formatRupiah(chartOmzet[best]) + " | Laba " + formatRupiah(chartLaba[best]);
        if (reducedMotion()) { chartRipple = 1; drawTrend(); return; }
        var t0 = null;
        function ripple(t) { if (t0 === null) { t0 = t; } chartRipple = Math.min(1, (t - t0) / 500); drawTrend(); if (chartRipple < 1) { requestAnimationFrame(ripple); } }
        requestAnimationFrame(ripple);
    };
}
