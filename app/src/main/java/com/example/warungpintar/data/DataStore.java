package com.example.warungpintar.data;

import android.content.Context;
import android.content.SharedPreferences;

// === KONSTRUKSI: PACKAGE ===
// APA FUNGSI : file ini berada di sub-package "data" (tempat penyimpanan data).
// CARA KERJA : baris "package ..." memberi tahu Java di folder mana file ini berada.
//              Pencarian, pengurutan, dan format teks ada di package "util".

/**
 * DataStore = "gudang data" seluruh aplikasi.
 *
 * Data bekerja di DUA tempat:
 *   1. RAM  -> array 1 dimensi (cepat dipakai oleh semua layar)
 *   2. SharedPreferences -> penyimpanan permanen di HP, supaya data TIDAK hilang
 *      ketika aplikasi ditutup / di-swipe dari Recents.
 *
 * Setiap akun toko punya data sendiri-sendiri (produk, log stok, transaksi, QRIS).
 * Kuncinya diberi awalan nama pengguna, contoh: "user_budi_products".
 *
 * Format penyimpanan (tanpa library JSON):
 *   - satu data (record)   = beberapa isian dipisah  "||"
 *   - banyak data          = record dipisah          ";;"
 *   Contoh produk: "Teh Botol||Minuman||🧃||||1001||3500||5000||24;;Gula||Dapur||..."
 *   Dibaca kembali memakai String.split() dan perulangan for.
 */
public class DataStore {

    // ---------------------------------------------------------------
    // BATAS-BATAS (ukuran array dan angka maksimum)
    // ---------------------------------------------------------------
    // APA FUNGSI : menentukan ukuran tetap tiap array dan batas angka yang aman.
    // CARA KERJA : array tidak bisa membesar, jadi ukuran dipilih sekali di sini.
    //              MAX_PRICE dan MAX_STOCK menjaga hasil "harga x jumlah" tetap muat di int.
    public static final int MAX_PRODUCTS = 50;
    public static final int MAX_TRANSACTION_LINES = 200;
    public static final int MAX_MOVEMENTS = 300;
    public static final int MAX_CART = 20;
    public static final int MAX_PRICE = 1000000;   // Rp1.000.000 per barang
    public static final int MAX_STOCK = 999;

    // ---------------------------------------------------------------
    // PENGATURAN PENYIMPANAN PERMANEN
    // ---------------------------------------------------------------
    // APA FUNGSI : nama file SharedPreferences, nama kunci global, dan pemisah data.
    // CARA KERJA : FIELD_REGEX / RECORD_REGEX adalah bentuk "regex" dari pemisah,
    //              karena String.split() menerima regex ( "|" harus ditulis "\\|" ).
    private static final String PREFS_NAME = "warungpintar_data";
    private static final String KEY_ACCOUNTS = "accounts";                // daftar akun: "user||password;;user2||password2"
    private static final String KEY_LOGGED_IN = "loggedInUsername";       // sesi masuk yang tersimpan di HP
    private static final String FIELD_SEP = "||";
    private static final String RECORD_SEP = ";;";
    private static final String FIELD_REGEX = "\\|\\|";
    private static final String RECORD_REGEX = ";;";

    private static SharedPreferences prefs = null;   // null = belum dibuka

    // Nama pengguna yang sedang masuk ("" = belum masuk)
    public static String loggedInUser = "";

    // Alamat (uri.toString()) gambar QRIS milik toko yang sedang masuk ("" = belum diatur)
    public static String qrisImageUri = "";

