package com.example.warungpintar;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.example.warungpintar.data.DataStore;
import com.example.warungpintar.util.ProductHelper;
import com.example.warungpintar.util.UiHelper;

// === KONSTRUKSI: PACKAGE ===
// APA FUNGSI : import dari package ".data" dan ".util" (lihat baris di atas).
// CARA KERJA : DataStore = array transaksi + QRIS, ProductHelper = filter periode dan jumlah,
//              UiHelper = tab, pemilih gambar, dan gaya tampilan.

/**
 * TAB "LAPORAN": kartu KPI + dua diagram batang untuk periode terpilih,
 * "Pengaturan QRIS Toko", dan tombol "Keluar Akun".
 * File layout: res/layout/activity_report.xml
 *
 * Diagram batang TIDAK memakai library. Setiap batang adalah View berwarna biasa di dalam
 * lintasan abu-abu. Kita hanya mengubah layout_weight (0..100) sehingga batang mengisi persen itu.
 */
public class ReportActivity extends AppCompatActivity {

    private static final int REQUEST_PICK_QRIS = 3001;   // tanda pengenal jawaban galeri untuk gambar QRIS

    private String selectedPeriod = "Bulan ini";   // Hari ini, Kemarin, Minggu ini, Bulan ini

    private TextView segToday, segYesterday, segWeek, segMonth;
    private TextView tvKpiOmzet, tvKpiLaba, tvKpiTrx, tvKpiAvg, tvProfitChartEmpty, tvMethodChartEmpty;
    private TextView tvQrisStatus, tvAccountName;
    private View btnQrisRemove;
    private ImageView ivQrisPreview;
    private LinearLayout layoutProfitChart, layoutMethodChart;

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
        tvProfitChartEmpty = findViewById(R.id.tvProfitChartEmpty);
        tvMethodChartEmpty = findViewById(R.id.tvMethodChartEmpty);
        tvQrisStatus = findViewById(R.id.tvQrisStatus);
        tvAccountName = findViewById(R.id.tvAccountName);
        btnQrisRemove = findViewById(R.id.btnQrisRemove);
        ivQrisPreview = findViewById(R.id.ivQrisPreview);
        layoutProfitChart = findViewById(R.id.layoutProfitChart);
        layoutMethodChart = findViewById(R.id.layoutMethodChart);

        tvAccountName.setText("Masuk sebagai " + DataStore.loggedInUser);

        updatePeriodButtons();
        showReport();
        showQrisSettings();
    }

    // ===============================================================
    // FILTER PERIODE (Hari ini, Kemarin, Minggu ini, Bulan ini)
    // ===============================================================

    // APA FUNGSI : empat tombol periode. CARA KERJA : tag-nya adalah nama periode.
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

    // APA FUNGSI : mengisi kartu KPI dan kedua diagram untuk periode terpilih.
    private void showReport() {
        showKpis();
        showProfitChart();
        showMethodChart();
    }

    // ===============================================================
    // 4 KARTU KPI
    // ===============================================================
    // APA FUNGSI : Omzet, Laba kotor, Transaksi, dan Rata-rata nota.
    // CARA KERJA : helper hanya menjumlahkan baris yang termasuk periode.
    //              Rata-rata = omzet / jumlah transaksi (jangan pernah membagi dengan nol!).
    private void showKpis() {
        int revenue = ProductHelper.sumRevenueInPeriod(selectedPeriod);
        int profit = ProductHelper.sumProfitInPeriod(selectedPeriod);
        int transactions = ProductHelper.countTransactionsInPeriod(selectedPeriod);

        int average = 0;
        if (transactions > 0) {
            average = revenue / transactions;
        }

        tvKpiOmzet.setText(ProductHelper.formatRupiah(revenue));
        tvKpiLaba.setText(ProductHelper.formatRupiah(profit));
        tvKpiTrx.setText(String.valueOf(transactions));
        tvKpiAvg.setText(ProductHelper.formatRupiah(average));
    }

    // ===============================================================
    // DIAGRAM 1: OMZET & LABA PER PRODUK
    // ===============================================================
    private void showProfitChart() {
        layoutProfitChart.removeAllViews();

        // APA FUNGSI : langkah 1 = omzet dan laba setiap produk dalam periode.
        // CARA KERJA : dua array yang sejajar dengan array produk (indeks sama = produk sama).
        int[] omzetPerProduct = new int[DataStore.MAX_PRODUCTS];
        int[] labaPerProduct = new int[DataStore.MAX_PRODUCTS];
        for (int p = 0; p < DataStore.productCount; p++) {
            omzetPerProduct[p] = ProductHelper.sumRevenueForProductInPeriod(DataStore.productNames[p], selectedPeriod);
            labaPerProduct[p] = ProductHelper.sumProfitForProductInPeriod(DataStore.productNames[p], selectedPeriod);
        }

        // Omzet terbesar mendapat batang terpanjang (100%). Laba selalu lebih kecil dari omzet.
        int maxOmzet = ProductHelper.findMaxValue(omzetPerProduct, DataStore.productCount);

        // Pesan kosong
        if (maxOmzet == 0) {
            tvProfitChartEmpty.setVisibility(View.VISIBLE);
            return;
        }
        tvProfitChartEmpty.setVisibility(View.GONE);

        // APA FUNGSI : langkah 2 = meranking produk dari omzet terbesar ke terkecil.
        // CARA KERJA : selection sort pada array kecil "order" (lihat ProductHelper).
        int[] order = new int[DataStore.MAX_PRODUCTS];
        ProductHelper.sortIndexesByValue(omzetPerProduct, order, DataStore.productCount, true);

        // === KONSTRUKSI: PERULANGAN WHILE ===
        // APA FUNGSI : langkah 3 = satu batang ganda per produk, maksimal 8, berhenti di produk beromzet 0.
        // CARA KERJA : kita tidak tahu berapa produk yang laku, jadi "while" cocok.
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
            position++;
        }
    }

    // ===============================================================
    // DIAGRAM 2: RINGKASAN METODE PEMBAYARAN
    // ===============================================================
    private void showMethodChart() {
        layoutMethodChart.removeAllViews();

        int totalRevenue = ProductHelper.sumRevenueInPeriod(selectedPeriod);

        if (totalRevenue == 0) {
            tvMethodChartEmpty.setVisibility(View.VISIBLE);
            return;
        }
        tvMethodChartEmpty.setVisibility(View.GONE);

        // APA FUNGSI : satu batang untuk setiap metode pembayaran.
        // CARA KERJA : kode metode disimpan di array kecil; perulangan "for" memprosesnya satu per satu:
        //              omzet metode itu -> bagiannya dari total (%) -> panjang batang.
        String[] methods = {"Cash", "QRIS", "Transfer"};

        // === KONSTRUKSI: PERULANGAN FOR ===
        for (int i = 0; i < methods.length; i++) {
            int methodRevenue = ProductHelper.sumRevenueByMethodInPeriod(methods[i], selectedPeriod);
            int percent = ProductHelper.calculateBarWidth(methodRevenue, totalRevenue, 100);

            View row = getLayoutInflater().inflate(R.layout.item_bar_row, layoutMethodChart, false);
            TextView tvLabel = row.findViewById(R.id.tvBarLabel);
            TextView tvValue = row.findViewById(R.id.tvBarValue);
            View viewBar = row.findViewById(R.id.viewBar);

            tvLabel.setText(ProductHelper.getPaymentLabel(methods[i]));
            tvValue.setText(ProductHelper.formatRupiah(methodRevenue) + "  (" + percent + "%)");
            setBarWeight(viewBar, percent);

            layoutMethodChart.addView(row);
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
}
