package com.example.warungpintar;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.example.warungpintar.data.DataStore;
import com.example.warungpintar.util.UiHelper;
import com.example.warungpintar.util.ProductHelper;
// === KONSTRUKSI: PACKAGE ===
// APA FUNGSI : file ini berada di package utama "com.example.warungpintar" (layar-layar aplikasi).
// CARA KERJA : data ada di ".data" (DataStore) dan alat bantu ada di ".util" (ProductHelper, UiHelper).

/**
 * LAYAR LOGIN MERCHANT: masuk dengan akun yang sudah ada, atau "Buat Akun Baru".
 * File layout: res/layout/activity_login.xml
 *
 * Cara kerja sebuah layar di Android:
 *   1. onCreate() berjalan ketika layar dibuka -> kita menghubungkan view XML ke variabel Java.
 *   2. Tombol di XML punya android:onClick="onLoginClick" -> saat diketuk, Android memanggil
 *      method onLoginClick() di bawah.
 *
 * LOGIN OTOMATIS: jika di HP ini ada sesi tersimpan (loggedInUsername), layar login dilewati
 * dan CashierActivity langsung dibuka. Sesi hanya dihapus saat pengguna menekan "Keluar Akun".
 */
public class LoginActivity extends AppCompatActivity {

    // Variabel yang menunjuk ke view di XML
    private EditText etUsername, etPassword, etConfirmPassword;
    private TextView tvLoginMessage, tvLoginTitle, tvLoginSubtitle, btnLoginAction, segLogin, segRegister;
    private View layoutConfirm;

    private boolean isRegisterMode = false;   // false = tab "Masuk", true = tab "Buat Akun Baru"
    private int failedAttempts = 0;           // menghitung login yang salah

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // APA FUNGSI : membuka penyimpanan permanen dan melewati layar login bila sudah ada sesi.
        // CARA KERJA : ensureLoaded membaca "loggedInUsername" dari SharedPreferences. Jika isinya
        //              ada, kita langsung membuka CashierActivity, menutup layar ini, dan keluar
        //              dari onCreate dengan return (layout login tidak sempat ditampilkan).
        DataStore.ensureLoaded(this);
        if (!DataStore.loggedInUser.isEmpty()) {
            startActivity(new Intent(this, CashierActivity.class));
            finish();
            return;
        }

        // APA FUNGSI : menampilkan layout dan menghubungkan semua view.
        // CARA KERJA : setContentView memuat activity_login.xml; findViewById mencari
        //              view yang android:id-nya sama dengan nama di dalam kurung, di XML itu.
        setContentView(R.layout.activity_login);
        etUsername = findViewById(R.id.etUsername);
        etPassword = findViewById(R.id.etPassword);
        etConfirmPassword = findViewById(R.id.etConfirmPassword);
        tvLoginMessage = findViewById(R.id.tvLoginMessage);
        tvLoginTitle = findViewById(R.id.tvLoginTitle);
        tvLoginSubtitle = findViewById(R.id.tvLoginSubtitle);
        btnLoginAction = findViewById(R.id.btnLoginAction);
        segLogin = findViewById(R.id.segLogin);
        segRegister = findViewById(R.id.segRegister);
        layoutConfirm = findViewById(R.id.layoutConfirm);

        // APA FUNGSI : pedagang baru (belum ada akun sama sekali di HP ini) langsung diarahkan ke "Buat Akun Baru".
        // CARA KERJA : DataStore.hasAnyAccount() false -> isRegisterMode = true sebelum tampilan digambar.
        if (!DataStore.hasAnyAccount()) {
            isRegisterMode = true;
        }

        updateMode();

