package retrowriter.ui;

import retrowriter.Theme;

import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.plaf.basic.BasicScrollBarUI;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Rectangle;
import java.util.function.Supplier;

/** A thin phosphor scrollbar: dotted track, solid thumb, no arrow buttons. */
public class RetroScrollBarUI extends BasicScrollBarUI {
    private final Supplier<Theme> theme;

    public RetroScrollBarUI(Supplier<Theme> theme) {
        this.theme = theme;
    }

    @Override
    protected void installDefaults() {
        super.installDefaults();
        scrollbar.setBackground(Color.BLACK);
        scrollbar.setOpaque(true);
    }

    @Override
    protected JButton createDecreaseButton(int orientation) {
        return zeroButton();
    }

    @Override
    protected JButton createIncreaseButton(int orientation) {
        return zeroButton();
    }

    private static JButton zeroButton() {
        JButton b = new JButton();
        Dimension d = new Dimension(0, 0);
        b.setPreferredSize(d);
        b.setMinimumSize(d);
        b.setMaximumSize(d);
        b.setFocusable(false);
        return b;
    }

    @Override
    public Dimension getPreferredSize(JComponent c) {
        return new Dimension(14, 48);
    }

    @Override
    protected void paintTrack(Graphics g, JComponent c, Rectangle r) {
        g.setColor(Color.BLACK);
        g.fillRect(r.x, r.y, r.width, r.height);
        g.setColor(theme.get().faint);
        int cx = r.x + r.width / 2 - 1;
        for (int y = r.y; y < r.y + r.height; y += 4) g.fillRect(cx, y, 2, 2);
    }

    @Override
    protected void paintThumb(Graphics g, JComponent c, Rectangle r) {
        if (r.isEmpty() || !scrollbar.isEnabled()) return;
        Theme t = theme.get();
        g.setColor(isDragging || isThumbRollover() ? t.fg : t.dim);
        g.fillRect(r.x + 3, r.y + 1, r.width - 6, r.height - 2);
    }
}
