package com.example.warungpintar.util;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.os.Handler;
import android.os.Looper;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.widget.TextView;

import com.example.warungpintar.R;

// === KONSTRUKSI: PACKAGE + CLASS TURUNAN View ===
// APA FUNGSI : TrendChartView = "grafik garis" buatan sendiri untuk tab Laporan (Omzet dan Laba per hari).
// CARA KERJA : class ini "extends View", artinya ia adalah sebuah View seperti TextView atau ImageView, tetapi
//              isinya kita gambar sendiri di method onDraw() memakai Canvas (kertas gambar) dan Paint (kuas).
//              Tidak ada library grafik. Alur satu kali gambar:
//                 1) hitung skala sumbu Y dan posisi titik-titik,
//                 2) gambar garis grid + label sumbu Y,
//                 3) gambar area teduh + garis Omzet dan garis Laba (kurva halus),
//                 4) gambar titik-titik bulat, garis panduan titik terpilih, dan label tanggal sumbu X.
//              Dipakai di XML dengan tag <com.example.warungpintar.util.TrendChartView ... />.

/**
 * Grafik tren Omzet (hijau Emerald, dengan area teduh) dan Laba kotor (Amber Gold) per hari.
 *
 * Cara memakai dari Activity:
 *     chart.setDetailTextView(tvChartDetail);   // TextView yang menampilkan detail titik yang diketuk
 *     chart.setPeriod("Bulan ini");             // ambil + jumlahkan data harian periode itu
 *     chart.startChartAnimation();              // grafik "tumbuh" dari bawah dalam 400 ms
 */
public class TrendChartView extends View {

    // ---------------------------------------------------------------
    // DATA GRAFIK
    // ---------------------------------------------------------------
    // APA FUNGSI : tempat data per hari. Satu indeks = satu hari = satu titik grafik (array paralel, seperti DataStore).
    // CARA KERJA : ukuran 31 = jumlah hari terbanyak dalam satu bulan. pointCount = berapa isi yang dipakai (0, 1, atau banyak).
    private static final int MAX_POINTS = 31;
    private final long[] omzetValues = new long[MAX_POINTS];
    private final long[] labaValues = new long[MAX_POINTS];
    private final int[] dayNumbers = new int[MAX_POINTS];
    private int pointCount = 0;

    // Posisi layar tiap titik (dihitung ulang setiap menggambar / menyentuh)
    private final float[] pointX = new float[MAX_POINTS];
    private final float[] omzetY = new float[MAX_POINTS];
    private final float[] labaY = new float[MAX_POINTS];

    private int selectedIndex = -1;            // titik yang sedang diketuk (-1 = belum ada)
    private TextView detailView = null;        // TextView detail di atas grafik (diberikan oleh Activity)
    private static final String DEFAULT_DETAIL = "Ketuk titik grafik untuk melihat detail";

    // ---------------------------------------------------------------
    // ANIMASI (Handler + Runnable, tanpa library)
    // ---------------------------------------------------------------
    // APA FUNGSI : membuat grafik "tumbuh" dari garis dasar ke nilai sebenarnya dalam 25 langkah x 16 ms = 400 ms.
    // CARA KERJA : Handler = "penjadwal" yang menjalankan Runnable (sepotong kode) setelah jeda tertentu.
    //              Setiap langkah: naikkan animStep, hitung animProgress (0.0 sampai 1.0), minta gambar ulang
    //              (invalidate), lalu jadwalkan langkah berikutnya sampai langkah ke-25.
    private static final int ANIM_STEPS = 25;
    private static final long FRAME_DELAY = 16;   // 16 ms ~ 60 gambar per detik
    private final Handler handler = new Handler(Looper.getMainLooper());
    private int animStep = ANIM_STEPS;
    private float animProgress = 1f;              // 1 = tampil penuh

    private final Runnable stepRunnable = new Runnable() {
        @Override
        public void run() {
            animStep++;
            float t = (float) animStep / ANIM_STEPS;     // 0.0 -> 1.0 secara merata
            animProgress = 1f - (1f - t) * (1f - t);     // "ease-out": cepat di awal, melambat di akhir
            invalidate();                                // minta Android memanggil onDraw() lagi
            if (animStep < ANIM_STEPS) {
                handler.postDelayed(this, FRAME_DELAY);  // jadwalkan langkah berikutnya
            }
        }
    };

    // ---------------------------------------------------------------
    // ALAT GAMBAR (Paint), dibuat SEKALI di sini, bukan di dalam onDraw
    // ---------------------------------------------------------------
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint axisTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint omzetLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labaLinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint areaPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pointPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pointInnerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint guidePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint emptyTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Path omzetPath = new Path();
    private final Path labaPath = new Path();
    private final Path areaPath = new Path();

