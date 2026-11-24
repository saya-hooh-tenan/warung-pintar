package com.example.warungpintar.util;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import com.example.warungpintar.CashierActivity;
import com.example.warungpintar.HistoryActivity;
import com.example.warungpintar.LoginActivity;
import com.example.warungpintar.MainActivity;
import com.example.warungpintar.R;
import com.example.warungpintar.ReportActivity;
import com.example.warungpintar.data.DataStore;

import java.io.InputStream;

// === KONSTRUKSI: PACKAGE ===
// APA FUNGSI : UiHelper juga berada di package "util". Isinya kode yang dibutuhkan BEBERAPA layar,
//              jadi cukup ditulis satu kali di sini.
// CARA KERJA : Activity memanggil UiHelper.sesuatu(...). Tidak ada data yang disimpan di sini;
//              data selalu ada di DataStore.

/**
 * Alat bantu tampilan bersama:
 *   - bilah tab bawah (Kasir, Riwayat, Stok, Laporan) dengan ikon vektor
 *   - popup (dialog) dan popup struk
 *   - memilih gambar dari galeri + menampilkannya (emoji atau foto)
 *   - gaya chip, tombol segmen, dan pil status
 */
public class UiHelper {

    // Mengingat tab mana yang sedang terbuka
    private static String currentTab = "";

    // Mengingat popup yang sedang terbuka (hanya SATU popup terbuka pada satu waktu)
    private static Dialog activeDialog = null;

    // ===============================================================
    // BILAH TAB DI BAWAH
    // ===============================================================

    // APA FUNGSI : dipanggil SATU kali di onCreate() setiap layar tab.
    // CARA KERJA : 1) pastikan penyimpanan permanen sudah dibuka dan data akun dimuat,
    //              2) jika ternyata belum ada akun yang masuk, kembali ke layar login,
    //              3) beri tab aktif pil hijau + ikon putih, tab lain ikon sage.
    public static void setupScreen(Activity activity, String activeTab) {
        DataStore.ensureLoaded(activity);

        if (DataStore.loggedInUser.isEmpty()) {
            activity.startActivity(new Intent(activity, LoginActivity.class));
            activity.finish();
            return;
        }

        currentTab = activeTab;
        styleTab(activity, R.id.tabKasir, R.id.iconKasir, R.id.labelKasir, activeTab.equals("Kasir"));
        styleTab(activity, R.id.tabRiwayat, R.id.iconRiwayat, R.id.labelRiwayat, activeTab.equals("Riwayat"));
        styleTab(activity, R.id.tabStok, R.id.iconStok, R.id.labelStok, activeTab.equals("Stok"));
        styleTab(activity, R.id.tabLaporan, R.id.iconLaporan, R.id.labelLaporan, activeTab.equals("Laporan"));
    }

    // APA FUNGSI : memberi gaya pada SATU tab.
    // CARA KERJA : aktif = latar pil hijau emerald + ikon putih (#FFFFFF) + teks putih tebal.
    //              tidak aktif = tanpa latar + ikon sage (#A7C4B5) + teks sage.
    //              setColorFilter mewarnai ikon vektor dengan satu warna.
    private static void styleTab(Activity activity, int tabId, int iconId, int labelId, boolean active) {
        View tab = activity.findViewById(tabId);
        ImageView icon = activity.findViewById(iconId);
        TextView label = activity.findViewById(labelId);

        if (active) {
            tab.setBackgroundResource(R.drawable.bg_nav_active);
            icon.setColorFilter(activity.getColor(R.color.white));
            label.setTextColor(activity.getColor(R.color.white));
            label.setTypeface(null, Typeface.BOLD);
        } else {
            tab.setBackgroundResource(0);   // 0 = tanpa latar
            icon.setColorFilter(activity.getColor(R.color.sage));
            label.setTextColor(activity.getColor(R.color.sage));
            label.setTypeface(null, Typeface.NORMAL);
        }
    }

