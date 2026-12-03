package com.example.warungpintar.util;

import com.example.warungpintar.data.DataStore;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

// === KONSTRUKSI: PACKAGE ===
// APA FUNGSI : class ini berada di sub-package "util" (utilities = alat bantu kecil).
// CARA KERJA : ia meng-import DataStore dari package "data" supaya bisa membaca array.
//              Tidak ada kode Android di sini, jadi mudah dibaca dan mudah diuji.

/**
 * ProductHelper = alat bantu kecil dengan satu tugas masing-masing:
 * mencari, mengurutkan, menghitung, filter periode, data grafik, memeriksa input, dan memformat teks.
 * Semua method bersifat "static", jadi bisa dipanggil tanpa membuat objek:
 *     ProductHelper.formatRupiah(5000)
 *
 * Semua uang dan jumlah memakai tipe "long" (64-bit, sampai +/- 9 triliun-triliun) sehingga tidak ada "int overflow".
 */
public class ProductHelper {

    // Aturan stok (dipakai pil "Aman / Menipis / Habis" dan kartu KPI)
    public static final int LOW_STOCK_LIMIT = 5;        // 1..5 buah = "Menipis"
    public static final int CRITICAL_STOCK_LIMIT = 2;   // 0..2 buah = "Kritis / habis"

    // APA FUNGSI : pengaman teknis agar hasil perkalian (harga x jumlah) tidak melewati batas long.
    // CARA KERJA : bukan batas harga/stok bagi pedagang. Nilainya 100 kuadriliun Rupiah (10^17); jauh di atas
    //              kebutuhan nyata, tetapi cukup kecil sehingga menjumlahkan ratusan baris pun tidak meluap.
    public static final long MAX_TOTAL_VALUE = 100000000000000000L;

    // APA FUNGSI : jumlah digit maksimum yang diterima parseNumber (15 digit = sampai 999 triliun).
    // CARA KERJA : kolom isian di XML juga diberi android:maxLength="15" supaya cocok dengan angka ini.
    public static final int MAX_DIGITS = 15;

    // ===============================================================
    // BAGIAN 1: PENCARIAN
    // ===============================================================

    // === KONSTRUKSI: PENCARIAN MANUAL (LINEAR SEARCH) + PERULANGAN WHILE ===
    // APA FUNGSI : mencari nomor indeks produk yang namanya PERSIS "name" (huruf besar/kecil diabaikan).
    // CARA KERJA : linear search = lihat produk satu per satu dari pertama sampai terakhir,
    //              berhenti begitu ketemu. Hasil -1 artinya produk tidak ada.
    public static int findProductIndex(String name) {
        String target = name.trim();     // METHOD STRING: buang spasi di awal dan akhir
        int i = 0;                       // mulai dari produk pertama
        int foundIndex = -1;             // -1 = "belum ketemu"

        // === KONSTRUKSI: PERULANGAN WHILE ===
        // Kita tidak tahu berapa putaran yang dibutuhkan (bisa berhenti lebih awal), jadi "while" cocok.
        while (i < DataStore.productCount && foundIndex == -1) {
            // METHOD STRING: equalsIgnoreCase -> "TEH BOTOL" dianggap sama dengan "Teh Botol"
            if (DataStore.productNames[i].equalsIgnoreCase(target)) {
                foundIndex = i;
            }
            i++;                         // lanjut ke produk berikutnya
        }
        return foundIndex;
    }

    // === KONSTRUKSI: PENCARIAN MANUAL (LINEAR SEARCH) + PERULANGAN FOR ===
    // APA FUNGSI : mencari SEMUA produk yang cocok dengan kotak pencarian DAN kategori terpilih.
    // CARA KERJA : 1) kata kunci diubah ke huruf kecil, 2) periksa SETIAP produk dengan "for",
    //              3) tulis nomor produk yang cocok ke array "foundIndexes", 4) kembalikan jumlahnya.
    //              Array foundIndexes harus minimal sepanjang DataStore.productCount.
    //   keyword  = isi kotak pencarian (kosong = semua nama cocok)
    //   category = "Semua" atau "Makanan", "Minuman", "Dapur", "Lainnya"
    public static int searchProducts(String keyword, String category, int[] foundIndexes) {
        String key = keyword.trim().toLowerCase();   // METHOD STRING: trim + toLowerCase
        int foundCount = 0;

        for (int i = 0; i < DataStore.productCount; i++) {
            String name = DataStore.productNames[i].toLowerCase();

            // METHOD STRING: contains -> "teh botol".contains("botol") bernilai true
            boolean nameMatches = name.contains(key);

            // Kategori cocok bila "Semua" dipilih ATAU produk memang punya kategori itu
            boolean categoryMatches = category.equals("Semua")
                    || DataStore.productCategories[i].equalsIgnoreCase(category);

            if (nameMatches && categoryMatches) {
                foundIndexes[foundCount] = i;
                foundCount++;
            }
        }
        return foundCount;
    }

