package com.example.warungpintar.data;

import android.content.Context;
import android.content.SharedPreferences;
import com.example.warungpintar.util.SyncManager;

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
 *   Contoh produk: "Teh Botol||Minuman||🧃||||1001||3500||5000||24;;Gula||Dapur||...
 *   Dibaca kembali memakai String.split() dan perulangan for.
 *
 * Semua uang (harga, modal, omzet, laba, uang diterima) dan semua jumlah barang memakai tipe "long"
 * supaya pedagang bisa memasukkan angka sangat besar (jutaan sampai triliunan Rupiah) tanpa "int overflow".
 */
public class DataStore {

    // ---------------------------------------------------------------
    // KAPASITAS AWAL ARRAY (BUKAN BATAS MAKSIMUM!)
    // ---------------------------------------------------------------
    // APA FUNGSI : ukuran awal tiap kelompok array.
    // CARA KERJA : array di Java tidak bisa membesar sendiri. Karena itu, setiap kali jumlah data sudah
    //              menyentuh panjang array, method grow...() di bawah membuat array BARU berukuran 2x lipat
    //              lalu menyalin isi lama dengan perulangan for. Jadi pengguna tidak pernah terblokir "penuh".
    public static final int INITIAL_CAPACITY = 500;   // kapasitas awal produk, baris transaksi, log stok
    public static final int INITIAL_CART_CAPACITY = 50;   // kapasitas awal keranjang (juga membesar otomatis)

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
    //              Harga dan stok bertipe long (bilangan bulat 64-bit).
    public static String[] productNames = new String[INITIAL_CAPACITY];
    public static String[] productCategories = new String[INITIAL_CAPACITY];  // Makanan, Minuman, Dapur, Lainnya
    public static String[] productEmojis = new String[INITIAL_CAPACITY];      // contoh "🍜"
    public static String[] productImageUris = new String[INITIAL_CAPACITY];   // foto galeri (uri.toString()) atau ""
    public static int[] productSkus = new int[INITIAL_CAPACITY];              // 1001, 1002, ...
    public static long[] costPrices = new long[INITIAL_CAPACITY];             // Harga Modal
    public static long[] sellPrices = new long[INITIAL_CAPACITY];             // Harga Jual
    public static long[] stocks = new long[INITIAL_CAPACITY];                 // jumlah barang di toko
    public static int productCount = 0;                                       // jumlah slot yang terpakai
    public static int nextSku = 1001;                                         // SKU untuk produk baru berikutnya

    // ---------------------------------------------------------------
    // TRANSAKSI PENJUALAN
    // ---------------------------------------------------------------
    // === KONSTRUKSI: ARRAY PARALEL 1 DIMENSI (transaksi) ===
    // APA FUNGSI : satu indeks = satu "baris terjual" (satu produk di dalam satu pembayaran).
    // CARA KERJA : pembayaran dengan 3 produk berbeda membuat 3 baris dengan nomor transaksi SAMA.
    //              Layar Riwayat mengelompokkannya kembali.
    public static int[] trxNumbers = new int[INITIAL_CAPACITY];          // 1, 1, 1, 2, 3, 3 ...
    public static String[] trxNotaIds = new String[INITIAL_CAPACITY];    // nomor nota, contoh "117330522112026"
    public static String[] trxDateTimes = new String[INITIAL_CAPACITY];  // "22/11/2026, 17.33.05"
    public static int[] trxDayNumbers = new int[INITIAL_CAPACITY];       // nomor hari, dipakai filter periode + grafik
    public static int[] trxMonthKeys = new int[INITIAL_CAPACITY];        // 202611 = November 2026
    public static String[] trxProductNames = new String[INITIAL_CAPACITY];
    public static long[] trxQuantities = new long[INITIAL_CAPACITY];
    public static long[] trxRevenues = new long[INITIAL_CAPACITY];       // harga jual x jumlah (omzet)
    public static long[] trxProfits = new long[INITIAL_CAPACITY];        // (harga jual - modal) x jumlah (laba)
    public static String[] trxMethods = new String[INITIAL_CAPACITY];    // "Cash", "QRIS" atau "Transfer"
    public static long[] trxPaidAmounts = new long[INITIAL_CAPACITY];    // uang diterima (untuk kembalian)
    public static int transactionCount = 0;   // jumlah baris tersimpan
    public static int lastTrxNumber = 0;      // nomor pembayaran terakhir

