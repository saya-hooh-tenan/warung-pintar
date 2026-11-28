package com.warungpintar.desktop;

import java.awt.Dimension;
import javax.swing.JFrame;

/*
 * LoginFrame : jendela untuk LoginView. Setelah login berhasil, DashboardFrame dibuka dan jendela ini ditutup.
 */
public class LoginFrame extends JFrame {
    public LoginFrame() {
        super("WarungPintar - Masuk");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setContentPane(new LoginView(new Runnable() {
            public void run() { new DashboardFrame().setVisible(true); dispose(); }
        }));
        setSize(1100, 720);
        setMinimumSize(new Dimension(700, 560));
        setLocationRelativeTo(null);
    }
}
