package com.example.warungpintar;

import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.example.warungpintar.util.SyncManager;
import androidx.appcompat.app.AppCompatActivity;

import com.example.warungpintar.data.DataStore;
import com.example.warungpintar.util.UiHelper;
import com.example.warungpintar.util.ProductHelper;
// === KONSTRUKSI: PACKAGE ===
// APA FUNGSI : import dari package ".data" dan ".util" (lihat baris di atas).
// CARA KERJA : DataStore = array transaksi, ProductHelper = format teks, UiHelper = popup struk + animasi.

/**
 * TAB "RIWAYAT": daftar penjualan yang sudah selesai milik akun yang sedang masuk.
 * File layout: res/layout/activity_history.xml
 *
 * "implements View.OnClickListener" = layar ini bereaksi saat tombol "Struk" diketuk.
 */
public class HistoryActivity extends AppCompatActivity implements View.OnClickListener {

    // APA FUNGSI : jumlah kartu nota terbaru yang digambar sekaligus.
    // CARA KERJA : ini BUKAN batas data (semua nota tetap tersimpan dan ikut dihitung di ringkasan). Menggambar
    //              ribuan kartu sekaligus membuat layar berat, jadi yang digambar 100 nota terbaru; nota lama
    //              bisa dicari lewat kolom "Cari nomor nota".
    private static final int MAX_CARDS_SHOWN = 100;

    private String selectedMethod = "Semua";   // "Semua", "Cash", "QRIS" atau "Transfer"

    private EditText etSearch;
    private TextView tvHistorySummary, tvHistoryMore;
    private TextView chipMethodAll, chipMethodCash, chipMethodQris, chipMethodTransfer;
    private LinearLayout layoutContent, layoutHistory;
    private View emptyHistory;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // APA FUNGSI : menampilkan layout, menyiapkan tab bar, dan menghubungkan view.
        // CARA KERJA : tiga langkah yang sama seperti di setiap layar.
        setContentView(R.layout.activity_history);
        UiHelper.setupScreen(this, "Riwayat");

        etSearch = findViewById(R.id.etSearch);
        tvHistorySummary = findViewById(R.id.tvHistorySummary);
        tvHistoryMore = findViewById(R.id.tvHistoryMore);
        emptyHistory = findViewById(R.id.emptyHistory);
        chipMethodAll = findViewById(R.id.chipMethodAll);
        chipMethodCash = findViewById(R.id.chipMethodCash);
        chipMethodQris = findViewById(R.id.chipMethodQris);
        chipMethodTransfer = findViewById(R.id.chipMethodTransfer);
        layoutContent = findViewById(R.id.layoutContent);
        layoutHistory = findViewById(R.id.layoutHistory);

        updateMethodChips();
        showHistory();

