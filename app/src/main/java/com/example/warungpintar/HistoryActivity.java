package com.example.warungpintar;

import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.example.warungpintar.data.DataStore;
import com.example.warungpintar.util.ProductHelper;
import com.example.warungpintar.util.UiHelper;

// === KONSTRUKSI: PACKAGE ===
// APA FUNGSI : import dari package ".data" dan ".util" (lihat baris di atas).
// CARA KERJA : DataStore = array transaksi, ProductHelper = format teks, UiHelper = popup struk.

/**
 * TAB "RIWAYAT": daftar penjualan yang sudah selesai milik akun yang sedang masuk.
 * File layout: res/layout/activity_history.xml
 *
 * "implements View.OnClickListener" = layar ini bereaksi saat tombol "Struk" diketuk.
 */
public class HistoryActivity extends AppCompatActivity implements View.OnClickListener {

    private String selectedMethod = "Semua";   // "Semua", "Cash", "QRIS" atau "Transfer"

    private EditText etSearch;
    private TextView tvHistorySummary, tvHistoryEmpty;
    private TextView chipMethodAll, chipMethodCash, chipMethodQris, chipMethodTransfer;
    private LinearLayout layoutHistory;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // APA FUNGSI : menampilkan layout, menyiapkan tab bar, dan menghubungkan view.
        // CARA KERJA : tiga langkah yang sama seperti di setiap layar.
        setContentView(R.layout.activity_history);
        UiHelper.setupScreen(this, "Riwayat");

        etSearch = findViewById(R.id.etSearch);
        tvHistorySummary = findViewById(R.id.tvHistorySummary);
        tvHistoryEmpty = findViewById(R.id.tvHistoryEmpty);
        chipMethodAll = findViewById(R.id.chipMethodAll);
        chipMethodCash = findViewById(R.id.chipMethodCash);
        chipMethodQris = findViewById(R.id.chipMethodQris);
        chipMethodTransfer = findViewById(R.id.chipMethodTransfer);
        layoutHistory = findViewById(R.id.layoutHistory);

