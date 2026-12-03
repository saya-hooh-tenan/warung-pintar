package com.example.warungpintar;

import android.app.Dialog;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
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
//              UiHelper = tab, popup, pemuat foto, animasi, dan gaya tampilan.

/**
 * TAB "KASIR": layar kasir utama.
 * File layout: res/layout/activity_cashier.xml (+ popup dialog_*.xml)
 *
 * Keranjang disimpan di DataStore, BUKAN di class ini, jadi masih ada ketika pengguna
 * pindah tab lalu kembali.
 *
 * "implements View.OnClickListener" = layar ini bereaksi saat kartu/baris produk atau tombol
 * "+" / "-" keranjang diketuk (view-view itu dibuat oleh kode, bukan oleh XML).
 * "implements TextWatcher" = layar ini ikut mendengar perubahan teks pada kotak "Uang diterima"
 * supaya Kembalian dihitung langsung saat mengetik.
 *
 * Jumlah barang di keranjang HANYA dibatasi oleh stok barang itu; tidak ada batas harga, jumlah, atau jenis barang lain.
 */
public class CashierActivity extends AppCompatActivity implements View.OnClickListener, TextWatcher {

    private static final int REQUEST_PICK_QRIS = 2001;   // tanda pengenal jawaban galeri untuk gambar QRIS

    // ---- Status layar ----
    private boolean isGridMode = true;           // true = grid 2 kolom, false = daftar ringkas
    private String selectedCategory = "Semua";   // Semua, Makanan, Minuman, Dapur, Lainnya
    private String selectedMethod = "Cash";      // "Cash", "QRIS" atau "Transfer"
    private String cashInputText = "";           // mengingat uang yang diketik saat popup berganti
    private long pendingPaid = 0;                // uang diterima (long), menunggu popup konfirmasi

    // ---- View milik layar ----
    private EditText etSearch;
    private TextView tvKasirDate, segGrid, segList, tvCartBarItems, tvCartBarTotal;
    private TextView chipSemua, chipMakanan, chipMinuman, chipDapur, chipLainnya;
    private LinearLayout layoutContent, layoutProductGrid, layoutProductList;
    private View emptyProducts, layoutCartBar;

    // ---- View milik popup KERANJANG (hanya ada selama popup itu terbuka) ----
    private Dialog cartDialog = null;
    private EditText etCashPaid;
    private TextView chipCash, chipQris, chipTransfer, tvCartDialogTotal, tvCartChange;
    private LinearLayout layoutCartItems, layoutCashSection, layoutCartPayment;
    private View emptyCart;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // APA FUNGSI : menampilkan layout, menyiapkan tab bar, dan menghubungkan semua view.
        // CARA KERJA : setContentView -> UiHelper.setupScreen memuat data akun + mewarnai tab "Kasir" ->
        //              findViewById menghubungkan tiap variabel Java dengan view XML ber-id sama.
        setContentView(R.layout.activity_cashier);
        UiHelper.setupScreen(this, "Kasir");

        etSearch = findViewById(R.id.etSearch);
        tvKasirDate = findViewById(R.id.tvKasirDate);
        segGrid = findViewById(R.id.segGrid);
        segList = findViewById(R.id.segList);
        emptyProducts = findViewById(R.id.emptyProducts);
        layoutCartBar = findViewById(R.id.layoutCartBar);
        tvCartBarItems = findViewById(R.id.tvCartBarItems);
        tvCartBarTotal = findViewById(R.id.tvCartBarTotal);
        chipSemua = findViewById(R.id.chipSemua);
        chipMakanan = findViewById(R.id.chipMakanan);
        chipMinuman = findViewById(R.id.chipMinuman);
        chipDapur = findViewById(R.id.chipDapur);
        chipLainnya = findViewById(R.id.chipLainnya);
        layoutContent = findViewById(R.id.layoutContent);
        layoutProductGrid = findViewById(R.id.layoutProductGrid);
        layoutProductList = findViewById(R.id.layoutProductList);

        // APA FUNGSI : mengisi layar dengan isi pertamanya.
        // CARA KERJA : tanggal di bawah judul, lalu tombol Grid/List, chip, produk, dan bilah keranjang.
        tvKasirDate.setText(ProductHelper.getTodayText());
        updateModeToggle();
        updateCategoryChips();
        showProducts();
        refreshCartBar();