        // Judul, pencarian, chip, dan ringkasan (4 anak pertama) masuk satu per satu
        UiHelper.animateChildrenEntrance(layoutContent, 4);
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
    // Penelusuran dilakukan dari baris TERAKHIR ke pertama, sehingga nota terbaru langsung berada di atas.
    private void showHistory() {
        layoutHistory.removeAllViews();

        // APA FUNGSI : membaca filter dari pengguna.
        // CARA KERJA : teks pencarian diubah ke huruf kecil supaya besar/kecil huruf tidak berpengaruh.
        String keyword = etSearch.getText().toString().trim().toLowerCase();   // METHOD STRING

        int line = DataStore.transactionCount - 1;   // mulai dari baris paling baru
        int matchedCount = 0;       // berapa transaksi yang lolos filter (semua, bukan hanya yang digambar)
        long matchedTotal = 0;      // jumlah total mereka (long)
        int cardsBuilt = 0;         // berapa kartu yang sudah digambar

        // === KONSTRUKSI: PERULANGAN WHILE (luar) ===
        // APA FUNGSI : satu putaran = satu transaksi utuh.
        // CARA KERJA : kita tidak tahu berapa baris yang dimiliki sebuah transaksi, jadi "for" dengan
        //              langkah tetap tidak cocok. Perulangan dalam menggeser "line" mundur melewati semua baris
        //              transaksi ini.
        while (line >= 0) {
            int trxNo = DataStore.trxNumbers[line];
            String notaId = DataStore.trxNotaIds[line];
            String method = DataStore.trxMethods[line];
            String dateTime = DataStore.trxDateTimes[line];
            long trxTotal = 0;

            // === KONSTRUKSI: PERULANGAN WHILE (dalam) ===
            // Kumpulkan setiap baris yang punya nomor transaksi SAMA.
            while (line >= 0 && DataStore.trxNumbers[line] == trxNo) {
                trxTotal = trxTotal + DataStore.trxRevenues[line];
                line--;   // lanjut ke baris sebelumnya (penting, kalau tidak perulangan tidak pernah berhenti!)
            }

            // APA FUNGSI : lewati transaksi yang tidak lolos filter.
            // CARA KERJA : metode harus cocok (atau "Semua"), dan nomor nota harus memuat kata kunci.
            // === KONSTRUKSI: IF-ELSE ===
            boolean methodOk = selectedMethod.equals("Semua") || selectedMethod.equals(method);
            boolean keywordOk = notaId.toLowerCase().contains(keyword);   // METHOD STRING: contains
            if (!methodOk || !keywordOk) {
                continue;
            }

            matchedCount++;
            matchedTotal = matchedTotal + trxTotal;

            // Kartu hanya digambar untuk MAX_CARDS_SHOWN nota terbaru
            if (cardsBuilt >= MAX_CARDS_SHOWN) {
                continue;
            }

            // APA FUNGSI : membuat kartu nota untuk transaksi ini.
            // CARA KERJA : inflate item_receipt.xml, isi view-nya, beri tombol Struk tag berisi nomor
            //              transaksi, tambahkan kartu di BAWAH kartu sebelumnya (karena kita menelusuri dari yang
            //              terbaru), lalu beri animasi masuk bertahap dan animasi sentuhan.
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
            UiHelper.attachTapAnimation(btnStruk);

            layoutHistory.addView(card);
            UiHelper.animateCardEntrance(card, cardsBuilt);
            cardsBuilt++;
        }

        // APA FUNGSI : baris ringkasan "X transaksi · RpTotal", catatan "menampilkan N terbaru", dan tampilan kosong.
        // CARA KERJA : String.format mengisi %d dengan bilangan bulat dan %s dengan teks.
        tvHistorySummary.setText(String.format("%d transaksi \u00B7 %s", matchedCount, ProductHelper.formatRupiah(matchedTotal)));

        if (matchedCount > cardsBuilt) {
            tvHistoryMore.setText("Menampilkan " + cardsBuilt + " nota terbaru dari " + matchedCount
                    + ". Cari nomor nota untuk menemukan nota yang lebih lama.");
            tvHistoryMore.setVisibility(View.VISIBLE);
        } else {
            tvHistoryMore.setVisibility(View.GONE);
        }

        if (matchedCount == 0) {
            if (DataStore.transactionCount == 0) {
                UiHelper.showEmptyState(emptyHistory, R.drawable.ic_empty_receipt,
                        "Belum ada transaksi",
                        "Selesaikan pembayaran di tab Kasir dan notanya akan muncul di sini.");
            } else {
                UiHelper.showEmptyState(emptyHistory, R.drawable.ic_empty_search,
                        "Nota tidak ditemukan",
                        "Tidak ada nota yang cocok dengan pencarian atau filter pembayaran ini.");
            }
        } else {
            UiHelper.hideEmptyState(emptyHistory);
        }
    }

    // APA FUNGSI : tombol "Struk" pada kartu nota.
    // CARA KERJA : tag tombol berisi nomor transaksi sebagai teks; kita ubah jadi angka dengan
    //              parseNumber lalu membuka popup struk untuknya (judul "Struk Pembelian", tombol "Tutup").
    @Override
    public void onClick(View v) {
        long trxNo = ProductHelper.parseNumber(v.getTag().toString());
        if (trxNo > 0) {
            UiHelper.showReceiptDialog(this, (int) trxNo, false);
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

    // APA FUNGSI : sinkron otomatis tiap 4 detik selama layar tampil; riwayat dari perangkat lain muncul sendiri.
    @Override
    protected void onResume() {
        super.onResume();
        SyncManager.setListeners(() -> showHistory(), null);
        SyncManager.startPolling();
    }

    @Override
    protected void onPause() {
        super.onPause();
        SyncManager.stopPolling();
        SyncManager.clearListeners();
    }
}