    // ---------------------------------------------------------------
    // PRODUK
    // ---------------------------------------------------------------
    // === KONSTRUKSI: ARRAY PARALEL 1 DIMENSI (produk) ===
    // APA FUNGSI : menyimpan semua produk dalam beberapa array.
    // CARA KERJA : "paralel" = indeks yang SAMA di setiap array menunjuk produk yang SAMA.
    //              Contoh: productNames[2], productEmojis[2], sellPrices[2] ... milik produk nomor 2.
    public static String[] productNames = new String[MAX_PRODUCTS];
    public static String[] productCategories = new String[MAX_PRODUCTS];  // Makanan, Minuman, Dapur, Lainnya
    public static String[] productEmojis = new String[MAX_PRODUCTS];      // contoh "🍜"
    public static String[] productImageUris = new String[MAX_PRODUCTS];   // foto galeri (uri.toString()) atau ""
    public static int[] productSkus = new int[MAX_PRODUCTS];              // 1001, 1002, ...
    public static int[] costPrices = new int[MAX_PRODUCTS];               // Harga Modal
    public static int[] sellPrices = new int[MAX_PRODUCTS];               // Harga Jual
    public static int[] stocks = new int[MAX_PRODUCTS];                   // jumlah barang di toko
    public static int productCount = 0;                                   // jumlah slot yang terpakai
    public static int nextSku = 1001;                                     // SKU untuk produk baru berikutnya

    // ---------------------------------------------------------------
    // TRANSAKSI PENJUALAN
    // ---------------------------------------------------------------
    // === KONSTRUKSI: ARRAY PARALEL 1 DIMENSI (transaksi) ===
    // APA FUNGSI : satu indeks = satu "baris terjual" (satu produk di dalam satu pembayaran).
    // CARA KERJA : pembayaran dengan 3 produk berbeda membuat 3 baris dengan nomor transaksi SAMA.
    //              Layar Riwayat mengelompokkannya kembali.
    public static int[] trxNumbers = new int[MAX_TRANSACTION_LINES];          // 1, 1, 1, 2, 3, 3 ...
    public static String[] trxNotaIds = new String[MAX_TRANSACTION_LINES];    // nomor nota, contoh "117330522112026"
    public static String[] trxDateTimes = new String[MAX_TRANSACTION_LINES];  // "22/11/2026, 17.33.05"
    public static int[] trxDayNumbers = new int[MAX_TRANSACTION_LINES];       // nomor hari, dipakai filter periode
    public static int[] trxMonthKeys = new int[MAX_TRANSACTION_LINES];        // 202611 = November 2026
    public static String[] trxProductNames = new String[MAX_TRANSACTION_LINES];
    public static int[] trxQuantities = new int[MAX_TRANSACTION_LINES];
    public static int[] trxRevenues = new int[MAX_TRANSACTION_LINES];         // harga jual x jumlah
    public static int[] trxProfits = new int[MAX_TRANSACTION_LINES];          // (harga jual - modal) x jumlah
    public static String[] trxMethods = new String[MAX_TRANSACTION_LINES];    // "Cash", "QRIS" atau "Transfer"
    public static int[] trxPaidAmounts = new int[MAX_TRANSACTION_LINES];      // uang diterima (untuk kembalian)
    public static int transactionCount = 0;   // jumlah baris tersimpan
    public static int lastTrxNumber = 0;      // nomor pembayaran terakhir

    // ---------------------------------------------------------------
    // LOG PERGERAKAN STOK
    // ---------------------------------------------------------------
    // === KONSTRUKSI: ARRAY PARALEL 1 DIMENSI (log pergerakan) ===
    // APA FUNGSI : mencatat setiap kali stok sebuah produk naik atau turun.
    // CARA KERJA : indeks i di kelima array = satu catatan log yang sama.
    public static String[] moveTimes = new String[MAX_MOVEMENTS];
    public static String[] moveProductNames = new String[MAX_MOVEMENTS];
    public static String[] moveTypes = new String[MAX_MOVEMENTS];     // "Masuk" atau "Keluar"
    public static int[] moveQuantities = new int[MAX_MOVEMENTS];
    public static String[] moveNotes = new String[MAX_MOVEMENTS];     // Keterangan
    public static int movementCount = 0;

