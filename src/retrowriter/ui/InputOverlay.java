package retrowriter.ui;

import retrowriter.App;
import retrowriter.Theme;

import java.awt.Graphics2D;
import java.awt.event.KeyEvent;
import java.util.function.Consumer;

/** A single-line text prompt. */
public class InputOverlay extends Overlay {
    private static final int FIELD = 46;
    private final String label;
    private final StringBuilder text;
    private final Consumer<String> onOk;

    public InputOverlay(App app, String title, String label, String initial, Consumer<String> onOk) {
        super(app, title);
        this.label = label;
        this.text = new StringBuilder(initial == null ? "" : initial);
        this.onOk = onOk;
    }

    @Override
    public void opened() {
        startBlinking();
    }

    @Override
    protected int cols() {
        return FIELD + 8;
    }

    @Override
    protected int rows() {
        return 8;
    }

    @Override
    protected void paintContent(Graphics2D g) {
        Theme t = theme();
        text(g, 4, 2, label, t.bright);
        bar(g, 4, 3, FIELD, Theme.scale(t.fg, 0.18));
        String s = text.toString();
        int room = FIELD - 1;
        String shown = s.length() > room ? s.substring(s.length() - room) : s;
        text(g, 4, 3, shown, t.fg);
        if (blinkOn()) bar(g, 4 + shown.length(), 3, 1, t.fg);
        text(g, 4, 5, "[ENTER] OK   [ESC] CANCEL", t.dim);
    }

    @Override
    protected void onKey(KeyEvent e) {
        switch (e.getKeyCode()) {
            case KeyEvent.VK_ENTER -> {
                close();
                onOk.accept(text.toString());
            }
            case KeyEvent.VK_ESCAPE -> cancel();
            case KeyEvent.VK_BACK_SPACE -> {
                if (!text.isEmpty()) text.setLength(text.length() - 1);
                repaint();
            }
            default -> {
            }
        }
    }

    @Override
    protected void onChar(char c) {
        if (text.length() < 200) text.append(c);
        repaint();
    }
}