    // ===============================================================
    // BAGIAN 2: PENGURUTAN (ditulis sendiri, tanpa sort bawaan Java)
    // Pengurutan hanya menyusun ulang array kecil berisi NOMOR produk ("found").
    // Array produk asli di DataStore tidak digeser, jadi SKU tetap stabil.
    // ===============================================================

    // === KONSTRUKSI: PENGURUTAN MANUAL (BUBBLE SORT) ===
    // APA FUNGSI : mengurutkan nomor produk di "found" berdasarkan HARGA JUAL, termurah dulu.
    // CARA KERJA : bandingkan dua tetangga; jika urutannya salah, tukar. Setelah satu putaran luar,
    //              harga termahal "menggelembung" ke ujung belakang.
    public static void sortFoundByPrice(int[] found, int count) {
        for (int round = 0; round < count - 1; round++) {
            for (int j = 0; j < count - 1 - round; j++) {
                if (DataStore.sellPrices[found[j]] > DataStore.sellPrices[found[j + 1]]) {
                    int temp = found[j];          // tukar dua nomor produk
                    found[j] = found[j + 1];
                    found[j + 1] = temp;
                }
            }
        }
    }

    // === KONSTRUKSI: PENGURUTAN MANUAL (SELECTION SORT) ===
    // APA FUNGSI : mengurutkan nomor produk di "found" berdasarkan STOK, paling sedikit dulu.
    // CARA KERJA : cari stok terkecil di bagian yang belum terurut, tukar ke depan,
    //              lalu ulangi untuk posisi berikutnya sampai semuanya terurut.
    public static void sortFoundByStock(int[] found, int count) {
        for (int start = 0; start < count - 1; start++) {
            int smallest = start;                           // anggap yang pertama paling kecil

            for (int j = start + 1; j < count; j++) {       // cari yang lebih kecil di sisanya
                if (DataStore.stocks[found[j]] < DataStore.stocks[found[smallest]]) {
                    smallest = j;
                }
            }

            if (smallest != start) {                        // tukar hanya jika ketemu yang lebih kecil
                int temp = found[start];
                found[start] = found[smallest];
                found[smallest] = temp;
            }
        }
    }

    // === KONSTRUKSI: PENGURUTAN MANUAL (SELECTION SORT pada array "order") ===
    // APA FUNGSI : dipakai diagram laporan untuk meranking produk (terlaris dulu, dsb.).
    // CARA KERJA : kita mengisi "order" dengan nomor produk dalam urutan yang benar tanpa
    //              menggeser nilainya. Contoh: values = {5, 40, 12}, menurun -> order = {1, 2, 0}.
    //              Nilai bertipe long supaya omzet besar tetap benar.
    public static void sortIndexesByValue(long[] values, int[] order, int count, boolean descending) {
        for (int i = 0; i < count; i++) {
            order[i] = i;                                   // mulai dari 0, 1, 2, 3 ...
        }

        for (int start = 0; start < count - 1; start++) {
            int best = start;

            for (int j = start + 1; j < count; j++) {
                boolean isBetter;
                if (descending) {
                    isBetter = values[order[j]] > values[order[best]];
                } else {
                    isBetter = values[order[j]] < values[order[best]];
                }
                if (isBetter) {
                    best = j;
                }
            }

            if (best != start) {
                int temp = order[start];
                order[start] = order[best];
                order[best] = temp;
            }
        }
    }

    // ===============================================================
    // BAGIAN 3: STATUS STOK DAN STATISTIK STOK
    // ===============================================================

    // APA FUNGSI : mengubah angka stok menjadi teks status pada pil.
    // CARA KERJA : 0 -> "Habis", 1 sampai 5 -> "Menipis", lebih dari itu -> "Aman".
    public static String getStockStatus(long stock) {
        // === KONSTRUKSI: IF-ELSE ===
        if (stock <= 0) {
            return "Habis";
        } else if (stock <= LOW_STOCK_LIMIT) {
            return "Menipis";
        } else {
            return "Aman";
        }
    }

