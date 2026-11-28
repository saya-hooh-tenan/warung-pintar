package com.warungpintar.desktop;

import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import javax.swing.*;
import javax.swing.plaf.basic.BasicScrollBarUI;

/*
 * UiHelperDesktop (cermin UiHelper.java Android & style.css Web)
 * APA FUNGSI : token desain (warna, radius, font) dan komponen Swing buatan sendiri yang digambar
 *              dengan Graphics2D: kartu bulat, tombol pill, kolom isian bulat, scrollbar tipis, dialog.
 * CARA KERJA : tiap komponen menimpa paintComponent(): mengaktifkan anti-aliasing lalu menggambar
 *              fillRoundRect / drawRoundRect dengan radius sesuai token (16 kartu, 12 tombol/isian, 50 pill).
 */
public class UiHelperDesktop {

    // ----- Token warna (sama dengan web/css/style.css) -----
    public static final Color BG = new Color(0xF5, 0xF6, 0xF2);       // kanvas
    public static final Color CARD = Color.WHITE;                      // kartu
    public static final Color BORDER = new Color(0xE2, 0xE8, 0xE4);   // garis kartu 1px
    public static final Color DARK = new Color(0x16, 0x38, 0x28);     // sidebar
    public static final Color GREEN = new Color(0x1E, 0x8E, 0x5A);    // aksen utama
    public static final Color GREEN_SOFT = new Color(0xE6, 0xF4, 0xEC);
    public static final Color TEXT = new Color(0x1A, 0x24, 0x20);
    public static final Color MUTED = new Color(0x5C, 0x6B, 0x64);
    public static final Color RED = new Color(0xD6, 0x45, 0x45);
    public static final Color RED_SOFT = new Color(0xFD, 0xE8, 0xE8);
    public static final Color GOLD = new Color(0xF4, 0xB4, 0x00);
    public static final Color GOLD_SOFT = new Color(0xFF, 0xF4, 0xD6);
    public static final int R_CARD = 16, R_BOX = 12, R_PILL = 50;   // radius sudut

    // ----- Font -----
    public static Font font(int style, int size) { return new Font("Segoe UI", style, size); }
    public static Font emojiFont(int size) { return new Font("Segoe UI Emoji", Font.PLAIN, size); }

    // ----- Label siap pakai -----
    public static JLabel label(String text, int size, boolean bold, Color color) {
        JLabel l = new JLabel(text);
        l.setFont(font(bold ? Font.BOLD : Font.PLAIN, size));
        l.setForeground(color);
        return l;
    }

    // Menyalakan anti-aliasing supaya sudut bulat halus
    private static Graphics2D smooth(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        return g2;
    }