    // ---------------------------------------------------------------
    // LOG PERGERAKAN STOK
    // ---------------------------------------------------------------
    // === KONSTRUKSI: ARRAY PARALEL 1 DIMENSI (log pergerakan) ===
    // APA FUNGSI : mencatat setiap kali stok sebuah produk naik atau turun.
    // CARA KERJA : indeks i di kelima array = satu catatan log yang sama.
    public static String[] moveTimes = new String[INITIAL_CAPACITY];
    public static String[] moveProductNames = new String[INITIAL_CAPACITY];
    public static String[] moveTypes = new String[INITIAL_CAPACITY];     // "Masuk" atau "Keluar"
    public static long[] moveQuantities = new long[INITIAL_CAPACITY];
    public static String[] moveNotes = new String[INITIAL_CAPACITY];     // Keterangan
    public static int movementCount = 0;

    // ---------------------------------------------------------------
    // KERANJANG
    // ---------------------------------------------------------------
    // === KONSTRUKSI: ARRAY PARALEL 1 DIMENSI (keranjang) ===
    // APA FUNGSI : barang yang sedang akan dibeli pelanggan.
    // CARA KERJA : indeks i di kedua array = satu baris keranjang yang sama.
    //              Keranjang tidak disimpan permanen (hanya dipakai selama transaksi berjalan).
    //              Jumlah per barang dibatasi HANYA oleh stok barang itu (diperiksa di CashierActivity).
    public static String[] cartNames = new String[INITIAL_CART_CAPACITY];
    public static long[] cartQuantities = new long[INITIAL_CART_CAPACITY];
    public static int cartCount = 0;

    // ===============================================================
    // MEMPERBESAR ARRAY OTOMATIS (menggandakan ukuran, tanpa kehilangan data)
    // ===============================================================

    // === KONSTRUKSI: PERULANGAN FOR (menyalin array) ===
    // APA FUNGSI : menggandakan ukuran SEMUA array produk ketika sudah penuh.
    // CARA KERJA : 1) buat array baru berukuran 2x panjang lama, 2) perulangan for menyalin isi lama
    //              indeks demi indeks ke array baru (indeks yang sama = produk yang sama, jadi array paralel
    //              tetap sejajar), 3) variabel array lama diarahkan ke array baru. Array lama dibuang Java otomatis.
    private static void growProductArrays() {
        int newSize = productNames.length * 2;
        String[] newNames = new String[newSize];
        String[] newCategories = new String[newSize];
        String[] newEmojis = new String[newSize];
        String[] newImages = new String[newSize];
        int[] newSkus = new int[newSize];
        long[] newCosts = new long[newSize];
        long[] newSells = new long[newSize];
        long[] newStocks = new long[newSize];

        for (int i = 0; i < productCount; i++) {
            newNames[i] = productNames[i];
            newCategories[i] = productCategories[i];
            newEmojis[i] = productEmojis[i];
            newImages[i] = productImageUris[i];
            newSkus[i] = productSkus[i];
            newCosts[i] = costPrices[i];
            newSells[i] = sellPrices[i];
            newStocks[i] = stocks[i];
        }

        productNames = newNames;
        productCategories = newCategories;
        productEmojis = newEmojis;
        productImageUris = newImages;
        productSkus = newSkus;
        costPrices = newCosts;
        sellPrices = newSells;
        stocks = newStocks;
    }

    // APA FUNGSI : dipanggil SEBELUM menambah satu produk. Jika productCount sudah menyentuh panjang array, perbesar dulu.
    // CARA KERJA : "while" (bukan "if") supaya tetap aman walau satu kali penggandaan belum cukup.
    private static void ensureProductCapacity() {
        while (productCount >= productNames.length) {
            growProductArrays();
        }
    }

