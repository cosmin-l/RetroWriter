package retrowriter.ui;

import retrowriter.App;
import retrowriter.Theme;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.event.KeyEvent;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

/** A keyboard-driven pull-down style menu. */
public class MenuOverlay extends Overlay {

    /** A menu entry. A null label is a separator. */
    public record Item(String label, Supplier<String> right, Runnable action, boolean keepOpen) {
        public boolean separator() {
            return label == null;
        }
    }

    public static Item item(String label, String shortcut, Runnable action) {
        return new Item(label, () -> shortcut, action, false);
    }

    public static Item toggle(String label, Supplier<Boolean> state, Runnable flip) {
        return new Item(label, () -> state.get() ? "[X]" : "[ ]", flip, true);
    }

    public static Item live(String label, Supplier<String> right, Runnable action) {
        return new Item(label, right, action, true);
    }

    public static Item separator() {
        return new Item(null, null, null, false);
    }

    private final List<Item> items;
    private int sel;
    private IntConsumer onHighlight;
    private Runnable onCancel;

    public MenuOverlay(App app, String title, List<Item> items) {
        super(app, title);
        this.items = items;
        sel = 0;
        while (sel < items.size() - 1 && items.get(sel).separator()) sel++;
    }

    public MenuOverlay onHighlight(IntConsumer c) {
        onHighlight = c;
        return this;
    }

    public MenuOverlay onCancel(Runnable r) {
        onCancel = r;
        return this;
    }

    public MenuOverlay select(int index) {
        if (index >= 0 && index < items.size() && !items.get(index).separator()) sel = index;
        return this;
    }

    @Override
    protected int cols() {
        int w = (title == null ? 0 : title.length()) + 8;
        for (Item it : items) {
            if (it.separator()) continue;
            String r = it.right() == null ? "" : it.right().get();
            w = Math.max(w, it.label().length() + (r == null ? 0 : r.length()) + 10);
        }
        return w;
    }

    @Override
    protected int rows() {
        return items.size() + 4;
    }

    @Override
    protected void paintContent(Graphics2D g) {
        Theme t = theme();
        int cols = cols();
        for (int i = 0; i < items.size(); i++) {
            Item it = items.get(i);
            int row = 2 + i;
            if (it.separator()) {
                hline(g, row);
                continue;
            }
            boolean s = i == sel;
            if (s) bar(g, 2, row, cols - 4, t.fg);
            text(g, 3, row, it.label(), s ? Color.BLACK : t.fg);
            String r = it.right() == null ? null : it.right().get();
            if (r != null && !r.isEmpty()) text(g, cols - 3 - r.length(), row, r, s ? Color.BLACK : t.dim);
        }
    }

    private void move(int dir) {
        int n = items.size();
        int i = sel;
        for (int k = 0; k < n; k++) {
            i = (i + dir + n) % n;
            if (!items.get(i).separator()) break;
        }
        setSel(i);
    }

    private void setSel(int i) {
        if (i == sel) return;
        sel = i;
        if (onHighlight != null) onHighlight.accept(sel);
        repaint();
    }

    private void activate() {
        Item it = items.get(sel);
        if (it.separator() || it.action() == null) return;
        if (it.keepOpen()) {
            it.action().run();
            repaint();
        } else {
            close();
            it.action().run();
        }
    }

    @Override
    protected void cancel() {
        close();
        if (onCancel != null) onCancel.run();
    }

    @Override
    protected void onKey(KeyEvent e) {
        switch (e.getKeyCode()) {
            case KeyEvent.VK_UP, KeyEvent.VK_KP_UP -> move(-1);
            case KeyEvent.VK_DOWN, KeyEvent.VK_KP_DOWN -> move(1);
            case KeyEvent.VK_HOME -> {
                sel = items.size() - 1;
                move(1);
            }
            case KeyEvent.VK_END -> {
                sel = 0;
                move(-1);
            }
            case KeyEvent.VK_ENTER, KeyEvent.VK_SPACE -> activate();
            case KeyEvent.VK_ESCAPE, KeyEvent.VK_F10 -> cancel();
            default -> {
            }
        }
    }

    @Override
    protected void onChar(char c) {
        char up = Character.toUpperCase(c);
        int n = items.size();
        for (int k = 1; k <= n; k++) {
            int i = (sel + k) % n;
            Item it = items.get(i);
            if (!it.separator() && !it.label().isEmpty() && Character.toUpperCase(it.label().charAt(0)) == up) {
                setSel(i);
                return;
            }
        }
    }

    @Override
    protected void onHover(Point cell) {
        if (cell == null) return;
        int i = cell.y - 2;
        if (i >= 0 && i < items.size() && !items.get(i).separator()) setSel(i);
    }

    @Override
    protected void onMouse(Point cell, int clicks) {
        if (cell == null) {
            cancel();
            return;
        }
        int i = cell.y - 2;
        if (i >= 0 && i < items.size() && !items.get(i).separator()) {
            setSel(i);
            activate();
        }
    }

    @Override
    protected void onWheel(int rotation) {
        move(rotation > 0 ? 1 : -1);
    }
}