        // APA FUNGSI : animasi pembuka layar login.
        // CARA KERJA : header muncul lebih dulu (indeks 0), kartu form menyusul (indeks 1) dengan fade-in + naik;
        //              lalu semua tombol / segmen diberi animasi sentuhan (mengecil saat ditekan).
        UiHelper.animateCardEntrance(findViewById(R.id.layoutLoginHeader), 0);
        UiHelper.animateCardEntrance(findViewById(R.id.layoutLoginCard), 2);
        UiHelper.attachTapToClickables(findViewById(android.R.id.content));
    }

    // ===============================================================
    // TAB "MASUK" <-> "BUAT AKUN BARU"
    // ===============================================================

    // APA FUNGSI : dua tombol tab di bagian atas kartu putih.
    // CARA KERJA : tag tombol berisi "Login" atau "Register". Kita simpan pilihannya di variabel
    //              boolean isRegisterMode, lalu menggambar ulang tampilan dan menghapus pesan lama.
    public void onModeClick(View view) {
        isRegisterMode = view.getTag().toString().equals("Register");
        tvLoginMessage.setText("");
        updateMode();
        UiHelper.animateCardEntrance(tvLoginSubtitle, 0);   // teks judul "berganti" dengan halus
    }

    // APA FUNGSI : menyesuaikan tampilan dengan mode yang dipilih.
    // CARA KERJA : if-else: mode daftar menampilkan kolom "Ulangi password" dan mengganti teks
    //              judul + tombol; mode masuk menyembunyikan kolom itu (View.GONE).
    private void updateMode() {
        UiHelper.setSegmentLook(this, segLogin, !isRegisterMode);
        UiHelper.setSegmentLook(this, segRegister, isRegisterMode);

        // === KONSTRUKSI: IF-ELSE ===
        if (isRegisterMode) {
            tvLoginTitle.setText("Daftarkan toko Anda");
            tvLoginSubtitle.setText("Buat akun merchant untuk mulai mencatat penjualan dan stok");
            layoutConfirm.setVisibility(View.VISIBLE);
            btnLoginAction.setText("Buat Akun");
        } else {
            tvLoginTitle.setText("Selamat datang kembali");
            tvLoginSubtitle.setText("Masuk ke akun toko Anda untuk mulai berjualan");
            layoutConfirm.setVisibility(View.GONE);
            btnLoginAction.setText("Masuk");
        }
    }

    // Dipanggil tombol utama (android:onClick="onLoginClick"): masuk ATAU buat akun, tergantung mode
    public void onLoginClick(View view) {
        if (isRegisterMode) {
            registerAccount();
        } else {
            loginAccount();
        }
    }

    // APA FUNGSI : menampilkan pesan kesalahan merah dengan animasi muncul.
    // CARA KERJA : isi teks, lalu animateCardEntrance membuatnya fade-in + naik sehingga pengguna sadar ada pesan baru.
    private void showError(String message) {
        tvLoginMessage.setText(message);
        UiHelper.animateCardEntrance(tvLoginMessage, 0);
    }

    // ===============================================================
    // MASUK
    // ===============================================================
    private void loginAccount() {

        // APA FUNGSI : membaca isian pengguna.
        // CARA KERJA : getText().toString() mengambil teks; trim() membuang spasi di awal dan akhir.
        // === KONSTRUKSI: METHOD STRING ===
        String username = etUsername.getText().toString().trim().toLowerCase();
        String password = etPassword.getText().toString().trim();

        // APA FUNGSI : berhenti jika ada kolom kosong.
        // CARA KERJA : isEmpty() bernilai true untuk "" -> tampilkan pesan lalu keluar dengan return.
        // === KONSTRUKSI: IF-ELSE ===
        if (username.isEmpty() || password.isEmpty()) {
            showError("Username dan password harus diisi.");
            return;
        }

        // APA FUNGSI : login lintas perangkat (Firebase dicek dulu di DataStore.authLogin).
        // CARA KERJA : tombol dikunci + teks "Menghubungkan ke server..." selama menunggu; hasil datang lewat callback.
        setBusy(true);
        DataStore.authLogin(username, password, error -> {
            setBusy(false);
            if (error.isEmpty()) {
                openCashier();
            } else {
                failedAttempts++;
                showError(error);
                etPassword.setText("");
            }
        });
    }

    // APA FUNGSI : mengunci/membuka tombol agar tidak terklik dua kali saat menunggu server.
    private void setBusy(boolean busy) {
        btnLoginAction.setEnabled(!busy);
        if (busy) { showError("Menghubungkan ke server..."); }
    }

    // ===============================================================
    // BUAT AKUN BARU
    // ===============================================================
    private void registerAccount() {
        String username = etUsername.getText().toString().trim().toLowerCase();
        String password = etPassword.getText().toString().trim();
        String confirm = etConfirmPassword.getText().toString().trim();

        // APA FUNGSI : rangkaian pemeriksaan sebelum akun dibuat.
        // CARA KERJA : setiap if memeriksa satu syarat. Jika gagal, tampilkan pesan lalu return
        //              sehingga pemeriksaan berikutnya (dan penyimpanan) tidak dijalankan.
        if (username.isEmpty() || password.isEmpty() || confirm.isEmpty()) {
            showError("Semua kolom harus diisi.");
            return;
        }
        if (!ProductHelper.isValidUsername(username)) {
            showError("Username 3-20 karakter: huruf kecil, angka, _ atau -");
            return;
        }
        if (!ProductHelper.isValidPassword(password)) {
            showError("Password 4-30 karakter dan tanpa tanda | atau ;");
            return;
        }
        if (!password.equals(confirm)) {
            showError("Password dan ulangi password tidak sama.");
            return;
        }

        // APA FUNGSI : daftar akun baru. DataStore.authRegister menolak username yang sudah ada di HP ATAU di Firebase.
        // CARA KERJA : sama seperti login: tombol dikunci sampai server menjawab.
        setBusy(true);
        DataStore.authRegister(username, password, error -> {
            setBusy(false);
            if (error.isEmpty()) { openCashier(); } else { showError(error); }
        });
    }

    // Membuka tab Kasir dan menutup layar login (tombol Back tidak kembali ke login)
    private void openCashier() {
        startActivity(new Intent(this, CashierActivity.class));
        finish();
    }
}