        updateMethodChips();
        showHistory();
    }

    // Dipanggil tombol "Cari"
    public void onSearchClick(View view) {
        showHistory();
    }

    // APA FUNGSI : chip filter pembayaran (Semua, Tunai, QRIS, Transfer).
    // CARA KERJA : tag chip = kode yang tersimpan ("Semua", "Cash", "QRIS", "Transfer").
    public void onMethodClick(View view) {
        selectedMethod = view.getTag().toString();
        updateMethodChips();
        showHistory();
    }

    private void updateMethodChips() {
        // === KONSTRUKSI: SWITCH-CASE (filter pembayaran) ===
        // Pertama reset keempat chip, lalu sorot yang dipilih.
        UiHelper.setChipLook(this, chipMethodAll, false);
        UiHelper.setChipLook(this, chipMethodCash, false);
        UiHelper.setChipLook(this, chipMethodQris, false);
        UiHelper.setChipLook(this, chipMethodTransfer, false);

        switch (selectedMethod) {
            case "Cash":
                UiHelper.setChipLook(this, chipMethodCash, true);
                break;
            case "QRIS":
                UiHelper.setChipLook(this, chipMethodQris, true);
                break;
            case "Transfer":
                UiHelper.setChipLook(this, chipMethodTransfer, true);
                break;
            default:
                UiHelper.setChipLook(this, chipMethodAll, true);
                break;
        }
    }

    // ===============================================================
    // MENAMPILKAN KARTU NOTA
    // ===============================================================
    // Di dalam array, SATU transaksi bisa memakai BEBERAPA baris (satu per produk) yang punya nomor
    // transaksi sama. Karena itu kita menelusuri baris-barisnya lalu mengelompokkannya.
    private void showHistory() {
        layoutHistory.removeAllViews();

        // APA FUNGSI : membaca filter dari pengguna.
        // CARA KERJA : teks pencarian diubah ke huruf kecil supaya besar/kecil huruf tidak berpengaruh.
        String keyword = etSearch.getText().toString().trim().toLowerCase();   // METHOD STRING

        int line = 0;               // posisi di array transaksi
        int shownCount = 0;         // berapa transaksi yang lolos filter
        int shownTotal = 0;         // jumlah total mereka

        // === KONSTRUKSI: PERULANGAN WHILE (luar) ===
        // APA FUNGSI : satu putaran = satu transaksi utuh.
        // CARA KERJA : kita tidak tahu berapa baris yang dimiliki sebuah transaksi, jadi "for" dengan
        //              langkah tetap tidak cocok. Perulangan dalam menggeser "line" melewati semua baris
        //              transaksi ini.
        while (line < DataStore.transactionCount) {
            int trxNo = DataStore.trxNumbers[line];
            String notaId = DataStore.trxNotaIds[line];
            String method = DataStore.trxMethods[line];
            String dateTime = DataStore.trxDateTimes[line];
            int trxTotal = 0;

            // === KONSTRUKSI: PERULANGAN WHILE (dalam) ===
            // Kumpulkan setiap baris yang punya nomor transaksi SAMA.
            while (line < DataStore.transactionCount && DataStore.trxNumbers[line] == trxNo) {
                trxTotal = trxTotal + DataStore.trxRevenues[line];
                line++;   // lanjut ke baris berikutnya (penting, kalau tidak perulangan tidak pernah berhenti!)
            }

            // APA FUNGSI : lewati transaksi yang tidak lolos filter.
            // CARA KERJA : metode harus cocok (atau "Semua"), dan nomor nota harus memuat kata kunci.
            // === KONSTRUKSI: IF-ELSE ===
            boolean methodOk = selectedMethod.equals("Semua") || selectedMethod.equals(method);
            boolean keywordOk = notaId.toLowerCase().contains(keyword);   // METHOD STRING: contains
            if (!methodOk || !keywordOk) {
                continue;
            }

            shownCount++;
            shownTotal = shownTotal + trxTotal;

            // APA FUNGSI : membuat kartu nota untuk transaksi ini.
            // CARA KERJA : inflate item_receipt.xml, isi view-nya, beri tombol Struk tag berisi nomor
            //              transaksi, lalu tambahkan kartu di posisi 0 (PALING ATAS) supaya yang terbaru di atas.
            View card = getLayoutInflater().inflate(R.layout.item_receipt, layoutHistory, false);
            TextView tvNota = card.findViewById(R.id.tvItemNota);
            TextView tvTime = card.findViewById(R.id.tvItemTime);
            TextView tvMethod = card.findViewById(R.id.tvItemMethod);
            TextView tvTotal = card.findViewById(R.id.tvItemTotal);
            TextView btnStruk = card.findViewById(R.id.btnItemStruk);

            tvNota.setText("#" + notaId);
            tvTime.setText(dateTime);
            tvMethod.setText(ProductHelper.getPaymentLabel(method));
            tvTotal.setText(ProductHelper.formatRupiah(trxTotal));

            btnStruk.setTag(String.valueOf(trxNo));
            btnStruk.setOnClickListener(this);

            layoutHistory.addView(card, 0);
        }

        // APA FUNGSI : baris ringkasan "X transaksi · RpTotal" dan pesan kosong.
        // CARA KERJA : String.format mengisi %d dengan bilangan bulat dan %s dengan teks.
        tvHistorySummary.setText(String.format("%d transaksi \u00B7 %s", shownCount, ProductHelper.formatRupiah(shownTotal)));

        if (shownCount == 0) {
            if (DataStore.transactionCount == 0) {
                tvHistoryEmpty.setText("Belum ada transaksi. Selesaikan pembayaran di tab Kasir.");
            } else {
                tvHistoryEmpty.setText("Tidak ada nota yang cocok dengan filter.");
            }
            tvHistoryEmpty.setVisibility(View.VISIBLE);
        } else {
            tvHistoryEmpty.setVisibility(View.GONE);
        }
    }

    // APA FUNGSI : tombol "Struk" pada kartu nota.
    // CARA KERJA : tag tombol berisi nomor transaksi sebagai teks; kita ubah jadi angka dengan
    //              parseNumber lalu membuka popup struk untuknya (judul "Struk Pembelian", tombol "Tutup").
    @Override
    public void onClick(View v) {
        int trxNo = ProductHelper.parseNumber(v.getTag().toString());
        if (trxNo > 0) {
            UiHelper.showReceiptDialog(this, trxNo, false);
        }
    }

    // Dipanggil tombol "Tutup" di popup struk
    public void onReceiptDoneClick(View view) {
        UiHelper.closeDialog();
    }

    // Dipanggil 4 tab di bawah (android:onClick="onTabClick")
    public void onTabClick(View view) {
        UiHelper.openTab(this, view.getTag().toString());
    }
}