    // ================= Kartu bulat (RoundPanel) =================
    // Panel transparan yang menggambar dirinya sebagai persegi bulat berisi warna + garis tepi 1px.
    public static class RoundPanel extends JPanel {
        private Color fill, line;
        private int radius;
        public RoundPanel(Color fill, Color line, int radius) {
            this.fill = fill; this.line = line; this.radius = radius;
            setOpaque(false);
        }
        public void setFill(Color c) { fill = c; repaint(); }
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = smooth(g);
            g2.setColor(fill);
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, radius, radius);
            if (line != null) { g2.setColor(line); g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, radius, radius); }
            g2.dispose();
            super.paintComponent(g);
        }
    }
    public static RoundPanel card() { return new RoundPanel(CARD, BORDER, R_CARD); }

    // Label kecil berbentuk pill (status: Aman / Menipis / Habis / Masuk / Keluar / metode bayar)
    public static RoundPanel pill(String text, Color bg, Color fg) {
        RoundPanel p = new RoundPanel(bg, null, R_PILL);
        p.setLayout(new FlowLayout(FlowLayout.CENTER, 10, 2));
        p.add(label(text, 11, true, fg));
        return p;
    }
    public static RoundPanel statusPill(String status) {
        if (status.equals("Habis") || status.equals("Keluar")) { return pill(status, RED_SOFT, RED); }
        if (status.equals("Menipis")) { return pill(status, GOLD_SOFT, new Color(0xA8, 0x7A, 0x00)); }
        return pill(status, GREEN_SOFT, GREEN);
    }

    // ================= Tombol pill/bulat (PillButton) =================
    // Gaya: isi hijau (utama), outline, atau "ghost". setActive(true) = terpilih (isi hijau).
    public static class PillButton extends JButton {
        private Color baseFill, baseText, outline;
        private int radius;
        private boolean hover = false, active = false;
        public PillButton(String text, Color fill, Color textColor, Color outline, int radius) {
            super(text);
            this.baseFill = fill; this.baseText = textColor; this.outline = outline; this.radius = radius;
            setFont(font(Font.BOLD, 13));
            setContentAreaFilled(false); setBorderPainted(false); setFocusPainted(false);
            setOpaque(false); setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setMargin(new Insets(8, 16, 8, 16));
            addMouseListener(new MouseAdapter() {
                public void mouseEntered(MouseEvent e) { hover = true; repaint(); }
                public void mouseExited(MouseEvent e) { hover = false; repaint(); }
            });
        }
        public void setActive(boolean on) { active = on; repaint(); }
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = smooth(g);
            Color fill = active ? GREEN : baseFill;
            Color text = active ? Color.WHITE : baseText;
            if (!isEnabled()) { fill = new Color(0xC9, 0xD2, 0xCD); text = Color.WHITE; }
            if (fill != null) {
                g2.setColor(hover && isEnabled() ? fill.darker() : fill);
                g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, radius, radius);
            }
            if (outline != null && !active) {
                g2.setColor(hover ? GREEN : outline);
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, radius, radius);
            }
            g2.setFont(getFont());
            FontMetrics fm = g2.getFontMetrics();
            g2.setColor(text);
            int tx = (getWidth() - fm.stringWidth(getText())) / 2, ty = (getHeight() - fm.getHeight()) / 2 + fm.getAscent();
            g2.drawString(getText(), tx, ty);
            g2.dispose();
        }
    }
    // Tiga gaya tombol siap pakai
    public static PillButton primary(String text) { return new PillButton(text, GREEN, Color.WHITE, null, R_BOX); }
    public static PillButton outlined(String text) { return new PillButton(text, Color.WHITE, GREEN, BORDER, R_BOX); }
    public static PillButton chip(String text) { return new PillButton(text, Color.WHITE, TEXT, BORDER, R_PILL); }

    // ================= Kolom isian bulat (RoundField / RoundPasswordField) =================
    private static void paintField(Graphics g, JComponent c, String hint, String text) {
        Graphics2D g2 = smooth(g);
        g2.setColor(Color.WHITE);
        g2.fillRoundRect(0, 0, c.getWidth() - 1, c.getHeight() - 1, R_BOX, R_BOX);
        g2.setColor(c.hasFocus() ? GREEN : BORDER);
        g2.drawRoundRect(0, 0, c.getWidth() - 1, c.getHeight() - 1, R_BOX, R_BOX);
        if (text.isEmpty() && !c.hasFocus()) {   // teks petunjuk (placeholder)
            g2.setColor(MUTED); g2.setFont(c.getFont());
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString(hint, 12, (c.getHeight() - fm.getHeight()) / 2 + fm.getAscent());
        }
        g2.dispose();
    }
    public static class RoundField extends JTextField {
        private String hint;
        public RoundField(String hint) {
            this.hint = hint;
            setOpaque(false); setFont(font(Font.PLAIN, 14)); setForeground(TEXT); setCaretColor(GREEN);
            setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
            addFocusListener(new java.awt.event.FocusAdapter() {
                public void focusGained(java.awt.event.FocusEvent e) { repaint(); }
                public void focusLost(java.awt.event.FocusEvent e) { repaint(); }
            });
        }
        protected void paintComponent(Graphics g) { paintField(g, this, hint, getText()); super.paintComponent(g); }
    }
    public static class RoundPasswordField extends JPasswordField {
        private String hint;
        public RoundPasswordField(String hint) {
            this.hint = hint;
            setOpaque(false); setFont(font(Font.PLAIN, 14)); setForeground(TEXT); setCaretColor(GREEN);
            setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
            addFocusListener(new java.awt.event.FocusAdapter() {
                public void focusGained(java.awt.event.FocusEvent e) { repaint(); }
                public void focusLost(java.awt.event.FocusEvent e) { repaint(); }
            });
        }
        protected void paintComponent(Graphics g) { paintField(g, this, hint, new String(getPassword())); super.paintComponent(g); }
    }

    // ================= Scrollbar tipis bulat =================
    // Tanpa tombol panah; hanya "jempol" abu-hijau berujung bulat.
    public static class SoftScrollBarUI extends BasicScrollBarUI {
        protected JButton createDecreaseButton(int o) { return zeroButton(); }
        protected JButton createIncreaseButton(int o) { return zeroButton(); }
        private JButton zeroButton() { JButton b = new JButton(); b.setPreferredSize(new Dimension(0, 0)); return b; }
        protected void paintTrack(Graphics g, JComponent c, Rectangle r) { }
        protected void paintThumb(Graphics g, JComponent c, Rectangle r) {
            if (r.isEmpty()) { return; }
            Graphics2D g2 = smooth(g);
            g2.setColor(new Color(0xC3, 0xCD, 0xC7));
            g2.fillRoundRect(r.x + 2, r.y + 2, r.width - 4, r.height - 4, 8, 8);
            g2.dispose();
        }
        protected Dimension getMinimumThumbSize() { return new Dimension(8, 30); }
    }
    // Membungkus komponen menjadi area gulir transparan dengan scrollbar tipis
    public static JScrollPane scroll(JComponent inner) {
        JScrollPane sp = new JScrollPane(inner);
        sp.setBorder(BorderFactory.createEmptyBorder());
        sp.setOpaque(false); sp.getViewport().setOpaque(false);
        sp.getVerticalScrollBar().setUI(new SoftScrollBarUI());
        sp.getVerticalScrollBar().setPreferredSize(new Dimension(10, 0));
        sp.getVerticalScrollBar().setUnitIncrement(20);
        sp.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        sp.getViewport().setScrollMode(JViewport.SIMPLE_SCROLL_MODE);   // cegah sisa gambar saat menggulir panel transparan
        return sp;
    }

    // ================= Dialog bergaya =================
    // Dialog modal berisi kartu putih; tombol Tutup di bawah. Dipakai struk, detail nota, pesan.
    public static JDialog dialog(Component parent, String title, JComponent body) {
        JDialog d = new JDialog(SwingUtilities.getWindowAncestor(parent), title, Dialog.ModalityType.APPLICATION_MODAL);
        JPanel wrap = new JPanel(new BorderLayout());
        wrap.setBackground(BG);
        wrap.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
        wrap.add(body, BorderLayout.CENTER);
        d.setContentPane(wrap);
        return d;
    }
    public static void showMessage(Component parent, String text) {
        JPanel body = new JPanel(new BorderLayout(0, 12)); body.setOpaque(false);
        JTextArea t = new JTextArea(text);
        t.setEditable(false); t.setOpaque(false); t.setFont(font(Font.PLAIN, 14)); t.setForeground(TEXT);
        PillButton ok = primary("OK");
        body.add(t, BorderLayout.CENTER); body.add(ok, BorderLayout.SOUTH);
        final JDialog d = dialog(parent, "WarungPintar", body);
        ok.addActionListener(new java.awt.event.ActionListener() { public void actionPerformed(java.awt.event.ActionEvent e) { d.dispose(); } });
        d.pack(); d.setMinimumSize(new Dimension(320, 140)); d.setLocationRelativeTo(parent); d.setVisible(true);
    }
    public static boolean confirm(Component parent, String text) {
        final boolean[] answer = {false};
        JPanel body = new JPanel(new BorderLayout(0, 12)); body.setOpaque(false);
        JTextArea t = new JTextArea(text);
        t.setEditable(false); t.setOpaque(false); t.setFont(font(Font.PLAIN, 14)); t.setForeground(TEXT);
        JPanel row = new JPanel(new GridLayout(1, 2, 8, 0)); row.setOpaque(false);
        PillButton no = outlined("Batal"), yes = primary("Ya, Lanjut");
        row.add(no); row.add(yes);
        body.add(t, BorderLayout.CENTER); body.add(row, BorderLayout.SOUTH);
        final JDialog d = dialog(parent, "Konfirmasi", body);
        yes.addActionListener(new java.awt.event.ActionListener() { public void actionPerformed(java.awt.event.ActionEvent e) { answer[0] = true; d.dispose(); } });
        no.addActionListener(new java.awt.event.ActionListener() { public void actionPerformed(java.awt.event.ActionEvent e) { d.dispose(); } });
        d.pack(); d.setMinimumSize(new Dimension(340, 150)); d.setLocationRelativeTo(parent); d.setVisible(true);
        return answer[0];
    }
}
