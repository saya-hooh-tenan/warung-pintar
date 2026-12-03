package com.example.warungpintar;

import android.app.Activity;
import android.net.Uri;
import android.widget.Button;
import android.widget.Toast;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.example.warungpintar.util.ProductHelper;
import androidx.appcompat.app.AppCompatActivity;

import com.example.warungpintar.data.DataStore;
import com.example.warungpintar.util.TrendChartView;
import com.example.warungpintar.util.SyncManager;
import com.example.warungpintar.util.UiHelper;

// === KONSTRUKSI: PACKAGE ===
// APA FUNGSI : import dari package ".data" dan ".util" (lihat baris di atas).
// CARA KERJA : DataStore = array transaksi + QRIS, ProductHelper = filter periode dan jumlah,
//              TrendChartView = grafik garis kustom, UiHelper = tab, pemilih gambar, animasi, dan gaya tampilan.

/**
 * TAB "LAPORAN": kartu KPI, Grafik Tren Omzet & Laba, dua diagram batang untuk periode terpilih,
 * "Pengaturan QRIS Toko", dan tombol "Keluar Akun".
 * File layout: res/layout/activity_report.xml
 *
 * Diagram batang TIDAK memakai library. Setiap batang adalah View berwarna biasa di dalam
 * lintasan abu-abu. Kita hanya mengubah layout_weight (0..100) sehingga batang mengisi persen itu,
 * lalu UiHelper.animateBarGrow membuatnya "tumbuh" dari 0% ke 100% selama 400 ms.
 * Grafik Tren digambar oleh TrendChartView (Canvas + Paint) dan ikut beranimasi 400 ms.
 */
public class ReportActivity extends AppCompatActivity {

    private static final int REQUEST_PICK_QRIS = 3001;   // tanda pengenal jawaban galeri untuk gambar QRIS

    private String selectedPeriod = "Bulan ini";   // Hari ini, Kemarin, Minggu ini, Bulan ini

    private TextView segToday, segYesterday, segWeek, segMonth;
    private TextView tvKpiOmzet, tvKpiLaba, tvKpiTrx, tvKpiAvg, tvChartDetail;
    private TextView tvQrisStatus, tvAccountName;
    private View btnQrisRemove, emptyTrend, emptyProfit, emptyMethod;
    private ImageView ivQrisPreview;
    private LinearLayout layoutContent, layoutProfitChart, layoutMethodChart;
    private TrendChartView trendChart;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // APA FUNGSI : menampilkan layout, menyiapkan tab bar, dan menghubungkan semua view.
        // CARA KERJA : tiga langkah yang sama seperti di setiap layar.
        setContentView(R.layout.activity_report);
        UiHelper.setupScreen(this, "Laporan");

        segToday = findViewById(R.id.segToday);
        segYesterday = findViewById(R.id.segYesterday);
        segWeek = findViewById(R.id.segWeek);
        segMonth = findViewById(R.id.segMonth);
        tvKpiOmzet = findViewById(R.id.tvKpiOmzet);
        tvKpiLaba = findViewById(R.id.tvKpiLaba);
        tvKpiTrx = findViewById(R.id.tvKpiTrx);
        tvKpiAvg = findViewById(R.id.tvKpiAvg);
        tvChartDetail = findViewById(R.id.tvChartDetail);
        trendChart = findViewById(R.id.trendChart);
        emptyTrend = findViewById(R.id.emptyTrend);
        emptyProfit = findViewById(R.id.emptyProfit);
        emptyMethod = findViewById(R.id.emptyMethod);
        tvQrisStatus = findViewById(R.id.tvQrisStatus);
        tvAccountName = findViewById(R.id.tvAccountName);
        btnQrisRemove = findViewById(R.id.btnQrisRemove);
        ivQrisPreview = findViewById(R.id.ivQrisPreview);
        layoutContent = findViewById(R.id.layoutContent);
        addSyncCard();   // kartu Ekspor/Impor + Cloud ditambahkan lewat kode
        layoutProfitChart = findViewById(R.id.layoutProfitChart);
        layoutMethodChart = findViewById(R.id.layoutMethodChart);

        tvAccountName.setText("Masuk sebagai " + DataStore.loggedInUser);

        // APA FUNGSI : memberi tahu grafik TextView mana yang menampilkan detail titik yang diketuk.
        trendChart.setDetailTextView(tvChartDetail);

        updatePeriodButtons();
        showReport();
        showQrisSettings();

