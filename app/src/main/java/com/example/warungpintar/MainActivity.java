package com.example.warungpintar;

import android.app.Dialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.example.warungpintar.util.SyncManager;
import androidx.appcompat.app.AppCompatActivity;

import com.example.warungpintar.data.DataStore;
import com.example.warungpintar.util.UiHelper;
import com.example.warungpintar.util.ProductHelper;
// === KONSTRUKSI: PACKAGE ===
// APA FUNGSI : import di atas membawa class dari package LAIN.
// CARA KERJA : DataStore = array + penyimpanan permanen, ProductHelper = alat cari/urut/format,
//              UiHelper = tab, popup, pemuat foto, dan gaya tampilan.

/**
 * TAB "STOK": daftar produk, tambah / edit / hapus produk, Barang Masuk / Keluar, dan Log pergerakan.
 * File layout: res/layout/activity_main.xml (+ dialog_product.xml, dialog_stock_move.xml, dialog_confirm_delete.xml)
 *
 * "implements View.OnClickListener" = layar ini bereaksi saat baris produk, tombol "Edit", atau
 * pilihan produk di popup Masuk/Keluar diketuk. View-view itu dibuat oleh kode, bukan oleh XML.
 *
 * Harga, modal, dan stok bertipe long dan TIDAK punya batas atas buatan (hanya pengaman agar perkalian tidak meluap).
 */
public class MainActivity extends AppCompatActivity implements View.OnClickListener {

    private static final int REQUEST_PICK_IMAGE = 1001;   // tanda pengenal jawaban galeri untuk FOTO PRODUK

    // APA FUNGSI : jumlah catatan log terbaru yang digambar sekaligus.
    // CARA KERJA : BUKAN batas data (semua log tetap tersimpan). Menggambar ribuan kartu sekaligus membuat layar berat.
    private static final int MAX_LOGS_SHOWN = 100;

    // ---- Status layar ----
    private boolean showLog = false;        // false = Daftar stok, true = Log pergerakan
    private String sortMode = "Normal";     // "Normal" (terbaru dulu), "Harga", "Stok"
    private String logFilter = "Semua";     // "Semua", "Masuk", "Keluar"

    // ---- View milik layar ----
    private TextView segStockList, segStockLog;
    private TextView tvKpiTotal, tvKpiCritical, tvKpiLow, tvKpiValue, tvLogMore;
    private TextView chipSortAll, chipSortPrice, chipSortStock, chipLogAll, chipLogMasuk, chipLogKeluar;
    private EditText etSearch;
    private LinearLayout layoutContent, layoutStockPanel, layoutLogPanel, layoutProductList, layoutLogList;
    private View emptyList, emptyLog;   // tampilan kosong daftar stok dan log (include view_empty_state)

    // ---- Status + view milik popup TAMBAH / EDIT PRODUK ----
    private Dialog productDialog = null;
    private int editingIndex = -1;          // -1 = menambah produk baru, selain itu = produk yang sedang diedit
    private String dialogCategory = "Makanan";
    private String dialogEmoji = "";        // emoji yang dipilih (preset atau ketikan sendiri)
    private String dialogImageUri = "";     // foto galeri yang dipilih ("" = tidak ada)
    private View boxPreview, btnDeleteProduct, layoutCustomEmoji;
    private ImageView ivPreviewImage;
    private TextView tvPreviewEmoji, btnRemovePhoto, cellEmojiPlus;
    private TextView chipDlgMakanan, chipDlgMinuman, chipDlgDapur, chipDlgLainnya;
    private LinearLayout layoutEmojiRow1, layoutEmojiRow2;
    private EditText etCustomEmoji, etDialogName, etDialogCost, etDialogSell, etDialogStock;

    // ---- Status + view milik popup BARANG MASUK / KELUAR ----
    private String moveType = "Masuk";
    private String moveSelectedName = "";
    private TextView chipMoveMasuk, chipMoveKeluar, tvMoveSelected;
    private EditText etMoveSearch, etMoveQty, etMoveNote;
    private LinearLayout layoutPickList;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // APA FUNGSI : menampilkan layout, menyiapkan tab bar, dan menghubungkan semua view.
        // CARA KERJA : setContentView -> UiHelper.setupScreen memuat data akun + mewarnai tab "Stok" ->
        //              findViewById menghubungkan tiap variabel Java dengan view XML ber-id sama.
        setContentView(R.layout.activity_main);
        UiHelper.setupScreen(this, "Stok");

        segStockList = findViewById(R.id.segStockList);
        segStockLog = findViewById(R.id.segStockLog);
        tvKpiTotal = findViewById(R.id.tvKpiTotal);
        tvKpiCritical = findViewById(R.id.tvKpiCritical);
        tvKpiLow = findViewById(R.id.tvKpiLow);
        tvKpiValue = findViewById(R.id.tvKpiValue);
        emptyList = findViewById(R.id.emptyList);
        emptyLog = findViewById(R.id.emptyLog);
        tvLogMore = findViewById(R.id.tvLogMore);
        layoutContent = findViewById(R.id.layoutContent);
        chipSortAll = findViewById(R.id.chipSortAll);
        chipSortPrice = findViewById(R.id.chipSortPrice);
        chipSortStock = findViewById(R.id.chipSortStock);
        chipLogAll = findViewById(R.id.chipLogAll);
        chipLogMasuk = findViewById(R.id.chipLogMasuk);
        chipLogKeluar = findViewById(R.id.chipLogKeluar);
        etSearch = findViewById(R.id.etSearch);
        layoutStockPanel = findViewById(R.id.layoutStockPanel);
        layoutLogPanel = findViewById(R.id.layoutLogPanel);
        layoutProductList = findViewById(R.id.layoutProductList);
        layoutLogList = findViewById(R.id.layoutLogList);

