package retrowriter.ui;

import retrowriter.App;
import retrowriter.Theme;

import javax.swing.JComponent;
import javax.swing.Timer;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;

/**
 * Base class for text-mode dialog boxes drawn inside the CRT. Content is laid out
 * on a character grid (columns x rows) like an old TUI.
 */
public abstract class Overlay extends JComponent {
    protected final App app;
    protected final String title;
    protected final Rectangle box = new Rectangle();
    protected int cw = 10;
    protected int ch = 18;
    protected int asc = 14;
    private Timer blinkTimer;

    protected Overlay(App app, String title) {
        this.app = app;
        this.title = title;
        setOpaque(false);
        setFocusable(true);
        setFocusTraversalKeysEnabled(false);
        addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                onKey(e);
                e.consume();
            }

            @Override
            public void keyTyped(KeyEvent e) {
                char c = e.getKeyChar();
                if (c != KeyEvent.CHAR_UNDEFINED && c >= 32 && c != 127 && !e.isControlDown() && !e.isAltDown()) {
                    onChar(c);
                }
                e.consume();
            }

            @Override
            public void keyReleased(KeyEvent e) {
                e.consume();
            }
        });
        MouseAdapter ma = new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                requestFocusInWindow();
                onMouse(cellAt(e.getPoint()), e.getClickCount());
            }

            @Override
            public void mouseMoved(MouseEvent e) {
                onHover(cellAt(e.getPoint()));
            }

            @Override
            public void mouseWheelMoved(MouseWheelEvent e) {
                onWheel(e.getWheelRotation());
            }
        };
        addMouseListener(ma);
        addMouseMotionListener(ma);
        addMouseWheelListener(ma);
    }

    protected abstract int cols();

    protected abstract int rows();

    protected abstract void paintContent(Graphics2D g);

    protected void onKey(KeyEvent e) {
        if (e.getKeyCode() == KeyEvent.VK_ESCAPE) cancel();
    }

    protected void onChar(char c) {
    }

    /** @param cell grid cell inside the box, or null when the click was outside it */
    protected void onMouse(Point cell, int clicks) {
        if (cell == null) cancel();
    }

    protected void onHover(Point cell) {
    }

    protected void onWheel(int rotation) {
    }

    protected void cancel() {
        close();
    }

    public void opened() {
    }

    public void closed() {
        if (blinkTimer != null) blinkTimer.stop();
    }

    public void close() {
        app.screen().closeOverlay(this);
    }

    /** Repaints a few times per second so text cursors blink even with effects off. */
    protected void startBlinking() {
        blinkTimer = new Timer(265, e -> repaint());
        blinkTimer.start();
    }

    protected static boolean blinkOn() {
        return (System.currentTimeMillis() / 530) % 2 == 0;
    }

    protected Theme theme() {
        return app.theme();
    }

    /** Usable number of text rows on screen. */
    protected int screenRows() {
        return Math.max(8, getHeight() / Math.max(1, ch) - 2);
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            app.applyTextHints(g2);
            g2.setFont(app.uiFont());
            FontMetrics fm = g2.getFontMetrics();
            cw = fm.charWidth('M');
            ch = fm.getHeight();
            asc = fm.getAscent();
            g2.setColor(new Color(0, 0, 0, 165));
            g2.fillRect(0, 0, getWidth(), getHeight());
            int bw = cols() * cw;
            int bh = rows() * ch;
            box.setBounds((getWidth() - bw) / 2, (getHeight() - bh) / 2, bw, bh);
            Theme t = theme();
            g2.setColor(Theme.scale(t.fg, 0.14));
            g2.fillRect(box.x + cw, box.y + ch, box.width, box.height);
            g2.setColor(Color.BLACK);
            g2.fillRect(box.x, box.y, box.width, box.height);
            drawFrame(g2);
            paintContent(g2);
        } finally {
            g2.dispose();
        }
    }

    private void drawFrame(Graphics2D g) {
        Theme t = theme();
        int x = box.x + cw / 2;
        int y = box.y + ch / 2;
        int w = box.width - cw;
        int h = box.height - ch;
        g.setColor(t.fg);
        g.setStroke(new BasicStroke(2f));
        g.drawRect(x, y, w, h);
        g.drawRect(x + 5, y + 5, w - 10, h - 10);
        g.setStroke(new BasicStroke(1f));
        if (title != null && !title.isEmpty()) {
            String s = " " + title + " ";
            int col = (cols() - s.length()) / 2;
            inverse(g, col, 0, s);
        }
    }

    // ------------------------------------------------------------------ grid helpers

    protected int cx(int col) {
        return box.x + col * cw;
    }

    protected int cy(int row) {
        return box.y + row * ch;
    }

    protected void text(Graphics2D g, int col, int row, String s, Color c) {
        g.setColor(c);
        g.drawString(s, cx(col), cy(row) + asc);
    }

    protected void inverse(Graphics2D g, int col, int row, String s) {
        g.setColor(theme().fg);
        g.fillRect(cx(col), cy(row), s.length() * cw, ch);
        text(g, col, row, s, Color.BLACK);
    }

    protected void bar(Graphics2D g, int col, int row, int width, Color c) {
        g.setColor(c);
        g.fillRect(cx(col), cy(row), width * cw, ch);
    }

    protected void hline(Graphics2D g, int row) {
        g.setColor(theme().faint);
        int y = cy(row) + ch / 2;
        g.drawLine(cx(2), y, cx(cols() - 2), y);
    }

    protected void centered(Graphics2D g, int row, String s, Color c) {
        text(g, Math.max(1, (cols() - s.length()) / 2), row, s, c);
    }

    protected Point cellAt(Point p) {
        if (!box.contains(p) || cw <= 0 || ch <= 0) return null;
        return new Point((p.x - box.x) / cw, (p.y - box.y) / ch);
    }

    protected static String fit(String s, int width) {
        if (width <= 0) return "";
        if (s.length() <= width) return s;
        if (width <= 3) return s.substring(0, width);
        return s.substring(0, width - 3) + "...";
    }

    protected static String pad(String s, int width) {
        String f = fit(s, width);
        return f + " ".repeat(Math.max(0, width - f.length()));
    }
}
