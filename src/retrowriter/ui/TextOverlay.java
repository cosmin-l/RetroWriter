package retrowriter.ui;

import retrowriter.App;
import retrowriter.Theme;

import java.awt.Graphics2D;
import java.awt.event.KeyEvent;
import java.util.List;

/** A scrollable page of text (used for HELP). Lines without leading space are headings. */
public class TextOverlay extends Overlay {
    private final List<String> lines;
    private int scroll;

    public TextOverlay(App app, String title, List<String> lines) {
        super(app, title);
        this.lines = lines;
    }

    @Override
    protected int cols() {
        int w = title.length() + 8;
        for (String l : lines) w = Math.max(w, l.length() + 6);
        return Math.min(w, 96);
    }

    @Override
    protected int rows() {
        return Math.min(lines.size() + 5, screenRows());
    }

    private int visible() {
        return rows() - 5;
    }

    @Override
    protected void paintContent(Graphics2D g) {
        Theme t = theme();
        int vis = visible();
        scroll = Math.max(0, Math.min(scroll, lines.size() - vis));
        for (int i = 0; i < vis && scroll + i < lines.size(); i++) {
            String l = lines.get(scroll + i);
            boolean heading = !l.isEmpty() && l.charAt(0) != ' ';
            text(g, 3, 2 + i, fit(l, cols() - 5), heading ? t.bright : t.fg);
        }
        String foot = lines.size() > vis
                ? "UP/DOWN SCROLL   " + (scroll + 1) + "-" + Math.min(lines.size(), scroll + vis) + " OF " + lines.size() + "   [ESC] CLOSE"
                : "[ESC] CLOSE";
        text(g, 3, rows() - 2, foot, t.dim);
    }

    @Override
    protected void onKey(KeyEvent e) {
        int vis = visible();
        switch (e.getKeyCode()) {
            case KeyEvent.VK_UP -> scroll--;
            case KeyEvent.VK_DOWN -> scroll++;
            case KeyEvent.VK_PAGE_UP -> scroll -= vis;
            case KeyEvent.VK_PAGE_DOWN, KeyEvent.VK_SPACE -> scroll += vis;
            case KeyEvent.VK_HOME -> scroll = 0;
            case KeyEvent.VK_END -> scroll = lines.size();
            case KeyEvent.VK_ESCAPE, KeyEvent.VK_ENTER, KeyEvent.VK_F1 -> {
                cancel();
                return;
            }
            default -> {
                return;
            }
        }
        repaint();
    }

    @Override
    protected void onWheel(int rotation) {
        scroll += rotation * 3;
        repaint();
    }
}
