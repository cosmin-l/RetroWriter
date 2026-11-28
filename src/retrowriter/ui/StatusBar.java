package retrowriter.ui;

import retrowriter.App;
import retrowriter.Theme;

import javax.swing.JComponent;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

/** Two bottom lines: document statistics and a Norton-style function-key bar (clickable). */
public class StatusBar extends JComponent {
    private static final String[] KEYS = {"HELP", "SAVE", "OPEN", "MODE", "THEME", "CRT", "SOUND", "FONT", "NEXT", "MENU", "FULL"};

    private final App app;
    private final Rectangle[] keyRects = new Rectangle[KEYS.length];

    public StatusBar(App app) {
        this.app = app;
        setOpaque(true);
        addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                for (int i = 0; i < keyRects.length; i++) {
                    if (keyRects[i] != null && keyRects[i].contains(e.getPoint())) {
                        app.functionKey(i + 1);
                        return;
                    }
                }
            }
        });
    }

    @Override
    public Dimension getPreferredSize() {
        FontMetrics fm = getFontMetrics(app.uiFont());
        return new Dimension(200, fm.getHeight() * 2 + 14);
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            app.applyTextHints(g2);
            Theme t = app.theme();
            int w = getWidth();
            g2.setColor(Color.BLACK);
            g2.fillRect(0, 0, w, getHeight());
            g2.setFont(app.uiFont());
            FontMetrics fm = g2.getFontMetrics();
            int cw = fm.charWidth('M');
            int lh = fm.getHeight();

            g2.setColor(t.faint);
            g2.fillRect(0, 3, w, 1);

            // line 1: statistics
            int y1 = 7;
            int base1 = y1 + fm.getAscent();
            String element = " " + app.currentElementLabel() + " ";
            g2.setColor(t.fg);
            g2.fillRect(0, y1, fm.stringWidth(element), lh);
            g2.setColor(Color.BLACK);
            g2.drawString(element, 0, base1);
            int x = fm.stringWidth(element) + cw;
            g2.setColor(t.fg);
            String stats = app.statusText();
            g2.drawString(stats, x, base1);
            String right = app.statusMessage();
            if (right == null) right = t.label;
            g2.setColor(app.statusMessage() != null ? t.bright : t.dim);
            g2.drawString(right + " ", w - fm.stringWidth(right + " "), base1);

            // line 2: function keys
            int y2 = y1 + lh + 4;
            int base2 = y2 + fm.getAscent();
            int totalCols = Math.max(KEYS.length * 5, w / cw);
            int slot = Math.max(5, totalCols / KEYS.length);
            int labelW = slot - 3;
            for (int i = 0; i < KEYS.length; i++) {
                int sx = i * slot * cw;
                String num = String.valueOf(i + 1);
                String label = KEYS[i].length() > labelW ? KEYS[i].substring(0, labelW) : KEYS[i];
                label = label + " ".repeat(Math.max(0, labelW - label.length()));
                g2.setColor(t.fg);
                int nx = sx + (num.length() == 1 ? cw : 0);
                g2.drawString(num, nx, base2);
                int lx = sx + 2 * cw;
                g2.setColor(t.dim);
                g2.fillRect(lx, y2, labelW * cw, lh);
                g2.setColor(Color.BLACK);
                g2.drawString(label, lx, base2);
                keyRects[i] = new Rectangle(sx, y2, slot * cw, lh);
            }
        } finally {
            g2.dispose();
        }
    }
}