    // APA FUNGSI : menggandakan semua array baris transaksi (11 array paralel). Cara kerjanya sama dengan growProductArrays().
    private static void growTransactionArrays() {
        int newSize = trxNumbers.length * 2;
        int[] newNumbers = new int[newSize];
        String[] newNotaIds = new String[newSize];
        String[] newDateTimes = new String[newSize];
        int[] newDays = new int[newSize];
        int[] newMonths = new int[newSize];
        String[] newProducts = new String[newSize];
        long[] newQuantities = new long[newSize];
        long[] newRevenues = new long[newSize];
        long[] newProfits = new long[newSize];
        String[] newMethods = new String[newSize];
        long[] newPaid = new long[newSize];

        for (int i = 0; i < transactionCount; i++) {
            newNumbers[i] = trxNumbers[i];
            newNotaIds[i] = trxNotaIds[i];
            newDateTimes[i] = trxDateTimes[i];
            newDays[i] = trxDayNumbers[i];
            newMonths[i] = trxMonthKeys[i];
            newProducts[i] = trxProductNames[i];
            newQuantities[i] = trxQuantities[i];
            newRevenues[i] = trxRevenues[i];
            newProfits[i] = trxProfits[i];
            newMethods[i] = trxMethods[i];
            newPaid[i] = trxPaidAmounts[i];
        }

        trxNumbers = newNumbers;
        trxNotaIds = newNotaIds;
        trxDateTimes = newDateTimes;
        trxDayNumbers = newDays;
        trxMonthKeys = newMonths;
        trxProductNames = newProducts;
        trxQuantities = newQuantities;
        trxRevenues = newRevenues;
        trxProfits = newProfits;
        trxMethods = newMethods;
        trxPaidAmounts = newPaid;
    }

    // APA FUNGSI : memastikan masih ada tempat untuk satu baris transaksi lagi (perbesar bila penuh).
    private static void ensureTransactionCapacity() {
        while (transactionCount >= trxNumbers.length) {
            growTransactionArrays();
        }
    }

    // APA FUNGSI : menggandakan kelima array log pergerakan stok. Cara kerjanya sama dengan growProductArrays().
    private static void growMovementArrays() {
        int newSize = moveTimes.length * 2;
        String[] newTimes = new String[newSize];
        String[] newNames = new String[newSize];
        String[] newTypes = new String[newSize];
        long[] newQuantities = new long[newSize];
        String[] newNotes = new String[newSize];

        for (int i = 0; i < movementCount; i++) {
            newTimes[i] = moveTimes[i];
            newNames[i] = moveProductNames[i];
            newTypes[i] = moveTypes[i];
            newQuantities[i] = moveQuantities[i];
            newNotes[i] = moveNotes[i];
        }

        moveTimes = newTimes;
        moveProductNames = newNames;
        moveTypes = newTypes;
        moveQuantities = newQuantities;
        moveNotes = newNotes;
    }

    // APA FUNGSI : memastikan masih ada tempat untuk satu catatan log lagi (perbesar bila penuh).
    private static void ensureMovementCapacity() {
        while (movementCount >= moveTimes.length) {
            growMovementArrays();
        }
    }

    // APA FUNGSI : menggandakan kedua array keranjang. Cara kerjanya sama dengan growProductArrays().
    private static void growCartArrays() {
        int newSize = cartNames.length * 2;
        String[] newNames = new String[newSize];
        long[] newQuantities = new long[newSize];

        for (int i = 0; i < cartCount; i++) {
            newNames[i] = cartNames[i];
            newQuantities[i] = cartQuantities[i];
        }

        cartNames = newNames;
        cartQuantities = newQuantities;
    }

    // APA FUNGSI : memastikan masih ada baris kosong di keranjang (perbesar bila penuh).
    private static void ensureCartCapacity() {
        while (cartCount >= cartNames.length) {
            growCartArrays();
        }
    }

    // ===============================================================
    // MEMBUKA PENYIMPANAN + MEMULIHKAN SESI
    // ===============================================================

    // APA FUNGSI : dipanggil di awal SETIAP layar. Membuka SharedPreferences satu kali
    //              dan, bila ada sesi masuk yang tersimpan, memuat data akun itu.
    // CARA KERJA : 1) kalau prefs sudah terbuka, tidak perlu apa-apa (return),
    //              2) buka file SharedPreferences,
    //              3) baca "loggedInUsername"; jika akunnya masih ada -> muat datanya.
    //              Ini juga menolong saat Android mematikan aplikasi di latar belakang lalu
    //              membuka lagi layar terakhir: data tetap kembali dari penyimpanan.
    public static void ensureLoaded(Context context) {
        if (prefs != null) {
            return;
        }
        prefs = context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);

