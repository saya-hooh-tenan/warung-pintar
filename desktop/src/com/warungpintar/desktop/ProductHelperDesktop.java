package com.warungpintar.desktop;

import java.util.Calendar;
import java.util.TimeZone;

/*
 * ProductHelperDesktop (cermin ProductHelper.java)
 * APA FUNGSI : format Rp, nomor hari, nomor nota, pencarian (Linear Search), pengurutan (Selection Sort), rekap laporan.
 */
public class ProductHelperDesktop {

    // Hasil rekap laporan (diisi oleh buildReport)
    public static long omzet, laba, cash, qris, transfer;
    public static int notaCount;
    public static String[] labels = new String[31];
    public static long[] omzetPoints = new long[31];
    public static long[] labaPoints = new long[31];
    public static int pointCount;

    // Format "Rp12.500": angka dipecah tiap 3 digit dari belakang dengan loop
    public static String formatRupiah(long n) {
        String digits = "" + Math.abs(n), result = "";
        int count = 0;
        for (int i = digits.length() - 1; i >= 0; i--) {
            result = digits.charAt(i) + result;
            count++;
            if (count % 3 == 0 && i > 0) { result = "." + result; }
        }
        return (n < 0 ? "-Rp" : "Rp") + result;
    }
    public static String pad2(int n) { return n < 10 ? "0" + n : "" + n; }

    // Nomor hari sejak 1 Jan 1970 (sama dengan Android) dan kunci bulan 202611
    public static int getDayNumber(Calendar c) {
        long offset = TimeZone.getDefault().getOffset(c.getTimeInMillis());
        return (int) ((c.getTimeInMillis() + offset) / 86400000L);
    }
    public static int getMonthKey(Calendar c) { return c.get(Calendar.YEAR) * 100 + c.get(Calendar.MONTH) + 1; }

    // Teks waktu "22/11/2026, 17.33.05"
    public static String getDateTimeText(Calendar c) {
        return pad2(c.get(Calendar.DAY_OF_MONTH)) + "/" + pad2(c.get(Calendar.MONTH) + 1) + "/" + c.get(Calendar.YEAR) + ", "
                + pad2(c.get(Calendar.HOUR_OF_DAY)) + "." + pad2(c.get(Calendar.MINUTE)) + "." + pad2(c.get(Calendar.SECOND));
    }

    // Nomor nota: [urutan harian][HHmmssddMMyyyy]. Urutan = jumlah nota berbeda hari ini + 1.
    public static String makeNotaId(Calendar c) {
        String[] seen = new String[DataStoreDesktop.transactionCount + 1];
        int seenCount = 0, today = getDayNumber(c);
        for (int i = 0; i < DataStoreDesktop.transactionCount; i++) {
            if (DataStoreDesktop.trxDayNumbers[i] != today) { continue; }
            boolean found = false;
            for (int k = 0; k < seenCount; k++) { if (seen[k].equals(DataStoreDesktop.trxNotaIds[i])) { found = true; } }
            if (!found) { seen[seenCount] = DataStoreDesktop.trxNotaIds[i]; seenCount++; }
        }
        return "" + (seenCount + 1) + pad2(c.get(Calendar.HOUR_OF_DAY)) + pad2(c.get(Calendar.MINUTE)) + pad2(c.get(Calendar.SECOND))
                + pad2(c.get(Calendar.DAY_OF_MONTH)) + pad2(c.get(Calendar.MONTH) + 1) + c.get(Calendar.YEAR);
    }

    // Linear Search: indeks produk dari nama (-1 jika tidak ada)
    public static int findProduct(String name) {
        for (int i = 0; i < DataStoreDesktop.productCount; i++) { if (DataStoreDesktop.productNames[i].equals(name)) { return i; } }
        return -1;
    }

    // Selection Sort: indeks produk urut nama A-Z
    public static int[] sortedProductIndexes() {
        int n = DataStoreDesktop.productCount;
        int[] idx = new int[n];
        for (int i = 0; i < n; i++) { idx[i] = i; }
        for (int i = 0; i < n - 1; i++) {
            int min = i;
            for (int j = i + 1; j < n; j++) {
                if (DataStoreDesktop.productNames[idx[j]].toLowerCase().compareTo(DataStoreDesktop.productNames[idx[min]].toLowerCase()) < 0) { min = j; }
            }
            int tmp = idx[i]; idx[i] = idx[min]; idx[min] = tmp;
        }
        return idx;
    }

    public static String stockStatus(int i) {
        if (DataStoreDesktop.stocks[i] <= 0) { return "Habis"; }
        return DataStoreDesktop.stocks[i] <= 5 ? "Menipis" : "Aman";
    }

    // Rekap laporan. period: 0 Hari ini, 1 Kemarin, 2 Minggu ini, 3 Bulan ini
    public static void buildReport(int period) {
        Calendar now = Calendar.getInstance();
        int today = getDayNumber(now), monthKey = getMonthKey(now), n, start;
        boolean hourly = period <= 1;
        if (hourly) { n = 24; start = period == 0 ? today : today - 1; }
        else if (period == 2) { n = 7; start = today - 6; }
        else { n = now.get(Calendar.DAY_OF_MONTH); start = today - n + 1; }
        pointCount = n; omzet = 0; laba = 0; cash = 0; qris = 0; transfer = 0;
        for (int k = 0; k < n; k++) {
            omzetPoints[k] = 0; labaPoints[k] = 0;
            labels[k] = hourly ? k + ":00" : "H" + (k + 1);
        }
        String[] seen = new String[DataStoreDesktop.transactionCount + 1];
        int seenCount = 0;
        for (int i = 0; i < DataStoreDesktop.transactionCount; i++) {
            boolean ok;
            if (period == 3) { ok = DataStoreDesktop.trxMonthKeys[i] == monthKey; }
            else if (hourly) { ok = DataStoreDesktop.trxDayNumbers[i] == start; }
            else { ok = DataStoreDesktop.trxDayNumbers[i] >= start && DataStoreDesktop.trxDayNumbers[i] <= today; }
            if (!ok) { continue; }
            omzet += DataStoreDesktop.trxRevenues[i]; laba += DataStoreDesktop.trxProfits[i];
            String m = DataStoreDesktop.trxMethods[i];
            if (m.equals("QRIS")) { qris += DataStoreDesktop.trxRevenues[i]; }
            else if (m.equals("Transfer")) { transfer += DataStoreDesktop.trxRevenues[i]; }
            else { cash += DataStoreDesktop.trxRevenues[i]; }
            int slot = hourly ? Integer.parseInt(DataStoreDesktop.trxDateTimes[i].substring(12, 14)) : DataStoreDesktop.trxDayNumbers[i] - start;
            if (slot >= 0 && slot < n) { omzetPoints[slot] += DataStoreDesktop.trxRevenues[i]; labaPoints[slot] += DataStoreDesktop.trxProfits[i]; }
            boolean found = false;
            for (int k = 0; k < seenCount; k++) { if (seen[k].equals(DataStoreDesktop.trxNotaIds[i])) { found = true; } }
            if (!found) { seen[seenCount] = DataStoreDesktop.trxNotaIds[i]; seenCount++; }
        }
        notaCount = seenCount;
    }
}
