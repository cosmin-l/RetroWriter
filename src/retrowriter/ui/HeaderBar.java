package retrowriter.ui;

import retrowriter.App;
import retrowriter.Theme;

import javax.swing.JComponent;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/** Inverse-video title line across the top of the screen. */
public class HeaderBar extends JComponent {
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm:ss");
    private final App app;

    public HeaderBar(App app) {
        this.app = app;
        setOpaque(true);
    }

    @Override
    public Dimension getPreferredSize() {
        FontMetrics fm = getFontMetrics(app.uiFont());
        return new Dimension(200, fm.getHeight() + 12);
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            app.applyTextHints(g2);
            Theme t = app.theme();
            g2.setColor(Color.BLACK);
            g2.fillRect(0, 0, getWidth(), getHeight());
            g2.setFont(app.uiFont());
            FontMetrics fm = g2.getFontMetrics();
            int barH = fm.getHeight() + 2;
            g2.setColor(t.fg);
            g2.fillRect(0, 0, getWidth(), barH);
            g2.setColor(Color.BLACK);
            int base = 1 + fm.getAscent();
            String left = " RETROWRITER 1.0  │  " + app.mode().label + "  │  " + app.docName()
                    + (app.isDirty() ? "  [MODIFIED]" : "");
            String right = LocalTime.now().format(CLOCK) + " ";
            g2.drawString(left, 0, base);
            g2.drawString(right, getWidth() - fm.stringWidth(right), base);
        } finally {
            g2.dispose();
        }
    }
}