    // Berapa produk yang stoknya 0..2? (kartu merah "Kritis / habis")
    public static int countCriticalProducts() {
        int count = 0;
        for (int i = 0; i < DataStore.productCount; i++) {
            if (DataStore.stocks[i] <= CRITICAL_STOCK_LIMIT) {
                count++;
            }
        }
        return count;
    }

    // Berapa produk yang stoknya 3..5? (kartu kuning "Menipis")
    public static int countLowProducts() {
        int count = 0;
        for (int i = 0; i < DataStore.productCount; i++) {
            if (DataStore.stocks[i] > CRITICAL_STOCK_LIMIT && DataStore.stocks[i] <= LOW_STOCK_LIMIT) {
                count++;
            }
        }
        return count;
    }

    // Nilai seluruh stok pada harga MODAL = jumlah dari (harga modal x stok). Semua long, jadi aman untuk angka besar.
    public static long calculateStockValue() {
        long total = 0;
        for (int i = 0; i < DataStore.productCount; i++) {
            total = total + DataStore.costPrices[i] * DataStore.stocks[i];
        }
        return total;
    }

    // ===============================================================
    // BAGIAN 4: PERHITUNGAN
    // ===============================================================

    // APA FUNGSI : memeriksa apakah (harga x jumlah) masih aman dihitung (tidak melewati MAX_TOTAL_VALUE).
    // CARA KERJA : daripada mengalikan lalu berharap tidak meluap, kita membagi batas dengan harga:
    //              jumlah <= MAX_TOTAL_VALUE / harga  berarti  harga x jumlah <= MAX_TOTAL_VALUE.
    public static boolean fitsTotal(long price, long quantity) {
        if (price <= 0 || quantity <= 0) {
            return true;                       // perkalian dengan 0 selalu aman
        }
        return quantity <= MAX_TOTAL_VALUE / price;
    }

    // Laba satu baris terjual = (harga jual - harga modal) x jumlah
    public static long calculateProfit(long costPrice, long sellPrice, long quantity) {
        long profitPerItem = sellPrice - costPrice;   // laba toko dari SATU barang
        return profitPerItem * quantity;
    }

    // Kembalian = uang diterima - total yang harus dibayar
    public static long calculateChange(long paidAmount, long totalAmount) {
        return paidAmount - totalAmount;
    }

    // APA FUNGSI : membantu diagram batang = seberapa panjang sebuah batang?
    // CARA KERJA : panjang = nilai / nilaiTerbesar x panjangMaksimum.
    //              Contoh: nilai 30, terbesar 60, maksimum 100 -> 50. Nilai terbesar selalu penuh.
    //              Dihitung dengan double (bilangan pecahan) supaya perkalian tidak pernah meluap walau nilainya triliunan.
    public static int calculateBarWidth(long value, long maxValue, int maxWidth) {
        if (maxValue <= 0) {
            return 0;                                // tidak ada pembanding -> tanpa batang
        }
        int width = (int) ((double) value * maxWidth / maxValue);
        if (value > 0 && width < 1) {
            width = 1;                               // nilai kecil tetap diberi batang tipis yang terlihat
        }
        if (width > maxWidth) {
            width = maxWidth;                        // jaga-jaga pembulatan
        }
        return width;
    }

    // Mencari angka terbesar pada "count" isi pertama sebuah array long
    public static long findMaxValue(long[] values, int count) {
        long max = 0;
        for (int i = 0; i < count; i++) {
            if (values[i] > max) {
                max = values[i];
            }
        }
        return max;
    }

    // Subtotal seluruh keranjang = harga x jumlah setiap baris, dijumlahkan. Hasil long.
    public static long calculateCartTotal() {
        long total = 0;
        for (int i = 0; i < DataStore.cartCount; i++) {
            int p = findProductIndex(DataStore.cartNames[i]);   // di mana produk ini?
            if (p >= 0) {                                       // jaga-jaga produk sudah tidak ada
                total = total + DataStore.sellPrices[p] * DataStore.cartQuantities[i];
            }
        }
        return total;
    }

    // Berapa buah barang di keranjang seluruhnya?
    public static long countCartItems() {
        long total = 0;
        for (int i = 0; i < DataStore.cartCount; i++) {
            total = total + DataStore.cartQuantities[i];
        }
        return total;
    }

    // ===============================================================
    // BAGIAN 5: FILTER PERIODE (Hari ini, Kemarin, Minggu ini, Bulan ini)
    // ===============================================================

