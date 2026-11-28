package retrowriter.ui;

import retrowriter.App;
import retrowriter.Theme;

import javax.swing.Timer;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.event.KeyEvent;
import java.util.Locale;

/** A fake BIOS POST / DOS boot shown at start-up. Any key skips it. */
public class BootOverlay extends Overlay {
    private static final int MEM_START = 650;
    private static final int MEM_END = 1500;
    private static final int TYPE_START = 2700;
    private static final int CHAR_MS = 55;

    private final long start = System.currentTimeMillis();
    private final String command;
    private final int total;
    private Timer timer;

    public BootOverlay(App app) {
        super(app, null);
        command = "WRITER.EXE /" + app.mode().label.toUpperCase(Locale.ROOT);
        total = TYPE_START + command.length() * CHAR_MS + 650;
    }

    @Override
    public void opened() {
        timer = new Timer(30, e -> {
            repaint();
            if (elapsed() > total) finish();
        });
        timer.start();
    }

    @Override
    public void closed() {
        super.closed();
        if (timer != null) timer.stop();
    }

    private long elapsed() {
        return System.currentTimeMillis() - start;
    }

    private void finish() {
        if (timer != null) timer.stop();
        close();
    }

    @Override
    protected int cols() {
        return 1;
    }

    @Override
    protected int rows() {
        return 1;
    }

    @Override
    protected void paintContent(Graphics2D g) {
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            app.applyTextHints(g2);
            Theme t = theme();
            g2.setColor(Color.BLACK);
            g2.fillRect(0, 0, getWidth(), getHeight());
            Font f = app.uiFont().deriveFont(Font.PLAIN, app.uiFont().getSize2D() + 2f);
            g2.setFont(f);
            FontMetrics fm = g2.getFontMetrics();
            int lh = fm.getHeight();
            int x = Math.max(24, getWidth() / 18);
            int y = Math.max(24, getHeight() / 14) + fm.getAscent();
            long el = elapsed();

            String[] logo = {
                    "  ____  _____ _____ ____   ___  ",
                    " |  _ \\| ____|_   _|  _ \\ / _ \\ ",
                    " | |_) |  _|   | | | |_) | | | |",
                    " |  _ <| |___  | | |  _ <| |_| |",
                    " |_| \\_\\_____| |_| |_| \\_\\\\___/ ",
            };
            g2.setColor(t.bright);
            for (String l : logo) {
                g2.drawString(l, x, y);
                y += lh;
            }
            y += lh / 2;
            line(g2, el, 0, "RETROTRON MODULAR BIOS v2.07   (C) 1984-1994 RETROTRON SYSTEMS", x, y, t.fg);
            y += lh * 2;
            line(g2, el, 350, "CPU         : RT-486DX2  66 MHZ", x, y, t.fg);
            y += lh;
            if (el >= MEM_START) {
                long kb = Math.min(16384, (el - MEM_START) * 16384 / (MEM_END - MEM_START));
                kb -= kb % 64;
                String mem = String.format("MEMORY TEST : %05dK", kb) + (el >= MEM_END ? " OK" : "");
                g2.setColor(t.fg);
                g2.drawString(mem, x, y);
            }
            y += lh;
            line(g2, el, 1650, "DISPLAY     : MONOCHROME CRT, " + t.label + " PHOSPHOR", x, y, t.fg);
            y += lh;
            line(g2, el, 1850, "DRIVE C:    : 540 MB  OK", x, y, t.fg);
            y += lh * 2;
            line(g2, el, 2150, "STARTING RETRO-DOS...", x, y, t.dim);
            y += lh * 2;
            if (el >= TYPE_START - 250) {
                int n = (int) Math.max(0, Math.min(command.length(), (el - TYPE_START) / CHAR_MS));
                String s = "C:\\> " + command.substring(0, n);
                g2.setColor(t.fg);
                g2.drawString(s, x, y);
                if (blinkOn()) {
                    int cx = x + fm.stringWidth(s);
                    g2.fillRect(cx, y + 2, fm.charWidth('M'), Math.max(2, lh / 7));
                }
            }
            g2.setColor(t.faint);
            String skip = "PRESS ANY KEY TO SKIP";
            g2.drawString(skip, getWidth() - x - fm.stringWidth(skip), getHeight() - Math.max(24, getHeight() / 14));
        } finally {
            g2.dispose();
        }
    }

    private static void line(Graphics2D g, long el, long at, String s, int x, int y, Color c) {
        if (el < at) return;
        g.setColor(c);
        g.drawString(s, x, y);
    }

    @Override
    protected void onKey(KeyEvent e) {
        finish();
    }

    @Override
    protected void onMouse(Point cell, int clicks) {
        finish();
    }
}
