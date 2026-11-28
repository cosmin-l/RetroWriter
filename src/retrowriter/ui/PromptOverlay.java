package retrowriter.ui;

import retrowriter.App;
import retrowriter.Theme;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.List;

/** A message box with hot-key answers, e.g. "[Y] YES  [N] NO  [ESC] CANCEL". */
public class PromptOverlay extends Overlay {

    /** One answer. {@code keyCode} is a KeyEvent.VK_ code; action may be null. */
    public record Option(int keyCode, String key, String label, Runnable action) {
    }

    private final String[] lines;
    private final List<Option> options;
    private final List<int[]> optionSpans = new ArrayList<>();

    public PromptOverlay(App app, String title, String[] lines, List<Option> options) {
        super(app, title);
        this.lines = lines;
        this.options = options;
    }

    public static PromptOverlay alert(App app, String title, String... lines) {
        return new PromptOverlay(app, title, lines, List.of(new Option(KeyEvent.VK_ENTER, "ENTER", "OK", null)));
    }

    private String optionsLine() {
        StringBuilder sb = new StringBuilder();
        for (Option o : options) {
            if (!sb.isEmpty()) sb.append("   ");
            sb.append('[').append(o.key()).append("] ").append(o.label());
        }
        return sb.toString();
    }

    @Override
    protected int cols() {
        int w = Math.max(optionsLine().length(), title == null ? 0 : title.length() + 4);
        for (String l : lines) w = Math.max(w, l.length());
        return w + 8;
    }

    @Override
    protected int rows() {
        return lines.length + 6;
    }

    @Override
    protected void paintContent(Graphics2D g) {
        Theme t = theme();
        for (int i = 0; i < lines.length; i++) centered(g, 2 + i, lines[i], i == 0 ? t.bright : t.fg);
        int row = 3 + lines.length;
        String all = optionsLine();
        int col = (cols() - all.length()) / 2;
        optionSpans.clear();
        for (Option o : options) {
            String k = "[" + o.key() + "]";
            optionSpans.add(new int[]{col, col + k.length() + 1 + o.label().length()});
            inverse(g, col, row, k);
            text(g, col + k.length() + 1, row, o.label(), t.fg);
            col += k.length() + 1 + o.label().length() + 3;
        }
        g.setColor(Color.BLACK);
    }

    private void choose(Option o) {
        close();
        if (o.action() != null) o.action().run();
    }

    @Override
    protected void onKey(KeyEvent e) {
        for (Option o : options) {
            if (o.keyCode() == e.getKeyCode()) {
                choose(o);
                return;
            }
        }
        if (e.getKeyCode() == KeyEvent.VK_ESCAPE) cancel();
    }

    @Override
    protected void onMouse(Point cell, int clicks) {
        if (cell == null) return;
        if (cell.y != 3 + lines.length) return;
        for (int i = 0; i < optionSpans.size(); i++) {
            int[] sp = optionSpans.get(i);
            if (cell.x >= sp[0] && cell.x < sp[1]) {
                choose(options.get(i));
                return;
            }
        }
    }
}