    // ---------------------------------------------------------------
    // KERANJANG
    // ---------------------------------------------------------------
    // === KONSTRUKSI: ARRAY PARALEL 1 DIMENSI (keranjang) ===
    // APA FUNGSI : barang yang sedang akan dibeli pelanggan.
    // CARA KERJA : indeks i di kedua array = satu baris keranjang yang sama.
    //              Keranjang tidak disimpan permanen (hanya dipakai selama transaksi berjalan).
    public static String[] cartNames = new String[MAX_CART];
    public static int[] cartQuantities = new int[MAX_CART];
    public static int cartCount = 0;

    // ===============================================================
    // MEMBUKA PENYIMPANAN + MEMULIHKAN SESI
    // ===============================================================

    // APA FUNGSI : dipanggil di awal SETIAP layar. Membuka SharedPreferences satu kali
    //              dan, bila ada sesi masuk yang tersimpan, memuat data akun itu.
    // CARA KERJA : 1) kalau prefs sudah terbuka, tidak perlu apa-apa (return),
    //              2) buka file SharedPreferences, 3) buat akun contoh "admin" bila belum ada akun,
    //              4) baca "loggedInUsername"; jika akunnya masih ada -> muat datanya.
    //              Ini juga menolong saat Android mematikan aplikasi di latar belakang lalu
    //              membuka lagi layar terakhir: data tetap kembali dari penyimpanan.
    public static void ensureLoaded(Context context) {
        if (prefs != null) {
            return;
        }
        prefs = context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);

        if (prefs.getString(KEY_ACCOUNTS, "").isEmpty()) {
            prefs.edit().putString(KEY_ACCOUNTS, "admin" + FIELD_SEP + "1234").apply();   // akun demo
        }