    private float density = 1f;          // piksel per dp, supaya ukuran sama di semua layar
    private int colorOmzet;
    private int colorLaba;

    // Daerah gambar grafik (dihitung di updateGeometry)
    private float plotLeft, plotRight, plotTop, plotBottom;
    private long axisStep = 50000;       // jarak antar garis grid (Rp)
    private int tickCount = 4;           // jumlah garis grid di atas garis dasar
    private long axisMax = 200000;       // nilai tertinggi sumbu Y = axisStep x tickCount

    private float touchStartX, touchStartY;   // posisi awal sentuhan (untuk membedakan geser horizontal)

    // ---------------------------------------------------------------
    // KONSTRUKTOR (dua versi: dari kode dan dari XML)
    // ---------------------------------------------------------------
    // APA FUNGSI : Android memakai konstruktor (Context, AttributeSet) saat meng-inflate tag XML. Keduanya memanggil init().
    public TrendChartView(Context context) {
        super(context);
        init(context);
    }

    public TrendChartView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    // APA FUNGSI : menyiapkan warna, ketebalan, dan gaya semua Paint.
    // CARA KERJA : ukuran dalam dp dikalikan density supaya sama besar di HP kecil maupun besar.
    //              Paint.Style.STROKE = hanya garis tepi, FILL = diisi penuh.
    private void init(Context context) {
        density = context.getResources().getDisplayMetrics().density;
        colorOmzet = context.getColor(R.color.emerald);
        colorLaba = context.getColor(R.color.amber_gold);

        gridPaint.setColor(context.getColor(R.color.track));
        gridPaint.setStrokeWidth(1f * density);
        gridPaint.setStyle(Paint.Style.STROKE);

        axisTextPaint.setColor(context.getColor(R.color.text_secondary));
        axisTextPaint.setTextSize(10f * density);

        omzetLinePaint.setColor(colorOmzet);
        omzetLinePaint.setStyle(Paint.Style.STROKE);
        omzetLinePaint.setStrokeWidth(2.5f * density);
        omzetLinePaint.setStrokeCap(Paint.Cap.ROUND);
        omzetLinePaint.setStrokeJoin(Paint.Join.ROUND);

        labaLinePaint.setColor(colorLaba);
        labaLinePaint.setStyle(Paint.Style.STROKE);
        labaLinePaint.setStrokeWidth(2.5f * density);
        labaLinePaint.setStrokeCap(Paint.Cap.ROUND);
        labaLinePaint.setStrokeJoin(Paint.Join.ROUND);

        areaPaint.setStyle(Paint.Style.FILL);

        pointPaint.setStyle(Paint.Style.FILL);
        pointInnerPaint.setStyle(Paint.Style.FILL);
        pointInnerPaint.setColor(context.getColor(R.color.white));

        guidePaint.setColor(context.getColor(R.color.text_hint));
        guidePaint.setStyle(Paint.Style.STROKE);
        guidePaint.setStrokeWidth(1.5f * density);

        emptyTextPaint.setColor(context.getColor(R.color.text_hint));
        emptyTextPaint.setTextSize(13f * density);
        emptyTextPaint.setTextAlign(Paint.Align.CENTER);
    }

    // ===============================================================
    // METHOD YANG DIPANGGIL ACTIVITY
    // ===============================================================

    // APA FUNGSI : menerima TextView di atas grafik yang akan menampilkan detail titik yang diketuk.
    public void setDetailTextView(TextView textView) {
        detailView = textView;
        showDefaultDetail();
    }

    // APA FUNGSI : mengambil data harian untuk sebuah periode ("Hari ini", "Kemarin", "Minggu ini", "Bulan ini").
    // CARA KERJA : ProductHelper.aggregateDaily menjumlahkan omzet + laba setiap hari lalu mengisi array kita.
    //              Pilihan titik direset dan teks detail dikembalikan ke petunjuk awal.
    public void setPeriod(String period) {
        pointCount = ProductHelper.aggregateDaily(period, omzetValues, labaValues, dayNumbers);
        selectedIndex = -1;
        showDefaultDetail();
        invalidate();
    }

    // APA FUNGSI : apakah ada penjualan (omzet > 0) pada periode ini? Activity memakainya untuk memilih grafik atau tampilan kosong.
    public boolean hasData() {
        for (int i = 0; i < pointCount; i++) {
            if (omzetValues[i] > 0 || labaValues[i] > 0) {
                return true;
            }
        }
        return false;
    }