    // APA FUNGSI : hari ini sebagai satu bilangan = sudah berapa hari berlalu sejak 1 Jan 1970.
    // CARA KERJA : milidetik sekarang (+ selisih zona waktu) dibagi milidetik dalam satu hari.
    //              Dengan nomor hari, "kemarin" cukup ditulis hari ini - 1.
    public static int getTodayNumber() {
        long now = System.currentTimeMillis();
        long offset = TimeZone.getDefault().getOffset(now);   // selisih dengan UTC, dalam milidetik
        return (int) ((now + offset) / 86400000L);            // 86.400.000 ms = 1 hari
    }

    // APA FUNGSI : bulan ini sebagai satu bilangan, mis. November 2026 -> 202611.
    // CARA KERJA : tahun x 100 + bulan (Calendar menghitung bulan mulai dari 0, jadi ditambah 1).
    public static int getCurrentMonthKey() {
        Calendar calendar = Calendar.getInstance();
        return calendar.get(Calendar.YEAR) * 100 + calendar.get(Calendar.MONTH) + 1;
    }

    // === KONSTRUKSI: SWITCH-CASE (filter periode) ===
    // APA FUNGSI : menentukan apakah baris transaksi nomor "line" termasuk dalam periode terpilih.
    // CARA KERJA : switch pada nama periode lalu bandingkan nomor hari / nomor bulan yang tersimpan.
    public static boolean isLineInPeriod(int line, String period) {
        int today = getTodayNumber();
        int day = DataStore.trxDayNumbers[line];

        switch (period) {
            case "Hari ini":
                return day == today;
            case "Kemarin":
                return day == today - 1;
            case "Minggu ini":
                // Hari ke-0 (1 Jan 1970) adalah hari Kamis, jadi (today + 3) % 7 = jumlah hari sejak Senin.
                int weekStart = today - ((today + 3) % 7);
                return day >= weekStart && day <= today;
            case "Bulan ini":
                return DataStore.trxMonthKeys[line] == getCurrentMonthKey();
            default:
                return true;   // periode tidak dikenal: hitung semuanya
        }
    }

    // Total omzet pada baris-baris dalam satu periode
    public static long sumRevenueInPeriod(String period) {
        long total = 0;
        for (int i = 0; i < DataStore.transactionCount; i++) {
            if (isLineInPeriod(i, period)) {
                total = total + DataStore.trxRevenues[i];
            }
        }
        return total;
    }

    // Total laba kotor pada baris-baris dalam satu periode
    public static long sumProfitInPeriod(String period) {
        long total = 0;
        for (int i = 0; i < DataStore.transactionCount; i++) {
            if (isLineInPeriod(i, period)) {
                total = total + DataStore.trxProfits[i];
            }
        }
        return total;
    }

    // APA FUNGSI : berapa TRANSAKSI (bukan baris) dalam satu periode?
    // CARA KERJA : baris milik satu transaksi berdekatan dan punya nomor sama, jadi kita
    //              menambah 1 setiap kali nomor transaksi berbeda dari nomor sebelumnya.
    public static int countTransactionsInPeriod(String period) {
        int count = 0;
        int previousNumber = -1;
        for (int i = 0; i < DataStore.transactionCount; i++) {
            if (isLineInPeriod(i, period) && DataStore.trxNumbers[i] != previousNumber) {
                count++;
                previousNumber = DataStore.trxNumbers[i];
            }
        }
        return count;
    }

    // Omzet SATU metode pembayaran ("Cash", "QRIS" atau "Transfer") dalam satu periode
    public static long sumRevenueByMethodInPeriod(String method, String period) {
        long total = 0;
        for (int i = 0; i < DataStore.transactionCount; i++) {
            if (isLineInPeriod(i, period) && DataStore.trxMethods[i].equals(method)) {
                total = total + DataStore.trxRevenues[i];
            }
        }
        return total;
    }

    // Omzet SATU produk dalam satu periode
    public static long sumRevenueForProductInPeriod(String productName, String period) {
        long total = 0;
        for (int i = 0; i < DataStore.transactionCount; i++) {
            if (isLineInPeriod(i, period) && DataStore.trxProductNames[i].equalsIgnoreCase(productName)) {
                total = total + DataStore.trxRevenues[i];
            }
        }
        return total;
    }

