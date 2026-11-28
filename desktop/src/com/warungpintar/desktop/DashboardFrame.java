package com.warungpintar.desktop;

import java.awt.Dimension;
import javax.swing.JFrame;

/*
 * DashboardFrame : jendela utama untuk DashboardView (sidebar + 4 layar). Ukuran awal 1100x720.
 * Tombol "Keluar Akun" mengosongkan data dan kembali ke LoginFrame.
 */
public class DashboardFrame extends JFrame {
    public DashboardFrame() {
        super("WarungPintar - @" + DataStoreDesktop.loggedInUser);
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setContentPane(new DashboardView(new Runnable() {
            public void run() { DataStoreDesktop.logoutUser(); new LoginFrame().setVisible(true); dispose(); }
        }));
        setSize(1100, 720);
        setMinimumSize(new Dimension(1000, 640));
        setLocationRelativeTo(null);
    }
}
