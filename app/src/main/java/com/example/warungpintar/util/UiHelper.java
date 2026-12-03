package com.example.warungpintar.util;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.net.Uri;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.EditText;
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
 *   - tampilan kosong (empty state)
 *   - ANIMASI: sentuhan tombol/kartu, kartu masuk bertahap, popup masuk, batang tumbuh, denyut
 *
 * Semua animasi memakai view.animate() (ViewPropertyAnimator) bawaan Android:
 * tulis nilai akhirnya (alpha, scale, translation), tentukan durasi, lalu Android yang menghitung
 * gerakan di antaranya. Tanpa library, dan setiap baris mudah dijelaskan.
 */
public class UiHelper {

    // Mengingat tab mana yang sedang terbuka
    private static String currentTab = "";

    // Mengingat popup yang sedang terbuka (hanya SATU popup terbuka pada satu waktu)
    private static Dialog activeDialog = null;

    // ===============================================================
    // ANIMASI 1: UMPAN BALIK SENTUHAN (tekan = mengecil, lepas = memantul kembali)
    // ===============================================================

    // === KONSTRUKSI: OBJEK LISTENER TUNGGAL ===
    // APA FUNGSI : satu "pendengar sentuhan" yang dipakai bersama oleh semua tombol, kartu, chip, dan baris.
    // CARA KERJA : onTouch() dipanggil Android setiap jari menyentuh view:
    //   - ACTION_DOWN (jari menekan)            -> view mengecil ke skala 0,96 selama 80 ms (melambat di akhir)
    //   - ACTION_UP / ACTION_CANCEL (jari lepas, atau gesture dibatalkan karena halaman digulir)
    //                                           -> view kembali ke skala 1,0 selama 120 ms dengan efek memantul
    //                                              (OvershootInterpolator = sedikit melewati 1,0 lalu kembali)
    //   return false = "saya belum menghabiskan sentuhan ini", sehingga klik biasa (onClick dan efek ripple)
    //   tetap berjalan normal. Kita hanya "menumpang" menambah animasi.
    //   setStartDelay(0) wajib: animate() mengingat jeda lama dari animasi sebelumnya (mis. animasi masuk).
    private static final View.OnTouchListener TAP_LISTENER = new View.OnTouchListener() {
        @SuppressLint("ClickableViewAccessibility")
        @Override
        public boolean onTouch(View view, MotionEvent event) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                view.animate().scaleX(0.95f).scaleY(0.95f)
                        .setDuration(80).setStartDelay(0)
                        .setInterpolator(new DecelerateInterpolator())
                        .start();
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                view.animate().scaleX(1.0f).scaleY(1.0f)
                        .setDuration(120).setStartDelay(0)
                        .setInterpolator(new OvershootInterpolator(2f))
                        .start();
            }
            return false;
        }
    };

    // APA FUNGSI : memasang animasi sentuhan di SATU view (kartu produk, baris, tombol, chip, segmen).
    // CARA KERJA : cukup menyambungkan TAP_LISTENER ke view tersebut.
    public static void attachTapAnimation(View v) {
        v.setOnTouchListener(TAP_LISTENER);
    }

    // === KONSTRUKSI: PERULANGAN WHILE + ARRAY SEBAGAI "TUMPUKAN" ===
    // APA FUNGSI : memasang animasi sentuhan di SEMUA view yang bisa diketuk di dalam sebuah layar / popup / baris,
    //              tanpa perlu menulis id satu per satu.
    // CARA KERJA : kita menelusuri pohon view dengan array "stack" (tumpukan view yang menunggu diperiksa):
    //   1) taruh view awal di tumpukan, 2) selama tumpukan tidak kosong: ambil satu view dari ujung,
    //   3) bila view itu bisa diketuk (isClickable) dan bukan kotak isian (EditText) -> pasang animasi sentuhan,
    //   4) bila view itu ViewGroup (wadah), masukkan semua anaknya ke tumpukan, 5) ulangi.
    //   Jika tumpukan penuh, ukurannya digandakan dengan perulangan for (sama seperti array di DataStore).
    public static void attachTapToClickables(View root) {
        if (root == null) {
            return;
        }
        View[] stack = new View[64];
        int size = 0;
        stack[size] = root;
        size++;

        while (size > 0) {
            size--;
            View current = stack[size];

            if (current.isClickable() && !(current instanceof EditText)) {
                attachTapAnimation(current);
            }

            if (current instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) current;
                for (int i = 0; i < group.getChildCount(); i++) {
                    if (size >= stack.length) {
                        View[] bigger = new View[stack.length * 2];
                        for (int k = 0; k < size; k++) {
                            bigger[k] = stack[k];
                        }
                        stack = bigger;
                    }
                    stack[size] = group.getChildAt(i);
                    size++;
                }
            }
        }
    }

    // ===============================================================
    // ANIMASI 2: KARTU / BARIS MASUK BERTAHAP (fade-in + naik)
    // ===============================================================

    // APA FUNGSI : membuat satu kartu "muncul" pelan-pelan: transparan -> terlihat sambil naik dari bawah.
    // CARA KERJA : 1) kondisi awal: alpha = 0 (tak terlihat) dan translationY = 24 (24 piksel lebih rendah),
    //              2) animate() menuju alpha = 1 dan translationY = 0 (posisi aslinya) selama 220 ms,
    //              3) setStartDelay = 30 ms x nomor urut kartu, tetapi paling lama 240 ms.
    //                 Hasilnya kartu pertama muncul lebih dulu, kartu berikutnya menyusul satu per satu
    //                 (efek "stagger"), namun daftar panjang tidak pernah menunggu terlalu lama.
    public static void animateCardEntrance(View v, int index) {
        if (index < 0) {
            index = 0;
        }
        long delay = 30L * index;
        if (delay > 240) {
            delay = 240;
        }
        v.setAlpha(0f);
        v.setTranslationY(24f);
        v.animate().alpha(1f).translationY(0f)
                .setDuration(220).setStartDelay(delay)
                .setInterpolator(new DecelerateInterpolator())
                .start();
    }

    // APA FUNGSI : menganimasikan beberapa anak pertama sebuah wadah agar muncul berurutan (dipakai saat layar dibuka).
    // CARA KERJA : perulangan for memanggil animateCardEntrance untuk anak ke-0, ke-1, ... sampai "count" anak
    //              (atau sampai anak habis). Hanya bagian atas layar yang dianimasikan; daftar produk yang
    //              dibuat Java menganimasikan dirinya sendiri.
    public static void animateChildrenEntrance(ViewGroup container, int count) {
        int total = container.getChildCount();
        if (count > total) {
            count = total;
        }
        for (int i = 0; i < count; i++) {
            animateCardEntrance(container.getChildAt(i), i);
        }
    }

    // ===============================================================
    // ANIMASI 3: POPUP (DIALOG) MASUK
    // ===============================================================

    // APA FUNGSI : popup biasa muncul dengan fade-in + membesar halus.
    // CARA KERJA : kondisi awal alpha 0 dan skala 0,94 (sedikit lebih kecil); animate() menuju alpha 1 dan skala 1,0
    //              selama 180 ms dengan gerakan melambat di akhir.
    public static void animateDialogEntrance(View root) {
        root.setAlpha(0f);
        root.setScaleX(0.94f);
        root.setScaleY(0.94f);
        root.animate().alpha(1f).scaleX(1f).scaleY(1f)
                .setDuration(180).setStartDelay(0)
                .setInterpolator(new DecelerateInterpolator())
                .start();
    }

    // APA FUNGSI : keranjang (bottom sheet) meluncur naik dari bawah sambil fade-in.
    // CARA KERJA : kondisi awal alpha 0 dan translationY = 120 (lebih rendah); animate() menuju posisi aslinya selama 200 ms.
    public static void animateSheetEntrance(View root) {
        root.setAlpha(0f);
        root.setTranslationY(120f);
        root.animate().alpha(1f).translationY(0f)
                .setDuration(200).setStartDelay(0)
                .setInterpolator(new DecelerateInterpolator())
                .start();
    }

    // ===============================================================
    // ANIMASI 4: BATANG DIAGRAM TUMBUH + DENYUT
    // ===============================================================

    // APA FUNGSI : batang diagram "tumbuh" dari kiri sampai panjang akhirnya (0% -> 100%) selama 400 ms.
    // CARA KERJA : panjang akhir sudah dipasang lewat layout_weight oleh ReportActivity. Di sini kita memperkecil
    //              tampilan batang menjadi lebar 0 (scaleX = 0) dengan titik tumpu di tepi KIRI (pivotX = 0), lalu
    //              animate() mengembalikan scaleX ke 1. Hasilnya batang memanjang dari kiri ke kanan.
    public static void animateBarGrow(View bar) {
        bar.setPivotX(0f);
        bar.setScaleX(0f);
        bar.animate().scaleX(1f)
                .setDuration(400).setStartDelay(0)
                .setInterpolator(new DecelerateInterpolator())
                .start();
    }

    // APA FUNGSI : "denyut" kecil pada sebuah view (dipakai bilah keranjang saat barang bertambah).
    // CARA KERJA : membesar ke 1,04 selama 90 ms; saat selesai (withEndAction) kembali ke 1,0 selama 120 ms.
    public static void pulse(final View v) {
        v.animate().scaleX(1.04f).scaleY(1.04f)
                .setDuration(90).setStartDelay(0)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        v.animate().scaleX(1f).scaleY(1f)
                                .setDuration(120).setStartDelay(0)
                                .setInterpolator(new DecelerateInterpolator())
                                .start();
                    }
                })
                .start();
    }

    // ===============================================================
    // TAMPILAN KOSONG (EMPTY STATE)
    // ===============================================================

    // APA FUNGSI : menampilkan tampilan kosong berisi ikon vektor, judul, dan subjudul penjelas.
    // CARA KERJA : "emptyRoot" adalah view hasil <include layout="@layout/view_empty_state">. Kita cari ikon dan dua
    //              teks di dalamnya, isi, tampilkan (VISIBLE), lalu animasikan masuk.
    public static void showEmptyState(View emptyRoot, int iconResource, String title, String subtitle) {
        ImageView icon = emptyRoot.findViewById(R.id.ivEmptyIcon);
        TextView tvTitle = emptyRoot.findViewById(R.id.tvEmptyTitle);
        TextView tvSubtitle = emptyRoot.findViewById(R.id.tvEmptySubtitle);

        icon.setImageResource(iconResource);
        tvTitle.setText(title);
        tvSubtitle.setText(subtitle);
        emptyRoot.setVisibility(View.VISIBLE);
        animateCardEntrance(emptyRoot, 0);
    }

    // APA FUNGSI : menyembunyikan tampilan kosong (dipakai bila ada data untuk ditampilkan).
    public static void hideEmptyState(View emptyRoot) {
        emptyRoot.setVisibility(View.GONE);
    }

    // ===============================================================
    // BILAH TAB DI BAWAH
    // ===============================================================

    // APA FUNGSI : dipanggil SATU kali di onCreate() setiap layar tab.
    // CARA KERJA : 1) pastikan penyimpanan permanen sudah dibuka dan data akun dimuat,
    //              2) jika ternyata belum ada akun yang masuk, kembali ke layar login,
    //              3) beri tab aktif pil hijau + ikon putih, tab lain ikon sage,
    //              4) pasang animasi sentuhan di semua view yang bisa diketuk pada layar ini.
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

        attachTapToClickables(activity.findViewById(android.R.id.content));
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
    //              memilih layar, 3) buka layar TANPA animasi geser (tab bar tetap diam di tempatnya;
    //              isi layar baru muncul dengan animasi kartu masuk), 4) tutup layar lama.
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
        current.overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);   // pindah tab dengan fade halus
        current.finish();                          // tutup tab lama (data tetap aman di DataStore)
        current.overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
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
    //              6) pasang animasi sentuhan pada semua tombol di dalam popup,
    //              7) tampilkan, lalu animasikan masuk: bottom sheet meluncur naik, dialog biasa fade + membesar,
    //              8) ingat popup ini. Pemanggil lalu mengisi view dengan dialog.findViewById(...).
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

        View content = dialog.findViewById(android.R.id.content);
        attachTapToClickables(content);

        dialog.show();

        if (content != null) {
            if (bottomSheet) {
                animateSheetEntrance(content);
            } else {
                animateDialogEntrance(content);
            }
        }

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
    //              Total dan uang diterima bertipe long sehingga nominal besar tetap tepat.
    public static void showReceiptDialog(Activity activity, int trxNumber, boolean justPaid) {
        Dialog dialog = showDialog(activity, R.layout.dialog_receipt, false);

        String itemsText = "";
        String notaId = "";
        String dateTime = "";
        String method = "";
        long total = 0;
        long paid = 0;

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

    // APA FUNGSI : menampilkan ikon produk nomor "p" di dalam kotak pastel (sudut 12dp).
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

    // APA FUNGSI : chip kategori / pembayaran (kapsul 50dp). Terpilih = pil emerald + teks putih.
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
    public static void styleStatusBadge(Context context, TextView badge, long stock) {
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
    public static void styleStockPill(Context context, TextView pill, long stock) {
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
