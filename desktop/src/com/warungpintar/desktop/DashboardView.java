package com.warungpintar.desktop;

import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.Calendar;
import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/*
 * DashboardView : isi jendela utama = Sidebar hijau tua (kiri) + 4 layar (kanan): Kasir, Riwayat, Stok, Laporan.
 * CARA KERJA : CardLayout menampilkan satu layar sekali waktu. Setiap layar punya method refresh...() yang
 *              membangun ulang kartu dari array DataStoreDesktop. refreshAll() dipanggil setelah data berubah.
 */
public class DashboardView extends JPanel {
    private static final Color SIDEBAR_BTN = new Color(0xCF, 0xE3, 0xD7);
    private static final String[] NAV = {"Kasir", "Riwayat", "Stok", "Laporan"};
    private static final String[] CATS = {"Semua", "Makanan", "Minuman", "Sembako", "Lainnya"};
    private static final String[] PRESET = {"🍜", "💧", "🍞", "🥚", "🍬", "🧼", "📦"};

    private Runnable onLogout;
    private CardLayout cards = new CardLayout();
    private JPanel content = new JPanel(cards);
    private UiHelperDesktop.PillButton[] navButtons = new UiHelperDesktop.PillButton[4];
    private UiHelperDesktop.RoundPanel serverPill = new UiHelperDesktop.RoundPanel(UiHelperDesktop.GREEN, null, UiHelperDesktop.R_PILL);
    private JLabel serverLabel = UiHelperDesktop.label("Mode Offline", 12, true, Color.WHITE);

    // ----- Kasir -----
    private UiHelperDesktop.RoundField tfSearch = new UiHelperDesktop.RoundField("🔍  Cari produk...");
    private String filterCat = "Semua";
    private UiHelperDesktop.PillButton[] catButtons = new UiHelperDesktop.PillButton[CATS.length];
    private JPanel productGrid = new JPanel();
    private JScrollPane gridScroll;
    private int lastCols = 0;
    private JPanel cartItems = new JPanel();
    private JLabel lblTotal = UiHelperDesktop.label("Rp0", 20, true, UiHelperDesktop.GREEN);
    private JLabel lblChange = UiHelperDesktop.label("Rp0", 14, true, UiHelperDesktop.TEXT);
    private boolean payQris = false;
    private UiHelperDesktop.PillButton btnTunai = UiHelperDesktop.chip("Tunai"), btnQris = UiHelperDesktop.chip("QRIS");
    private UiHelperDesktop.RoundField tfCash = new UiHelperDesktop.RoundField("Uang diterima");
    private JPanel cashBox = new JPanel();

    // ----- Riwayat -----
    private UiHelperDesktop.RoundField tfHist = new UiHelperDesktop.RoundField("🔍  Cari nota / barang...");
    private JPanel histList = new JPanel();

    // ----- Stok -----
    private boolean stokLog = false;
    private UiHelperDesktop.PillButton segList = UiHelperDesktop.chip("Daftar Stok"), segLog = UiHelperDesktop.chip("Log Pergerakan");
    private JPanel stokList = new JPanel();

    // ----- Laporan -----
    private int period = 0;
    private UiHelperDesktop.PillButton[] perButtons = new UiHelperDesktop.PillButton[4];
    private JLabel[] kpiValue = new JLabel[4];
    private JLabel lblChart = UiHelperDesktop.label(" ", 13, false, UiHelperDesktop.MUTED);
    private TrendChartPanel chart = new TrendChartPanel(lblChart);
    private BarsPanel bars = new BarsPanel();

    public DashboardView(Runnable onLogout) {
        this.onLogout = onLogout;
        setLayout(new BorderLayout());
        setBackground(UiHelperDesktop.BG);
        content.setBackground(UiHelperDesktop.BG);
        content.setBorder(BorderFactory.createEmptyBorder(20, 24, 20, 24));
        content.add(buildKasir(), "Kasir");
        content.add(buildRiwayat(), "Riwayat");
        content.add(buildStok(), "Stok");
        content.add(buildLaporan(), "Laporan");
        add(buildSidebar(), BorderLayout.WEST);
        add(content, BorderLayout.CENTER);
        // Status server diperbarui otomatis oleh DataStoreDesktop setiap sinkronisasi selesai
        DataStoreDesktop.onSyncDone = new Runnable() { public void run() { refreshAll(); } };
        showScreen("Kasir");
        refreshAll();
    }

