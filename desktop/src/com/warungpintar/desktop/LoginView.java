package com.warungpintar.desktop;

import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import javax.swing.*;

/*
 * LoginView : isi layar Masuk / Buat Akun Baru (kartu putih 400px di tengah kanvas #F5F6F2).
 * CARA KERJA : toggle pill memilih mode; tombol utama memanggil DataStoreDesktop.authLogin / authRegister
 *              (cek Firebase dulu). Selama menunggu server, tombol dikunci dan tampil "Menghubungkan ke server...".
 */
public class LoginView extends JPanel {
    private boolean registerMode = false;
    private UiHelperDesktop.PillButton segLogin = UiHelperDesktop.chip("Masuk");
    private UiHelperDesktop.PillButton segRegister = UiHelperDesktop.chip("Buat Akun Baru");
    private UiHelperDesktop.PillButton btnAction = UiHelperDesktop.primary("Masuk");
    private UiHelperDesktop.RoundField tfUser = new UiHelperDesktop.RoundField("Username");
    private UiHelperDesktop.RoundPasswordField pfPass = new UiHelperDesktop.RoundPasswordField("Kata sandi");
    private JLabel lblError = UiHelperDesktop.label(" ", 13, false, UiHelperDesktop.RED);
    private Runnable onSuccess;

    public LoginView(Runnable onSuccess) {
        this.onSuccess = onSuccess;
        setBackground(UiHelperDesktop.BG);
        setLayout(new GridBagLayout());   // GridBagLayout kosong = isi otomatis di tengah

        // ----- Kartu putih -----
        UiHelperDesktop.RoundPanel card = UiHelperDesktop.card();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBorder(BorderFactory.createEmptyBorder(28, 28, 28, 28));
        card.setPreferredSize(new Dimension(400, 440));

        // ----- Header merek -----
        JLabel brand = UiHelperDesktop.label("🛒 WarungPintar", 26, true, UiHelperDesktop.DARK);
        brand.setFont(UiHelperDesktop.emojiFont(26).deriveFont(Font.BOLD));
        JLabel sub = UiHelperDesktop.label("Kasir & stok untuk warung Anda", 13, false, UiHelperDesktop.MUTED);
        brand.setAlignmentX(CENTER_ALIGNMENT); sub.setAlignmentX(CENTER_ALIGNMENT);

        // ----- Toggle pill Masuk | Buat Akun Baru -----
        UiHelperDesktop.RoundPanel seg = new UiHelperDesktop.RoundPanel(new Color(0xEC, 0xEE, 0xE8), null, UiHelperDesktop.R_PILL);
        seg.setLayout(new GridLayout(1, 2, 4, 0));
        seg.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
        seg.add(segLogin); seg.add(segRegister);
        seg.setMaximumSize(new Dimension(Integer.MAX_VALUE, 46));

        // ----- Susun semua baris -----
        tfUser.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));
        pfPass.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));
        btnAction.setMaximumSize(new Dimension(Integer.MAX_VALUE, 46));
        btnAction.setAlignmentX(CENTER_ALIGNMENT);
        lblError.setAlignmentX(LEFT_ALIGNMENT);
        card.add(brand); card.add(sub); card.add(Box.createVerticalStrut(18));
        card.add(seg); card.add(Box.createVerticalStrut(16));
        card.add(tfUser); card.add(Box.createVerticalStrut(10));
        card.add(pfPass); card.add(Box.createVerticalStrut(8));
        card.add(lblError); card.add(Box.createVerticalStrut(10));
        card.add(btnAction);
        add(card);

        // ----- Aksi tombol -----
        segLogin.addActionListener(new ActionListener() { public void actionPerformed(ActionEvent e) { setMode(false); } });
        segRegister.addActionListener(new ActionListener() { public void actionPerformed(ActionEvent e) { setMode(true); } });
        ActionListener submit = new ActionListener() { public void actionPerformed(ActionEvent e) { submitForm(); } };
        btnAction.addActionListener(submit);
        pfPass.addActionListener(submit);   // tekan Enter = kirim
        setMode(false);
    }

    // Mengganti mode: toggle aktif, teks tombol, pesan error dibersihkan
    private void setMode(boolean register) {
        registerMode = register;
        segLogin.setActive(!register); segRegister.setActive(register);
        btnAction.setText(register ? "Buat Akun" : "Masuk");
        lblError.setText(" ");
    }

    // Kunci/buka tombol agar tidak terklik dua kali saat menunggu Firebase
    private void setBusy(boolean busy) {
        btnAction.setEnabled(!busy); segLogin.setEnabled(!busy); segRegister.setEnabled(!busy);
        if (busy) { lblError.setForeground(UiHelperDesktop.MUTED); lblError.setText("Menghubungkan ke server..."); }
        else { lblError.setForeground(UiHelperDesktop.RED); }
    }

    // Validasi isian lalu panggil login/daftar lintas perangkat
    private void submitForm() {
        String u = tfUser.getText().trim().toLowerCase(), p = new String(pfPass.getPassword());
        lblError.setForeground(UiHelperDesktop.RED);
        if (u.isEmpty() || p.isEmpty()) { lblError.setText("Username dan kata sandi wajib diisi."); return; }
        if (!u.matches("[a-z0-9_-]{3,20}")) { lblError.setText("Username 3-20 karakter: huruf kecil, angka, _ atau -"); return; }
        setBusy(true);
        DataStoreDesktop.AuthCallback done = new DataStoreDesktop.AuthCallback() {
            public void onResult(String error) {
                setBusy(false);
                if (error.isEmpty()) { onSuccess.run(); } else { lblError.setText(error); }
            }
        };
        if (registerMode) { DataStoreDesktop.authRegister(u, p, done); } else { DataStoreDesktop.authLogin(u, p, done); }
    }
}