        // APA FUNGSI : mengisi layar dengan isi pertamanya.
        refreshKpis();
        updateStockView();
        updateSortChips();
        updateLogChips();
        showProducts();
        showLogs();

        // Judul, dan dua baris kartu KPI (3 anak pertama) masuk satu per satu
        UiHelper.animateChildrenEntrance(layoutContent, 3);
    }

    // ===============================================================
    // 4 KARTU KPI
    // ===============================================================
    // APA FUNGSI : menulis empat angka pada kartu KPI.
    // CARA KERJA : helper menelusuri array produk lalu menghitung / menjumlahkan.
    private void refreshKpis() {
        tvKpiTotal.setText(String.valueOf(DataStore.productCount));
        tvKpiCritical.setText(String.valueOf(ProductHelper.countCriticalProducts()));
        tvKpiLow.setText(String.valueOf(ProductHelper.countLowProducts()));
        tvKpiValue.setText(ProductHelper.formatRupiah(ProductHelper.calculateStockValue()));
    }

    // ===============================================================
    // TOMBOL: DAFTAR STOK <-> LOG PERGERAKAN
    // ===============================================================
    // APA FUNGSI : dua tombol di kanan atas. CARA KERJA : tag-nya "List" atau "Log".
    public void onStockViewClick(View view) {
        showLog = view.getTag().toString().equals("Log");
        updateStockView();
    }

    private void updateStockView() {
        UiHelper.setSegmentLook(this, segStockList, !showLog);
        UiHelper.setSegmentLook(this, segStockLog, showLog);

        if (showLog) {
            layoutStockPanel.setVisibility(View.GONE);
            layoutLogPanel.setVisibility(View.VISIBLE);
        } else {
            layoutStockPanel.setVisibility(View.VISIBLE);
            layoutLogPanel.setVisibility(View.GONE);
        }
    }

    // ===============================================================
    // PENCARIAN + URUTAN (Daftar stok)
    // ===============================================================

    // Dipanggil tombol "Cari"
    public void onSearchClick(View view) {
        showProducts();
    }

    // APA FUNGSI : chip urutan. CARA KERJA : tag-nya "Normal", "Harga" atau "Stok".
    public void onSortClick(View view) {
        sortMode = view.getTag().toString();
        updateSortChips();
        showProducts();
    }

    private void updateSortChips() {
        UiHelper.setChipLook(this, chipSortAll, sortMode.equals("Normal"));
        UiHelper.setChipLook(this, chipSortPrice, sortMode.equals("Harga"));
        UiHelper.setChipLook(this, chipSortStock, sortMode.equals("Stok"));
    }

    // ===============================================================
    // DAFTAR PRODUK (Daftar stok)
    // ===============================================================
    private void showProducts() {
        layoutProductList.removeAllViews();

        // APA FUNGSI : tampilan kosong yang ramah saat akun baru belum punya produk.
        if (DataStore.productCount == 0) {
            UiHelper.showEmptyState(emptyList, R.drawable.ic_empty_box,
                    "Belum ada barang",
                    "Ketuk tombol + Produk di atas untuk menambahkan barang pertama toko Anda.");
            return;
        }

        // APA FUNGSI : mencari produk yang cocok lalu menyusunnya sesuai urutan terpilih.
        // CARA KERJA : 1) linear search berdasarkan nama, 2) jika tidak ada yang cocok, coba cocokkan
        //              nomor SKU, 3) switch memilih pengurutan buatan sendiri yang akan dijalankan.
        int[] found = new int[DataStore.productCount];   // ukuran = jumlah produk saat ini (tanpa batas tetap)
        int count = ProductHelper.searchProducts(etSearch.getText().toString(), "Semua", found);

        String keyword = etSearch.getText().toString().trim();
        if (count == 0 && !keyword.isEmpty()) {
            for (int i = 0; i < DataStore.productCount; i++) {
                if (String.valueOf(DataStore.productSkus[i]).contains(keyword)) {
                    found[count] = i;
                    count++;
                }
            }
        }

        if (count == 0) {
            UiHelper.showEmptyState(emptyList, R.drawable.ic_empty_search,
                    "Barang tidak ditemukan",
                    "Coba nama produk atau nomor SKU yang lain.");
            return;
        }
        UiHelper.hideEmptyState(emptyList);

        // === KONSTRUKSI: SWITCH-CASE (mode urutan) ===
        switch (sortMode) {
            case "Harga":
                ProductHelper.sortFoundByPrice(found, count);   // Bubble Sort
                break;
            case "Stok":
                ProductHelper.sortFoundByStock(found, count);   // Selection Sort
                break;
            default:
                break;   // "Normal": urutan array dipertahankan (ditampilkan terbaru dulu di bawah)
        }

        // === KONSTRUKSI: PERULANGAN FOR === satu baris untuk setiap produk
        for (int i = 0; i < count; i++) {
            int p;
            if (sortMode.equals("Normal")) {
                p = found[count - 1 - i];   // produk terbaru dulu
            } else {
                p = found[i];
            }

            View row = getLayoutInflater().inflate(R.layout.item_stock_row, layoutProductList, false);
            View box = row.findViewById(R.id.boxStockIcon);
            TextView tvEmoji = row.findViewById(R.id.tvStockEmoji);
            ImageView ivImage = row.findViewById(R.id.ivStockImage);
            TextView tvName = row.findViewById(R.id.tvStockName);
            TextView tvSku = row.findViewById(R.id.tvStockSku);
            TextView tvPrices = row.findViewById(R.id.tvStockPrices);
            TextView tvQty = row.findViewById(R.id.tvStockQty);
            TextView tvStatus = row.findViewById(R.id.tvStockStatus);
            TextView btnEdit = row.findViewById(R.id.btnStockEdit);

            UiHelper.bindProductIcon(this, box, tvEmoji, ivImage, p, 160);
            tvName.setText(DataStore.productNames[p]);
            tvSku.setText(DataStore.productSkus[p] + " \u00B7 " + DataStore.productCategories[p]);
            tvPrices.setText("Harga " + ProductHelper.formatRupiah(DataStore.sellPrices[p])
                    + " \u00B7 Modal " + ProductHelper.formatRupiah(DataStore.costPrices[p]));
            tvQty.setText(String.valueOf(DataStore.stocks[p]));
            UiHelper.styleStatusBadge(this, tvStatus, DataStore.stocks[p]);   // Aman / Menipis / Habis

            // Baris DAN tombol "Edit" sama-sama membawa nama produk di tag dan membuka popup edit
            row.setTag(DataStore.productNames[p]);
            row.setOnClickListener(this);
            btnEdit.setTag(DataStore.productNames[p]);
            btnEdit.setOnClickListener(this);
            UiHelper.attachTapAnimation(row);
            UiHelper.attachTapAnimation(btnEdit);
            layoutProductList.addView(row);
            UiHelper.animateCardEntrance(row, i);   // masuk bertahap
        }
    }

    // ===============================================================
    // KETUKAN PADA BARIS (baris produk, tombol Edit, pilihan produk di popup Masuk/Keluar)
    // ===============================================================
    @Override
    public void onClick(View v) {
        String name = v.getTag().toString();
        int id = v.getId();

        // === KONSTRUKSI: IF-ELSE === jenis baris apa yang diketuk?
        if (id == R.id.stockRow || id == R.id.btnStockEdit) {
            // Baris produk atau tombol "Edit" -> buka popup EDIT yang sudah terisi
            openProductDialog(ProductHelper.findProductIndex(name));
        } else if (id == R.id.pickRow) {
            // Produk di dalam popup Masuk / Keluar -> pilih produk itu
            moveSelectedName = name;
            updateMoveSelected();
        }
    }

    // ===============================================================
    // POPUP TAMBAH / EDIT PRODUK
    // ===============================================================

    // Dipanggil tombol "+ Produk" (android:onClick="onAddProductClick")
    public void onAddProductClick(View view) {
        openProductDialog(-1);   // -1 = produk BARU
    }

    // APA FUNGSI : membuka popup. index = -1 -> form kosong (tambah), selain itu -> form terisi (edit).
    // CARA KERJA : 1) tampilkan dialog_product.xml, 2) hubungkan view-nya, 3) mulai variabel status,
    //              4) isi kolom jika sedang edit dan tampilkan tombol "Hapus Produk",
    //              5) gambar chip, sel emoji, dan pratinjau ikon.
    private void openProductDialog(int index) {
        productDialog = UiHelper.showDialog(this, R.layout.dialog_product, false);
        editingIndex = index;

        TextView tvTitle = productDialog.findViewById(R.id.tvProductDialogTitle);
        boxPreview = productDialog.findViewById(R.id.boxPreview);
        ivPreviewImage = productDialog.findViewById(R.id.ivPreviewImage);
        tvPreviewEmoji = productDialog.findViewById(R.id.tvPreviewEmoji);
        btnRemovePhoto = productDialog.findViewById(R.id.btnRemovePhoto);
        btnDeleteProduct = productDialog.findViewById(R.id.btnDeleteProduct);
        layoutCustomEmoji = productDialog.findViewById(R.id.layoutCustomEmoji);
        layoutEmojiRow1 = productDialog.findViewById(R.id.layoutEmojiRow1);
        layoutEmojiRow2 = productDialog.findViewById(R.id.layoutEmojiRow2);
        cellEmojiPlus = productDialog.findViewById(R.id.cellEmojiPlus);
        etCustomEmoji = productDialog.findViewById(R.id.etCustomEmoji);
        etDialogName = productDialog.findViewById(R.id.etDialogName);
        etDialogCost = productDialog.findViewById(R.id.etDialogCost);
        etDialogSell = productDialog.findViewById(R.id.etDialogSell);
        etDialogStock = productDialog.findViewById(R.id.etDialogStock);
        chipDlgMakanan = productDialog.findViewById(R.id.chipDlgMakanan);
        chipDlgMinuman = productDialog.findViewById(R.id.chipDlgMinuman);
        chipDlgDapur = productDialog.findViewById(R.id.chipDlgDapur);
        chipDlgLainnya = productDialog.findViewById(R.id.chipDlgLainnya);

        // === KONSTRUKSI: IF-ELSE === tambah (form kosong) versus edit (form terisi)
        if (index == -1) {
            tvTitle.setText("Tambah Produk");
            dialogCategory = "Makanan";
            dialogEmoji = "";
            dialogImageUri = "";
            btnDeleteProduct.setVisibility(View.GONE);      // belum ada yang bisa dihapus
        } else {
            tvTitle.setText("Edit Produk");
            dialogCategory = DataStore.productCategories[index];
            dialogEmoji = DataStore.productEmojis[index];
            dialogImageUri = DataStore.productImageUris[index];
            if (dialogImageUri == null) {
                dialogImageUri = "";
            }
            etDialogName.setText(DataStore.productNames[index]);
            etDialogCost.setText(String.valueOf(DataStore.costPrices[index]));
            etDialogSell.setText(String.valueOf(DataStore.sellPrices[index]));
            etDialogStock.setText(String.valueOf(DataStore.stocks[index]));
            btnDeleteProduct.setVisibility(View.VISIBLE);   // produk lama boleh dihapus
        }

        updateDialogCategoryChips();
        updateDialogPreview();
        updateEmojiCells();
    }

    // Keempat chip kategori di popup (android:tag = kategorinya)
    public void onDlgCategorySelect(View view) {
        dialogCategory = view.getTag().toString();
        updateDialogCategoryChips();
        updateDialogPreview();
    }

    private void updateDialogCategoryChips() {
        UiHelper.setChipLook(this, chipDlgMakanan, dialogCategory.equals("Makanan"));
        UiHelper.setChipLook(this, chipDlgMinuman, dialogCategory.equals("Minuman"));
        UiHelper.setChipLook(this, chipDlgDapur, dialogCategory.equals("Dapur"));
        UiHelper.setChipLook(this, chipDlgLainnya, dialogCategory.equals("Lainnya"));
    }

    // APA FUNGSI : menggambar pratinjau ikon kecil (foto atau emoji) di bagian atas popup.
    // CARA KERJA : 1) warnai kotak sesuai kategori, 2) jika ada foto terpilih coba tampilkan,
    //              3) jika tidak, tampilkan emoji (atau emoji bawaan kategori),
    //              4) tombol "Hapus Foto" hanya terlihat saat ada foto terpilih.
    private void updateDialogPreview() {
        UiHelper.styleIconBox(boxPreview, dialogCategory);

        boolean photoShown = false;
        if (!dialogImageUri.isEmpty()) {
            photoShown = UiHelper.loadImageInto(this, ivPreviewImage, dialogImageUri, 200);
        }

        if (photoShown) {
            ivPreviewImage.setVisibility(View.VISIBLE);
            tvPreviewEmoji.setVisibility(View.GONE);
        } else {
            ivPreviewImage.setVisibility(View.GONE);
            tvPreviewEmoji.setVisibility(View.VISIBLE);
            String emoji = dialogEmoji;
            if (emoji == null || emoji.isEmpty()) {
                emoji = ProductHelper.getCategoryEmoji(dialogCategory);
            }
            tvPreviewEmoji.setText(emoji);
        }

        if (dialogImageUri.isEmpty()) {
            btnRemovePhoto.setVisibility(View.GONE);
        } else {
            btnRemovePhoto.setVisibility(View.VISIBLE);
        }
    }

    // ===============================================================
    // PEMILIH EMOJI (grid 2 x 4: 7 emoji bawaan + tombol "+")
    // ===============================================================

    // APA FUNGSI : salah satu dari 7 emoji bawaan diketuk.
    // CARA KERJA : emojinya ada di android:tag sel. Kita simpan, lupakan foto yang mungkin sudah dipilih
    //              (emoji menggantikan foto), sembunyikan kotak emoji sendiri, lalu gambar ulang.
    public void onEmojiPick(View view) {
        dialogEmoji = view.getTag().toString();
        dialogImageUri = "";
        etCustomEmoji.setText("");
        layoutCustomEmoji.setVisibility(View.GONE);
        updateDialogPreview();
        updateEmojiCells();
    }

    // APA FUNGSI : tombol "+" memunculkan kotak kecil untuk mengetik emoji APA SAJA dari keyboard HP.
    // CARA KERJA : tampilkan kotaknya, minta fokus, lalu buka keyboard (InputMethodManager).
    //              Di keyboard, tekan tombol emoji untuk memilih emoji.
    public void onEmojiPlusClick(View view) {
        layoutCustomEmoji.setVisibility(View.VISIBLE);
        etCustomEmoji.requestFocus();

        InputMethodManager keyboard = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        keyboard.showSoftInput(etCustomEmoji, InputMethodManager.SHOW_IMPLICIT);
    }

    // APA FUNGSI : tombol "Pakai" di samping kotak emoji sendiri.
    // CARA KERJA : 1) ambil teks, 2) ProductHelper.isEmojiOnly menolak huruf / angka / kata,
    //              3) jika valid -> jadikan emoji produk, hapus foto, tutup keyboard, gambar ulang.
    public void onUseEmojiClick(View view) {
        String typed = etCustomEmoji.getText().toString().trim();

        // === KONSTRUKSI: IF-ELSE ===
        if (!ProductHelper.isEmojiOnly(typed)) {
            UiHelper.showMessage(this, "Hanya emoji yang boleh diisi. Huruf dan angka ditolak.");
            return;
        }

        dialogEmoji = typed;
        dialogImageUri = "";
        layoutCustomEmoji.setVisibility(View.GONE);

        InputMethodManager keyboard = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        keyboard.hideSoftInputFromWindow(etCustomEmoji.getWindowToken(), 0);

        updateDialogPreview();
        updateEmojiCells();
    }

    // === KONSTRUKSI: PERULANGAN FOR ===
    // APA FUNGSI : memberi warna hijau pada sel emoji yang sedang dipilih.
    // CARA KERJA : telusuri semua sel di dua baris. Sel yang tag-nya sama dengan dialogEmoji menjadi
    //              hijau. Jika emoji terpilih BUKAN salah satu dari 7 bawaan (emoji sendiri),
    //              tombol "+" yang dihijaukan. Jika yang dipilih foto, tidak ada sel yang hijau.
    private void updateEmojiCells() {
        boolean presetMatched = false;
        boolean usingEmoji = !dialogEmoji.isEmpty() && dialogImageUri.isEmpty();

        for (int row = 0; row < 2; row++) {
            LinearLayout rowLayout;
            if (row == 0) {
                rowLayout = layoutEmojiRow1;
            } else {
                rowLayout = layoutEmojiRow2;
            }

            for (int i = 0; i < rowLayout.getChildCount(); i++) {
                TextView cell = (TextView) rowLayout.getChildAt(i);
                String tag = cell.getTag().toString();

                if (!tag.equals("+") && usingEmoji && tag.equals(dialogEmoji)) {
                    cell.setBackgroundResource(R.drawable.bg_chip_selected);
                    presetMatched = true;
                } else if (!tag.equals("+")) {
                    cell.setBackgroundResource(R.drawable.bg_chip_normal);
                }
            }
        }

        if (usingEmoji && !presetMatched) {
            cellEmojiPlus.setBackgroundResource(R.drawable.bg_chip_selected);
            cellEmojiPlus.setTextColor(getColor(R.color.white));
        } else {
            cellEmojiPlus.setBackgroundResource(R.drawable.bg_chip_normal);
            cellEmojiPlus.setTextColor(getColor(R.color.emerald));
        }
    }

    // ===============================================================
    // FOTO DARI GALERI
    // ===============================================================

    // APA FUNGSI : "Pilih Foto dari Galeri" membuka galeri HP.
    // CARA KERJA : UiHelper.openImagePicker memakai Intent.ACTION_OPEN_DOCUMENT dan startActivityForResult;
    //              jawabannya datang ke onActivityResult() di bawah.
    public void onPickImageClick(View view) {
        UiHelper.openImagePicker(this, REQUEST_PICK_IMAGE);
    }

    // APA FUNGSI : menerima foto yang dipilih pengguna.
    // CARA KERJA : 1) pastikan ini permintaan kita dan pengguna benar-benar memilih, 2) UiHelper.readPickedImage
    //              mengambil alamatnya dan meminta izin permanen (try-catch di dalamnya), 3) simpan
    //              alamat sebagai teks, 4) tampilkan pratinjau. Foto baru masuk ke
    //              DataStore.productImageUris saat pengguna menekan "Simpan".
    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        // productDialog == null berarti popup produk sudah tidak ada (mis. layar dibuat ulang): abaikan saja
        if (requestCode == REQUEST_PICK_IMAGE && resultCode == RESULT_OK && productDialog != null) {
            String uri = UiHelper.readPickedImage(this, data);
            if (!uri.isEmpty()) {
                dialogImageUri = uri;
                dialogEmoji = "";
                etCustomEmoji.setText("");
                layoutCustomEmoji.setVisibility(View.GONE);
                updateDialogPreview();
                updateEmojiCells();
            }
        }
    }

    // "Hapus Foto / Pakai Emot": lupakan foto, kembali ke emoji
    public void onRemovePhotoClick(View view) {
        dialogImageUri = "";
        updateDialogPreview();
        updateEmojiCells();
    }

    public void onProductCancelClick(View view) {
        UiHelper.closeDialog();
    }

    // APA FUNGSI : "Simpan" - memeriksa semua kolom lalu menambah atau memperbarui produk.
    // CARA KERJA : 1) baca + trim teks, 2) rangkaian if (tiap if menampilkan pesan lalu return),
    //              3) tentukan emoji / foto, 4) simpan dengan addProduct atau updateProduct
    //              (otomatis tersimpan permanen), 5) catat perubahan stok di Log pergerakan,
    //              6) tutup popup dan segarkan layar.
    public void onProductSaveClick(View view) {
        String name = etDialogName.getText().toString().trim();
        String costText = etDialogCost.getText().toString().trim();
        String sellText = etDialogSell.getText().toString().trim();
        String stockText = etDialogStock.getText().toString().trim();

        // === KONSTRUKSI: IF-ELSE === Pemeriksaan 1: tidak boleh ada yang kosong
        if (name.isEmpty() || costText.isEmpty() || sellText.isEmpty() || stockText.isEmpty()) {
            UiHelper.showMessage(this, "Semua kolom harus diisi.");
            return;
        }
        if (name.length() > 30) {
            UiHelper.showMessage(this, "Nama barang terlalu panjang (maksimal 30 huruf).");
            return;
        }

        // Pemeriksaan 2: teks -> angka long (parseNumber menghasilkan -1 jika teks bukan angka valid).
        // Tidak ada batas harga atau stok selain: angka valid, harga > 0, dan hasil perkalian tidak meluap.
        long cost = ProductHelper.parseNumber(costText);
        long sell = ProductHelper.parseNumber(sellText);
        long stock = ProductHelper.parseNumber(stockText);

        if (cost <= 0 || sell <= 0) {
            UiHelper.showMessage(this, "Harga harus berupa angka di atas 0.");
            return;
        }
        if (stock < 0) {
            UiHelper.showMessage(this, "Stok harus berupa angka.");
            return;
        }
        // Pengaman overflow: (harga x stok) harus masih bisa dihitung. Batasnya 10^17 (jauh di atas kebutuhan nyata).
        if (!ProductHelper.fitsTotal(cost, stock) || !ProductHelper.fitsTotal(sell, stock)) {
            UiHelper.showMessage(this, "Nilai harga x stok terlalu besar untuk dihitung. Kecilkan harga atau stok.");
            return;
        }
        if (sell < cost) {
            UiHelper.showMessage(this, "Harga jual lebih kecil dari harga modal. Kamu akan rugi!");
            return;
        }

        // Pemeriksaan 3: nama tidak boleh kembar (linear search). Mengedit produk yang sama boleh.
        name = ProductHelper.capitalizeWords(name);
        int existing = ProductHelper.findProductIndex(name);
        if (existing != -1 && existing != editingIndex) {
            UiHelper.showMessage(this, name + " sudah ada.");
            return;
        }

        // APA FUNGSI : menentukan ikon produk.
        // CARA KERJA : bila ada emoji yang diketik tetapi belum ditekan "Pakai", kita periksa dan pakai
        //              di sini juga (emoji menggantikan foto). Jika tidak ada pilihan sama sekali, pakai
        //              emoji bawaan kategori.
        String emojiToSave = dialogEmoji;
        String imageToSave = dialogImageUri;
        String typedEmoji = etCustomEmoji.getText().toString().trim();
        if (!typedEmoji.isEmpty()) {
            if (!ProductHelper.isEmojiOnly(typedEmoji)) {
                UiHelper.showMessage(this, "Hanya emoji yang boleh diisi. Huruf dan angka ditolak.");
                return;
            }
            emojiToSave = typedEmoji;
            imageToSave = "";
        }
        if (emojiToSave == null || emojiToSave.isEmpty()) {
            emojiToSave = ProductHelper.getCategoryEmoji(dialogCategory);
        }

        String time = ProductHelper.getCurrentDateTime();

        // === KONSTRUKSI: IF-ELSE === produk BARU versus produk yang DIEDIT
        if (editingIndex == -1) {
            DataStore.addProduct(name, dialogCategory, emojiToSave, imageToSave, cost, sell, stock);
            if (stock > 0) {
                DataStore.addMovement(time, name, "Masuk", stock, "Stok awal");
            }
            UiHelper.showMessage(this, name + " berhasil ditambahkan.");
        } else {
            String oldName = DataStore.productNames[editingIndex];
            long oldStock = DataStore.stocks[editingIndex];

            DataStore.updateProduct(editingIndex, name, dialogCategory, emojiToSave, imageToSave, cost, sell, stock);

            // Jika nama berubah, keranjang / riwayat / log harus memakai nama baru juga
            if (!oldName.equals(name)) {
                DataStore.renameProductReferences(oldName, name);
            }
            // Jika angka stok diedit, tulis selisihnya di log pergerakan
            if (stock > oldStock) {
                DataStore.addMovement(time, name, "Masuk", stock - oldStock, "Koreksi stok (edit)");
            } else if (stock < oldStock) {
                DataStore.addMovement(time, name, "Keluar", oldStock - stock, "Koreksi stok (edit)");
            }
            UiHelper.showMessage(this, name + " berhasil diperbarui.");
        }

        UiHelper.closeDialog();
        refreshKpis();
        showProducts();
        showLogs();
    }

    // ===============================================================
    // HAPUS PRODUK (dengan konfirmasi)
    // ===============================================================

    // APA FUNGSI : tombol merah "Hapus Produk" di popup edit.
    // CARA KERJA : tutup popup edit lalu tampilkan popup konfirmasi berisi nama produk.
    //              editingIndex tetap diingat untuk dipakai tombol "Hapus" / "Batal".
    public void onDeleteProductClick(View view) {
        if (editingIndex == -1) {
            return;
        }
        String name = DataStore.productNames[editingIndex];

        Dialog dialog = UiHelper.showDialog(this, R.layout.dialog_confirm_delete, false);
        TextView tvMessage = dialog.findViewById(R.id.tvDeleteMessage);
        tvMessage.setText("\"" + name + "\" akan dihapus dari daftar stok. Riwayat penjualan lama tetap tersimpan.");
    }

    // "Batal": kembali ke popup edit produk yang sama
    public void onDeleteCancelClick(View view) {
        UiHelper.closeDialog();
        openProductDialog(editingIndex);
    }

    // APA FUNGSI : "Hapus" - benar-benar menghapus produk.
    // CARA KERJA : 1) catat sisa stok sebagai "Keluar" di log, 2) DataStore.deleteProduct menggeser array
    //              dan menyimpan permanen, 3) lupakan pilihan produk di popup Masuk/Keluar bila itu
    //              produk yang sama, 4) segarkan layar.
    public void onDeleteConfirmClick(View view) {
        if (editingIndex == -1 || editingIndex >= DataStore.productCount) {
            UiHelper.closeDialog();
            return;
        }

        String name = DataStore.productNames[editingIndex];
        if (DataStore.stocks[editingIndex] > 0) {
            DataStore.addMovement(ProductHelper.getCurrentDateTime(), name, "Keluar",
                    DataStore.stocks[editingIndex], "Produk dihapus");
        }
        DataStore.deleteProduct(editingIndex);

        if (moveSelectedName.equalsIgnoreCase(name)) {
            moveSelectedName = "";
        }
        editingIndex = -1;

        UiHelper.closeDialog();
        UiHelper.showMessage(this, name + " dihapus.");
        refreshKpis();
        showProducts();
        showLogs();
    }

    // ===============================================================
    // POPUP BARANG MASUK / KELUAR
    // ===============================================================

    // Dipanggil tombol "Barang Masuk" / "Barang Keluar" (android:tag = Masuk / Keluar)
    public void onMoveOpenClick(View view) {
        if (DataStore.productCount == 0) {
            UiHelper.showMessage(this, "Belum ada barang. Tambahkan barang dulu.");
            return;
        }

        moveType = view.getTag().toString();
        moveSelectedName = "";

        Dialog dialog = UiHelper.showDialog(this, R.layout.dialog_stock_move, false);
        chipMoveMasuk = dialog.findViewById(R.id.chipMoveMasuk);
        chipMoveKeluar = dialog.findViewById(R.id.chipMoveKeluar);
        tvMoveSelected = dialog.findViewById(R.id.tvMoveSelected);
        etMoveSearch = dialog.findViewById(R.id.etMoveSearch);
        etMoveQty = dialog.findViewById(R.id.etMoveQty);
        etMoveNote = dialog.findViewById(R.id.etMoveNote);
        layoutPickList = dialog.findViewById(R.id.layoutPickList);

        updateMoveChips();
        showPickList("");
        updateMoveSelected();
    }

    // Dua chip "Masuk" / "Keluar" di dalam popup
    public void onMoveTypeSelect(View view) {
        moveType = view.getTag().toString();
        updateMoveChips();
    }

    private void updateMoveChips() {
        // === KONSTRUKSI: SWITCH-CASE (jenis pergerakan stok) ===
        switch (moveType) {
            case "Masuk":
                UiHelper.setChipLook(this, chipMoveMasuk, true);
                UiHelper.setChipLook(this, chipMoveKeluar, false);
                break;
            case "Keluar":
                UiHelper.setChipLook(this, chipMoveMasuk, false);
                UiHelper.setChipLook(this, chipMoveKeluar, true);
                break;
            default:
                break;
        }
    }

    // Dipanggil tombol "Cari" di popup
    public void onMoveSearchClick(View view) {
        showPickList(etMoveSearch.getText().toString());
    }

    // === KONSTRUKSI: PERULANGAN WHILE ===
    // APA FUNGSI : menampilkan paling banyak 5 produk yang bisa dipilih (supaya popup tetap ringkas).
    // CARA KERJA : linear search mengisi "found"; perulangan while menambah baris sampai semua yang cocok
    //              tampil atau sudah 5. Pengguna bisa mengetik nama lalu menekan "Cari" untuk produk lain.
    private void showPickList(String keyword) {
        layoutPickList.removeAllViews();

        int[] found = new int[DataStore.productCount];
        int count = ProductHelper.searchProducts(keyword, "Semua", found);

        int shown = 0;
        while (shown < count && shown < 5) {
            int p = found[shown];

            View row = getLayoutInflater().inflate(R.layout.item_pick_row, layoutPickList, false);
            TextView tvName = row.findViewById(R.id.tvPickName);
            TextView tvStock = row.findViewById(R.id.tvPickStock);
            tvName.setText(DataStore.productNames[p]);
            tvStock.setText("stok " + DataStore.stocks[p]);

            row.setTag(DataStore.productNames[p]);
            row.setOnClickListener(this);
            UiHelper.attachTapAnimation(row);
            layoutPickList.addView(row);

            shown++;
        }
        updateMoveSelected();
    }

    // APA FUNGSI : menampilkan produk yang dipilih dan memberi garis hijau pada barisnya.
    private void updateMoveSelected() {
        if (moveSelectedName.isEmpty()) {
            tvMoveSelected.setText("Ketuk salah satu barang di atas.");
        } else {
            tvMoveSelected.setText("Dipilih: " + moveSelectedName);
        }

        for (int i = 0; i < layoutPickList.getChildCount(); i++) {
            View row = layoutPickList.getChildAt(i);
            if (row.getTag().toString().equalsIgnoreCase(moveSelectedName)) {
                row.setBackgroundResource(R.drawable.bg_row_selected);
            } else {
                row.setBackgroundResource(R.drawable.bg_row_normal);
            }
        }
    }

    public void onMoveCancelClick(View view) {
        UiHelper.closeDialog();
    }

    // APA FUNGSI : "Simpan" di popup Masuk / Keluar: mengubah stok dan menulis log.
    // CARA KERJA : 1) pastikan produk dipilih dan jumlah valid, 2) switch pada jenis: Masuk menambah stok,
    //              Keluar mengurangi (ditolak jika stok kurang), 3) simpan stok baru dan tambahkan baris
    //              ke Log pergerakan - keduanya langsung tersimpan permanen, 4) tutup popup dan segarkan layar.
    public void onMoveSaveClick(View view) {
        if (moveSelectedName.isEmpty()) {
            UiHelper.showMessage(this, "Pilih barang dulu.");
            return;
        }

        int index = ProductHelper.findProductIndex(moveSelectedName);   // linear search
        if (index == -1) {
            UiHelper.showMessage(this, "Barang tidak ditemukan.");
            return;
        }

        long qty = ProductHelper.parseNumber(etMoveQty.getText().toString());
        if (qty <= 0) {
            UiHelper.showMessage(this, "Jumlah harus berupa angka di atas 0.");
            return;
        }

        String note = etMoveNote.getText().toString().trim();

        // === KONSTRUKSI: SWITCH-CASE (jenis pergerakan stok) ===
        switch (moveType) {
            case "Masuk":   // BARANG MASUK: barang datang, stok NAIK
                // Pengaman overflow saja (bukan batas stok): stok baru x harga harus masih bisa dihitung
                long newStock = DataStore.stocks[index] + qty;
                if (!ProductHelper.fitsTotal(DataStore.costPrices[index], newStock)
                        || !ProductHelper.fitsTotal(DataStore.sellPrices[index], newStock)) {
                    UiHelper.showMessage(this, "Jumlah terlalu besar untuk dihitung.");
                    return;
                }
                DataStore.stocks[index] = DataStore.stocks[index] + qty;
                if (note.isEmpty()) {
                    note = "Barang masuk";
                }
                break;

            case "Keluar":  // BARANG KELUAR: barang rusak / hilang, stok TURUN
                // === KONSTRUKSI: IF-ELSE === peringatan stok tidak cukup
                if (qty > DataStore.stocks[index]) {
                    UiHelper.showMessage(this, "Stok tidak cukup! Sisa " + DataStore.stocks[index] + ".");
                    return;
                }
                DataStore.stocks[index] = DataStore.stocks[index] - qty;
                if (note.isEmpty()) {
                    note = "Barang keluar";
                }
                break;

            default:
                return;
        }

        DataStore.saveProducts();   // simpan stok baru secara permanen
        DataStore.addMovement(ProductHelper.getCurrentDateTime(), DataStore.productNames[index], moveType, qty, note);
        UiHelper.showMessage(this, "Stok " + DataStore.productNames[index] + " sekarang " + DataStore.stocks[index] + ".");

        UiHelper.closeDialog();
        refreshKpis();
        showProducts();
        showLogs();
    }

    // ===============================================================
    // LOG PERGERAKAN
    // ===============================================================

    // Chip filter "Semua jenis" / "Masuk" / "Keluar" (android:tag = jenisnya)
    public void onLogFilterClick(View view) {
        logFilter = view.getTag().toString();
        updateLogChips();
        showLogs();
    }

    private void updateLogChips() {
        UiHelper.setChipLook(this, chipLogAll, logFilter.equals("Semua"));
        UiHelper.setChipLook(this, chipLogMasuk, logFilter.equals("Masuk"));
        UiHelper.setChipLook(this, chipLogKeluar, logFilter.equals("Keluar"));
    }

    // APA FUNGSI : menggambar catatan log, yang terbaru di atas (paling banyak MAX_LOGS_SHOWN kartu sekaligus).
    // CARA KERJA : perulangan "for" yang menghitung MUNDUR (dari catatan terakhir ke pertama);
    //              switch menentukan apakah sebuah catatan lolos filter; tiap catatan jadi satu kartu
    //              dengan animasi masuk bertahap. Catatan yang lolos filter tetap dihitung semua (matched)
    //              walau yang digambar dibatasi supaya layar tetap ringan.
    private void showLogs() {
        layoutLogList.removeAllViews();
        int matched = 0;
        int shown = 0;

        for (int i = DataStore.movementCount - 1; i >= 0; i--) {
            String type = DataStore.moveTypes[i];

            // === KONSTRUKSI: SWITCH-CASE (filter log) ===
            boolean passes;
            switch (logFilter) {
                case "Masuk":
                    passes = type.equals("Masuk");
                    break;
                case "Keluar":
                    passes = type.equals("Keluar");
                    break;
                default:
                    passes = true;
                    break;
            }
            if (!passes) {
                continue;
            }

            matched++;
            if (shown >= MAX_LOGS_SHOWN) {
                continue;   // sudah cukup kartu digambar; lanjut hanya untuk menghitung
            }

            View row = getLayoutInflater().inflate(R.layout.item_log_row, layoutLogList, false);
            TextView tvProduct = row.findViewById(R.id.tvLogProduct);
            TextView tvType = row.findViewById(R.id.tvLogType);
            TextView tvTime = row.findViewById(R.id.tvLogTime);
            TextView tvQty = row.findViewById(R.id.tvLogQty);
            TextView tvNote = row.findViewById(R.id.tvLogNote);

            tvProduct.setText(DataStore.moveProductNames[i]);
            UiHelper.styleMovementPill(this, tvType, type);
            tvTime.setText(DataStore.moveTimes[i]);
            tvNote.setText(DataStore.moveNotes[i]);

            if (type.equals("Masuk")) {
                tvQty.setText("+" + DataStore.moveQuantities[i]);
                tvQty.setTextColor(getColor(R.color.emerald));
            } else {
                tvQty.setText("-" + DataStore.moveQuantities[i]);
                tvQty.setTextColor(getColor(R.color.red));
            }

            layoutLogList.addView(row);
            UiHelper.animateCardEntrance(row, shown);
            shown++;
        }

        // Catatan "menampilkan N terbaru" hanya bila ada log yang tidak digambar
        if (matched > shown) {
            tvLogMore.setText("Menampilkan " + shown + " catatan terbaru dari " + matched + ".");
            tvLogMore.setVisibility(View.VISIBLE);
        } else {
            tvLogMore.setVisibility(View.GONE);
        }

        // Tampilan kosong
        if (shown == 0) {
            if (DataStore.movementCount == 0) {
                UiHelper.showEmptyState(emptyLog, R.drawable.ic_empty_receipt,
                        "Belum ada pergerakan stok",
                        "Setiap barang masuk, keluar, dan penjualan akan tercatat di sini.");
            } else {
                UiHelper.showEmptyState(emptyLog, R.drawable.ic_empty_search,
                        "Tidak ada data untuk filter ini",
                        "Pilih jenis pergerakan lain.");
            }
        } else {
            UiHelper.hideEmptyState(emptyLog);
        }
    }

    // Dipanggil 4 tab di bawah (android:onClick="onTabClick")
    public void onTabClick(View view) {
        UiHelper.openTab(this, view.getTag().toString());
    }

    // APA FUNGSI : sinkron otomatis tiap 4 detik selama layar tampil; stok & log dari perangkat lain muncul sendiri.
    @Override
    protected void onResume() {
        super.onResume();
        SyncManager.setListeners(() -> { refreshKpis(); showProducts(); showLogs(); }, null);
        SyncManager.startPolling();
    }

    @Override
    protected void onPause() {
        super.onPause();
        SyncManager.stopPolling();
        SyncManager.clearListeners();
    }
}