        String savedUser = prefs.getString(KEY_LOGGED_IN, "");
        if (!savedUser.isEmpty() && !prefs.getString("auth_token", "").isEmpty()) {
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

    // APA FUNGSI : apakah sudah ada minimal SATU akun terdaftar di HP ini?
    // CARA KERJA : LoginActivity memakainya: kalau belum ada akun sama sekali, layar langsung dibuka
    //              pada tab "Buat Akun Baru" supaya pedagang baru bisa mendaftar tokonya.
    public static boolean hasAnyAccount() {
        return getAccountRecords().length > 0;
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




    // APA FUNGSI : keluar akun (tombol "Keluar Akun").
    // CARA KERJA : hapus "loggedInUsername" dari penyimpanan supaya tidak login otomatis lagi,
    //              lalu kosongkan data di RAM. Data permanen akun TIDAK dihapus.
    public static void logoutUser() {
        prefs.edit().remove(KEY_LOGGED_IN).apply();
        SyncManager.signOut();   // beri tahu server + hapus token Bearer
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

    // === KONSTRUKSI: PERULANGAN FOR + StringBuilder ===
    // APA FUNGSI : menyimpan semua produk + penghitung (nextSku).
    // CARA KERJA : perulangan for membuat satu teks record per produk, disambung dengan ";;",
    //              lalu seluruh teks ditulis dengan putString(...).apply().
    //              Teks disusun di StringBuilder (= "kertas coretan" teks): menambah teks di ujungnya TANPA
    //              menyalin ulang seluruh isi. Kalau memakai "text = text + record" untuk ribuan data,
    //              setiap putaran menyalin ulang semuanya sehingga aplikasi menjadi sangat lambat.
    public static void saveProducts() {
        if (prefs == null || loggedInUser.isEmpty()) {
            return;
        }
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < productCount; i++) {
            if (i > 0) {
                text.append(RECORD_SEP);
            }
            text.append(cleanText(productNames[i])).append(FIELD_SEP)
                    .append(cleanText(productCategories[i])).append(FIELD_SEP)
                    .append(cleanText(productEmojis[i])).append(FIELD_SEP)
                    .append(cleanUri(productImageUris[i])).append(FIELD_SEP)
                    .append(productSkus[i]).append(FIELD_SEP)
                    .append(costPrices[i]).append(FIELD_SEP)
                    .append(sellPrices[i]).append(FIELD_SEP)
                    .append(stocks[i]);
        }
        prefs.edit().putString(keyFor("products"), text.toString()).apply();
        saveCounters();
    }

    // APA FUNGSI : menyimpan seluruh log pergerakan stok. Cara kerjanya sama dengan saveProducts().
    public static void saveMovements() {
        if (prefs == null || loggedInUser.isEmpty()) {
            return;
        }
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < movementCount; i++) {
            if (i > 0) {
                text.append(RECORD_SEP);
            }
            text.append(cleanText(moveTimes[i])).append(FIELD_SEP)
                    .append(cleanText(moveProductNames[i])).append(FIELD_SEP)
                    .append(moveTypes[i]).append(FIELD_SEP)
                    .append(moveQuantities[i]).append(FIELD_SEP)
                    .append(cleanText(moveNotes[i]));
        }
        prefs.edit().putString(keyFor("movements"), text.toString()).apply();
    }

    // APA FUNGSI : menyimpan seluruh baris transaksi penjualan + penghitung (lastTrxNumber).
    public static void saveTransactions() {
        if (prefs == null || loggedInUser.isEmpty()) {
            return;
        }
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < transactionCount; i++) {
            if (i > 0) {
                text.append(RECORD_SEP);
            }
            text.append(trxNumbers[i]).append(FIELD_SEP)
                    .append(trxNotaIds[i]).append(FIELD_SEP)
                    .append(cleanText(trxDateTimes[i])).append(FIELD_SEP)
                    .append(trxDayNumbers[i]).append(FIELD_SEP)
                    .append(trxMonthKeys[i]).append(FIELD_SEP)
                    .append(cleanText(trxProductNames[i])).append(FIELD_SEP)
                    .append(trxQuantities[i]).append(FIELD_SEP)
                    .append(trxRevenues[i]).append(FIELD_SEP)
                    .append(trxProfits[i]).append(FIELD_SEP)
                    .append(trxMethods[i]).append(FIELD_SEP)
                    .append(trxPaidAmounts[i]);
        }
        prefs.edit().putString(keyFor("transactions"), text.toString()).apply();
        saveCounters();
    }