    // APA FUNGSI : memulai animasi grafik tumbuh dari garis dasar (0%) ke nilai penuh (100%) dalam 400 ms.
    // CARA KERJA : hentikan animasi lama (removeCallbacks), reset langkah ke 0 dan progres ke 0, lalu jalankan stepRunnable.
    public void startChartAnimation() {
        handler.removeCallbacks(stepRunnable);
        animStep = 0;
        animProgress = 0f;
        invalidate();
        handler.postDelayed(stepRunnable, FRAME_DELAY);
    }

    // APA FUNGSI : berhenti menjadwalkan animasi saat layar ditutup (mencegah kode berjalan pada view yang sudah hilang).
    @Override
    protected void onDetachedFromWindow() {
        handler.removeCallbacks(stepRunnable);
        super.onDetachedFromWindow();
    }

    // APA FUNGSI : mengembalikan teks detail ke petunjuk awal.
    private void showDefaultDetail() {
        if (detailView != null) {
            detailView.setText(DEFAULT_DETAIL);
        }
    }

    // ===============================================================
    // MENGHITUNG GEOMETRI (skala sumbu dan posisi titik)
    // ===============================================================

    // APA FUNGSI : menghitung daerah gambar, skala sumbu Y, dan posisi layar setiap titik.
    // CARA KERJA :
    //   1) nilai terbesar dari semua omzet dan laba = maxValue (nilai negatif dianggap 0 untuk gambar),
    //   2) ProductHelper.niceAxisStep memilih jarak grid "bulat"; tickCount = pembulatan ke atas maxValue / step,
    //      sehingga axisMax = step x tickCount selalu >= maxValue (puncak grafik tidak keluar kotak),
    //   3) lebar label sumbu Y diukur supaya sisi kiri daerah gambar cukup lebar,
    //   4) posisi X titik: jika hanya 1 titik -> di tengah; jika banyak -> dibagi rata dari kiri ke kanan:
    //        x[i] = plotLeft + i x (lebar daerah / (jumlahTitik - 1))      <- hanya dihitung bila jumlahTitik > 1,
    //        sehingga TIDAK PERNAH membagi dengan nol,
    //   5) posisi Y titik: y = dasar - (nilai / axisMax) x tinggiDaerah x animProgress.
    //        Dengan animProgress dari 0 ke 1, semua titik "naik" dari garis dasar ke posisi sebenarnya.
    private void updateGeometry() {
        long maxValue = 0;
        for (int i = 0; i < pointCount; i++) {
            if (omzetValues[i] > maxValue) {
                maxValue = omzetValues[i];
            }
            if (labaValues[i] > maxValue) {
                maxValue = labaValues[i];
            }
        }

        axisStep = ProductHelper.niceAxisStep(maxValue);
        tickCount = (int) ((maxValue + axisStep - 1) / axisStep);
        if (tickCount < 1) {
            tickCount = 1;
        }
        axisMax = axisStep * tickCount;

        float widestLabel = 0f;
        for (int t = 0; t <= tickCount; t++) {
            float w = axisTextPaint.measureText(ProductHelper.formatRupiahShort(axisStep * t));
            if (w > widestLabel) {
                widestLabel = w;
            }
        }

        plotLeft = widestLabel + 10f * density;
        plotRight = getWidth() - 14f * density;
        plotTop = 12f * density;
        plotBottom = getHeight() - 28f * density;

        float plotWidth = plotRight - plotLeft;
        float plotHeight = plotBottom - plotTop;

        for (int i = 0; i < pointCount; i++) {
            if (pointCount == 1) {
                pointX[i] = plotLeft + plotWidth / 2f;
            } else {
                pointX[i] = plotLeft + i * (plotWidth / (pointCount - 1));
            }
            omzetY[i] = valueToY(omzetValues[i], plotHeight);
            labaY[i] = valueToY(labaValues[i], plotHeight);
        }
    }

    // APA FUNGSI : mengubah nilai Rupiah menjadi posisi Y di layar. Nilai negatif dianggap 0. Dibagi axisMax (selalu > 0).
    private float valueToY(long value, float plotHeight) {
        long safeValue = value;
        if (safeValue < 0) {
            safeValue = 0;
        }
        float fraction = (float) ((double) safeValue / axisMax);
        return plotBottom - fraction * plotHeight * animProgress;
    }

    // ===============================================================
    // MENGGAMBAR
    // ===============================================================