    // Laba SATU produk dalam satu periode
    public static long sumProfitForProductInPeriod(String productName, String period) {
        long total = 0;
        for (int i = 0; i < DataStore.transactionCount; i++) {
            if (isLineInPeriod(i, period) && DataStore.trxProductNames[i].equalsIgnoreCase(productName)) {
                total = total + DataStore.trxProfits[i];
            }
        }
        return total;
    }

    // ===============================================================
    // BAGIAN 5B: DATA UNTUK GRAFIK TREN (omzet & laba PER HARI)
    // ===============================================================

    // === KONSTRUKSI: SWITCH-CASE ===
    // APA FUNGSI : nomor hari PERTAMA pada sebuah periode (sumbu X grafik dimulai dari sini).
    // CARA KERJA : Hari ini = hari ini; Kemarin = hari ini - 1; Minggu ini = hari Senin pekan ini
    //              (rumus yang sama dengan isLineInPeriod); Bulan ini = tanggal 1 bulan ini, yaitu
    //              hari ini dikurangi (tanggal hari ini - 1).
    public static int getPeriodStartDay(String period) {
        int today = getTodayNumber();
        switch (period) {
            case "Kemarin":
                return today - 1;
            case "Minggu ini":
                return today - ((today + 3) % 7);
            case "Bulan ini":
                int dayOfMonth = Calendar.getInstance().get(Calendar.DAY_OF_MONTH);
                return today - (dayOfMonth - 1);
            default:
                return today;     // "Hari ini" dan periode tidak dikenal
        }
    }

    // APA FUNGSI : nomor hari TERAKHIR pada sebuah periode. "Kemarin" berakhir kemarin; yang lain berakhir hari ini.
    public static int getPeriodEndDay(String period) {
        int today = getTodayNumber();
        if (period.equals("Kemarin")) {
            return today - 1;
        }
        return today;
    }

    // === KONSTRUKSI: PERULANGAN FOR (dua kali) ===
    // APA FUNGSI : menjumlahkan omzet dan laba PER HARI untuk periode terpilih. Hasilnya: jumlah hari (titik grafik).
    // CARA KERJA : 1) jumlah titik = hari terakhir - hari pertama + 1 (hari tanpa penjualan tetap menjadi titik bernilai 0
    //                 supaya garis tren jujur), 2) kosongkan array hasil, 3) telusuri semua baris transaksi; baris yang
    //                 termasuk periode dimasukkan ke "kotak" harinya: nomor kotak = nomor hari baris - hari pertama,
    //                 4) isi nomor hari tiap kotak. Array hasil harus minimal 31 isi (bulan terpanjang).
    public static int aggregateDaily(String period, long[] omzet, long[] laba, int[] dayNumbers) {
        int startDay = getPeriodStartDay(period);
        int endDay = getPeriodEndDay(period);

        int count = endDay - startDay + 1;
        if (count < 0) {
            count = 0;
        }
        if (count > omzet.length) {
            count = omzet.length;       // pengaman: tidak pernah menulis di luar array
        }

        for (int i = 0; i < count; i++) {
            omzet[i] = 0;
            laba[i] = 0;
            dayNumbers[i] = startDay + i;
        }

        for (int line = 0; line < DataStore.transactionCount; line++) {
            if (isLineInPeriod(line, period)) {
                int slot = DataStore.trxDayNumbers[line] - startDay;
                if (slot >= 0 && slot < count) {
                    omzet[slot] = omzet[slot] + DataStore.trxRevenues[line];
                    laba[slot] = laba[slot] + DataStore.trxProfits[line];
                }
            }
        }
        return count;
    }

    // === KONSTRUKSI: PERULANGAN WHILE ===
    // APA FUNGSI : menentukan jarak antar garis horizontal sumbu Y yang "bulat", mis. 50.000, 100.000, 250.000, 1.000.000.
    // CARA KERJA : coba kelipatan 1, 2, 5, 10, 20, 50, 100 ... (pola 1-2-5) mulai dari yang terkecil sampai
    //              4 garis cukup untuk menampung nilai terbesar. Nilai 0 (belum ada data) memakai langkah 50.000.
    public static long niceAxisStep(long maxValue) {
        if (maxValue <= 0) {
            return 50000;
        }
        long step = 1;
        boolean found = false;
        while (!found) {
            if (step * 4 >= maxValue) {
                found = true;
            } else if (step * 8 >= maxValue) {
                step = step * 2;
                found = true;
            } else if (step * 20 >= maxValue) {
                step = step * 5;
                found = true;
            } else {
                step = step * 10;
            }
            if (step > 100000000000000000L) {
                found = true;           // pengaman agar tidak pernah meluap
            }
        }
        return step;
    }