    // APA FUNGSI : membuka tab lain (dipanggil dari onTabClick di setiap Activity).
    // CARA KERJA : 1) kalau sudah di tab itu, tidak melakukan apa-apa, 2) switch pada nama tab untuk
    //              memilih layar, 3) buka layar TANPA animasi, 4) tutup layar lama.
    public static void openTab(Activity current, String tab) {
        if (tab.equals(currentTab)) {
            return;
        }

        Intent intent;

        // === KONSTRUKSI: SWITCH-CASE === satu case untuk setiap tab
        switch (tab) {
            case "Kasir":
                intent = new Intent(current, CashierActivity.class);
                break;
            case "Riwayat":
                intent = new Intent(current, HistoryActivity.class);
                break;
            case "Stok":
                intent = new Intent(current, MainActivity.class);
                break;
            case "Laporan":
                intent = new Intent(current, ReportActivity.class);
                break;
            default:
                return;   // tab tidak dikenal: abaikan
        }

        current.startActivity(intent);
        current.overridePendingTransition(0, 0);   // 0, 0 = tanpa animasi geser = pindah tab instan
        current.finish();                          // tutup tab lama (data tetap aman di DataStore)
        current.overridePendingTransition(0, 0);
    }

    // APA FUNGSI : tombol "Keluar Akun".
    // CARA KERJA : DataStore.logoutUser() menghapus sesi tersimpan (tidak login otomatis lagi),
    //              lalu kita membuka layar login dan menutup layar ini.
    public static void logout(Activity current) {
        DataStore.logoutUser();
        current.startActivity(new Intent(current, LoginActivity.class));
        current.finish();
    }

    // ===============================================================
    // POPUP (DIALOG)
    // ===============================================================

