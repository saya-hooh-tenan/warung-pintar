package com.warungpintar.desktop;

import javax.swing.SwingUtilities;

/*
 * MainDesktop : titik awal program (main). Membuka LoginFrame di thread tampilan Swing.
 */
public class MainDesktop {
    public static void main(String[] args) {
        SwingUtilities.invokeLater(new Runnable() {
            public void run() { new LoginFrame().setVisible(true); }
        });
    }
}