    // APA FUNGSI : label singkat untuk sumbu Y: 0 -> "Rp0", 50000 -> "Rp50rb", 1000000 -> "Rp1jt", 1500000 -> "Rp1,5jt".
    // CARA KERJA : pilih satuan (rb = ribu, jt = juta, M = miliar, T = triliun) sesuai besar angka, lalu
    //              bagian bulat = angka / satuan, dan satu angka desimal = (sisa x 10) / satuan.
    //              Hanya bilangan bulat yang dipakai, jadi tidak ada pembulatan aneh.
    public static String formatRupiahShort(long amount) {
        long value = Math.abs(amount);
        long unit;
        String suffix;

        // === KONSTRUKSI: IF-ELSE ===
        if (value >= 1000000000000L) {
            unit = 1000000000000L;
            suffix = "T";
        } else if (value >= 1000000000L) {
            unit = 1000000000L;
            suffix = "M";
        } else if (value >= 1000000L) {
            unit = 1000000L;
            suffix = "jt";
        } else if (value >= 1000L) {
            unit = 1000L;
            suffix = "rb";
        } else {
            return (amount < 0 ? "-Rp" : "Rp") + value;
        }

        long whole = value / unit;
        long tenth = (value % unit) * 10 / unit;
        String sign = "";
        if (amount < 0) {
            sign = "-";
        }
        if (tenth == 0) {
            return sign + "Rp" + whole + suffix;
        }
        return sign + "Rp" + whole + "," + tenth + suffix;
    }

    // APA FUNGSI : nomor hari -> tanggal singkat untuk sumbu X, mis. "25/11".
    // CARA KERJA : selisih hari dari hari ini diubah menjadi milidetik lalu dikurangkan dari waktu sekarang.
    public static String formatDayLabel(int dayNumber) {
        SimpleDateFormat format = new SimpleDateFormat("d/M", Locale.forLanguageTag("id-ID"));
        return format.format(new Date(millisOfDay(dayNumber)));
    }

    // APA FUNGSI : nomor hari -> tanggal lengkap untuk bilah detail, mis. "Rabu, 25 Nov 2026".
    public static String formatDayLong(int dayNumber) {
        SimpleDateFormat format = new SimpleDateFormat("EEEE, d MMM yyyy", Locale.forLanguageTag("id-ID"));
        return format.format(new Date(millisOfDay(dayNumber)));
    }

    // Milidetik untuk "hari ke-dayNumber" = sekarang dikurangi (berapa hari yang lalu x 24 jam)
    private static long millisOfDay(int dayNumber) {
        long daysAgo = getTodayNumber() - dayNumber;
        return System.currentTimeMillis() - daysAgo * 86400000L;
    }

    // ===============================================================
    // BAGIAN 6: NOMOR NOTA
    // ===============================================================

    // APA FUNGSI : berapa transaksi yang terjadi pada satu hari tertentu?
    // CARA KERJA : sama seperti countTransactionsInPeriod: tambah 1 setiap nomor transaksi berganti,
    //              tetapi hanya untuk baris yang nomor harinya sama dengan "dayNumber".
    public static int countTransactionsInDay(int dayNumber) {
        int count = 0;
        int previousNumber = -1;
        for (int i = 0; i < DataStore.transactionCount; i++) {
            if (DataStore.trxDayNumbers[i] == dayNumber && DataStore.trxNumbers[i] != previousNumber) {
                count++;
                previousNumber = DataStore.trxNumbers[i];
            }
        }
        return count;
    }

    // APA FUNGSI : membuat nomor nota dengan pola
    //              [nomor urut hari ini][HH][mm][ss][dd][MM][yyyy]
    //              Contoh: transaksi ke-1 pukul 17:33:05 tanggal 22/11/2026 -> "117330522112026".
    // CARA KERJA : 1) nomor urut = jumlah transaksi HARI INI + 1 (otomatis kembali ke 1 di hari baru),
    //              2) SimpleDateFormat("HHmmssddMMyyyy") mengubah waktu sekarang menjadi teks jam + tanggal
    //                 (Locale.US menjamin angka 0-9 biasa di semua bahasa HP),
    //              3) kedua bagian digabung dengan tanda +.
    public static String createNotaId() {
        int sequence = countTransactionsInDay(getTodayNumber()) + 1;
        SimpleDateFormat format = new SimpleDateFormat("HHmmssddMMyyyy", Locale.US);
        return sequence + format.format(new Date());
    }