    // APA FUNGSI : menyiapkan gradasi untuk area teduh di bawah garis Omzet saat ukuran view diketahui.
    // CARA KERJA : LinearGradient mewarnai dari atas (hijau agak pekat) ke bawah (transparan) = efek "memudar".
    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        int top = (colorOmzet & 0x00FFFFFF) | 0x66000000;      // warna emerald dengan transparansi 40%
        int bottom = (colorOmzet & 0x00FFFFFF);                // warna emerald yang sepenuhnya transparan
        areaPaint.setShader(new LinearGradient(0, 0, 0, h, top, bottom, Shader.TileMode.CLAMP));
    }

    // APA FUNGSI : method utama yang menggambar seluruh grafik. Android memanggilnya setiap invalidate().
    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        // Kasus 0 titik: tulis pesan di tengah dan selesai (tidak ada yang dihitung -> tidak ada pembagian dengan nol)
        if (pointCount == 0) {
            canvas.drawText("Belum ada data", getWidth() / 2f, getHeight() / 2f, emptyTextPaint);
            return;
        }

        updateGeometry();

        // ---- 1. Garis grid horizontal + label sumbu Y ----
        // Satu putaran = satu garis grid, dari Rp0 (bawah) sampai nilai tertinggi (atas).
        axisTextPaint.setTextAlign(Paint.Align.RIGHT);
        float plotHeight = plotBottom - plotTop;
        for (int t = 0; t <= tickCount; t++) {
            float y = plotBottom - plotHeight * t / tickCount;
            canvas.drawLine(plotLeft, y, plotRight, y, gridPaint);
            canvas.drawText(ProductHelper.formatRupiahShort(axisStep * t),
                    plotLeft - 6f * density, y + 3.5f * density, axisTextPaint);
        }

        // ---- 2. Garis panduan vertikal untuk titik yang dipilih ----
        if (selectedIndex >= 0 && selectedIndex < pointCount) {
            canvas.drawLine(pointX[selectedIndex], plotTop, pointX[selectedIndex], plotBottom, guidePaint);
        }

        // ---- 3. Area teduh + garis (hanya bila minimal 2 titik; satu titik tidak bisa membentuk garis) ----
        if (pointCount >= 2) {
            // Area: mulai dari dasar di bawah titik pertama, naik ke titik pertama, ikuti kurva Omzet,
            // turun ke dasar di bawah titik terakhir, lalu close() menutup bentuknya.
            areaPath.reset();
            areaPath.moveTo(pointX[0], plotBottom);
            areaPath.lineTo(pointX[0], omzetY[0]);
            appendCurve(areaPath, pointX, omzetY, pointCount);
            areaPath.lineTo(pointX[pointCount - 1], plotBottom);
            areaPath.close();
            canvas.drawPath(areaPath, areaPaint);

            labaPath.reset();
            labaPath.moveTo(pointX[0], labaY[0]);
            appendCurve(labaPath, pointX, labaY, pointCount);
            canvas.drawPath(labaPath, labaLinePaint);

            omzetPath.reset();
            omzetPath.moveTo(pointX[0], omzetY[0]);
            appendCurve(omzetPath, pointX, omzetY, pointCount);
            canvas.drawPath(omzetPath, omzetLinePaint);
        }

        // ---- 4. Titik-titik bulat (titik terpilih digambar lebih besar) ----
        for (int i = 0; i < pointCount; i++) {
            float radius = 4f * density;
            if (i == selectedIndex) {
                radius = 6f * density;
            }
            drawPoint(canvas, pointX[i], labaY[i], radius, colorLaba);
            drawPoint(canvas, pointX[i], omzetY[i], radius, colorOmzet);
        }

        // ---- 5. Label tanggal sumbu X ----
        // Tidak semua titik diberi label (bulan ini bisa 31 titik dan label akan bertumpuk).
        // Rumus: stride = berapa titik dilompati. Lebar daerah dibagi 44dp = banyaknya label yang muat,
        // lalu stride = pembulatan ke atas (jumlahTitik / labelYangMuat).
        axisTextPaint.setTextAlign(Paint.Align.CENTER);
        int labelsFit = (int) ((plotRight - plotLeft) / (44f * density));
        if (labelsFit < 1) {
            labelsFit = 1;
        }
        int stride = (pointCount + labelsFit - 1) / labelsFit;
        if (stride < 1) {
            stride = 1;
        }
        for (int i = 0; i < pointCount; i++) {
            if (i % stride == 0 || i == selectedIndex) {
                canvas.drawText(ProductHelper.formatDayLabel(dayNumbers[i]),
                        pointX[i], getHeight() - 8f * density, axisTextPaint);
            }
        }
    }

    // === KONSTRUKSI: PERULANGAN FOR ===
    // APA FUNGSI : menyambung titik-titik dengan kurva yang HALUS (bukan patah-patah).
    // CARA KERJA : Path sudah berada di titik pertama. Untuk setiap pasangan titik bertetangga kita memakai
    //              cubicTo (kurva Bezier): dua titik kendali diletakkan di tengah-tengah secara horizontal, satu
    //              setinggi titik kiri dan satu setinggi titik kanan. Hasilnya kurva berbentuk huruf "S" lembut yang
    //              tidak pernah melampaui nilai titik-titiknya.
    private void appendCurve(Path path, float[] xs, float[] ys, int count) {
        for (int i = 1; i < count; i++) {
            float midX = (xs[i - 1] + xs[i]) / 2f;
            path.cubicTo(midX, ys[i - 1], midX, ys[i], xs[i], ys[i]);
        }
    }

    // APA FUNGSI : menggambar satu titik bulat berwarna dengan bagian tengah putih (gaya "cincin").
    private void drawPoint(Canvas canvas, float x, float y, float radius, int color) {
        pointPaint.setColor(color);
        canvas.drawCircle(x, y, radius, pointPaint);
        canvas.drawCircle(x, y, radius * 0.45f, pointInnerPaint);
    }

    // ===============================================================
    // SENTUHAN: KETUK / GESER UNTUK MELIHAT DETAIL TITIK
    // ===============================================================

    // APA FUNGSI : menangani jari pengguna di atas grafik.
    // CARA KERJA :
    //   DOWN   -> catat posisi awal dan langsung pilih titik terdekat (ketukan biasa).
    //   MOVE   -> jika jari bergeser lebih ke SAMPING daripada ke atas/bawah, ini gerakan "menyeret di grafik":
    //             larang ScrollView mencuri sentuhan (requestDisallowInterceptTouchEvent) dan pilih titik terdekat.
    //             Jika bergeser vertikal, biarkan halaman menggulir seperti biasa.
    //   UP     -> panggil performClick() (untuk aksesibilitas) dan izinkan ScrollView bekerja lagi.
    //   CANCEL -> izinkan ScrollView bekerja lagi.
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (pointCount == 0) {
            return super.onTouchEvent(event);
        }

        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            touchStartX = event.getX();
            touchStartY = event.getY();
            selectNearest(event.getX());
            return true;
        } else if (action == MotionEvent.ACTION_MOVE) {
            float dx = Math.abs(event.getX() - touchStartX);
            float dy = Math.abs(event.getY() - touchStartY);
            if (dx > dy) {
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                selectNearest(event.getX());
            }
            return true;
        } else if (action == MotionEvent.ACTION_UP) {
            if (getParent() != null) {
                getParent().requestDisallowInterceptTouchEvent(false);
            }
            performClick();
            return true;
        } else if (action == MotionEvent.ACTION_CANCEL) {
            if (getParent() != null) {
                getParent().requestDisallowInterceptTouchEvent(false);
            }
            return true;
        }
        return super.onTouchEvent(event);
    }

    // Wajib ada untuk aksesibilitas (pembaca layar): meneruskan ke perilaku standar View
    @Override
    public boolean performClick() {
        return super.performClick();
    }

    // === KONSTRUKSI: PENCARIAN LINEAR ===
    // APA FUNGSI : memilih titik yang posisi X-nya paling dekat dengan jari, lalu memperbarui detail dan gambar.
    // CARA KERJA : periksa semua titik satu per satu; simpan yang selisih |x jari - x titik|-nya paling kecil.
    private void selectNearest(float touchX) {
        updateGeometry();

        int nearest = 0;
        float smallestGap = Math.abs(touchX - pointX[0]);
        for (int i = 1; i < pointCount; i++) {
            float gap = Math.abs(touchX - pointX[i]);
            if (gap < smallestGap) {
                smallestGap = gap;
                nearest = i;
            }
        }

        selectedIndex = nearest;
        showDetail(nearest);
        invalidate();
    }

    // APA FUNGSI : menulis tanggal + Omzet + Laba titik terpilih ke TextView detail.
    private void showDetail(int index) {
        if (detailView == null) {
            return;
        }
        detailView.setText(ProductHelper.formatDayLong(dayNumbers[index]) + "\n"
                + "Omzet " + ProductHelper.formatRupiah(omzetValues[index])
                + "  \u00B7  Laba " + ProductHelper.formatRupiah(labaValues[index]));
    }
}