        // Judul, kolom pencarian, dan chip (3 anak pertama) masuk satu per satu
        UiHelper.animateChildrenEntrance(layoutContent, 3);
    }

    // ===============================================================
    // TOMBOL GRID / LIST, PENCARIAN, FILTER KATEGORI
    // ===============================================================

    // APA FUNGSI : tombol "Grid" dan "List".
    // CARA KERJA : tag tombol berisi "Grid" atau "List". Pilihannya disimpan di boolean isGridMode,
    //              lalu tombol diperbarui dan produk digambar ulang.
    public void onViewModeClick(View view) {
        isGridMode = view.getTag().toString().equals("Grid");
        updateModeToggle();
        showProducts();
    }

    private void updateModeToggle() {
        UiHelper.setSegmentLook(this, segGrid, isGridMode);
        UiHelper.setSegmentLook(this, segList, !isGridMode);
    }

    // Dipanggil tombol "Cari"
    public void onSearchClick(View view) {
        showProducts();
    }

    // APA FUNGSI : chip kategori (Semua, Makanan, ...).
    // CARA KERJA : tag chip = nama kategori; kita simpan lalu menggambar ulang produk.
    public void onCategoryClick(View view) {
        selectedCategory = view.getTag().toString();
        updateCategoryChips();
        showProducts();
    }

    private void updateCategoryChips() {
        UiHelper.setChipLook(this, chipSemua, selectedCategory.equals("Semua"));
        UiHelper.setChipLook(this, chipMakanan, selectedCategory.equals("Makanan"));
        UiHelper.setChipLook(this, chipMinuman, selectedCategory.equals("Minuman"));
        UiHelper.setChipLook(this, chipDapur, selectedCategory.equals("Dapur"));
        UiHelper.setChipLook(this, chipLainnya, selectedCategory.equals("Lainnya"));
    }

    // ===============================================================
    // MENAMPILKAN PRODUK (mode grid atau mode list)
    // ===============================================================
    private void showProducts() {

        // APA FUNGSI : membuang tampilan lama dan hanya menampilkan wadah sesuai mode terpilih.
        // CARA KERJA : removeAllViews() mengosongkan wadah; setVisibility menampilkan / menyembunyikan.
        layoutProductGrid.removeAllViews();
        layoutProductList.removeAllViews();
        if (isGridMode) {
            layoutProductGrid.setVisibility(View.VISIBLE);
            layoutProductList.setVisibility(View.GONE);
        } else {
            layoutProductGrid.setVisibility(View.GONE);
            layoutProductList.setVisibility(View.VISIBLE);
        }

        // APA FUNGSI : tampilan kosong yang ramah saat toko belum punya produk.
        // CARA KERJA : productCount = 0 pada akun baru -> tampilkan ikon + judul + petunjuk lalu berhenti.
        if (DataStore.productCount == 0) {
            UiHelper.showEmptyState(emptyProducts, R.drawable.ic_empty_box,
                    "Belum ada barang",
                    "Tambahkan produk pertama Anda di tab Stok, lalu kembali ke sini untuk berjualan.");
            return;
        }

        // APA FUNGSI : mencari produk yang cocok dengan teks pencarian dan kategori.
        // CARA KERJA : helper melakukan linear search dan mengisi foundIndexes dengan nomor produk.
        //              Ukuran array = jumlah produk saat ini (tidak ada batas tetap).
        int[] foundIndexes = new int[DataStore.productCount];
        int foundCount = ProductHelper.searchProducts(etSearch.getText().toString(), selectedCategory, foundIndexes);

        if (foundCount == 0) {
            UiHelper.showEmptyState(emptyProducts, R.drawable.ic_empty_search,
                    "Barang tidak ditemukan",
                    "Coba kata kunci atau kategori lain.");
            return;
        }
        UiHelper.hideEmptyState(emptyProducts);

        // === KONSTRUKSI: IF-ELSE === Mode Grid versus Mode List
        if (isGridMode) {
            // === KONSTRUKSI: PERULANGAN FOR ===
            // i bergerak 0, 2, 4 ... (loncat 2) karena setiap baris grid berisi DUA kartu produk.
            for (int i = 0; i < foundCount; i += 2) {
                View gridRow = getLayoutInflater().inflate(R.layout.item_grid_row, layoutProductGrid, false);
                FrameLayout slotLeft = gridRow.findViewById(R.id.slotLeft);
                FrameLayout slotRight = gridRow.findViewById(R.id.slotRight);

                fillCardSlot(slotLeft, foundIndexes[i], i);
                if (i + 1 < foundCount) {                     // kartu kanan hanya ada jika masih ada produk berikutnya
                    fillCardSlot(slotRight, foundIndexes[i + 1], i + 1);
                }
                layoutProductGrid.addView(gridRow);
            }
        } else {
            for (int i = 0; i < foundCount; i++) {
                addListRow(foundIndexes[i], i);
            }
        }
    }

    // APA FUNGSI : memasang SATU kartu produk (item_product_card.xml) ke dalam slot grid.
    // CARA KERJA : 1) inflate = membuat salinan baru dari XML, 2) cari view-nya, 3) isi dengan data
    //              produk (emoji / foto, pil stok, nama, harga), 4) simpan nama produk di tag kartu dan
    //              buat kartu bisa diketuk, 5) beri animasi sentuhan + animasi masuk bertahap (urutan = index),
    //              6) tambahkan ke slot.
    private void fillCardSlot(FrameLayout slot, int p, int index) {
        View card = getLayoutInflater().inflate(R.layout.item_product_card, slot, false);
        View box = card.findViewById(R.id.boxCardIcon);
        TextView tvEmoji = card.findViewById(R.id.tvCardEmoji);
        ImageView ivImage = card.findViewById(R.id.ivCardImage);
        TextView tvStock = card.findViewById(R.id.tvCardStock);
        TextView tvName = card.findViewById(R.id.tvCardName);
        TextView tvPrice = card.findViewById(R.id.tvCardPrice);

        UiHelper.bindProductIcon(this, box, tvEmoji, ivImage, p, 320);   // emoji ATAU foto galeri
        UiHelper.styleStockPill(this, tvStock, DataStore.stocks[p]);
        tvName.setText(DataStore.productNames[p]);
        tvPrice.setText(ProductHelper.formatRupiah(DataStore.sellPrices[p]));

        card.setTag(DataStore.productNames[p]);   // label tersembunyi: kartu ini produk yang mana?
        card.setOnClickListener(this);            // saat diketuk -> onClick() di bawah
        UiHelper.attachTapAnimation(card);        // mengecil 0,96 saat ditekan, memantul kembali saat dilepas
        slot.addView(card);
        UiHelper.animateCardEntrance(card, index);
    }

    // APA FUNGSI : menambah SATU baris ringkas (item_product_list.xml) untuk mode List.
    // CARA KERJA : langkahnya sama dengan kartu: inflate, isi, tag, pendengar klik, animasi, tambahkan.
    private void addListRow(int p, int index) {
        View row = getLayoutInflater().inflate(R.layout.item_product_list, layoutProductList, false);
        View box = row.findViewById(R.id.boxListIcon);
        TextView tvEmoji = row.findViewById(R.id.tvListEmoji);
        ImageView ivImage = row.findViewById(R.id.ivListImage);
        TextView tvName = row.findViewById(R.id.tvListName);
        TextView tvStock = row.findViewById(R.id.tvListStock);
        TextView tvPrice = row.findViewById(R.id.tvListPrice);

        UiHelper.bindProductIcon(this, box, tvEmoji, ivImage, p, 160);
        UiHelper.styleStockPill(this, tvStock, DataStore.stocks[p]);
        tvName.setText(DataStore.productNames[p]);
        tvPrice.setText(ProductHelper.formatRupiah(DataStore.sellPrices[p]));

        row.setTag(DataStore.productNames[p]);
        row.setOnClickListener(this);
        UiHelper.attachTapAnimation(row);
        layoutProductList.addView(row);
        UiHelper.animateCardEntrance(row, index);
    }

    // ===============================================================
    // KETUKAN PADA PRODUK DAN TOMBOL "+" / "-" KERANJANG
    // ===============================================================
    @Override
    public void onClick(View v) {
        // APA FUNGSI : memutuskan apa yang diinginkan view yang diketuk.
        // CARA KERJA : setiap view buatan kita membawa nama produk di tag-nya. Tombol "-" mengurangi
        //              satu buah; yang lain (kartu, baris, "+") menambah satu buah.
        String name = v.getTag().toString();

        // === KONSTRUKSI: IF-ELSE ===
        if (v.getId() == R.id.btnCartMinus) {
            DataStore.reduceCartItem(name);
            refreshCartViews();
        } else {
            addToCart(name);
        }
    }

    // APA FUNGSI : menambah SATU buah produk ke keranjang, hanya jika stok mencukupi.
    // CARA KERJA : 1) cari produknya, 2) lihat sudah berapa di keranjang, 3) tolak jika stok habis atau
    //              kurang (satu-satunya batas jumlah), 4) selain itu tambahkan + beri "denyut" pada bilah keranjang,
    //              5) perbarui tampilan.
    private void addToCart(String name) {
        int index = ProductHelper.findProductIndex(name);   // linear search
        if (index == -1) {
            UiHelper.showMessage(this, "Barang tidak ditemukan.");
            return;
        }

        int position = DataStore.findCartPosition(name);
        long alreadyInCart = 0;
        if (position >= 0) {
            alreadyInCart = DataStore.cartQuantities[position];
        }

        // === KONSTRUKSI: IF-ELSE === validasi stok
        if (DataStore.stocks[index] <= 0) {
            UiHelper.showMessage(this, name + " stoknya habis.");
        } else if (alreadyInCart + 1 > DataStore.stocks[index]) {
            UiHelper.showMessage(this, "Stok tidak cukup. Tersedia: " + DataStore.stocks[index]);
        } else {
            DataStore.addCartItem(name, 1);
            UiHelper.pulse(layoutCartBar);
        }

        refreshCartViews();
    }

    // ===============================================================
    // BILAH KERANJANG YANG MENEMPEL
    // ===============================================================

    // APA FUNGSI : memperbarui bilah hijau: "X item" di kiri dan "RpTotal >" di kanan.
    // CARA KERJA : helper menjumlahkan array keranjang; hasilnya ditulis ke dua TextView.
    private int lastCartCount = 0;   // jumlah item sebelumnya (untuk animasi bilah & lencana)
    private void refreshCartBar() {
        int count = ProductHelper.countCartItems();
        if (count > lastCartCount) {
            // lencana "X item" membesar sebentar (pop) setiap barang bertambah
            tvCartBarItems.setScaleX(1.3f); tvCartBarItems.setScaleY(1.3f);
            tvCartBarItems.animate().scaleX(1f).scaleY(1f).setDuration(260).setInterpolator(new android.view.animation.OvershootInterpolator(3f)).start();
            if (lastCartCount == 0) {
                // item pertama: bilah hijau meluncur naik dari bawah
                layoutCartBar.setTranslationY(160f);
                layoutCartBar.animate().translationY(0f).setDuration(320).setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
            }
        }
        lastCartCount = count;
        tvCartBarItems.setText(ProductHelper.countCartItems() + " item");
        tvCartBarTotal.setText(ProductHelper.formatRupiah(ProductHelper.calculateCartTotal()) + "  \u203A");
    }

    // APA FUNGSI : memperbarui bilah DAN popup keranjang (jika sedang terbuka).
    private void refreshCartViews() {
        refreshCartBar();
        if (cartDialog != null && cartDialog.isShowing()) {
            refreshCartDialog();
        }
    }

    // Dipanggil saat bilah keranjang diketuk (android:onClick="onCartBarClick").
    // Popup selalu dibuka; bila keranjang kosong, popup menampilkan tampilan kosong yang ramah.
    public void onCartBarClick(View view) {
        openCartDialog();
    }

    // ===============================================================
    // POPUP KERANJANG & PEMBAYARAN
    // ===============================================================

    // APA FUNGSI : membuka popup keranjang (bottom sheet yang meluncur dari bawah).
    // CARA KERJA : UiHelper.showDialog menampilkan dialog_cart.xml; lalu kita menghubungkan view-nya
    //              dengan cartDialog.findViewById (bukan findViewById biasa, karena view ini ada di popup).
    //              addTextChangedListener(this) membuat Kembalian dihitung setiap angka diketik.
    private void openCartDialog() {
        cartDialog = UiHelper.showDialog(this, R.layout.dialog_cart, true);

        layoutCartItems = cartDialog.findViewById(R.id.layoutCartItems);
        emptyCart = cartDialog.findViewById(R.id.emptyCart);
        layoutCartPayment = cartDialog.findViewById(R.id.layoutCartPayment);
        tvCartDialogTotal = cartDialog.findViewById(R.id.tvCartDialogTotal);
        tvCartChange = cartDialog.findViewById(R.id.tvCartChange);
        chipCash = cartDialog.findViewById(R.id.chipCash);
        chipQris = cartDialog.findViewById(R.id.chipQris);
        chipTransfer = cartDialog.findViewById(R.id.chipTransfer);
        layoutCashSection = cartDialog.findViewById(R.id.layoutCashSection);
        etCashPaid = cartDialog.findViewById(R.id.etCashPaid);

        etCashPaid.setText(cashInputText);        // kembalikan uang yang tadi diketik
        etCashPaid.addTextChangedListener(this);  // "dengarkan" setiap perubahan teks
        updatePaymentChips();
        refreshCartDialog();
    }

    // APA FUNGSI : menggambar baris keranjang dan total di dalam popup.
    // CARA KERJA : hapus baris lama, lalu buat satu baris baru per barang dengan "-", jumlah, dan "+".
    //              Bila keranjang kosong: bagian pembayaran disembunyikan dan tampilan kosong dimunculkan.
    private void refreshCartDialog() {
        layoutCartItems.removeAllViews();

        // === KONSTRUKSI: PERULANGAN FOR === satu baris untuk setiap barang di keranjang
        for (int i = 0; i < DataStore.cartCount; i++) {
            int p = ProductHelper.findProductIndex(DataStore.cartNames[i]);
            if (p == -1) {
                continue;   // produk sudah tidak ada: lewati
            }
            long price = DataStore.sellPrices[p];
            long qty = DataStore.cartQuantities[i];

            View row = getLayoutInflater().inflate(R.layout.item_cart_row, layoutCartItems, false);
            TextView tvName = row.findViewById(R.id.tvCartName);
            TextView tvPrice = row.findViewById(R.id.tvCartPrice);
            TextView tvQty = row.findViewById(R.id.tvCartQty);
            TextView tvSubtotal = row.findViewById(R.id.tvCartSubtotal);
            TextView btnMinus = row.findViewById(R.id.btnCartMinus);
            TextView btnPlus = row.findViewById(R.id.btnCartPlus);

            tvName.setText(DataStore.cartNames[i]);
            tvPrice.setText(ProductHelper.formatRupiah(price));
            tvQty.setText(String.valueOf(qty));
            tvSubtotal.setText(ProductHelper.formatRupiah(price * qty));

            // Tombol "+" dan "-" membawa nama produk di tag-nya, sama seperti kartu produk
            btnMinus.setTag(DataStore.cartNames[i]);
            btnMinus.setOnClickListener(this);
            btnPlus.setTag(DataStore.cartNames[i]);
            btnPlus.setOnClickListener(this);
            UiHelper.attachTapToClickables(row);   // animasi sentuhan untuk tombol + dan -

            layoutCartItems.addView(row);
        }

        // Keranjang kosong: tampilan kosong ditampilkan, bagian pembayaran disembunyikan
        if (DataStore.cartCount == 0) {
            UiHelper.showEmptyState(emptyCart, R.drawable.ic_empty_cart,
                    "Keranjang masih kosong",
                    "Ketuk produk di halaman Kasir untuk mulai transaksi.");
            layoutCartPayment.setVisibility(View.GONE);
        } else {
            UiHelper.hideEmptyState(emptyCart);
            layoutCartPayment.setVisibility(View.VISIBLE);
        }
        tvCartDialogTotal.setText(ProductHelper.formatRupiah(ProductHelper.calculateCartTotal()));
        updateChangeLabel();
    }

    // Dipanggil tombol "Tutup" di popup keranjang
    public void onCartCloseClick(View view) {
        cashInputText = etCashPaid.getText().toString();   // ingat uang yang diketik
        UiHelper.closeDialog();
        cartDialog = null;
    }

    // Dipanggil tombol "Kosongkan" di popup keranjang
    public void onClearCartClick(View view) {
        DataStore.clearCart();
        refreshCartViews();
    }

    // ===============================================================
    // METODE PEMBAYARAN (Tunai / QRIS / Transfer)
    // ===============================================================

    // Ketiga chip pembayaran memanggil method ini. Setiap chip punya android:tag = kodenya.
    public void onPaymentSelect(View view) {
        selectedMethod = view.getTag().toString();
        updatePaymentChips();
    }

    private void updatePaymentChips() {
        // Pertama kembalikan ketiga chip ke tampilan biasa...
        UiHelper.setChipLook(this, chipCash, false);
        UiHelper.setChipLook(this, chipQris, false);
        UiHelper.setChipLook(this, chipTransfer, false);

        // === KONSTRUKSI: SWITCH-CASE (metode pembayaran) ===
        // APA FUNGSI : menyorot HANYA metode yang dipilih.
        // CARA KERJA : switch pada kode metode. Hanya Tunai yang membutuhkan bagian "Uang diterima".
        switch (selectedMethod) {
            case "Cash":
                UiHelper.setChipLook(this, chipCash, true);
                layoutCashSection.setVisibility(View.VISIBLE);
                break;
            case "QRIS":
                UiHelper.setChipLook(this, chipQris, true);
                layoutCashSection.setVisibility(View.GONE);
                break;
            case "Transfer":
                UiHelper.setChipLook(this, chipTransfer, true);
                layoutCashSection.setVisibility(View.GONE);
                break;
            default:
                break;
        }
    }

    // ===============================================================
    // TOMBOL PINTAS UANG TUNAI + KEMBALIAN LANGSUNG
    // ===============================================================

    // APA FUNGSI : tiga tombol "Uang Pas", "50.000", "100.000".
    // CARA KERJA : tag tombol berisi "exact" atau nominalnya. "exact" = sama dengan total belanja.
    //              Teks kotak isian diganti; karena kita memasang TextWatcher, Kembalian ikut berubah.
    public void onCashShortcutClick(View view) {
        String tag = view.getTag().toString();

        // === KONSTRUKSI: IF-ELSE ===
        if (tag.equals("exact")) {
            etCashPaid.setText(String.valueOf(ProductHelper.calculateCartTotal()));
        } else {
            etCashPaid.setText(tag);
        }
        updateChangeLabel();
    }

    // Tiga method wajib dari TextWatcher. Hanya yang terakhir yang kita pakai.
    @Override
    public void beforeTextChanged(CharSequence s, int start, int count, int after) {
        // tidak dipakai
    }

    @Override
    public void onTextChanged(CharSequence s, int start, int before, int count) {
        // tidak dipakai
    }

    // Dipanggil Android SETELAH teks di kotak "Uang diterima" berubah -> hitung ulang Kembalian
    @Override
    public void afterTextChanged(Editable s) {
        updateChangeLabel();
    }

    // APA FUNGSI : menampilkan Kembalian, atau berapa uang yang masih kurang.
    // CARA KERJA : baca uang yang diketik; kosong -> Rp0; tidak valid -> pesan merah;
    //              kurang dari total -> "Kurang Rp..." merah; cukup -> kembalian berwarna hijau.
    //              Semua angka bertipe long.
    private void updateChangeLabel() {
        if (tvCartChange == null || etCashPaid == null) {
            return;   // popup belum terbuka
        }

        long total = ProductHelper.calculateCartTotal();
        String paidText = etCashPaid.getText().toString().trim();

        tvCartChange.setTextColor(getColor(R.color.text_primary));

        // === KONSTRUKSI: IF-ELSE === kosong / tidak valid / kurang / cukup
        if (paidText.isEmpty()) {
            tvCartChange.setText("Rp0");
            return;
        }

        long paid = ProductHelper.parseNumber(paidText);
        if (paid < 0) {
            tvCartChange.setText("Angka tidak valid");
            tvCartChange.setTextColor(getColor(R.color.red));
        } else if (paid < total) {
            tvCartChange.setText("Kurang " + ProductHelper.formatRupiah(total - paid));
            tvCartChange.setTextColor(getColor(R.color.red));
        } else {
            tvCartChange.setText(ProductHelper.formatRupiah(ProductHelper.calculateChange(paid, total)));
            tvCartChange.setTextColor(getColor(R.color.emerald));
        }
    }

    // ===============================================================
    // "BAYAR": PERIKSA SEMUANYA, LALU BUKA POPUP KONFIRMASI YANG TEPAT
    // ===============================================================
    public void onPayClick(View view) {
        long total = ProductHelper.calculateCartTotal();

        // --- Pemeriksaan 1: ada yang harus dibayar? ---
        if (DataStore.cartCount == 0) {
            UiHelper.showMessage(this, "Nota kosong. Ketuk produk untuk mulai transaksi.");
            return;
        }

        // --- Pemeriksaan 2: stok masih cukup untuk setiap baris keranjang? ---
        // (Stok bisa berubah di tab Stok setelah barang masuk keranjang, jadi dicek ulang sebelum membayar.)
        for (int i = 0; i < DataStore.cartCount; i++) {
            int p = ProductHelper.findProductIndex(DataStore.cartNames[i]);
            if (p == -1) {
                UiHelper.showMessage(this, DataStore.cartNames[i] + " sudah tidak ada. Kosongkan keranjang lalu ulangi.");
                return;
            }
            if (DataStore.cartQuantities[i] > DataStore.stocks[p]) {
                UiHelper.showMessage(this, "Stok " + DataStore.cartNames[i] + " tinggal " + DataStore.stocks[p]
                        + ". Kurangi jumlahnya di keranjang.");
                return;
            }
        }

        cashInputText = etCashPaid.getText().toString().trim();

        // === KONSTRUKSI: SWITCH-CASE (metode pembayaran) ===
        // APA FUNGSI : setiap metode pembayaran membuka popup konfirmasinya SENDIRI.
        // CARA KERJA : switch pada metode terpilih. Tunai diperiksa dulu (uang harus cukup). QRIS
        //              diperiksa apakah toko sudah punya gambar QRIS. Lalu popup keranjang ditutup
        //              dan popup konfirmasi dibuka.
        switch (selectedMethod) {
            case "Cash":
                // === KONSTRUKSI: IF-ELSE === kosong / tidak valid / uang kurang
                if (cashInputText.isEmpty()) {
                    UiHelper.showMessage(this, "Isi uang yang diterima.");
                    return;
                }
                long paid = ProductHelper.parseNumber(cashInputText);
                if (paid < 0) {
                    UiHelper.showMessage(this, "Uang diterima harus berupa angka.");
                    return;
                }
                if (paid < total) {
                    UiHelper.showMessage(this, "Uang kurang " + ProductHelper.formatRupiah(total - paid) + ".");
                    return;
                }
                pendingPaid = paid;
                UiHelper.closeDialog();
                cartDialog = null;
                showCashConfirmDialog(total, paid);
                break;

            case "QRIS":
                pendingPaid = total;          // QRIS: pelanggan membayar sebesar total
                UiHelper.closeDialog();
                cartDialog = null;
                // Toko BELUM punya gambar QRIS? tampilkan peringatan; kalau sudah, tampilkan QRIS-nya
                if (DataStore.qrisImageUri.isEmpty()) {
                    showQrisMissingDialog();
                } else {
                    showQrisDialog(total);
                }
                break;

            case "Transfer":
                pendingPaid = total;
                UiHelper.closeDialog();
                cartDialog = null;
                showTransferConfirmDialog(total);
                break;

            default:
                UiHelper.showMessage(this, "Pilih metode pembayaran.");
                return;
        }
    }

    // ===============================================================
    // POPUP QRIS (gambar QRIS milik toko) + PERINGATAN JIKA BELUM ADA
    // ===============================================================

    // APA FUNGSI : popup QRIS yang menampilkan gambar QRIS milik toko yang sedang masuk.
    // CARA KERJA : 1) buka dialog_pay_qris.xml, 2) muat gambar dari alamat (uri) yang tersimpan ke
    //              ImageView 200dp x 200dp, 3) jika gambarnya sudah hilang dari HP, tampilkan peringatan
    //              "QRIS Belum Diatur", 4) tulis total tagihan.
    private void showQrisDialog(long total) {
        Dialog dialog = UiHelper.showDialog(this, R.layout.dialog_pay_qris, false);
        ImageView ivQris = dialog.findViewById(R.id.ivQris);
        TextView tvQrisTotal = dialog.findViewById(R.id.tvQrisTotal);

        boolean loaded = UiHelper.loadImageInto(this, ivQris, DataStore.qrisImageUri, 700);
        if (!loaded) {
            showQrisMissingDialog();
            return;
        }
        tvQrisTotal.setText(ProductHelper.formatRupiah(total));
    }

    // APA FUNGSI : peringatan "QRIS Belum Diatur" dengan tombol "Batal" dan "Tambah QRIS Sekarang".
    // CARA KERJA : cukup membuka dialog_qris_missing.xml; tombolnya memanggil method di bawah.
    private void showQrisMissingDialog() {
        UiHelper.showDialog(this, R.layout.dialog_qris_missing, false);
    }

    // "Batal": kembali ke popup keranjang
    public void onQrisMissingCancelClick(View view) {
        UiHelper.closeDialog();
        openCartDialog();
    }

    // "Tambah QRIS Sekarang": langsung membuka galeri untuk memilih gambar QRIS
    public void onQrisAddClick(View view) {
        UiHelper.closeDialog();
        UiHelper.openImagePicker(this, REQUEST_PICK_QRIS);
    }

    // APA FUNGSI : menerima jawaban galeri (gambar QRIS yang dipilih).
    // CARA KERJA : 1) pastikan ini permintaan kita (requestCode), 2) ambil alamat gambar,
    //              3) jika ada: simpan permanen ke akun ini lalu langsung tampilkan popup QRIS,
    //              4) jika pengguna membatalkan: kembali ke popup keranjang.
    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == REQUEST_PICK_QRIS) {
            String uri = "";
            if (resultCode == RESULT_OK) {
                uri = UiHelper.readPickedImage(this, data);
            }

            if (uri.isEmpty()) {
                openCartDialog();
            } else {
                DataStore.setQrisImageUri(uri);   // tersimpan permanen untuk akun ini
                showQrisDialog(ProductHelper.calculateCartTotal());
            }
        }
    }

    // ===============================================================
    // POPUP KONFIRMASI TUNAI DAN TRANSFER
    // ===============================================================

    // APA FUNGSI : popup konfirmasi TUNAI: Total, Uang Diterima, Kembalian.
    // CARA KERJA : buka dialog_pay_confirm.xml, isi tiga barisnya, dan hitung kembalian.
    private void showCashConfirmDialog(long total, long paid) {
        Dialog dialog = UiHelper.showDialog(this, R.layout.dialog_pay_confirm, false);

        TextView tvTitle = dialog.findViewById(R.id.tvConfirmTitle);
        TextView tvLabel1 = dialog.findViewById(R.id.tvConfirmLabel1);
        TextView tvValue1 = dialog.findViewById(R.id.tvConfirmValue1);
        TextView tvLabel2 = dialog.findViewById(R.id.tvConfirmLabel2);
        TextView tvValue2 = dialog.findViewById(R.id.tvConfirmValue2);
        TextView tvLabel3 = dialog.findViewById(R.id.tvConfirmLabel3);
        TextView tvValue3 = dialog.findViewById(R.id.tvConfirmValue3);
        TextView tvOk = dialog.findViewById(R.id.tvConfirmOk);
        View row3 = dialog.findViewById(R.id.rowConfirm3);

        tvTitle.setText("Pembayaran Tunai");
        tvLabel1.setText("Total");
        tvValue1.setText(ProductHelper.formatRupiah(total));
        tvLabel2.setText("Uang Diterima");
        tvValue2.setText(ProductHelper.formatRupiah(paid));
        row3.setVisibility(View.VISIBLE);
        tvLabel3.setText("Kembalian");
        tvValue3.setText(ProductHelper.formatRupiah(ProductHelper.calculateChange(paid, total)));
        tvOk.setText("Konfirmasi Bayar");
    }

    // APA FUNGSI : popup konfirmasi TRANSFER / KARTU: Metode dan Total.
    // CARA KERJA : layout popup sama dengan tunai, tetapi baris ketiga disembunyikan.
    private void showTransferConfirmDialog(long total) {
        Dialog dialog = UiHelper.showDialog(this, R.layout.dialog_pay_confirm, false);

        TextView tvTitle = dialog.findViewById(R.id.tvConfirmTitle);
        TextView tvLabel1 = dialog.findViewById(R.id.tvConfirmLabel1);
        TextView tvValue1 = dialog.findViewById(R.id.tvConfirmValue1);
        TextView tvLabel2 = dialog.findViewById(R.id.tvConfirmLabel2);
        TextView tvValue2 = dialog.findViewById(R.id.tvConfirmValue2);
        TextView tvOk = dialog.findViewById(R.id.tvConfirmOk);
        View row3 = dialog.findViewById(R.id.rowConfirm3);

        tvTitle.setText("Pembayaran Transfer / Kartu");
        tvLabel1.setText("Metode");
        tvValue1.setText(ProductHelper.getPaymentLabel("Transfer"));
        tvLabel2.setText("Total");
        tvValue2.setText(ProductHelper.formatRupiah(total));
        row3.setVisibility(View.GONE);
        tvOk.setText("Konfirmasi Sudah Bayar");
    }

    // Dipanggil tombol "Batal" di popup konfirmasi mana pun: kembali ke popup keranjang
    public void onPayCancelClick(View view) {
        UiHelper.closeDialog();
        openCartDialog();
    }

    // Dipanggil "Konfirmasi Bayar" / "Konfirmasi Sudah Bayar": SEKARANG penjualan benar-benar terjadi
    public void onPayConfirmClick(View view) {
        UiHelper.closeDialog();
        finalizeSale();
    }

    // ===============================================================
    // PENJUALAN BENAR-BENAR TERJADI DI SINI (hanya setelah konfirmasi)
    // ===============================================================
    private void finalizeSale() {
        // APA FUNGSI : menyiapkan data yang sama untuk semua baris terjual.
        // CARA KERJA : nomor transaksi baru, nomor nota (urutan hari ini + jam + tanggal), waktu sekarang,
        //              dan angka hari / bulan yang dipakai filter periode laporan.
        int trxNo = DataStore.nextTransactionNumber();
        String notaId = ProductHelper.createNotaId();
        String dateTime = ProductHelper.getCurrentDateTime();
        int dayNumber = ProductHelper.getTodayNumber();
        int monthKey = ProductHelper.getCurrentMonthKey();

        // === KONSTRUKSI: PERULANGAN FOR ===
        // APA FUNGSI : memproses setiap baris keranjang: kurangi stok, simpan penjualan, tulis log stok.
        // CARA KERJA : untuk tiap baris: 1) hitung omzet dan laba (long), 2) kurangi stok produk,
        //              3) tambahkan baris ke array transaksi (Riwayat / Laporan) - langsung tersimpan permanen,
        //              4) tambahkan catatan "Keluar" ke log pergerakan - juga langsung tersimpan permanen.
        for (int i = 0; i < DataStore.cartCount; i++) {
            int p = ProductHelper.findProductIndex(DataStore.cartNames[i]);
            if (p == -1) {
                continue;   // jaga-jaga (sudah diperiksa di onPayClick)
            }
            long qty = DataStore.cartQuantities[i];

            long revenue = DataStore.sellPrices[p] * qty;
            long profit = ProductHelper.calculateProfit(DataStore.costPrices[p], DataStore.sellPrices[p], qty);

            DataStore.stocks[p] = DataStore.stocks[p] - qty;

            DataStore.addTransactionLine(trxNo, notaId, dateTime, dayNumber, monthKey, DataStore.productNames[p],
                    qty, revenue, profit, selectedMethod, pendingPaid);

            DataStore.addMovement(dateTime, DataStore.productNames[p], "Keluar", qty, "Penjualan #" + notaId);
        }
        DataStore.saveProducts();   // simpan stok yang baru

        // APA FUNGSI : menyiapkan layar untuk pelanggan berikutnya.
        // CARA KERJA : kosongkan keranjang, gambar ulang produk (stok berubah) dan bilah keranjang.
        DataStore.clearCart();
        cashInputText = "";
        refreshCartBar();
        showProducts();

        // Terakhir tampilkan popup sukses berisi struk
        UiHelper.showReceiptDialog(this, trxNo, true);
    }

    // Dipanggil tombol "Selesai" di popup struk
    public void onReceiptDoneClick(View view) {
        UiHelper.closeDialog();
    }

    // Dipanggil 4 tab di bawah (android:onClick="onTabClick")
    public void onTabClick(View view) {
        UiHelper.openTab(this, view.getTag().toString());
    }

    // APA FUNGSI : saat layar tampil -> sinkron otomatis tiap 4 detik. Transaksi dari Web/HP lain muncul sendiri.
    // CARA KERJA : SyncManager memanggil pendengar data (gambar ulang produk + keranjang) bila isi data berubah.
    @Override
    protected void onResume() {
        super.onResume();
        SyncManager.setListeners(() -> { showProducts(); refreshCartViews(); }, null);
        SyncManager.startPolling();
    }

    // Saat layar ditutup, polling dihentikan (hemat baterai & data)
    @Override
    protected void onPause() {
        super.onPause();
        SyncManager.stopPolling();
        SyncManager.clearListeners();
    }
}