        String savedUser = prefs.getString(KEY_LOGGED_IN, "");
        if (!savedUser.isEmpty() && findAccountIndex(savedUser) != -1) {
            loggedInUser = savedUser;
            loadUserData();
        }
    }

    // ===============================================================
    // AKUN (daftar pengguna)
    // ===============================================================

    // APA FUNGSI : mengubah teks "akun" yang tersimpan menjadi array record.
    // CARA KERJA : kalau teks kosong, hasilnya array kosong (split("") akan menghasilkan 1 isi kosong).
    private static String[] getAccountRecords() {
        String accounts = prefs.getString(KEY_ACCOUNTS, "");
        if (accounts.isEmpty()) {
            return new String[0];
        }
        return accounts.split(RECORD_REGEX, -1);
    }

    // === KONSTRUKSI: PENCARIAN LINEAR + PERULANGAN WHILE ===
    // APA FUNGSI : mencari nomor urut akun dengan nama pengguna tertentu (-1 = tidak ada).
    // CARA KERJA : periksa akun satu per satu. trim() + equalsIgnoreCase() membuat
    //              "Budi " dan "budi" dianggap SAMA. Berhenti begitu ketemu.
    public static int findAccountIndex(String username) {
        String[] records = getAccountRecords();
        String target = username.trim();
        int i = 0;
        int found = -1;
        while (i < records.length && found == -1) {
            String[] fields = records[i].split(FIELD_REGEX, -1);
            if (fields.length >= 2 && fields[0].trim().equalsIgnoreCase(target)) {
                found = i;
            }
            i++;
        }
        return found;
    }

    // APA FUNGSI : apakah nama pengguna ini sudah dipakai?
    public static boolean usernameExists(String username) {
        return findAccountIndex(username) != -1;
    }

    // APA FUNGSI : memeriksa username + password saat login.
    // CARA KERJA : cari akunnya, lalu bandingkan password dengan equals() (huruf besar/kecil berpengaruh).
    public static boolean checkPassword(String username, String password) {
        int index = findAccountIndex(username);
        if (index == -1) {
            return false;
        }
        String[] fields = getAccountRecords()[index].split(FIELD_REGEX, -1);
        return fields[1].equals(password);
    }

    // APA FUNGSI : menyimpan akun baru secara permanen.
    // CARA KERJA : tambahkan "username||password" di belakang daftar akun lalu tulis ke SharedPreferences.
    //              Akun baru mulai dengan data KOSONG karena kuncinya memakai nama pengguna sendiri.
    public static void registerAccount(String username, String password) {
        String accounts = prefs.getString(KEY_ACCOUNTS, "");
        String newRecord = username.trim() + FIELD_SEP + password;
        if (accounts.isEmpty()) {
            accounts = newRecord;
        } else {
            accounts = accounts + RECORD_SEP + newRecord;
        }
        prefs.edit().putString(KEY_ACCOUNTS, accounts).apply();
    }

    // APA FUNGSI : mulai sesi untuk satu akun (dipanggil setelah login / daftar berhasil).
    // CARA KERJA : 1) kosongkan data akun sebelumnya di RAM, 2) catat nama pengguna (huruf kecil
    //              supaya kunci selalu sama), 3) simpan "loggedInUsername" -> login otomatis di
    //              pembukaan aplikasi berikutnya, 4) muat data akun ini dari penyimpanan.
    public static void loginUser(String username) {
        clearRuntimeData();
        loggedInUser = username.trim().toLowerCase();
        prefs.edit().putString(KEY_LOGGED_IN, loggedInUser).apply();
        loadUserData();
    }

    // APA FUNGSI : keluar akun (tombol "Keluar Akun").
    // CARA KERJA : hapus "loggedInUsername" dari penyimpanan supaya tidak login otomatis lagi,
    //              lalu kosongkan data di RAM. Data permanen akun TIDAK dihapus.
    public static void logoutUser() {
        prefs.edit().remove(KEY_LOGGED_IN).apply();
        loggedInUser = "";
        clearRuntimeData();
    }

    // APA FUNGSI : mengosongkan semua data di RAM (bukan di penyimpanan permanen).
    // CARA KERJA : cukup mengembalikan semua penghitung ke 0; isi lama array akan tertimpa nanti.
    private static void clearRuntimeData() {
        productCount = 0;
        nextSku = 1001;
        transactionCount = 0;
        lastTrxNumber = 0;
        movementCount = 0;
        cartCount = 0;
        qrisImageUri = "";
    }

    // ===============================================================
    // MENYIMPAN KE SharedPreferences (otomatis dipanggil saat data berubah)
    // ===============================================================

    // APA FUNGSI : membuat nama kunci khusus akun yang sedang masuk.
    // CARA KERJA : "user_" + nama pengguna + "_" + jenis data. Contoh: "user_budi_products".
    //              Karena awalan berbeda untuk tiap akun, data antar toko TIDAK pernah tercampur.
    private static String keyFor(String suffix) {
        return "user_" + loggedInUser + "_" + suffix;
    }

    // APA FUNGSI : membuang karakter pemisah dari teks buatan pengguna.
    // CARA KERJA : "|" dan ";" diganti spasi supaya tidak merusak format penyimpanan.
    private static String cleanText(String text) {
        if (text == null) {
            return "";
        }
        return text.replace("|", " ").replace(";", " ");
    }

    // Alamat gambar (uri) kadang mengandung ";" atau "|" -> diganti kode persen yang aman
    private static String cleanUri(String uri) {
        if (uri == null) {
            return "";
        }
        return uri.replace("|", "%7C").replace(";", "%3B");
    }

    // APA FUNGSI : menyimpan semua produk + penghitung (nextSku).
    // CARA KERJA : perulangan for membuat satu teks record per produk, disambung dengan ";;",
    //              lalu seluruh teks ditulis dengan putString(...).apply().
    public static void saveProducts() {
        if (prefs == null || loggedInUser.isEmpty()) {
            return;
        }
        String text = "";
        for (int i = 0; i < productCount; i++) {
            String record = cleanText(productNames[i]) + FIELD_SEP + cleanText(productCategories[i])
                    + FIELD_SEP + cleanText(productEmojis[i]) + FIELD_SEP + cleanUri(productImageUris[i])
                    + FIELD_SEP + productSkus[i] + FIELD_SEP + costPrices[i]
                    + FIELD_SEP + sellPrices[i] + FIELD_SEP + stocks[i];
            if (i > 0) {
                text = text + RECORD_SEP;
            }
            text = text + record;
        }
        prefs.edit().putString(keyFor("products"), text).apply();
        saveCounters();
    }

    // APA FUNGSI : menyimpan seluruh log pergerakan stok.
    public static void saveMovements() {
        if (prefs == null || loggedInUser.isEmpty()) {
            return;
        }
        String text = "";
        for (int i = 0; i < movementCount; i++) {
            String record = cleanText(moveTimes[i]) + FIELD_SEP + cleanText(moveProductNames[i])
                    + FIELD_SEP + moveTypes[i] + FIELD_SEP + moveQuantities[i]
                    + FIELD_SEP + cleanText(moveNotes[i]);
            if (i > 0) {
                text = text + RECORD_SEP;
            }
            text = text + record;
        }
        prefs.edit().putString(keyFor("movements"), text).apply();
    }

    // APA FUNGSI : menyimpan seluruh baris transaksi penjualan + penghitung (lastTrxNumber).
    public static void saveTransactions() {
        if (prefs == null || loggedInUser.isEmpty()) {
            return;
        }
        String text = "";
        for (int i = 0; i < transactionCount; i++) {
            String record = trxNumbers[i] + FIELD_SEP + trxNotaIds[i] + FIELD_SEP + cleanText(trxDateTimes[i])
                    + FIELD_SEP + trxDayNumbers[i] + FIELD_SEP + trxMonthKeys[i]
                    + FIELD_SEP + cleanText(trxProductNames[i]) + FIELD_SEP + trxQuantities[i]
                    + FIELD_SEP + trxRevenues[i] + FIELD_SEP + trxProfits[i]
                    + FIELD_SEP + trxMethods[i] + FIELD_SEP + trxPaidAmounts[i];
            if (i > 0) {
                text = text + RECORD_SEP;
            }
            text = text + record;
        }
        prefs.edit().putString(keyFor("transactions"), text).apply();
        saveCounters();
    }

    // APA FUNGSI : menyimpan dua penghitung: SKU berikutnya dan nomor transaksi terakhir.
    private static void saveCounters() {
        prefs.edit().putString(keyFor("counters"), nextSku + FIELD_SEP + lastTrxNumber).apply();
    }

    // APA FUNGSI : menyimpan / menghapus alamat gambar QRIS toko ini.
    // CARA KERJA : ubah variabel qrisImageUri lalu tulis ke kunci "user_<nama>_qris_uri".
    public static void setQrisImageUri(String uri) {
        qrisImageUri = uri;
        if (prefs != null && !loggedInUser.isEmpty()) {
            prefs.edit().putString(keyFor("qris_uri"), cleanUri(uri)).apply();
        }
    }

    // ===============================================================
    // MEMUAT DARI SharedPreferences (otomatis saat aplikasi / akun dibuka)
    // ===============================================================

    // APA FUNGSI : mengubah teks angka menjadi int; jika rusak hasilnya 0.
    // CARA KERJA : Integer.parseInt dibungkus try-catch supaya data rusak tidak membuat aplikasi crash.
    private static int toNumber(String text) {
        try {
            return Integer.parseInt(text.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    // APA FUNGSI : memuat semua data milik akun yang sedang masuk ke dalam array di RAM.
    // CARA KERJA : untuk tiap jenis data: 1) baca teks dari SharedPreferences, 2) kalau kosong
    //              berarti belum ada data, 3) split(";;") -> daftar record, 4) perulangan for:
    //              split("||") -> isian, lalu isi array pada indeks yang sama (array paralel).
    private static void loadUserData() {
        // --- penghitung ---
        String[] counters = prefs.getString(keyFor("counters"), "").split(FIELD_REGEX, -1);
        if (counters.length >= 2) {
            nextSku = toNumber(counters[0]);
            lastTrxNumber = toNumber(counters[1]);
        }

        // --- produk ---
        String productText = prefs.getString(keyFor("products"), "");
        if (!productText.isEmpty()) {
            String[] records = productText.split(RECORD_REGEX, -1);
            for (int i = 0; i < records.length && productCount < MAX_PRODUCTS; i++) {
                String[] f = records[i].split(FIELD_REGEX, -1);
                if (f.length >= 8) {
                    productNames[productCount] = f[0];
                    productCategories[productCount] = f[1];
                    productEmojis[productCount] = f[2];
                    productImageUris[productCount] = f[3];
                    productSkus[productCount] = toNumber(f[4]);
                    costPrices[productCount] = toNumber(f[5]);
                    sellPrices[productCount] = toNumber(f[6]);
                    stocks[productCount] = toNumber(f[7]);
                    productCount++;
                }
            }
        }

        // --- log pergerakan ---
        String moveText = prefs.getString(keyFor("movements"), "");
        if (!moveText.isEmpty()) {
            String[] records = moveText.split(RECORD_REGEX, -1);
            for (int i = 0; i < records.length && movementCount < MAX_MOVEMENTS; i++) {
                String[] f = records[i].split(FIELD_REGEX, -1);
                if (f.length >= 5) {
                    moveTimes[movementCount] = f[0];
                    moveProductNames[movementCount] = f[1];
                    moveTypes[movementCount] = f[2];
                    moveQuantities[movementCount] = toNumber(f[3]);
                    moveNotes[movementCount] = f[4];
                    movementCount++;
                }
            }
        }

        // --- transaksi ---
        String trxText = prefs.getString(keyFor("transactions"), "");
        if (!trxText.isEmpty()) {
            String[] records = trxText.split(RECORD_REGEX, -1);
            for (int i = 0; i < records.length && transactionCount < MAX_TRANSACTION_LINES; i++) {
                String[] f = records[i].split(FIELD_REGEX, -1);
                if (f.length >= 11) {
                    trxNumbers[transactionCount] = toNumber(f[0]);
                    trxNotaIds[transactionCount] = f[1];
                    trxDateTimes[transactionCount] = f[2];
                    trxDayNumbers[transactionCount] = toNumber(f[3]);
                    trxMonthKeys[transactionCount] = toNumber(f[4]);
                    trxProductNames[transactionCount] = f[5];
                    trxQuantities[transactionCount] = toNumber(f[6]);
                    trxRevenues[transactionCount] = toNumber(f[7]);
                    trxProfits[transactionCount] = toNumber(f[8]);
                    trxMethods[transactionCount] = f[9];
                    trxPaidAmounts[transactionCount] = toNumber(f[10]);
                    transactionCount++;
                }
            }
        }

        // --- gambar QRIS ---
        qrisImageUri = prefs.getString(keyFor("qris_uri"), "");
    }

    // ===============================================================
    // METODE PRODUK
    // ===============================================================

    // APA FUNGSI : menambah produk BARU di slot kosong berikutnya, lalu menyimpannya permanen.
    // CARA KERJA : 1) cek masih ada tempat, 2) tulis nilai ke setiap array pada indeks "productCount",
    //              3) geser productCount satu langkah, 4) saveProducts().
    //              Hasilnya indeks produk baru, atau -1 jika penuh.
    public static int addProduct(String name, String category, String emoji, String imageUri,
                                 int cost, int sell, int stock) {
        // === KONSTRUKSI: IF-ELSE === (array penuh tidak bisa menerima produk lagi)
        if (productCount >= MAX_PRODUCTS) {
            return -1;
        }
        int index = productCount;
        productNames[index] = name;
        productCategories[index] = category;
        productEmojis[index] = emoji;
        productImageUris[index] = imageUri;
        productSkus[index] = nextSku;
        costPrices[index] = cost;
        sellPrices[index] = sell;
        stocks[index] = stock;
        nextSku++;
        productCount++;
        saveProducts();
        return index;
    }

    // APA FUNGSI : mengubah produk yang SUDAH ada (popup Edit), lalu menyimpan.
    // CARA KERJA : menimpa nilai array pada indeks itu saja. SKU tidak pernah berubah.
    public static void updateProduct(int index, String name, String category, String emoji,
                                     String imageUri, int cost, int sell, int stock) {
        productNames[index] = name;
        productCategories[index] = category;
        productEmojis[index] = emoji;
        productImageUris[index] = imageUri;
        costPrices[index] = cost;
        sellPrices[index] = sell;
        stocks[index] = stock;
        saveProducts();
    }

    // === KONSTRUKSI: PERULANGAN FOR ===
    // APA FUNGSI : menghapus produk nomor "index".
    // CARA KERJA : 1) keluarkan produk itu dari keranjang, 2) geser semua produk setelahnya satu
    //              langkah ke kiri (menutup lubang) di SEMUA array, 3) kurangi productCount, 4) simpan.
    public static void deleteProduct(int index) {
        removeFromCart(productNames[index]);

        for (int i = index; i < productCount - 1; i++) {
            productNames[i] = productNames[i + 1];
            productCategories[i] = productCategories[i + 1];
            productEmojis[i] = productEmojis[i + 1];
            productImageUris[i] = productImageUris[i + 1];
            productSkus[i] = productSkus[i + 1];
            costPrices[i] = costPrices[i + 1];
            sellPrices[i] = sellPrices[i + 1];
            stocks[i] = stocks[i + 1];
        }
        productCount--;
        saveProducts();
    }

    // === KONSTRUKSI: PERULANGAN FOR ===
    // APA FUNGSI : saat produk DIGANTI NAMA, nama lama di keranjang / riwayat / log ikut diganti.
    // CARA KERJA : telusuri tiga array nama, ganti setiap nama lama dengan nama baru, lalu simpan.
    public static void renameProductReferences(String oldName, String newName) {
        for (int i = 0; i < cartCount; i++) {
            if (cartNames[i].equalsIgnoreCase(oldName)) {
                cartNames[i] = newName;
            }
        }
        for (int i = 0; i < transactionCount; i++) {
            if (trxProductNames[i].equalsIgnoreCase(oldName)) {
                trxProductNames[i] = newName;
            }
        }
        for (int i = 0; i < movementCount; i++) {
            if (moveProductNames[i].equalsIgnoreCase(oldName)) {
                moveProductNames[i] = newName;
            }
        }
        saveTransactions();
        saveMovements();
    }

    // ===============================================================
    // METODE TRANSAKSI
    // ===============================================================

    // APA FUNGSI : memberi nomor pembayaran berikutnya (1, 2, 3, ...) dan menyimpannya.
    public static int nextTransactionNumber() {
        lastTrxNumber++;
        saveCounters();
        return lastTrxNumber;
    }

    // APA FUNGSI : menyimpan SATU baris terjual ke array transaksi, lalu menyimpan permanen.
    // CARA KERJA : tulis semua nilai pada indeks "transactionCount", geser penghitung, saveTransactions().
    //              Hasil false jika array sudah penuh.
    public static boolean addTransactionLine(int trxNo, String notaId, String dateTime, int dayNumber, int monthKey,
                                             String productName, int qty, int revenue, int profit,
                                             String method, int paidAmount) {
        if (transactionCount >= MAX_TRANSACTION_LINES) {
            return false;
        }
        trxNumbers[transactionCount] = trxNo;
        trxNotaIds[transactionCount] = notaId;
        trxDateTimes[transactionCount] = dateTime;
        trxDayNumbers[transactionCount] = dayNumber;
        trxMonthKeys[transactionCount] = monthKey;
        trxProductNames[transactionCount] = productName;
        trxQuantities[transactionCount] = qty;
        trxRevenues[transactionCount] = revenue;
        trxProfits[transactionCount] = profit;
        trxMethods[transactionCount] = method;
        trxPaidAmounts[transactionCount] = paidAmount;
        transactionCount++;
        saveTransactions();
        return true;
    }

    // ===============================================================
    // METODE LOG PERGERAKAN STOK
    // ===============================================================

    // APA FUNGSI : menulis satu baris di "Log pergerakan", lalu menyimpan permanen.
    // CARA KERJA : tulis kelima nilai pada indeks "movementCount", geser penghitung, saveMovements().
    public static boolean addMovement(String time, String productName, String type, int qty, String note) {
        if (movementCount >= MAX_MOVEMENTS) {
            return false;
        }
        moveTimes[movementCount] = time;
        moveProductNames[movementCount] = productName;
        moveTypes[movementCount] = type;
        moveQuantities[movementCount] = qty;
        moveNotes[movementCount] = note;
        movementCount++;
        saveMovements();
        return true;
    }

    // ===============================================================
    // METODE KERANJANG
    // ===============================================================

    // === KONSTRUKSI: PERULANGAN WHILE ===
    // APA FUNGSI : mencari posisi sebuah produk di keranjang (-1 = tidak ada di keranjang).
    // CARA KERJA : periksa baris keranjang satu per satu; boleh berhenti lebih awal jika sudah ketemu,
    //              dan kita tidak tahu berapa putaran yang diperlukan, jadi "while" lebih cocok daripada "for".
    public static int findCartPosition(String name) {
        int i = 0;
        int found = -1;
        while (i < cartCount && found == -1) {
            if (cartNames[i].equalsIgnoreCase(name)) {
                found = i;
            }
            i++;
        }
        return found;
    }

    // APA FUNGSI : memasukkan "qty" buah produk ke keranjang. Hasil false jika keranjang penuh.
    // CARA KERJA : jika produk sudah ada, tambah jumlahnya saja; jika belum, pakai baris kosong berikutnya.
    public static boolean addCartItem(String name, int qty) {
        int position = findCartPosition(name);

        if (position >= 0) {
            cartQuantities[position] = cartQuantities[position] + qty;
            return true;
        }
        if (cartCount >= MAX_CART) {
            return false;
        }
        cartNames[cartCount] = name;
        cartQuantities[cartCount] = qty;
        cartCount++;
        return true;
    }

    // APA FUNGSI : mengurangi SATU buah dari keranjang. Jika tinggal satu, barisnya dihapus.
    // CARA KERJA : 1) cari barisnya, 2) jumlah - 1, 3) jika jumlah jadi 0, geser semua baris
    //              sesudahnya satu langkah ke kiri untuk menutup lubang, lalu keranjang diperpendek.
    public static void reduceCartItem(String name) {
        int position = findCartPosition(name);
        if (position == -1) {
            return;
        }

        cartQuantities[position] = cartQuantities[position] - 1;

        if (cartQuantities[position] <= 0) {
            // === KONSTRUKSI: PERULANGAN FOR ===
            // Jumlah baris yang harus digeser sudah pasti, jadi "for" paling cocok.
            for (int i = position; i < cartCount - 1; i++) {
                cartNames[i] = cartNames[i + 1];
                cartQuantities[i] = cartQuantities[i + 1];
            }
            cartCount--;
        }
    }

    // APA FUNGSI : menghapus seluruh baris sebuah produk dari keranjang (dipakai saat produk dihapus).
    // CARA KERJA : selama produk itu masih ada di keranjang, kurangi satu buah demi satu buah.
    public static void removeFromCart(String name) {
        while (findCartPosition(name) != -1) {
            reduceCartItem(name);
        }
    }

    // APA FUNGSI : mengosongkan keranjang.
    // CARA KERJA : cukup penghitung kembali ke 0; nilai lama akan tertimpa kemudian.
    public static void clearCart() {
        cartCount = 0;
    }
}