    // =====================================================================
    // SIDEBAR (#163828, 230px): merek, badge toko, pill server, menu, Keluar Akun
    // =====================================================================
    private JPanel buildSidebar() {
        JPanel side = new JPanel();
        side.setBackground(UiHelperDesktop.DARK);
        side.setPreferredSize(new Dimension(230, 0));
        side.setLayout(new BoxLayout(side, BoxLayout.Y_AXIS));
        side.setBorder(BorderFactory.createEmptyBorder(22, 16, 20, 16));
        JLabel brand = UiHelperDesktop.label("WarungPintar", 22, true, Color.WHITE);
        brand.setAlignmentX(LEFT_ALIGNMENT);
        UiHelperDesktop.RoundPanel badge = new UiHelperDesktop.RoundPanel(new Color(0x0E, 0x23, 0x18), null, UiHelperDesktop.R_PILL);
        badge.setLayout(new FlowLayout(FlowLayout.LEFT, 12, 4));
        badge.add(UiHelperDesktop.label("@" + DataStoreDesktop.loggedInUser, 13, true, Color.WHITE));
        badge.setAlignmentX(LEFT_ALIGNMENT); badge.setMaximumSize(new Dimension(Integer.MAX_VALUE, 34));
        serverPill.setLayout(new FlowLayout(FlowLayout.LEFT, 12, 4));
        serverPill.add(serverLabel);
        serverPill.setAlignmentX(LEFT_ALIGNMENT); serverPill.setMaximumSize(new Dimension(Integer.MAX_VALUE, 30));
        side.add(brand); side.add(Box.createVerticalStrut(14)); side.add(badge); side.add(Box.createVerticalStrut(8)); side.add(serverPill);
        side.add(Box.createVerticalStrut(24));
        // Tombol menu: PillButton transparan; yang aktif berwarna hijau
        for (int i = 0; i < NAV.length; i++) {
            final String name = NAV[i];
            navButtons[i] = new UiHelperDesktop.PillButton(name, null, SIDEBAR_BTN, null, UiHelperDesktop.R_PILL);
            navButtons[i].setFont(UiHelperDesktop.font(Font.BOLD, 15));
            navButtons[i].setAlignmentX(LEFT_ALIGNMENT);
            navButtons[i].setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));
            navButtons[i].addActionListener(new ActionListener() { public void actionPerformed(ActionEvent e) { showScreen(name); refreshAll(); } });
            side.add(navButtons[i]); side.add(Box.createVerticalStrut(6));
        }
        side.add(Box.createVerticalGlue());
        UiHelperDesktop.PillButton out = new UiHelperDesktop.PillButton("Keluar Akun", new Color(0x0E, 0x23, 0x18), Color.WHITE, null, UiHelperDesktop.R_PILL);
        out.setAlignmentX(LEFT_ALIGNMENT); out.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));
        out.addActionListener(new ActionListener() { public void actionPerformed(ActionEvent e) { onLogout.run(); } });
        side.add(out);
        return side;
    }
    void showScreen(String name) {
        cards.show(content, name);
        for (int i = 0; i < NAV.length; i++) { navButtons[i].setActive(NAV[i].equals(name)); }
    }

    // =====================================================================
    // Util kecil: panel transparan, baris kiri-kanan, pendengar teks
    // =====================================================================
    private JPanel clear(LayoutManager lm) { JPanel p = new JPanel(lm); p.setOpaque(false); return p; }
    private JPanel row(String left, String right, boolean bold, Color rightColor) {
        JPanel p = clear(new BorderLayout());
        p.add(UiHelperDesktop.label(left, 13, bold, UiHelperDesktop.TEXT), BorderLayout.WEST);
        p.add(UiHelperDesktop.label(right, 13, bold, rightColor), BorderLayout.EAST);
        p.setMaximumSize(new Dimension(Integer.MAX_VALUE, 24));
        return p;
    }
    private void onChange(JTextField f, final Runnable r) {
        f.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { r.run(); }
            public void removeUpdate(DocumentEvent e) { r.run(); }
            public void changedUpdate(DocumentEvent e) { r.run(); }
        });
    }
    private JLabel emojiBadgeLabel(String emoji, int size) { JLabel l = new JLabel(emoji, JLabel.CENTER); l.setFont(UiHelperDesktop.emojiFont(size)); return l; }
    private UiHelperDesktop.RoundPanel emojiBadge(String emoji, int box, int size) {
        UiHelperDesktop.RoundPanel b = new UiHelperDesktop.RoundPanel(new Color(0xEE, 0xF3, 0xEC), null, UiHelperDesktop.R_BOX);
        b.setLayout(new BorderLayout());
        b.add(emojiBadgeLabel(emoji, size), BorderLayout.CENTER);
        b.setPreferredSize(new Dimension(box, box)); b.setMinimumSize(new Dimension(box, box)); b.setMaximumSize(new Dimension(box, box));
        return b;
    }
    private UiHelperDesktop.RoundPanel stockPill(int i) {
        String st = ProductHelperDesktop.stockStatus(i);
        UiHelperDesktop.RoundPanel p = UiHelperDesktop.statusPill(st);
        p.removeAll();
        Color fg = st.equals("Habis") ? UiHelperDesktop.RED : (st.equals("Menipis") ? new Color(0xA8, 0x7A, 0x00) : UiHelperDesktop.GREEN);
        p.add(UiHelperDesktop.label("Stok " + DataStoreDesktop.stocks[i], 11, true, fg));
        return p;
    }

    // =====================================================================
    // LAYAR KASIR: kiri cari + pill kategori + grid kartu produk, kanan kartu Keranjang & Pembayaran
    // =====================================================================
    private JPanel buildKasir() {
        JPanel root = clear(new BorderLayout(16, 0));
        // ----- sisi kiri -----
        JPanel left = clear(new BorderLayout(0, 12));
        JPanel top = clear(new BorderLayout(0, 10));
        tfSearch.setPreferredSize(new Dimension(100, 44));
        top.add(tfSearch, BorderLayout.NORTH);
        JPanel chips = clear(new FlowLayout(FlowLayout.LEFT, 6, 0));
        for (int i = 0; i < CATS.length; i++) {
            final String cat = CATS[i];
            catButtons[i] = UiHelperDesktop.chip(cat);
            catButtons[i].setMargin(new Insets(6, 8, 6, 8));   // lebih ramping agar 5 pill muat di 1100px
            catButtons[i].addActionListener(new ActionListener() { public void actionPerformed(ActionEvent e) { filterCat = cat; rebuildProducts(); } });
            chips.add(catButtons[i]);
        }
        top.add(chips, BorderLayout.SOUTH);
        left.add(top, BorderLayout.NORTH);
        JPanel wrap = clear(new BorderLayout());
        productGrid.setOpaque(false);
        wrap.add(productGrid, BorderLayout.NORTH);
        gridScroll = UiHelperDesktop.scroll(wrap);
        gridScroll.addComponentListener(new ComponentAdapter() {   // jumlah kolom menyesuaikan lebar jendela
            public void componentResized(ComponentEvent e) { if (colsNow() != lastCols) { rebuildProducts(); } }
        });
        left.add(gridScroll, BorderLayout.CENTER);
        onChange(tfSearch, new Runnable() { public void run() { rebuildProducts(); } });

        // ----- kartu keranjang (kanan) -----
        UiHelperDesktop.RoundPanel cart = UiHelperDesktop.card();
        cart.setLayout(new BorderLayout(0, 10));
        cart.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
        cart.setPreferredSize(new Dimension(360, 0));
        cart.add(UiHelperDesktop.label("Keranjang & Pembayaran", 16, true, UiHelperDesktop.TEXT), BorderLayout.NORTH);
        cartItems.setOpaque(false); cartItems.setLayout(new BoxLayout(cartItems, BoxLayout.Y_AXIS));
        JPanel cw = clear(new BorderLayout()); cw.add(cartItems, BorderLayout.NORTH);
        cart.add(UiHelperDesktop.scroll(cw), BorderLayout.CENTER);
        cart.add(buildCheckout(), BorderLayout.SOUTH);

        root.add(left, BorderLayout.CENTER);
        root.add(cart, BorderLayout.EAST);
        return root;
    }
    // Bagian bawah keranjang: kotak total, pill Tunai/QRIS, pintasan uang, isian uang, kembalian, tombol Bayar
    private JPanel buildCheckout() {
        JPanel p = clear(null);
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        UiHelperDesktop.RoundPanel totalBox = new UiHelperDesktop.RoundPanel(UiHelperDesktop.GREEN_SOFT, null, UiHelperDesktop.R_BOX);
        totalBox.setLayout(new BorderLayout());
        totalBox.setBorder(BorderFactory.createEmptyBorder(10, 14, 10, 14));
        totalBox.add(UiHelperDesktop.label("Total", 14, true, UiHelperDesktop.TEXT), BorderLayout.WEST);
        totalBox.add(lblTotal, BorderLayout.EAST);
        totalBox.setMaximumSize(new Dimension(Integer.MAX_VALUE, 50));
        JPanel methods = clear(new GridLayout(1, 2, 8, 0));
        methods.add(btnTunai); methods.add(btnQris);
        methods.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
        btnTunai.addActionListener(new ActionListener() { public void actionPerformed(ActionEvent e) { payQris = false; updatePayMode(); } });
        btnQris.addActionListener(new ActionListener() { public void actionPerformed(ActionEvent e) { payQris = true; updatePayMode(); } });
        // kotak tunai
        cashBox.setOpaque(false); cashBox.setLayout(new BoxLayout(cashBox, BoxLayout.Y_AXIS));
        JPanel quick = clear(new GridLayout(1, 3, 6, 0));
        String[] qText = {"Uang Pas", "50.000", "100.000"};
        for (int i = 0; i < 3; i++) {
            final int k = i;
            UiHelperDesktop.PillButton b = UiHelperDesktop.chip(qText[i]);
            b.addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) { tfCash.setText(k == 0 ? "" + cartTotal() : (k == 1 ? "50000" : "100000")); }
            });
            quick.add(b);
        }
        quick.setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));
        tfCash.setMaximumSize(new Dimension(Integer.MAX_VALUE, 42));
        onChange(tfCash, new Runnable() { public void run() { updateChange(); } });
        JPanel changeRow = clear(new BorderLayout());
        changeRow.add(UiHelperDesktop.label("Kembalian", 13, false, UiHelperDesktop.MUTED), BorderLayout.WEST);
        changeRow.add(lblChange, BorderLayout.EAST);
        changeRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 26));
        cashBox.add(quick); cashBox.add(Box.createVerticalStrut(8)); cashBox.add(tfCash); cashBox.add(Box.createVerticalStrut(6)); cashBox.add(changeRow);
        UiHelperDesktop.PillButton pay = UiHelperDesktop.primary("Bayar");
        pay.setFont(UiHelperDesktop.font(Font.BOLD, 15));
        pay.setMaximumSize(new Dimension(Integer.MAX_VALUE, 46)); pay.setPreferredSize(new Dimension(100, 46));
        pay.addActionListener(new ActionListener() { public void actionPerformed(ActionEvent e) { doPay(); } });
        totalBox.setAlignmentX(LEFT_ALIGNMENT); methods.setAlignmentX(LEFT_ALIGNMENT); cashBox.setAlignmentX(LEFT_ALIGNMENT); pay.setAlignmentX(LEFT_ALIGNMENT);
        p.add(totalBox); p.add(Box.createVerticalStrut(10)); p.add(methods); p.add(Box.createVerticalStrut(10)); p.add(cashBox);
        p.add(Box.createVerticalStrut(10)); p.add(pay);
        updatePayMode();
        return p;
    }
    private void updatePayMode() {
        btnTunai.setActive(!payQris); btnQris.setActive(payQris);
        cashBox.setVisible(!payQris);
        revalidate();
    }
    private void updateChange() {
        long c = 0;
        try { c = Long.parseLong(tfCash.getText().trim()); } catch (Exception e) { c = 0; }
        long t = cartTotal();
        lblChange.setText(c >= t ? ProductHelperDesktop.formatRupiah(c - t) : "Rp0");
    }

    // Jumlah kolom grid = lebar area / 190 (minimal 1)
    private int colsNow() {
        int w = gridScroll == null ? 0 : gridScroll.getViewport().getWidth();
        return w <= 0 ? 3 : Math.max(1, w / 190);
    }
    // Membangun ulang kartu produk sesuai pencarian + kategori (Linear Search dengan indexOf)
    private void rebuildProducts() {
        for (int i = 0; i < CATS.length; i++) { catButtons[i].setActive(CATS[i].equals(filterCat)); }
        productGrid.removeAll();
        lastCols = colsNow();
        productGrid.setLayout(new GridLayout(0, lastCols, 12, 12));
        String q = tfSearch.getText().trim().toLowerCase();
        int[] order = ProductHelperDesktop.sortedProductIndexes();
        int shown = 0;
        for (int k = 0; k < order.length; k++) {
            int i = order[k];
            if (!q.isEmpty() && DataStoreDesktop.productNames[i].toLowerCase().indexOf(q) < 0) { continue; }
            if (!filterCat.equals("Semua") && !DataStoreDesktop.productCategories[i].equals(filterCat)) { continue; }
            productGrid.add(productCard(i)); shown++;
        }
        if (shown == 0) {
            productGrid.setLayout(new FlowLayout(FlowLayout.LEFT));
            productGrid.add(UiHelperDesktop.label(DataStoreDesktop.productCount == 0 ? "Belum ada produk. Tambahkan di menu Stok." : "Produk tidak ditemukan.", 14, false, UiHelperDesktop.MUTED));
        }
        productGrid.revalidate(); productGrid.repaint();
    }
    // Satu kartu produk: lencana emoji, nama, harga hijau, pill stok, tombol + Tambah
    private JComponent productCard(final int i) {
        UiHelperDesktop.RoundPanel c = UiHelperDesktop.card();
        c.setLayout(new BoxLayout(c, BoxLayout.Y_AXIS));
        c.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        c.setPreferredSize(new Dimension(170, 190));
        UiHelperDesktop.RoundPanel badge = emojiBadge(DataStoreDesktop.productEmojis[i], 52, 28);
        badge.setAlignmentX(LEFT_ALIGNMENT);
        JLabel name = UiHelperDesktop.label(DataStoreDesktop.productNames[i], 14, true, UiHelperDesktop.TEXT);
        JLabel price = UiHelperDesktop.label(ProductHelperDesktop.formatRupiah(DataStoreDesktop.sellPrices[i]), 14, true, UiHelperDesktop.GREEN);
        name.setAlignmentX(LEFT_ALIGNMENT); price.setAlignmentX(LEFT_ALIGNMENT);
        UiHelperDesktop.RoundPanel sp = stockPill(i);
        UiHelperDesktop.PillButton add = UiHelperDesktop.primary("+ Tambah");
        add.setEnabled(DataStoreDesktop.stocks[i] > 0);
        add.addActionListener(new ActionListener() { public void actionPerformed(ActionEvent e) { addToCart(i); } });
        JPanel bottom = clear(new BorderLayout(0, 6));
        JPanel pr = clear(new FlowLayout(FlowLayout.LEFT, 0, 0)); pr.add(sp);
        bottom.add(pr, BorderLayout.NORTH); bottom.add(add, BorderLayout.SOUTH);
        bottom.setAlignmentX(LEFT_ALIGNMENT); bottom.setMaximumSize(new Dimension(Integer.MAX_VALUE, 80));
        c.add(badge); c.add(Box.createVerticalStrut(8)); c.add(name); c.add(price); c.add(Box.createVerticalGlue()); c.add(bottom);
        return c;
    }

    // ----- Keranjang -----
    private void addToCart(int i) {
        int k = DataStoreDesktop.findCartPosition(DataStoreDesktop.productNames[i]);
        long inCart = k >= 0 ? DataStoreDesktop.cartQuantities[k] : 0;
        if (inCart + 1 > DataStoreDesktop.stocks[i]) { UiHelperDesktop.showMessage(this, "Jumlah melebihi stok."); return; }
        DataStoreDesktop.addCartItem(DataStoreDesktop.productNames[i]);
        refreshCart();
    }
    private long cartTotal() {
        long t = 0;
        for (int k = 0; k < DataStoreDesktop.cartCount; k++) {
            int p = ProductHelperDesktop.findProduct(DataStoreDesktop.cartNames[k]);
            if (p >= 0) { t += DataStoreDesktop.sellPrices[p] * DataStoreDesktop.cartQuantities[k]; }
        }
        return t;
    }
    private void changeQty(int k, int delta) {
        int p = ProductHelperDesktop.findProduct(DataStoreDesktop.cartNames[k]);
        long q = DataStoreDesktop.cartQuantities[k] + delta;
        if (q > DataStoreDesktop.stocks[p]) { q = DataStoreDesktop.stocks[p]; }
        if (q <= 0) { DataStoreDesktop.removeCartItem(k); } else { DataStoreDesktop.cartQuantities[k] = q; }
        refreshCart();
    }
    private void refreshCart() {
        cartItems.removeAll();
        for (int k = 0; k < DataStoreDesktop.cartCount; k++) {
            final int pos = k;
            int p = ProductHelperDesktop.findProduct(DataStoreDesktop.cartNames[k]);
            JPanel r = clear(new BorderLayout(8, 0));
            JPanel info = clear(new GridLayout(2, 1));
            info.add(UiHelperDesktop.label(DataStoreDesktop.cartNames[k], 13, true, UiHelperDesktop.TEXT));
            info.add(UiHelperDesktop.label(ProductHelperDesktop.formatRupiah(DataStoreDesktop.sellPrices[p]), 12, false, UiHelperDesktop.MUTED));
            UiHelperDesktop.PillButton minus = UiHelperDesktop.chip("−"), plus = UiHelperDesktop.chip("+");
            minus.setMargin(new Insets(2, 2, 2, 2)); plus.setMargin(new Insets(2, 2, 2, 2));
            minus.setPreferredSize(new Dimension(32, 32)); plus.setPreferredSize(new Dimension(32, 32));
            minus.addActionListener(new ActionListener() { public void actionPerformed(ActionEvent e) { changeQty(pos, -1); } });
            plus.addActionListener(new ActionListener() { public void actionPerformed(ActionEvent e) { changeQty(pos, 1); } });
            JPanel qty = clear(new FlowLayout(FlowLayout.RIGHT, 6, 0));
            qty.add(minus); qty.add(UiHelperDesktop.label("" + DataStoreDesktop.cartQuantities[k], 14, true, UiHelperDesktop.TEXT)); qty.add(plus);
            r.add(info, BorderLayout.CENTER); r.add(qty, BorderLayout.EAST);
            r.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));
            cartItems.add(r); cartItems.add(Box.createVerticalStrut(8));
        }
        if (DataStoreDesktop.cartCount == 0) { cartItems.add(UiHelperDesktop.label("Keranjang kosong. Klik + Tambah pada produk.", 13, false, UiHelperDesktop.MUTED)); }
        lblTotal.setText(ProductHelperDesktop.formatRupiah(cartTotal()));
        updateChange();
        cartItems.revalidate(); cartItems.repaint();
    }

    // ----- Pembayaran: validasi -> konfirmasi -> kurangi stok, simpan transaksi, catat log -> struk -----
    private void doPay() {
        long total = cartTotal(), cash = 0;
        if (DataStoreDesktop.cartCount == 0) { UiHelperDesktop.showMessage(this, "Keranjang masih kosong."); return; }
        String method = payQris ? "QRIS" : "Cash";
        if (!payQris) {
            try { cash = Long.parseLong(tfCash.getText().trim()); } catch (Exception e) { cash = 0; }
            if (cash < total) { UiHelperDesktop.showMessage(this, "Uang diterima kurang dari total."); return; }
        } else { cash = total; }
        String ask = payQris ? "Pembayaran QRIS " + ProductHelperDesktop.formatRupiah(total) + " sudah diterima?" : "Total " + ProductHelperDesktop.formatRupiah(total) + "\nKembalian " + ProductHelperDesktop.formatRupiah(cash - total) + "\n\nSelesaikan pembayaran tunai?";
        if (!UiHelperDesktop.confirm(this, ask)) { return; }
        Calendar now = Calendar.getInstance();
        String nota = ProductHelperDesktop.makeNotaId(now), time = ProductHelperDesktop.getDateTimeText(now);
        DataStoreDesktop.lastTrxNumber++;
        JPanel lines = clear(null); lines.setLayout(new BoxLayout(lines, BoxLayout.Y_AXIS));
        for (int k = 0; k < DataStoreDesktop.cartCount; k++) {
            int p = ProductHelperDesktop.findProduct(DataStoreDesktop.cartNames[k]);
            long q = DataStoreDesktop.cartQuantities[k], rev = DataStoreDesktop.sellPrices[p] * q;
            DataStoreDesktop.stocks[p] -= q;
            DataStoreDesktop.addTransactionLine(DataStoreDesktop.lastTrxNumber, nota, time, ProductHelperDesktop.getDayNumber(now), ProductHelperDesktop.getMonthKey(now),
                    DataStoreDesktop.productNames[p], q, rev, (DataStoreDesktop.sellPrices[p] - DataStoreDesktop.costPrices[p]) * q, method, cash);
            DataStoreDesktop.addMovement(time, DataStoreDesktop.productNames[p], "Keluar", q, "Penjualan #" + nota);
            lines.add(row(DataStoreDesktop.productNames[p] + " x" + q, ProductHelperDesktop.formatRupiah(rev), false, UiHelperDesktop.TEXT));
        }
        DataStoreDesktop.cartCount = 0; tfCash.setText("");
        DataStoreDesktop.save();
        refreshAll();
        showReceipt("Transaksi Berhasil!", nota, time, lines, total, method, cash);
    }
    // Modal struk bersih: judul hijau, nota, daftar barang, total, tunai/kembalian
    private void showReceipt(String title, String nota, String time, JPanel lines, long total, String method, long paid) {
        UiHelperDesktop.RoundPanel c = UiHelperDesktop.card();
        c.setLayout(new BoxLayout(c, BoxLayout.Y_AXIS));
        c.setBorder(BorderFactory.createEmptyBorder(18, 20, 18, 20));
        JLabel t = UiHelperDesktop.label("✔ " + title, 18, true, UiHelperDesktop.GREEN);
        JLabel n = UiHelperDesktop.label("Nota " + nota + "  ·  " + time, 12, false, UiHelperDesktop.MUTED);
        t.setAlignmentX(LEFT_ALIGNMENT); n.setAlignmentX(LEFT_ALIGNMENT); lines.setAlignmentX(LEFT_ALIGNMENT);
        c.add(t); c.add(Box.createVerticalStrut(4)); c.add(n); c.add(Box.createVerticalStrut(12)); c.add(lines); c.add(Box.createVerticalStrut(10));
        c.add(row("Total", ProductHelperDesktop.formatRupiah(total), true, UiHelperDesktop.GREEN));
        c.add(row("Metode", method.equals("Cash") ? "Tunai" : method, false, UiHelperDesktop.TEXT));
        if (method.equals("Cash")) {
            c.add(row("Tunai", ProductHelperDesktop.formatRupiah(paid), false, UiHelperDesktop.TEXT));
            c.add(row("Kembalian", ProductHelperDesktop.formatRupiah(paid - total), false, UiHelperDesktop.TEXT));
        }
        UiHelperDesktop.PillButton ok = UiHelperDesktop.primary("Selesai");
        ok.setAlignmentX(LEFT_ALIGNMENT); ok.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));
        c.add(Box.createVerticalStrut(14)); c.add(ok);
        final JDialog d = UiHelperDesktop.dialog(this, "Struk", c);
        ok.addActionListener(new ActionListener() { public void actionPerformed(ActionEvent e) { d.dispose(); } });
        d.pack(); d.setMinimumSize(new Dimension(380, 200)); d.setLocationRelativeTo(this); d.setVisible(true);
    }

    // =====================================================================
    // LAYAR RIWAYAT: cari + kartu nota (klik = detail)
    // =====================================================================
    private JPanel buildRiwayat() {
        JPanel root = clear(new BorderLayout(0, 12));
        JPanel top = clear(new BorderLayout(0, 10));
        top.add(UiHelperDesktop.label("Riwayat", 24, true, UiHelperDesktop.TEXT), BorderLayout.NORTH);
        tfHist.setPreferredSize(new Dimension(100, 44));
        top.add(tfHist, BorderLayout.CENTER);
        histList.setOpaque(false); histList.setLayout(new BoxLayout(histList, BoxLayout.Y_AXIS));
        JPanel w = clear(new BorderLayout()); w.add(histList, BorderLayout.NORTH);
        root.add(top, BorderLayout.NORTH); root.add(UiHelperDesktop.scroll(w), BorderLayout.CENTER);
        onChange(tfHist, new Runnable() { public void run() { refreshHistory(); } });
        return root;
    }
    private void refreshHistory() {
        histList.removeAll();
        int n = DataStoreDesktop.transactionCount, count = 0;
        String[] notas = new String[n + 1];
        for (int i = n - 1; i >= 0; i--) {   // terbaru dulu, nota unik (Linear Search)
            boolean found = false;
            for (int k = 0; k < count; k++) { if (notas[k].equals(DataStoreDesktop.trxNotaIds[i])) { found = true; } }
            if (!found) { notas[count] = DataStoreDesktop.trxNotaIds[i]; count++; }
        }
        String q = tfHist.getText().trim().toLowerCase();
        int shown = 0;
        for (int k = 0; k < count; k++) {
            final String nota = notas[k];
            long total = 0, items = 0; String time = "", method = ""; boolean match = q.isEmpty() || nota.toLowerCase().indexOf(q) >= 0;
            for (int i = 0; i < n; i++) {
                if (!DataStoreDesktop.trxNotaIds[i].equals(nota)) { continue; }
                total += DataStoreDesktop.trxRevenues[i]; items += DataStoreDesktop.trxQuantities[i];
                time = DataStoreDesktop.trxDateTimes[i]; method = DataStoreDesktop.trxMethods[i];
                if (DataStoreDesktop.trxProductNames[i].toLowerCase().indexOf(q) >= 0) { match = true; }
            }
            if (!match) { continue; }
            UiHelperDesktop.RoundPanel c = UiHelperDesktop.card();
            c.setLayout(new BorderLayout(10, 0));
            c.setBorder(BorderFactory.createEmptyBorder(12, 16, 12, 16));
            JPanel info = clear(new GridLayout(2, 1));
            info.add(UiHelperDesktop.label("Nota " + nota, 14, true, UiHelperDesktop.TEXT));
            info.add(UiHelperDesktop.label(time + "  ·  " + items + " barang", 12, false, UiHelperDesktop.MUTED));
            JPanel right = clear(new FlowLayout(FlowLayout.RIGHT, 10, 6));
            right.add(UiHelperDesktop.pill(method.equals("Cash") ? "Tunai" : method, UiHelperDesktop.GREEN_SOFT, UiHelperDesktop.GREEN));
            right.add(UiHelperDesktop.label(ProductHelperDesktop.formatRupiah(total), 15, true, UiHelperDesktop.GREEN));
            c.add(info, BorderLayout.CENTER); c.add(right, BorderLayout.EAST);
            c.setMaximumSize(new Dimension(Integer.MAX_VALUE, 66));
            c.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            c.addMouseListener(new MouseAdapter() { public void mouseClicked(MouseEvent e) { showNotaDetail(nota); } });
            histList.add(c); histList.add(Box.createVerticalStrut(8)); shown++;
        }
        if (shown == 0) { histList.add(UiHelperDesktop.label("Belum ada transaksi.", 14, false, UiHelperDesktop.MUTED)); }
        histList.revalidate(); histList.repaint();
    }
    // Popup rincian satu nota (memakai modal struk yang sama)
    private void showNotaDetail(String nota) {
        JPanel lines = clear(null); lines.setLayout(new BoxLayout(lines, BoxLayout.Y_AXIS));
        long total = 0, paid = 0; String time = "", method = "";
        for (int i = 0; i < DataStoreDesktop.transactionCount; i++) {
            if (!DataStoreDesktop.trxNotaIds[i].equals(nota)) { continue; }
            lines.add(row(DataStoreDesktop.trxProductNames[i] + " x" + DataStoreDesktop.trxQuantities[i], ProductHelperDesktop.formatRupiah(DataStoreDesktop.trxRevenues[i]), false, UiHelperDesktop.TEXT));
            total += DataStoreDesktop.trxRevenues[i]; paid = DataStoreDesktop.trxPaidAmounts[i]; time = DataStoreDesktop.trxDateTimes[i]; method = DataStoreDesktop.trxMethods[i];
        }
        showReceipt("Detail Transaksi", nota, time, lines, total, method, paid);
    }

    // =====================================================================
    // LAYAR STOK: toggle Daftar/Log, tombol aksi, kartu produk (Edit/Hapus)
    // =====================================================================
    private JPanel buildStok() {
        JPanel root = clear(new BorderLayout(0, 12));
        JPanel top = clear(new BorderLayout(0, 10));
        top.add(UiHelperDesktop.label("Stok", 24, true, UiHelperDesktop.TEXT), BorderLayout.NORTH);
        JPanel bar = clear(new BorderLayout());
        UiHelperDesktop.RoundPanel seg = new UiHelperDesktop.RoundPanel(new Color(0xEC, 0xEE, 0xE8), null, UiHelperDesktop.R_PILL);
        seg.setLayout(new GridLayout(1, 2, 4, 0)); seg.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
        seg.add(segList); seg.add(segLog);
        JPanel segWrap = clear(new FlowLayout(FlowLayout.LEFT, 0, 0)); segWrap.add(seg);
        UiHelperDesktop.PillButton add = UiHelperDesktop.primary("+ Tambah Produk"), move = UiHelperDesktop.outlined("Barang Masuk / Keluar");
        JPanel btns = clear(new FlowLayout(FlowLayout.RIGHT, 8, 0)); btns.add(move); btns.add(add);
        bar.add(segWrap, BorderLayout.WEST); bar.add(btns, BorderLayout.EAST);
        top.add(bar, BorderLayout.CENTER);
        stokList.setOpaque(false); stokList.setLayout(new BoxLayout(stokList, BoxLayout.Y_AXIS));
        JPanel w = clear(new BorderLayout()); w.add(stokList, BorderLayout.NORTH);
        root.add(top, BorderLayout.NORTH); root.add(UiHelperDesktop.scroll(w), BorderLayout.CENTER);
        segList.addActionListener(new ActionListener() { public void actionPerformed(ActionEvent e) { stokLog = false; refreshStok(); } });
        segLog.addActionListener(new ActionListener() { public void actionPerformed(ActionEvent e) { stokLog = true; refreshStok(); } });
        add.addActionListener(new ActionListener() { public void actionPerformed(ActionEvent e) { productDialog(-1); } });
        move.addActionListener(new ActionListener() { public void actionPerformed(ActionEvent e) { moveDialog(); } });
        return root;
    }
    private void refreshStok() {
        segList.setActive(!stokLog); segLog.setActive(stokLog);
        stokList.removeAll();
        if (!stokLog) {
            int[] order = ProductHelperDesktop.sortedProductIndexes();   // Selection Sort A-Z
            for (int k = 0; k < order.length; k++) {
                final int i = order[k];
                UiHelperDesktop.RoundPanel c = UiHelperDesktop.card();
                c.setLayout(new BorderLayout(12, 0));
                c.setBorder(BorderFactory.createEmptyBorder(10, 14, 10, 14));
                JPanel info = clear(new GridLayout(2, 1));
                info.add(UiHelperDesktop.label(DataStoreDesktop.productNames[i] + "  ·  " + DataStoreDesktop.productCategories[i], 14, true, UiHelperDesktop.TEXT));
                info.add(UiHelperDesktop.label("Jual " + ProductHelperDesktop.formatRupiah(DataStoreDesktop.sellPrices[i]) + "  ·  Modal " + ProductHelperDesktop.formatRupiah(DataStoreDesktop.costPrices[i]), 12, false, UiHelperDesktop.MUTED));
                JPanel right = clear(new FlowLayout(FlowLayout.RIGHT, 8, 4));
                right.add(stockPill(i));
                UiHelperDesktop.PillButton edit = UiHelperDesktop.outlined("Edit");
                UiHelperDesktop.PillButton del = new UiHelperDesktop.PillButton("Hapus", Color.WHITE, UiHelperDesktop.RED, UiHelperDesktop.RED_SOFT, UiHelperDesktop.R_BOX);
                edit.addActionListener(new ActionListener() { public void actionPerformed(ActionEvent e) { productDialog(i); } });
                del.addActionListener(new ActionListener() { public void actionPerformed(ActionEvent e) { deleteProductAsk(i); } });
                right.add(edit); right.add(del);
                c.add(emojiBadge(DataStoreDesktop.productEmojis[i], 44, 22), BorderLayout.WEST);
                c.add(info, BorderLayout.CENTER); c.add(right, BorderLayout.EAST);
                c.setMaximumSize(new Dimension(Integer.MAX_VALUE, 68));
                stokList.add(c); stokList.add(Box.createVerticalStrut(8));
            }
            if (order.length == 0) { stokList.add(UiHelperDesktop.label("Belum ada produk. Klik + Tambah Produk.", 14, false, UiHelperDesktop.MUTED)); }
        } else {
            for (int i = DataStoreDesktop.movementCount - 1; i >= 0; i--) {   // terbaru di atas
                UiHelperDesktop.RoundPanel c = UiHelperDesktop.card();
                c.setLayout(new BorderLayout(12, 0));
                c.setBorder(BorderFactory.createEmptyBorder(10, 14, 10, 14));
                JPanel info = clear(new GridLayout(2, 1));
                info.add(UiHelperDesktop.label(DataStoreDesktop.moveProductNames[i], 14, true, UiHelperDesktop.TEXT));
                info.add(UiHelperDesktop.label(DataStoreDesktop.moveTimes[i] + "  ·  " + DataStoreDesktop.moveNotes[i], 12, false, UiHelperDesktop.MUTED));
                JPanel right = clear(new FlowLayout(FlowLayout.RIGHT, 10, 6));
                right.add(UiHelperDesktop.statusPill(DataStoreDesktop.moveTypes[i]));
                right.add(UiHelperDesktop.label("" + DataStoreDesktop.moveQuantities[i], 15, true, UiHelperDesktop.TEXT));
                c.add(info, BorderLayout.CENTER); c.add(right, BorderLayout.EAST);
                c.setMaximumSize(new Dimension(Integer.MAX_VALUE, 62));
                stokList.add(c); stokList.add(Box.createVerticalStrut(8));
            }
            if (DataStoreDesktop.movementCount == 0) { stokList.add(UiHelperDesktop.label("Belum ada pergerakan stok.", 14, false, UiHelperDesktop.MUTED)); }
        }
        stokList.revalidate(); stokList.repaint();
    }
    private void deleteProductAsk(int i) {
        if (!UiHelperDesktop.confirm(this, "Hapus produk \"" + DataStoreDesktop.productNames[i] + "\"?")) { return; }
        int k = DataStoreDesktop.findCartPosition(DataStoreDesktop.productNames[i]);
        if (k >= 0) { DataStoreDesktop.removeCartItem(k); }
        DataStoreDesktop.deleteProduct(i);
        DataStoreDesktop.save(); refreshAll();
    }

    // ----- Dialog Tambah/Edit Produk: nama, kategori, harga, stok, 7 emoji + tombol "+" kustom -----
    private void productDialog(final int idx) {
        final String[] pickEmoji = {idx >= 0 ? DataStoreDesktop.productEmojis[idx] : "📦"};
        final String[] pickCat = {idx >= 0 ? DataStoreDesktop.productCategories[idx] : "Lainnya"};
        final UiHelperDesktop.RoundField tfName = new UiHelperDesktop.RoundField("Nama produk"), tfCost = new UiHelperDesktop.RoundField("Harga modal"),
                tfSell = new UiHelperDesktop.RoundField("Harga jual"), tfStock = new UiHelperDesktop.RoundField("Stok"), tfEmoji = new UiHelperDesktop.RoundField("Ketik 1 emoji");
        if (idx >= 0) {
            tfName.setText(DataStoreDesktop.productNames[idx]); tfCost.setText("" + DataStoreDesktop.costPrices[idx]);
            tfSell.setText("" + DataStoreDesktop.sellPrices[idx]); tfStock.setText("" + DataStoreDesktop.stocks[idx]);
        }
        final JLabel err = UiHelperDesktop.label(" ", 12, false, UiHelperDesktop.RED);
        UiHelperDesktop.RoundPanel c = UiHelperDesktop.card();
        c.setLayout(new BoxLayout(c, BoxLayout.Y_AXIS));
        c.setBorder(BorderFactory.createEmptyBorder(18, 20, 18, 20));
        JComponent[] fields = {tfName, tfCost, tfSell, tfStock};
        c.add(UiHelperDesktop.label(idx >= 0 ? "Edit Produk" : "Tambah Produk", 18, true, UiHelperDesktop.TEXT));
        c.add(Box.createVerticalStrut(10));
        for (int i = 0; i < fields.length; i++) {
            fields[i].setMaximumSize(new Dimension(Integer.MAX_VALUE, 42)); fields[i].setAlignmentX(LEFT_ALIGNMENT);
            c.add(fields[i]); c.add(Box.createVerticalStrut(8));
        }
        // pill kategori
        final UiHelperDesktop.PillButton[] catB = new UiHelperDesktop.PillButton[4];
        JPanel catRow = clear(new FlowLayout(FlowLayout.LEFT, 6, 0)); catRow.setAlignmentX(LEFT_ALIGNMENT);
        for (int i = 1; i < CATS.length; i++) {
            final String cat = CATS[i];
            catB[i - 1] = UiHelperDesktop.chip(cat); catB[i - 1].setActive(cat.equals(pickCat[0]));
            catB[i - 1].addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) { pickCat[0] = cat; for (int k = 1; k < CATS.length; k++) { catB[k - 1].setActive(CATS[k].equals(cat)); } }
            });
            catRow.add(catB[i - 1]);
        }
        c.add(UiHelperDesktop.label("Kategori", 12, false, UiHelperDesktop.MUTED)); c.add(catRow); c.add(Box.createVerticalStrut(8));
        // tombol emoji: 7 preset + "+" (maksimal 8)
        final UiHelperDesktop.PillButton[] emoB = new UiHelperDesktop.PillButton[PRESET.length];
        JPanel emoRow = clear(new FlowLayout(FlowLayout.LEFT, 6, 0)); emoRow.setAlignmentX(LEFT_ALIGNMENT);
        for (int i = 0; i < PRESET.length; i++) {
            final String em = PRESET[i];
            emoB[i] = UiHelperDesktop.chip(em); emoB[i].setFont(UiHelperDesktop.emojiFont(18)); emoB[i].setPreferredSize(new Dimension(42, 40));
            emoB[i].setMargin(new Insets(2, 2, 2, 2)); emoB[i].setActive(em.equals(pickEmoji[0]));
            emoB[i].addActionListener(new ActionListener() {
                public void actionPerformed(ActionEvent e) { pickEmoji[0] = em; for (int k = 0; k < PRESET.length; k++) { emoB[k].setActive(PRESET[k].equals(em)); } }
            });
            emoRow.add(emoB[i]);
        }
        UiHelperDesktop.PillButton plus = UiHelperDesktop.chip("+"); plus.setPreferredSize(new Dimension(42, 40)); plus.setMargin(new Insets(2, 2, 2, 2));
        boolean custom = true;
        for (int i = 0; i < PRESET.length; i++) { if (PRESET[i].equals(pickEmoji[0])) { custom = false; } }
        tfEmoji.setVisible(custom); if (custom) { tfEmoji.setText(pickEmoji[0]); }
        plus.addActionListener(new ActionListener() { public void actionPerformed(ActionEvent e) { tfEmoji.setVisible(true); tfEmoji.requestFocus(); } });
        emoRow.add(plus);
        tfEmoji.setMaximumSize(new Dimension(Integer.MAX_VALUE, 42)); tfEmoji.setAlignmentX(LEFT_ALIGNMENT);
        c.add(UiHelperDesktop.label("Ikon", 12, false, UiHelperDesktop.MUTED)); c.add(emoRow); c.add(Box.createVerticalStrut(6)); c.add(tfEmoji);
        err.setAlignmentX(LEFT_ALIGNMENT); c.add(err); c.add(Box.createVerticalStrut(6));
        UiHelperDesktop.PillButton save = UiHelperDesktop.primary("Simpan");
        save.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44)); save.setAlignmentX(LEFT_ALIGNMENT);
        c.add(save);
        final JDialog d = UiHelperDesktop.dialog(this, idx >= 0 ? "Edit Produk" : "Tambah Produk", c);
        save.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                try {
                    String name = tfName.getText().trim().replace("|", " ").replace(";", " ");
                    long cost = Long.parseLong(tfCost.getText().trim()), sell = Long.parseLong(tfSell.getText().trim()), stock = Long.parseLong(tfStock.getText().trim());
                    if (name.isEmpty() || cost < 0 || sell < 0 || stock < 0) { throw new Exception("tidak valid"); }
                    String emoji = pickEmoji[0];
                    if (tfEmoji.isVisible() && !tfEmoji.getText().trim().isEmpty()) {
                        String t = tfEmoji.getText().trim();
                        if (t.matches(".*[A-Za-z0-9].*")) { err.setText("Masukkan emoji saja (bukan huruf/angka)."); return; }   // tolak huruf/angka
                        emoji = t.replace("|", " ").replace(";", " ");
                    }
                    if (idx >= 0) {
                        DataStoreDesktop.productNames[idx] = name; DataStoreDesktop.productCategories[idx] = pickCat[0]; DataStoreDesktop.productEmojis[idx] = emoji;
                        DataStoreDesktop.costPrices[idx] = cost; DataStoreDesktop.sellPrices[idx] = sell; DataStoreDesktop.stocks[idx] = stock;
                    } else {
                        DataStoreDesktop.addProduct(name, pickCat[0], emoji, DataStoreDesktop.nextSku, cost, sell, stock);
                        DataStoreDesktop.nextSku++;
                    }
                    DataStoreDesktop.save(); refreshAll(); d.dispose();
                } catch (Exception ex) { err.setText("Lengkapi semua kolom dengan angka yang valid."); }
            }
        });
        d.pack(); d.setMinimumSize(new Dimension(420, 560)); d.setLocationRelativeTo(this); d.setVisible(true);
    }

    // ----- Dialog Barang Masuk / Keluar -----
    private void moveDialog() {
        if (DataStoreDesktop.productCount == 0) { UiHelperDesktop.showMessage(this, "Tambahkan produk dulu."); return; }
        final int[] order = ProductHelperDesktop.sortedProductIndexes();
        String[] names = new String[order.length];
        for (int k = 0; k < order.length; k++) { names[k] = DataStoreDesktop.productNames[order[k]] + " (stok " + DataStoreDesktop.stocks[order[k]] + ")"; }
        final JComboBox<String> cb = new JComboBox<String>(names);
        cb.setFont(UiHelperDesktop.font(Font.PLAIN, 14));
        final boolean[] masuk = {true};
        final UiHelperDesktop.PillButton bIn = UiHelperDesktop.chip("Masuk"), bOut = UiHelperDesktop.chip("Keluar");
        bIn.setActive(true);
        final UiHelperDesktop.RoundField tfQty = new UiHelperDesktop.RoundField("Jumlah");
        final JLabel err = UiHelperDesktop.label(" ", 12, false, UiHelperDesktop.RED);
        UiHelperDesktop.RoundPanel c = UiHelperDesktop.card();
        c.setLayout(new BoxLayout(c, BoxLayout.Y_AXIS));
        c.setBorder(BorderFactory.createEmptyBorder(18, 20, 18, 20));
        JPanel tp = clear(new GridLayout(1, 2, 8, 0)); tp.add(bIn); tp.add(bOut);
        UiHelperDesktop.PillButton save = UiHelperDesktop.primary("Simpan");
        JComponent[] parts = {UiHelperDesktop.label("Barang Masuk / Keluar", 18, true, UiHelperDesktop.TEXT), cb, tp, tfQty, err, save};
        for (int i = 0; i < parts.length; i++) {
            parts[i].setAlignmentX(LEFT_ALIGNMENT);
            if (i > 0) { parts[i].setMaximumSize(new Dimension(Integer.MAX_VALUE, 42)); }
            c.add(parts[i]); c.add(Box.createVerticalStrut(8));
        }
        final JDialog d = UiHelperDesktop.dialog(this, "Barang Masuk / Keluar", c);
        bIn.addActionListener(new ActionListener() { public void actionPerformed(ActionEvent e) { masuk[0] = true; bIn.setActive(true); bOut.setActive(false); } });
        bOut.addActionListener(new ActionListener() { public void actionPerformed(ActionEvent e) { masuk[0] = false; bIn.setActive(false); bOut.setActive(true); } });
        save.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                long q;
                try { q = Long.parseLong(tfQty.getText().trim()); } catch (Exception ex) { q = 0; }
                if (q <= 0) { err.setText("Jumlah harus bilangan bulat > 0."); return; }
                int i = order[cb.getSelectedIndex()];
                if (!masuk[0] && q > DataStoreDesktop.stocks[i]) { err.setText("Stok tidak cukup."); return; }
                DataStoreDesktop.stocks[i] += masuk[0] ? q : -q;
                DataStoreDesktop.addMovement(ProductHelperDesktop.getDateTimeText(Calendar.getInstance()), DataStoreDesktop.productNames[i], masuk[0] ? "Masuk" : "Keluar", q, "Penyesuaian stok");
                DataStoreDesktop.save(); refreshAll(); d.dispose();
            }
        });
        d.pack(); d.setMinimumSize(new Dimension(400, 300)); d.setLocationRelativeTo(this); d.setVisible(true);
    }

    // =====================================================================
    // LAYAR LAPORAN: pill periode, 4 kartu KPI, grafik tren, batang metode pembayaran
    // =====================================================================
    private JPanel buildLaporan() {
        JPanel root = clear(new BorderLayout(0, 14));
        JPanel top = clear(new BorderLayout(0, 10));
        top.add(UiHelperDesktop.label("Laporan", 24, true, UiHelperDesktop.TEXT), BorderLayout.NORTH);
        JPanel pills = clear(new FlowLayout(FlowLayout.LEFT, 8, 0));
        String[] pn = {"Hari ini", "Kemarin", "Minggu ini", "Bulan ini"};
        for (int i = 0; i < 4; i++) {
            final int k = i;
            perButtons[i] = UiHelperDesktop.chip(pn[i]);
            perButtons[i].addActionListener(new ActionListener() { public void actionPerformed(ActionEvent e) { period = k; refreshReport(); } });
            pills.add(perButtons[i]);
        }
        top.add(pills, BorderLayout.CENTER);
        JPanel kpis = clear(new GridLayout(1, 4, 12, 0));
        String[] kn = {"Omzet", "Laba Bersih", "Transaksi", "Rata-rata"};
        for (int i = 0; i < 4; i++) {
            UiHelperDesktop.RoundPanel k = UiHelperDesktop.card();
            k.setLayout(new GridLayout(2, 1)); k.setBorder(BorderFactory.createEmptyBorder(12, 16, 12, 16));
            kpiValue[i] = UiHelperDesktop.label("-", 20, true, UiHelperDesktop.TEXT);
            k.add(UiHelperDesktop.label(kn[i], 13, false, UiHelperDesktop.MUTED)); k.add(kpiValue[i]);
            kpis.add(k);
        }
        JPanel upper = clear(new BorderLayout(0, 12)); upper.add(top, BorderLayout.NORTH); upper.add(kpis, BorderLayout.CENTER);
        // kartu grafik + kartu metode pembayaran berdampingan
        UiHelperDesktop.RoundPanel chartCard = UiHelperDesktop.card();
        chartCard.setLayout(new BorderLayout(0, 8)); chartCard.setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));
        chartCard.add(UiHelperDesktop.label("Grafik Tren Omzet & Laba", 15, true, UiHelperDesktop.TEXT), BorderLayout.NORTH);
        chart.setOpaque(false);
        chartCard.add(chart, BorderLayout.CENTER); chartCard.add(lblChart, BorderLayout.SOUTH);
        UiHelperDesktop.RoundPanel payCard = UiHelperDesktop.card();
        payCard.setLayout(new BorderLayout(0, 8)); payCard.setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));
        payCard.setPreferredSize(new Dimension(290, 0));
        payCard.add(UiHelperDesktop.label("Metode Pembayaran", 15, true, UiHelperDesktop.TEXT), BorderLayout.NORTH);
        payCard.add(bars, BorderLayout.CENTER);
        JPanel lower = clear(new BorderLayout(12, 0)); lower.add(chartCard, BorderLayout.CENTER); lower.add(payCard, BorderLayout.EAST);
        root.add(upper, BorderLayout.NORTH); root.add(lower, BorderLayout.CENTER);
        return root;
    }
    private void refreshReport() {
        for (int i = 0; i < 4; i++) { perButtons[i].setActive(i == period); }
        ProductHelperDesktop.buildReport(period);
        long avg = ProductHelperDesktop.notaCount > 0 ? ProductHelperDesktop.omzet / ProductHelperDesktop.notaCount : 0;
        kpiValue[0].setText(ProductHelperDesktop.formatRupiah(ProductHelperDesktop.omzet));
        kpiValue[1].setText(ProductHelperDesktop.formatRupiah(ProductHelperDesktop.laba));
        kpiValue[2].setText("" + ProductHelperDesktop.notaCount);
        kpiValue[3].setText(ProductHelperDesktop.formatRupiah(avg));
        int n = ProductHelperDesktop.pointCount;
        String[] lb = new String[n]; long[] om = new long[n], la = new long[n];
        for (int i = 0; i < n; i++) { lb[i] = ProductHelperDesktop.labels[i]; om[i] = ProductHelperDesktop.omzetPoints[i]; la[i] = ProductHelperDesktop.labaPoints[i]; }
        chart.setData(lb, om, la);
        bars.setValues(ProductHelperDesktop.cash, ProductHelperDesktop.qris, ProductHelperDesktop.transfer);
    }

    // Panel batang progres untuk Tunai / QRIS / Transfer (digambar dengan Graphics2D)
    private static class BarsPanel extends JPanel {
        private long[] v = new long[3];
        private String[] names = {"Tunai", "QRIS", "Transfer"};
        BarsPanel() { setOpaque(false); }
        void setValues(long cash, long qris, long transfer) { v[0] = cash; v[1] = qris; v[2] = transfer; repaint(); }
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            long total = v[0] + v[1] + v[2];
            for (int i = 0; i < 3; i++) {
                int y = 10 + i * 56;
                g2.setFont(UiHelperDesktop.font(Font.PLAIN, 13)); g2.setColor(UiHelperDesktop.TEXT); g2.drawString(names[i], 0, y + 12);
                String amount = ProductHelperDesktop.formatRupiah(v[i]);
                g2.drawString(amount, getWidth() - g2.getFontMetrics().stringWidth(amount), y + 12);
                g2.setColor(new Color(0xEC, 0xEE, 0xE8)); g2.fillRoundRect(0, y + 22, getWidth(), 10, 10, 10);
                g2.setColor(UiHelperDesktop.GREEN);
                g2.fillRoundRect(0, y + 22, total == 0 ? 0 : (int) (getWidth() * v[i] / total), 10, 10, 10);
            }
            g2.dispose();
        }
    }

    // =====================================================================
    // Menyegarkan semua layar + pill status server
    // =====================================================================
    public void refreshAll() {
        rebuildProducts(); refreshCart(); refreshHistory(); refreshStok(); refreshReport();
        String s = DataStoreDesktop.syncStatus;
        serverLabel.setText(s);
        serverPill.setFill(s.startsWith("Terhubung") ? UiHelperDesktop.GREEN : (s.startsWith("Menyinkron") ? UiHelperDesktop.GOLD : new Color(0x8A, 0x45, 0x45)));
    }
}
