package com.warungpintar.desktop;

import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.Timer;

/*
 * TrendChartPanel (cermin TrendChartView.java)
 * APA FUNGSI : menggambar garis Omzet (hijau) & Laba (emas), beranimasi, klik titik untuk melihat nilainya.
 * CARA KERJA : paintComponent menggambar ulang memakai progress 0..1 yang dinaikkan Timer.
 */
public class TrendChartPanel extends JPanel {
    private String[] labels = new String[0];
    private long[] omzet = new long[0];
    private long[] laba = new long[0];
    private double progress = 1;
    private int selected = -1;
    private JLabel infoLabel;

    public TrendChartPanel(JLabel infoLabel) {
        this.infoLabel = infoLabel;
        setBackground(Color.WHITE);
        setPreferredSize(new Dimension(500, 240));
        // Klik: cari titik terdekat (Linear Search jarak horizontal) lalu tampilkan nilainya
        addMouseListener(new MouseAdapter() {
            public void mousePressed(MouseEvent e) {
                int best = 0; double d = 1e9;
                for (int i = 0; i < omzet.length; i++) {
                    double dist = Math.abs(xOf(i) - e.getX());
                    if (dist < d) { d = dist; best = i; }
                }
                if (omzet.length == 0) { return; }
                selected = best;
                infoLabel.setText(labels[best] + " → Omzet " + ProductHelperDesktop.formatRupiah(omzet[best]) + " | Laba " + ProductHelperDesktop.formatRupiah(laba[best]));
                repaint();
            }
        });
    }

    private double xOf(int i) { return 40 + (getWidth() - 50.0) * i / Math.max(omzet.length - 1, 1); }

    // Data baru + animasi naik (Timer tiap 20 ms menambah progress 0,07)
    public void setData(String[] newLabels, long[] newOmzet, long[] newLaba) {
        labels = newLabels; omzet = newOmzet; laba = newLaba; selected = -1; progress = 0;
        infoLabel.setText("Klik titik pada grafik untuk melihat nilainya.");
        final Timer timer = new Timer(20, null);
        timer.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent e) {
                progress += 0.07;
                if (progress >= 1) { progress = 1; timer.stop(); }
                repaint();
            }
        });
        timer.start();
    }

    private String shortText(double v) { return v >= 1000000 ? String.format("%.1fjt", v / 1000000) : (v >= 1000 ? Math.round(v / 1000) + "rb" : Math.round(v) + ""); }

    protected void paintComponent(Graphics g0) {
        super.paintComponent(g0);
        Graphics2D g = (Graphics2D) g0;
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        int w = getWidth(), h = getHeight(), top = 10, bottom = 24, n = omzet.length;
        long max = 1;
        for (int i = 0; i < n; i++) { if (omzet[i] > max) { max = omzet[i]; } }
        g.setFont(new Font("SansSerif", Font.PLAIN, 11));
        // garis bantu + label sumbu Y
        for (int i = 0; i <= 4; i++) {
            int y = top + (h - top - bottom) * i / 4;
            g.setColor(new Color(0xE5, 0xE8, 0xE2)); g.drawLine(40, y, w - 10, y);
            g.setColor(Color.GRAY); g.drawString(shortText(max * (4 - i) / 4.0), 2, y + 4);
        }
        int step = (int) Math.ceil(n / 6.0);
        for (int i = 0; i < n; i += Math.max(step, 1)) { g.setColor(Color.GRAY); g.drawString(labels[i], (int) xOf(i) - 10, h - 6); }
        // dua garis data
        long[][] series = {omzet, laba};
        Color[] colors = {UiHelperDesktop.GREEN, new Color(0xF4, 0xB4, 0x00)};
        for (int s = 0; s < 2; s++) {
            g.setColor(colors[s]); g.setStroke(new BasicStroke(2f));
            int px = 0, py = 0;
            for (int i = 0; i < n; i++) {
                double v = Math.max(0, series[s][i]);
                int x = (int) xOf(i);
                int y = (int) ((h - bottom) - ((h - bottom) - (top + (h - top - bottom) * (1 - v / max))) * progress);
                if (i > 0) { g.drawLine(px, py, x, y); }
                g.fillOval(x - (i == selected ? 5 : 3), y - (i == selected ? 5 : 3), i == selected ? 10 : 6, i == selected ? 10 : 6);
                px = x; py = y;
            }
        }
    }
}