    // APA FUNGSI : membuka popup yang menampilkan salah satu layout dialog_*.xml.
    // CARA KERJA : 1) tutup popup lain yang masih terbuka, 2) buat Dialog tanpa judul, 3) muat layout,
    //              4) buat latar jendela transparan (supaya kartu putih membulat kita yang terlihat),
    //              5) atur ukuran: bottom sheet selebar layar di bawah, dialog biasa selebar 92%,
    //              6) tampilkan dan ingat. Pemanggil lalu mengisi view dengan dialog.findViewById(...).
    public static Dialog showDialog(Activity activity, int layoutResource, boolean bottomSheet) {
        closeDialog();

        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(layoutResource);

        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawableResource(android.R.color.transparent);

            if (bottomSheet) {
                window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT);
                window.setGravity(Gravity.BOTTOM);
            } else {
                int screenWidth = activity.getResources().getDisplayMetrics().widthPixels;
                window.setLayout((int) (screenWidth * 0.92), WindowManager.LayoutParams.WRAP_CONTENT);
            }
            // adjustResize = saat keyboard muncul, popup naik ke atas (tidak tertutup) dan isinya bisa digulir
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }

        dialog.show();
        activeDialog = dialog;
        return dialog;
    }

    // APA FUNGSI : menutup popup yang sedang terbuka (jika ada).
    // CARA KERJA : dismiss() lalu lupakan referensinya.
    public static void closeDialog() {
        if (activeDialog != null) {
            activeDialog.dismiss();
            activeDialog = null;
        }
    }

    // ===============================================================
    // POPUP STRUK ("Transaksi Berhasil!" dan "Struk Pembelian")
    // ===============================================================

    // APA FUNGSI : menampilkan struk SATU transaksi.
    //   justPaid = true  -> judul "Transaksi Berhasil!" dan tombol "Selesai" (setelah membayar)
    //   justPaid = false -> judul "Struk Pembelian" dan tombol "Tutup"     (tombol Struk di Riwayat)
    // CARA KERJA : 1) buka popup, 2) telusuri SEMUA baris transaksi dan kumpulkan yang bernomor sama,
    //              3) tulis hasilnya ke view, 4) atur teks tombol sesuai situasi.
    public static void showReceiptDialog(Activity activity, int trxNumber, boolean justPaid) {
        Dialog dialog = showDialog(activity, R.layout.dialog_receipt, false);

        String itemsText = "";
        String notaId = "";
        String dateTime = "";
        String method = "";
        int total = 0;
        int paid = 0;

        for (int i = 0; i < DataStore.transactionCount; i++) {
            if (DataStore.trxNumbers[i] == trxNumber) {
                itemsText = itemsText + DataStore.trxQuantities[i] + " x " + DataStore.trxProductNames[i]
                        + "   " + ProductHelper.formatRupiah(DataStore.trxRevenues[i]) + "\n";
                total = total + DataStore.trxRevenues[i];
                notaId = DataStore.trxNotaIds[i];
                dateTime = DataStore.trxDateTimes[i];
                method = DataStore.trxMethods[i];
                paid = DataStore.trxPaidAmounts[i];
            }
        }

        TextView tvHeading = dialog.findViewById(R.id.tvReceiptHeading);
        TextView tvNota = dialog.findViewById(R.id.tvReceiptNota);
        TextView tvTime = dialog.findViewById(R.id.tvReceiptTime);
        TextView tvMethod = dialog.findViewById(R.id.tvReceiptMethod);
        TextView tvItems = dialog.findViewById(R.id.tvReceiptItems);
        TextView tvTotal = dialog.findViewById(R.id.tvReceiptTotal);
        TextView tvPaid = dialog.findViewById(R.id.tvReceiptPaid);
        TextView tvChange = dialog.findViewById(R.id.tvReceiptChange);
        TextView btnClose = dialog.findViewById(R.id.btnReceiptClose);
        View rowPaid = dialog.findViewById(R.id.rowReceiptPaid);
        View rowChange = dialog.findViewById(R.id.rowReceiptChange);

        // === KONSTRUKSI: IF-ELSE === judul + teks tombol berbeda untuk "baru bayar" dan "lihat lagi"
        if (justPaid) {
            tvHeading.setText("Transaksi Berhasil!");
            btnClose.setText("Selesai");
        } else {
            tvHeading.setText("Struk Pembelian");
            btnClose.setText("Tutup");
        }

        tvNota.setText("#" + notaId);
        tvTime.setText(dateTime);
        tvMethod.setText(ProductHelper.getPaymentLabel(method));
        tvItems.setText(itemsText.trim());          // trim() membuang baris kosong terakhir
        tvTotal.setText(ProductHelper.formatRupiah(total));

        // Hanya pembayaran TUNAI yang punya "uang diterima" dan "kembalian"
        if (method.equals("Cash")) {
            rowPaid.setVisibility(View.VISIBLE);
            rowChange.setVisibility(View.VISIBLE);
            tvPaid.setText(ProductHelper.formatRupiah(paid));
            tvChange.setText(ProductHelper.formatRupiah(ProductHelper.calculateChange(paid, total)));
        } else {
            rowPaid.setVisibility(View.GONE);
            rowChange.setVisibility(View.GONE);
        }
    }

    // ===============================================================
    // MEMILIH GAMBAR DARI GALERI
    // ===============================================================

    // APA FUNGSI : membuka galeri HP supaya pengguna memilih satu gambar.
    // CARA KERJA : ACTION_OPEN_DOCUMENT = layar "pilih berkas" standar Android. CATEGORY_OPENABLE +
    //              jenis "image/*" = hanya gambar. startActivityForResult = buka layar itu DAN bawa
    //              jawabannya kembali ke onActivityResult() milik Activity (requestCode = tanda pengenal).
    public static void openImagePicker(Activity activity, int requestCode) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("image/*");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        activity.startActivityForResult(intent, requestCode);
    }

    // APA FUNGSI : mengambil alamat gambar dari jawaban galeri. Hasil "" jika tidak ada gambar.
    // CARA KERJA : 1) ambil Uri dari data, 2) minta Android mengingat izin membaca gambar itu
    //              (takePersistableUriPermission) supaya gambar masih bisa dibuka setelah aplikasi
    //              ditutup. Ini bisa gagal di beberapa HP, jadi dibungkus try-catch,
    //              3) kembalikan alamat sebagai teks (uri.toString()).
    public static String readPickedImage(Activity activity, Intent data) {
        if (data == null || data.getData() == null) {
            return "";
        }
        Uri uri = data.getData();

        try {
            activity.getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (Exception e) {
            // Beberapa aplikasi galeri tidak mengizinkan izin permanen; gambar tetap bisa dipakai sementara.
        }
        return uri.toString();
    }

    // ===============================================================
    // EMOJI ATAU FOTO PRODUK
    // ===============================================================

    // APA FUNGSI : menampilkan ikon produk nomor "p" di dalam kotak pastel.
    // CARA KERJA : 1) warnai kotak sesuai kategori, 2) jika produk punya foto galeri, coba tampilkan di
    //              ImageView, 3) jika tidak ada / gagal dibuka, tampilkan emoji.
    public static void bindProductIcon(Context context, View box, TextView tvEmoji, ImageView image,
                                       int p, int targetPixels) {
        styleIconBox(box, DataStore.productCategories[p]);

        boolean photoShown = false;
        String uri = DataStore.productImageUris[p];
        if (uri != null && !uri.isEmpty()) {
            photoShown = loadImageInto(context, image, uri, targetPixels);
        }

        if (photoShown) {
            image.setVisibility(View.VISIBLE);
            tvEmoji.setVisibility(View.GONE);
        } else {
            image.setVisibility(View.GONE);
            tvEmoji.setVisibility(View.VISIBLE);
            String emoji = DataStore.productEmojis[p];
            if (emoji == null || emoji.isEmpty()) {
                emoji = ProductHelper.getCategoryEmoji(DataStore.productCategories[p]);
            }
            tvEmoji.setText(emoji);
        }
    }

    // === KONSTRUKSI: SWITCH-CASE (kategori) ===
    // APA FUNGSI : memberi kotak ikon warna pastel sesuai kategorinya.
    // CARA KERJA : switch pada nama kategori lalu pilih drawable yang cocok.
    public static void styleIconBox(View box, String category) {
        switch (category) {
            case "Makanan":
                box.setBackgroundResource(R.drawable.bg_icon_makanan);
                break;
            case "Minuman":
                box.setBackgroundResource(R.drawable.bg_icon_minuman);
                break;
            case "Dapur":
                box.setBackgroundResource(R.drawable.bg_icon_dapur);
                break;
            default:
                box.setBackgroundResource(R.drawable.bg_icon_lainnya);
                break;
        }
    }

    // APA FUNGSI : memuat gambar dari galeri HP ke dalam ImageView TANPA library.
    //              Hasil true jika berhasil, false jika gambar tidak bisa dibuka.
    // CARA KERJA : foto kamera besar memakan banyak memori, jadi kita muat versi yang LEBIH KECIL:
    //              1) baca ukuran foto saja, 2) bagi dua terus (inSampleSize) sampai kira-kira
    //              sebesar yang dibutuhkan, 3) muat versi kecil itu dan pasang di ImageView.
    //              Semuanya di dalam try-catch: jika ada masalah kita cukup mengembalikan false.
    public static boolean loadImageInto(Context context, ImageView image, String uriText, int targetPixels) {
        try {
            Uri uri = Uri.parse(uriText);

            // Langkah 1: baca lebar dan tinggi saja (piksel belum dimuat)
            BitmapFactory.Options sizeOptions = new BitmapFactory.Options();
            sizeOptions.inJustDecodeBounds = true;
            InputStream firstStream = context.getContentResolver().openInputStream(uri);
            BitmapFactory.decodeStream(firstStream, null, sizeOptions);
            if (firstStream != null) {
                firstStream.close();
            }

            // Langkah 2: pilih seberapa kecil (1 = ukuran asli, 2 = setengah, 4 = seperempat ...)
            int sampleSize = 1;
            // === KONSTRUKSI: PERULANGAN WHILE ===
            // Terus dibagi dua selama foto masih minimal dua kali lebih besar dari yang dibutuhkan.
            while (sizeOptions.outWidth / (sampleSize * 2) >= targetPixels
                    && sizeOptions.outHeight / (sampleSize * 2) >= targetPixels) {
                sampleSize = sampleSize * 2;
            }

            // Langkah 3: muat versi kecilnya
            BitmapFactory.Options loadOptions = new BitmapFactory.Options();
            loadOptions.inSampleSize = sampleSize;
            InputStream secondStream = context.getContentResolver().openInputStream(uri);
            Bitmap bitmap = BitmapFactory.decodeStream(secondStream, null, loadOptions);
            if (secondStream != null) {
                secondStream.close();
            }

            if (bitmap == null) {
                return false;
            }
            image.setImageBitmap(bitmap);
            return true;
        } catch (Exception e) {
            return false;   // foto terhapus / izin hilang / bukan gambar
        }
    }

    // ===============================================================
    // GAYA CHIP, SEGMEN, DAN PIL
    // ===============================================================

    // APA FUNGSI : chip kategori / pembayaran. Terpilih = pil emerald + teks putih.
    public static void setChipLook(Context context, TextView chip, boolean selected) {
        if (selected) {
            chip.setBackgroundResource(R.drawable.bg_chip_selected);
            chip.setTextColor(context.getColor(R.color.white));
        } else {
            chip.setBackgroundResource(R.drawable.bg_chip_normal);
            chip.setTextColor(context.getColor(R.color.text_primary));
        }
    }

    // APA FUNGSI : satu bagian tombol segmen (Grid/List, Daftar stok/Log, Masuk/Buat Akun, periode laporan).
    // CARA KERJA : terpilih = latar emerald + teks putih; tidak terpilih = transparan + teks abu-abu.
    public static void setSegmentLook(Context context, TextView segment, boolean selected) {
        if (selected) {
            segment.setBackgroundResource(R.drawable.bg_segment_active);
            segment.setTextColor(context.getColor(R.color.white));
        } else {
            segment.setBackgroundResource(0);
            segment.setTextColor(context.getColor(R.color.text_secondary));
        }
    }

    // === KONSTRUKSI: SWITCH-CASE (status stok) ===
    // APA FUNGSI : pil "Aman" / "Menipis" / "Habis" beserta warnanya.
    // CARA KERJA : minta teks status dari ProductHelper, lalu switch pada teks itu untuk memilih warna.
    public static void styleStatusBadge(Context context, TextView badge, int stock) {
        String status = ProductHelper.getStockStatus(stock);
        badge.setText(status);

        switch (status) {
            case "Habis":
                badge.setBackgroundResource(R.drawable.bg_pill_red);
                badge.setTextColor(context.getColor(R.color.red_dark));
                break;
            case "Menipis":
                badge.setBackgroundResource(R.drawable.bg_pill_amber);
                badge.setTextColor(context.getColor(R.color.amber_dark));
                break;
            default:
                badge.setBackgroundResource(R.drawable.bg_pill_green);
                badge.setTextColor(context.getColor(R.color.emerald));
                break;
        }
    }

    // APA FUNGSI : pil stok kecil pada kartu / baris produk: "50 stok" atau "Habis".
    // CARA KERJA : merah jika kosong, kuning jika menipis, hijau jika aman. Latar pil solid dengan garis
    //              tepi putih tipis supaya tetap jelas di atas foto produk.
    public static void styleStockPill(Context context, TextView pill, int stock) {
        // === KONSTRUKSI: IF-ELSE ===
        if (stock <= 0) {
            pill.setText("Habis");
            pill.setBackgroundResource(R.drawable.bg_pill_red);
            pill.setTextColor(context.getColor(R.color.red_dark));
        } else if (stock <= ProductHelper.LOW_STOCK_LIMIT) {
            pill.setText(stock + " stok");
            pill.setBackgroundResource(R.drawable.bg_pill_amber);
            pill.setTextColor(context.getColor(R.color.amber_dark));
        } else {
            pill.setText(stock + " stok");
            pill.setBackgroundResource(R.drawable.bg_pill_green);
            pill.setTextColor(context.getColor(R.color.emerald));
        }
    }

    // APA FUNGSI : pil "Masuk" (hijau) atau "Keluar" (merah) pada log pergerakan.
    public static void styleMovementPill(Context context, TextView pill, String type) {
        pill.setText(type);
        if (type.equals("Masuk")) {
            pill.setBackgroundResource(R.drawable.bg_pill_green);
            pill.setTextColor(context.getColor(R.color.emerald));
        } else {
            pill.setBackgroundResource(R.drawable.bg_pill_red);
            pill.setTextColor(context.getColor(R.color.red_dark));
        }
    }

    // Pembantu kecil supaya baris Toast yang panjang tidak ditulis berulang-ulang
    public static void showMessage(Context context, String text) {
        Toast.makeText(context, text, Toast.LENGTH_SHORT).show();
    }
}
