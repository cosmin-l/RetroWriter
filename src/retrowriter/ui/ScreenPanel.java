package retrowriter.ui;

import javax.swing.JComponent;
import javax.swing.JPanel;
import java.awt.Color;
import java.util.ArrayDeque;
import java.util.Deque;

/** Everything that appears "on the tube": the main editor screen plus a stack of modal overlays. */
public class ScreenPanel extends JPanel {
    private final JComponent main;
    private final Runnable focusMain;
    private final Deque<Overlay> overlays = new ArrayDeque<>();

    public ScreenPanel(JComponent main, Runnable focusMain) {
        super(null);
        this.main = main;
        this.focusMain = focusMain;
        setBackground(Color.BLACK);
        setOpaque(true);
        add(main);
    }

    @Override
    public void doLayout() {
        int w = getWidth();
        int h = getHeight();
        main.setBounds(0, 0, w, h);
        for (Overlay o : overlays) o.setBounds(0, 0, w, h);
    }

    @Override
    public boolean isOptimizedDrawingEnabled() {
        return overlays.isEmpty();
    }

    public void showOverlay(Overlay o) {
        overlays.push(o);
        add(o, 0);
        o.setBounds(0, 0, getWidth(), getHeight());
        revalidate();
        repaint();
        o.requestFocusInWindow();
        o.opened();
    }

    public void closeOverlay(Overlay o) {
        if (!overlays.remove(o)) return;
        remove(o);
        o.closed();
        repaint();
        Overlay top = overlays.peek();
        if (top != null) top.requestFocusInWindow();
        else focusMain.run();
    }

    public boolean hasOverlay() {
        return !overlays.isEmpty();
    }
}