    // APA FUNGSI : menyimpan dua penghitung: SKU berikutnya dan nomor transaksi terakhir.
    private static void saveCounters() {
        if (!isBulk) { SyncManager.requestSync(); }   // data berubah -> sinkron (tarik dulu, baru kirim)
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

    // === KONSTRUKSI: try-catch ===
    // APA FUNGSI : mengubah teks angka menjadi long; jika rusak hasilnya 0.
    // CARA KERJA : Long.parseLong dibungkus try-catch supaya data rusak tidak membuat aplikasi crash.
    //              Data lama (rev5) yang tersimpan sebagai angka biasa tetap terbaca benar,
    //              karena angka int selalu muat di dalam long.
    private static long toNumber(String text) {
        try {
            return Long.parseLong(text.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    // APA FUNGSI : seperti toNumber, tetapi hasilnya int (untuk SKU, nomor hari, dan nomor transaksi yang kecil).
    private static int toSmallNumber(String text) {
        return (int) toNumber(text);
    }

    // APA FUNGSI : memuat semua data milik akun yang sedang masuk ke dalam array di RAM.
    // CARA KERJA : untuk tiap jenis data: 1) baca teks dari SharedPreferences, 2) kalau kosong
    //              berarti belum ada data, 3) split(";;") -> daftar record, 4) perulangan for:
    //              split("||") -> isian, lalu isi array pada indeks yang sama (array paralel).
    //              Sebelum mengisi satu baris, ensure...Capacity() memperbesar array bila perlu,
    //              sehingga data sebanyak apa pun tetap termuat.
    private static void loadUserData() {
        // --- penghitung ---
        String[] counters = prefs.getString(keyFor("counters"), "").split(FIELD_REGEX, -1);
        if (counters.length >= 2) {
            nextSku = toSmallNumber(counters[0]);
            lastTrxNumber = toSmallNumber(counters[1]);
        }

        // --- produk ---
        String productText = prefs.getString(keyFor("products"), "");
        if (!productText.isEmpty()) {
            String[] records = productText.split(RECORD_REGEX, -1);
            for (int i = 0; i < records.length; i++) {
                String[] f = records[i].split(FIELD_REGEX, -1);
                if (f.length >= 8) {
                    ensureProductCapacity();
                    productNames[productCount] = f[0];
                    productCategories[productCount] = f[1];
                    productEmojis[productCount] = f[2];
                    productImageUris[productCount] = f[3];
                    productSkus[productCount] = toSmallNumber(f[4]);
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
            for (int i = 0; i < records.length; i++) {
                String[] f = records[i].split(FIELD_REGEX, -1);
                if (f.length >= 5) {
                    ensureMovementCapacity();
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
            for (int i = 0; i < records.length; i++) {
                String[] f = records[i].split(FIELD_REGEX, -1);
                if (f.length >= 11) {
                    ensureTransactionCapacity();
                    trxNumbers[transactionCount] = toSmallNumber(f[0]);
                    trxNotaIds[transactionCount] = f[1];
                    trxDateTimes[transactionCount] = f[2];
                    trxDayNumbers[transactionCount] = toSmallNumber(f[3]);
                    trxMonthKeys[transactionCount] = toSmallNumber(f[4]);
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
    // CARA KERJA : 1) pastikan masih ada tempat (array otomatis diperbesar bila penuh), 2) tulis nilai ke
    //              setiap array pada indeks "productCount", 3) geser productCount satu langkah,
    //              4) saveProducts(). Hasilnya indeks produk baru (tidak pernah gagal karena "penuh").
    public static int addProduct(String name, String category, String emoji, String imageUri,
                                 long cost, long sell, long stock) {
        ensureProductCapacity();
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
                                     String imageUri, long cost, long sell, long stock) {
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
    // CARA KERJA : pastikan ada tempat (array diperbesar otomatis bila penuh), tulis semua nilai pada
    //              indeks "transactionCount", geser penghitung, saveTransactions().
    //              Hasil selalu true (disimpan agar pemanggil lama tidak perlu diubah).
    public static boolean addTransactionLine(int trxNo, String notaId, String dateTime, int dayNumber, int monthKey,
                                             String productName, long qty, long revenue, long profit,
                                             String method, long paidAmount) {
        ensureTransactionCapacity();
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
    // CARA KERJA : pastikan ada tempat, tulis kelima nilai pada indeks "movementCount", geser penghitung, saveMovements().
    public static boolean addMovement(String time, String productName, String type, long qty, String note) {
        ensureMovementCapacity();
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

    // APA FUNGSI : memasukkan "qty" buah produk ke keranjang. Keranjang tidak punya batas jenis barang.
    // CARA KERJA : jika produk sudah ada, tambah jumlahnya saja; jika belum, pakai baris kosong berikutnya
    //              (array keranjang diperbesar otomatis bila penuh). Pemeriksaan stok dilakukan di CashierActivity.
    public static boolean addCartItem(String name, long qty) {
        int position = findCartPosition(name);

        if (position >= 0) {
            cartQuantities[position] = cartQuantities[position] + qty;
            return true;
        }
        ensureCartCapacity();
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
    //              (Dibuat cepat untuk jumlah besar: baris langsung dihapus tanpa mengurangi satu per satu.)
    public static void removeFromCart(String name) {
        int position = findCartPosition(name);
        if (position == -1) {
            return;
        }
        for (int i = position; i < cartCount - 1; i++) {
            cartNames[i] = cartNames[i + 1];
            cartQuantities[i] = cartQuantities[i + 1];
        }
        cartCount--;
    }

    // APA FUNGSI : mengosongkan keranjang.
    // CARA KERJA : cukup penghitung kembali ke 0; nilai lama akan tertimpa kemudian.
    public static void clearCart() {
        cartCount = 0;
    }

    // ===============================================================
    // BANTUAN UNTUK SyncManager (login server + sinkronisasi per-record)
    // ===============================================================
    private static boolean isBulk = false;   // true saat SyncManager menulis hasil gabungan (jangan memicu sinkron lagi)

    // APA FUNGSI : membuka SharedPreferences yang sama untuk SyncManager (token & metadata sinkron).
    public static SharedPreferences getPrefs() { return prefs; }

    // APA FUNGSI : memulai sesi setelah login/daftar server berhasil: ingat nama, muat data lokal akun itu.
    public static void startSession(String username) {
        clearRuntimeData();
        loggedInUser = username.trim().toLowerCase();
        prefs.edit().putString(KEY_LOGGED_IN, loggedInUser).apply();
        loadUserData();
    }

    // APA FUNGSI : mulai menulis ulang seluruh array dari hasil gabungan server.
    // CARA KERJA : semua penghitung dikembalikan ke 0 lalu diisi lewat bulkAdd...; saveCounters tidak memicu sinkron (isBulk).
    public static void beginBulk() {
        isBulk = true;
        productCount = 0; movementCount = 0; transactionCount = 0;
    }
    public static void bulkAddProduct(String name, String category, String emoji, String imageUri, int sku, long cost, long sell, long stock) {
        ensureProductCapacity();
        productNames[productCount] = name; productCategories[productCount] = category; productEmojis[productCount] = emoji;
        productImageUris[productCount] = imageUri; productSkus[productCount] = sku;
        costPrices[productCount] = cost; sellPrices[productCount] = sell; stocks[productCount] = stock;
        productCount++;
    }
    public static void bulkAddMovement(String time, String name, String type, long qty, String note) {
        ensureMovementCapacity();
        moveTimes[movementCount] = time; moveProductNames[movementCount] = name; moveTypes[movementCount] = type;
        moveQuantities[movementCount] = qty; moveNotes[movementCount] = note;
        movementCount++;
    }
    public static void bulkAddTransaction(int trxNo, String nota, String time, int day, int month, String name, long qty, long revenue, long profit, String method, long paid) {
        ensureTransactionCapacity();
        trxNumbers[transactionCount] = trxNo; trxNotaIds[transactionCount] = nota; trxDateTimes[transactionCount] = time;
        trxDayNumbers[transactionCount] = day; trxMonthKeys[transactionCount] = month; trxProductNames[transactionCount] = name;
        trxQuantities[transactionCount] = qty; trxRevenues[transactionCount] = revenue; trxProfits[transactionCount] = profit;
        trxMethods[transactionCount] = method; trxPaidAmounts[transactionCount] = paid;
        transactionCount++;
    }
    // APA FUNGSI : selesai menulis: set penghitung, simpan permanen, buka kembali pemicu sinkron.
    public static void endBulk(int newNextSku, int newLastTrxNumber) {
        nextSku = newNextSku; lastTrxNumber = newLastTrxNumber;
        saveProducts(); saveMovements(); saveTransactions();
        isBulk = false;
    }
}