        // Seluruh kartu laporan masuk satu per satu (fade-in + naik, jeda 30 ms per kartu)
        UiHelper.animateChildrenEntrance(layoutContent, layoutContent.getChildCount());
    }

    // ===============================================================
    // FILTER PERIODE (Hari ini, Kemarin, Minggu ini, Bulan ini)
    // ===============================================================

    // APA FUNGSI : empat tombol periode. CARA KERJA : tag-nya adalah nama periode.
    //              Setelah periode berganti, KPI, grafik, dan diagram dihitung ulang dan beranimasi lagi dari 0%.
    public void onPeriodClick(View view) {
        selectedPeriod = view.getTag().toString();
        updatePeriodButtons();
        showReport();
    }

    private void updatePeriodButtons() {
        // === KONSTRUKSI: SWITCH-CASE (filter periode) ===
        // Pertama reset keempat tombol, lalu sorot yang dipilih.
        UiHelper.setSegmentLook(this, segToday, false);
        UiHelper.setSegmentLook(this, segYesterday, false);
        UiHelper.setSegmentLook(this, segWeek, false);
        UiHelper.setSegmentLook(this, segMonth, false);

        switch (selectedPeriod) {
            case "Hari ini":
                UiHelper.setSegmentLook(this, segToday, true);
                break;
            case "Kemarin":
                UiHelper.setSegmentLook(this, segYesterday, true);
                break;
            case "Minggu ini":
                UiHelper.setSegmentLook(this, segWeek, true);
                break;
            default:
                UiHelper.setSegmentLook(this, segMonth, true);
                break;
        }
    }

    // APA FUNGSI : mengisi kartu KPI, Grafik Tren, dan kedua diagram batang untuk periode terpilih.
    private void showReport() {
        showKpis();
        showTrendChart();
        showProfitChart();
        showMethodChart();
    }

    // ===============================================================
    // 4 KARTU KPI
    // ===============================================================
    // APA FUNGSI : Omzet, Laba kotor, Transaksi, dan Rata-rata nota.
    // CARA KERJA : helper hanya menjumlahkan baris yang termasuk periode. Semua uang bertipe long.
    //              Rata-rata = omzet / jumlah transaksi (jangan pernah membagi dengan nol!).
    private void showKpis() {
        long revenue = ProductHelper.sumRevenueInPeriod(selectedPeriod);
        long profit = ProductHelper.sumProfitInPeriod(selectedPeriod);
        int transactions = ProductHelper.countTransactionsInPeriod(selectedPeriod);

        long average = 0;
        if (transactions > 0) {
            average = revenue / transactions;
        }

        tvKpiOmzet.setText(ProductHelper.formatRupiah(revenue));
        tvKpiLaba.setText(ProductHelper.formatRupiah(profit));
        tvKpiTrx.setText(String.valueOf(transactions));
        tvKpiAvg.setText(ProductHelper.formatRupiah(average));
    }

    // ===============================================================
    // GRAFIK TREN OMZET & LABA (TrendChartView)
    // ===============================================================
    // APA FUNGSI : mengisi grafik dengan data harian periode terpilih lalu menjalankan animasinya.
    // CARA KERJA : 1) setPeriod membuat grafik menjumlahkan omzet + laba PER HARI,
    //              2) jika tidak ada penjualan sama sekali pada periode itu, grafik disembunyikan dan
    //                 tampilan kosong (ikon + penjelasan) ditampilkan; bilah detail juga disembunyikan,
    //              3) jika ada data (1 titik maupun banyak titik): tampilkan grafik dan jalankan
    //                 startChartAnimation() agar garis "tumbuh" dari 0% ke 100% dalam 400 ms.
    private void showTrendChart() {
        trendChart.setPeriod(selectedPeriod);

        // === KONSTRUKSI: IF-ELSE ===
        if (trendChart.hasData()) {
            UiHelper.hideEmptyState(emptyTrend);
            tvChartDetail.setVisibility(View.VISIBLE);
            trendChart.setVisibility(View.VISIBLE);
            trendChart.startChartAnimation();
        } else {
            trendChart.setVisibility(View.GONE);
            tvChartDetail.setVisibility(View.GONE);
            UiHelper.showEmptyState(emptyTrend, R.drawable.ic_empty_chart,
                    "Belum ada data grafik",
                    "Grafik tren akan muncul setelah ada penjualan pada periode ini.");
        }
    }

    // ===============================================================
    // DIAGRAM 1: OMZET & LABA PER PRODUK
    // ===============================================================
    private void showProfitChart() {
        layoutProfitChart.removeAllViews();

        // APA FUNGSI : langkah 1 = omzet dan laba setiap produk dalam periode.
        // CARA KERJA : dua array long yang sejajar dengan array produk (indeks sama = produk sama).
        //              Ukurannya mengikuti jumlah produk saat ini, jadi tidak ada batas tetap.
        long[] omzetPerProduct = new long[DataStore.productCount];
        long[] labaPerProduct = new long[DataStore.productCount];
        for (int p = 0; p < DataStore.productCount; p++) {
            omzetPerProduct[p] = ProductHelper.sumRevenueForProductInPeriod(DataStore.productNames[p], selectedPeriod);
            labaPerProduct[p] = ProductHelper.sumProfitForProductInPeriod(DataStore.productNames[p], selectedPeriod);
        }

        // Omzet terbesar mendapat batang terpanjang (100%). Laba selalu lebih kecil dari omzet.
        long maxOmzet = ProductHelper.findMaxValue(omzetPerProduct, DataStore.productCount);

        // Tampilan kosong
        if (maxOmzet == 0) {
            UiHelper.showEmptyState(emptyProfit, R.drawable.ic_empty_chart,
                    "Belum ada penjualan",
                    "Omzet dan laba tiap produk akan tampil di sini setelah ada transaksi pada periode ini.");
            return;
        }
        UiHelper.hideEmptyState(emptyProfit);

        // APA FUNGSI : langkah 2 = meranking produk dari omzet terbesar ke terkecil.
        // CARA KERJA : selection sort pada array kecil "order" (lihat ProductHelper).
        int[] order = new int[DataStore.productCount];
        ProductHelper.sortIndexesByValue(omzetPerProduct, order, DataStore.productCount, true);

        // === KONSTRUKSI: PERULANGAN WHILE ===
        // APA FUNGSI : langkah 3 = satu batang ganda per produk, maksimal 8, berhenti di produk beromzet 0.
        // CARA KERJA : kita tidak tahu berapa produk yang laku, jadi "while" cocok. Tiap batang dipasang
        //              panjang akhirnya lalu dianimasikan tumbuh dari 0% ke 100%.
        int position = 0;
        while (position < DataStore.productCount && position < 8 && omzetPerProduct[order[position]] > 0) {
            int p = order[position];

            View row = getLayoutInflater().inflate(R.layout.item_bar_row2, layoutProfitChart, false);
            TextView tvLabel = row.findViewById(R.id.tvBar2Label);
            TextView tvOmzet = row.findViewById(R.id.tvBar2Omzet);
            TextView tvLaba = row.findViewById(R.id.tvBar2Laba);
            View barOmzet = row.findViewById(R.id.viewBar2Omzet);
            View barLaba = row.findViewById(R.id.viewBar2Laba);

            tvLabel.setText(DataStore.productNames[p]);
            tvOmzet.setText(ProductHelper.formatRupiah(omzetPerProduct[p]));
            tvLaba.setText(ProductHelper.formatRupiah(labaPerProduct[p]));
            setBarWeight(barOmzet, ProductHelper.calculateBarWidth(omzetPerProduct[p], maxOmzet, 100));
            setBarWeight(barLaba, ProductHelper.calculateBarWidth(labaPerProduct[p], maxOmzet, 100));

            layoutProfitChart.addView(row);
            UiHelper.animateBarGrow(barOmzet);
            UiHelper.animateBarGrow(barLaba);
            position++;
        }
    }

    // ===============================================================
    // DIAGRAM 2: RINGKASAN METODE PEMBAYARAN
    // ===============================================================
    private void showMethodChart() {
        layoutMethodChart.removeAllViews();

        long totalRevenue = ProductHelper.sumRevenueInPeriod(selectedPeriod);

        if (totalRevenue == 0) {
            UiHelper.showEmptyState(emptyMethod, R.drawable.ic_empty_chart,
                    "Belum ada pembayaran",
                    "Porsi Tunai, QRIS, dan Transfer akan tampil di sini setelah ada transaksi.");
            return;
        }
        UiHelper.hideEmptyState(emptyMethod);

        // APA FUNGSI : satu batang untuk setiap metode pembayaran.
        // CARA KERJA : kode metode disimpan di array kecil; perulangan "for" memprosesnya satu per satu:
        //              omzet metode itu -> bagiannya dari total (%) -> panjang batang -> animasi tumbuh.
        String[] methods = {"Cash", "QRIS", "Transfer"};

        // === KONSTRUKSI: PERULANGAN FOR ===
        for (int i = 0; i < methods.length; i++) {
            long methodRevenue = ProductHelper.sumRevenueByMethodInPeriod(methods[i], selectedPeriod);
            int percent = ProductHelper.calculateBarWidth(methodRevenue, totalRevenue, 100);

            View row = getLayoutInflater().inflate(R.layout.item_bar_row, layoutMethodChart, false);
            TextView tvLabel = row.findViewById(R.id.tvBarLabel);
            TextView tvValue = row.findViewById(R.id.tvBarValue);
            View viewBar = row.findViewById(R.id.viewBar);

            tvLabel.setText(ProductHelper.getPaymentLabel(methods[i]));
            tvValue.setText(ProductHelper.formatRupiah(methodRevenue) + "  (" + percent + "%)");
            setBarWeight(viewBar, percent);

            layoutMethodChart.addView(row);
            UiHelper.animateBarGrow(viewBar);
        }
    }

    // APA FUNGSI : memanjangkan atau memendekkan sebuah batang.
    // CARA KERJA : lintasan abu-abu punya weightSum = 100, jadi layout_weight 40 = 40% lintasan.
    //              Kita membaca parameter layout batang, mengubah weight, lalu memasangnya kembali.
    private void setBarWeight(View bar, int percent) {
        LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) bar.getLayoutParams();
        params.weight = percent;
        bar.setLayoutParams(params);
    }

    // ===============================================================
    // PENGATURAN QRIS TOKO (gambar QRIS milik akun yang sedang masuk)
    // ===============================================================

    // APA FUNGSI : menampilkan status QRIS toko: pratinjau gambar atau pesan "belum diatur".
    // CARA KERJA : jika DataStore.qrisImageUri tidak kosong, coba muat gambarnya ke ImageView.
    //              Jika berhasil -> tampilkan pratinjau + tombol "Hapus QRIS". Jika kosong / gagal ->
    //              sembunyikan pratinjau dan tampilkan pesan.
    private void showQrisSettings() {
        boolean loaded = false;
        if (!DataStore.qrisImageUri.isEmpty()) {
            loaded = UiHelper.loadImageInto(this, ivQrisPreview, DataStore.qrisImageUri, 500);
        }

        // === KONSTRUKSI: IF-ELSE ===
        if (loaded) {
            ivQrisPreview.setVisibility(View.VISIBLE);
            btnQrisRemove.setVisibility(View.VISIBLE);
            tvQrisStatus.setText("QRIS toko sudah diatur");
            tvQrisStatus.setTextColor(getColor(R.color.emerald));
        } else {
            ivQrisPreview.setVisibility(View.GONE);
            btnQrisRemove.setVisibility(View.GONE);
            tvQrisStatus.setText("QRIS belum diatur untuk akun toko ini");
            tvQrisStatus.setTextColor(getColor(R.color.text_secondary));
        }
    }

    // Dipanggil tombol "Pilih / Ganti Gambar QRIS": membuka galeri
    public void onQrisPickClick(View view) {
        UiHelper.openImagePicker(this, REQUEST_PICK_QRIS);
    }

    // Dipanggil tombol "Hapus QRIS": mengosongkan alamat gambar (tersimpan permanen)
    public void onQrisRemoveClick(View view) {
        DataStore.setQrisImageUri("");
        showQrisSettings();
        UiHelper.showMessage(this, "QRIS dihapus dari akun ini.");
    }

    // APA FUNGSI : menerima gambar QRIS yang dipilih.
    // CARA KERJA : pastikan ini permintaan kita, ambil alamatnya (izin permanen diminta di dalam
    //              UiHelper.readPickedImage dengan try-catch), simpan permanen lewat DataStore
    //              untuk akun ini saja, lalu segarkan pratinjau.
    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == REQUEST_PICK_QRIS && resultCode == RESULT_OK) {
            String uri = UiHelper.readPickedImage(this, data);
            if (!uri.isEmpty()) {
                DataStore.setQrisImageUri(uri);
                showQrisSettings();
                UiHelper.showMessage(this, "QRIS toko berhasil disimpan.");
            }
        }
        handleSyncResult(requestCode, resultCode, data);   // lanjutkan ke penanganan Ekspor/Impor
    }

    // ===============================================================
    // KELUAR AKUN + TAB
    // ===============================================================

    // Dipanggil tombol "Keluar Akun": hapus sesi tersimpan lalu kembali ke layar login
    public void onLogoutClick(View view) {
        UiHelper.logout(this);
    }

    // Dipanggil 4 tab di bawah (android:onClick="onTabClick")
    public void onTabClick(View view) {
        UiHelper.openTab(this, view.getTag().toString());
    }

    // ===============================================================
    // SINKRONISASI & CADANGAN (lencana status, Sinkronkan Sekarang, Ekspor/Impor JSON)
    // ===============================================================
    private static final int REQUEST_EXPORT = 3001;   // tanda pengenal jawaban "simpan file"
    private static final int REQUEST_IMPORT = 3002;   // tanda pengenal jawaban "pilih file"
    private TextView tvSync;                           // lencana: Tersinkron • Baru saja / Menyinkronkan... / Mode Offline

    // APA FUNGSI : membuat kartu sinkronisasi di bawah isi Laporan.
    // CARA KERJA : LinearLayout vertikal berisi lencana status + tombol; dibuat lewat kode agar XML tidak perlu diubah.
    private void addSyncCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(32, 32, 32, 32);
        card.setBackgroundResource(R.drawable.bg_card_white);
        TextView title = new TextView(this);
        title.setText("Sinkronisasi & Akun");
        title.setTextSize(16);
        card.addView(title);
        tvSync = new TextView(this);
        tvSync.setText(SyncManager.statusText());
        card.addView(tvSync);
        Button btnNow = new Button(this);
        btnNow.setText("Sinkronkan Sekarang");
        btnNow.setOnClickListener(v -> SyncManager.requestSync());
        card.addView(btnNow);
        Button btnExport = new Button(this);
        btnExport.setText("Ekspor Data (JSON)");
        btnExport.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("application/json");
            i.putExtra(Intent.EXTRA_TITLE, "WarungPintar_" + DataStore.loggedInUser + "_backup.json");
            startActivityForResult(i, REQUEST_EXPORT);
        });
        card.addView(btnExport);
        Button btnImport = new Button(this);
        btnImport.setText("Impor Data (JSON)");
        btnImport.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            startActivityForResult(i, REQUEST_IMPORT);
        });
        card.addView(btnImport);
        layoutContent.addView(card);
    }

    // APA FUNGSI : menerima hasil pilih/simpan file dari Android.
    // CARA KERJA : EXPORT -> tulis JSON ke Uri lewat OutputStream; IMPORT -> baca Uri dengan BufferedReader lalu
    //              SyncManager.importJson() (digabung, tidak menimpa); layar Laporan lalu digambar ulang.
    private void handleSyncResult(int requestCode, int resultCode, Intent data) {
        if (resultCode != Activity.RESULT_OK || data == null || data.getData() == null) { return; }
        Uri uri = data.getData();
        try {
            if (requestCode == REQUEST_EXPORT) {
                OutputStream out = getContentResolver().openOutputStream(uri);
                out.write(SyncManager.exportJson().getBytes("UTF-8"));
                out.close();
                Toast.makeText(this, "Data berhasil diekspor.", Toast.LENGTH_SHORT).show();
            } else if (requestCode == REQUEST_IMPORT) {
                BufferedReader reader = new BufferedReader(new InputStreamReader(getContentResolver().openInputStream(uri), "UTF-8"));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) { sb.append(line).append("\n"); }
                reader.close();
                String error = SyncManager.importJson(sb.toString());
                Toast.makeText(this, error.isEmpty() ? "Impor berhasil (digabung dengan data yang ada)." : error, Toast.LENGTH_LONG).show();
                if (error.isEmpty()) { showReport(); }
            }
        } catch (Exception e) {
            Toast.makeText(this, "Gagal: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    // APA FUNGSI : saat layar tampil -> sinkron otomatis tiap 4 detik; data dari perangkat lain muncul sendiri.
    @Override
    protected void onResume() {
        super.onResume();
        SyncManager.setListeners(() -> showReport(), () -> { if (tvSync != null) { tvSync.setText(SyncManager.statusText()); } });
        SyncManager.startPolling();
    }

    // Saat layar tertutup, polling dihentikan (hemat baterai & data)
    @Override
    protected void onPause() {
        super.onPause();
        SyncManager.stopPolling();
        SyncManager.clearListeners();
    }
}