    // ===============================================================
    // BAGIAN 7: MEMERIKSA INPUT (akun dan emoji)
    // ===============================================================

    // APA FUNGSI : apakah username valid? (3-20 karakter: huruf, angka, atau garis bawah)
    // CARA KERJA : cek panjangnya, lalu periksa setiap karakter dengan perulangan for.
    public static boolean isValidUsername(String username) {
        if (username.length() < 3 || username.length() > 20) {
            return false;
        }
        for (int i = 0; i < username.length(); i++) {
            char c = username.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_' || c == '-' || c == '.';
            if (!ok) {
                return false;
            }
        }
        return true;
    }

    // APA FUNGSI : apakah password valid? (4-30 karakter dan tanpa tanda | atau ;)
    // CARA KERJA : tanda "|" dan ";" dilarang karena dipakai sebagai pemisah penyimpanan data.
    public static boolean isValidPassword(String password) {
        if (password.length() < 4 || password.length() > 30) {
            return false;
        }
        return !password.contains("|") && !password.contains(";");   // METHOD STRING: contains
    }

    // APA FUNGSI : apakah satu "kode karakter" (code point) termasuk karakter emoji?
    // CARA KERJA : emoji berada pada rentang angka tertentu di tabel Unicode; huruf dan angka tidak.
    private static boolean isEmojiCodePoint(int cp) {
        return (cp >= 0x1F000 && cp <= 0x1FAFF)    // wajah, makanan, benda, bendera, dll.
                || (cp >= 0x2600 && cp <= 0x27BF)  // simbol misc. (matahari, hati, centang, dll.)
                || (cp >= 0x2B00 && cp <= 0x2BFF)  // bintang, panah besar
                || (cp >= 0x2300 && cp <= 0x23FF)  // jam, tombol
                || (cp >= 0x2190 && cp <= 0x21FF)  // panah
                || cp == 0x203C || cp == 0x2049 || cp == 0x2122 || cp == 0x2139
                || cp == 0x24C2 || cp == 0x00A9 || cp == 0x00AE
                || (cp >= 0x25AA && cp <= 0x25FE)
                || cp == 0x3030 || cp == 0x303D || cp == 0x3297 || cp == 0x3299;
    }

    // === KONSTRUKSI: PERULANGAN WHILE ===
    // APA FUNGSI : memastikan teks yang diketik HANYA berisi emoji (kata / huruf / angka ditolak).
    // CARA KERJA : 1) teks kosong ditolak, 2) kita membaca teks per "code point" (satu emoji bisa
    //              terdiri dari 2 karakter Java, jadi tidak bisa memakai charAt biasa),
    //              3) karakter pelengkap emoji (variasi, penyambung, warna kulit, keycap) boleh,
    //              4) karakter lain -> langsung ditolak, 5) harus ada minimal 1 emoji dan paling banyak 8.
    public static boolean isEmojiOnly(String text) {
        String clean = text.trim();
        if (clean.isEmpty()) {
            return false;
        }

        int position = 0;
        int emojiCount = 0;
        while (position < clean.length()) {
            int codePoint = clean.codePointAt(position);
            position = position + Character.charCount(codePoint);

            boolean isHelper = codePoint == 0xFE0F || codePoint == 0x200D || codePoint == 0x20E3
                    || (codePoint >= 0x1F3FB && codePoint <= 0x1F3FF);

            if (isEmojiCodePoint(codePoint)) {
                emojiCount++;
            } else if (!isHelper) {
                return false;   // ada huruf / angka / tanda baca -> bukan emoji
            }
        }
        return emojiCount >= 1 && emojiCount <= 8;
    }

    // ===============================================================
    // BAGIAN 8: FORMAT TEKS
    // ===============================================================

    // APA FUNGSI : mengubah teks ketikan pengguna menjadi angka long. Hasil -1 bila bukan angka yang valid.
    // CARA KERJA : 1) trim, 2) tolak kosong atau lebih dari 15 digit (pengaman agar tidak meluap),
    //              3) pastikan setiap karakter digit, 4) bentuk angkanya digit demi digit ("123" -> 1, 12, 123).
    //              (Kita memeriksa manual, bukan try-catch, supaya mudah dijelaskan.)
    public static long parseNumber(String text) {
        String clean = text.trim();                              // METHOD STRING: trim
        if (clean.isEmpty() || clean.length() > MAX_DIGITS) {    // METHOD STRING: isEmpty, length
            return -1;
        }

        long result = 0;
        for (int i = 0; i < clean.length(); i++) {
            char c = clean.charAt(i);                     // lihat SATU karakter
            if (c < '0' || c > '9') {
                return -1;                                // bukan digit -> tidak valid
            }
            result = result * 10 + (c - '0');
        }
        return result;
    }

    // "teh BOTOL manis" -> "Teh Botol Manis"
    public static String capitalizeWords(String text) {
        String[] words = text.trim().toLowerCase().split("\\s+");   // METHOD STRING: split pada spasi
        String result = "";
        for (int i = 0; i < words.length; i++) {
            if (!words[i].isEmpty()) {
                result = result + words[i].substring(0, 1).toUpperCase() + words[i].substring(1);
                if (i < words.length - 1) {
                    result = result + " ";
                }
            }
        }
        return result;
    }

    // === KONSTRUKSI: PERULANGAN DO-WHILE ===
    // APA FUNGSI : 3500 -> "Rp3.500" dan 1500000 -> "Rp1.500.000" (juga untuk miliaran dan triliunan).
    // CARA KERJA : ambil digit dari KANAN ke KIRI dan beri titik setelah setiap 3 digit.
    //              Mengapa do-while? Isinya harus berjalan MINIMAL SEKALI, bahkan untuk angka 0,
    //              kalau tidak 0 akan menjadi teks kosong, bukan "Rp0". do-while memeriksa
    //              syaratnya SESUDAH isi perulangan dijalankan. Parameter bertipe long, sehingga angka besar aman.
    public static String formatRupiah(long amount) {
        long rest = Math.abs(amount);   // bekerja dengan angka positif
        String digits = "";
        int counter = 0;                // berapa digit yang sudah ditulis

        do {
            if (counter > 0 && counter % 3 == 0) {
                digits = "." + digits;               // titik setelah setiap 3 digit
            }
            digits = (rest % 10) + digits;           // rest % 10 = digit terakhir
            rest = rest / 10;                        // buang digit terakhir
            counter++;
        } while (rest > 0);                          // lanjut selama masih ada digit

        // === KONSTRUKSI: IF-ELSE === (angka negatif diberi tanda minus)
        if (amount < 0) {
            return "-Rp" + digits;
        } else {
            return "Rp" + digits;
        }
    }

    // === KONSTRUKSI: SWITCH-CASE (metode pembayaran) ===
    // APA FUNGSI : mengubah kode singkat yang disimpan ("Cash") menjadi label yang enak dibaca.
    // CARA KERJA : switch pada kode lalu pilih teks yang cocok.
    public static String getPaymentLabel(String method) {
        String label;
        switch (method) {
            case "Cash":
                label = "Tunai";
                break;
            case "QRIS":
                label = "QRIS";
                break;
            case "Transfer":
                label = "Transfer / Kartu";
                break;
            default:
                label = method;     // kode tidak dikenal: tampilkan apa adanya
                break;
        }
        return label;
    }

    // === KONSTRUKSI: SWITCH-CASE (kategori) ===
    // APA FUNGSI : emoji bawaan sebuah kategori (dipakai jika pengguna belum memilih emoji).
    // CARA KERJA : switch pada nama kategori lalu kembalikan emojinya.
    public static String getCategoryEmoji(String category) {
        String emoji;
        switch (category) {
            case "Makanan":
                emoji = "\uD83C\uDF5C";   // mangkuk mi
                break;
            case "Minuman":
                emoji = "\uD83E\uDDC3";   // kotak jus
                break;
            case "Dapur":
                emoji = "\uD83E\uDDC2";   // garam
                break;
            default:
                emoji = "\uD83D\uDCE6";   // kotak paket
                break;
        }
        return emoji;
    }

    // Tanggal dan jam sekarang sebagai teks, mis. "22/11/2026, 17.33.05"
    public static String getCurrentDateTime() {
        SimpleDateFormat format = new SimpleDateFormat("dd/MM/yyyy, HH.mm.ss", Locale.forLanguageTag("id-ID"));
        return format.format(new Date());
    }

    // Hari ini sebagai teks untuk judul Kasir, mis. "Minggu, 22 November"
    public static String getTodayText() {
        SimpleDateFormat format = new SimpleDateFormat("EEEE, d MMMM", Locale.forLanguageTag("id-ID"));
        return format.format(new Date());
    }
}
