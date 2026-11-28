package retrowriter.ui;

import retrowriter.App;
import retrowriter.Theme;

import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.event.KeyEvent;
import java.io.File;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;

/** A DOS-style directory browser for opening and saving files. */
public class FileOverlay extends Overlay {
    public enum Kind { OPEN, SAVE }

    private record Entry(File file, String name, boolean dir, boolean up, boolean drive) {
    }

    private static final Set<String> EXTENSIONS = Set.of("fountain", "spmd", "md", "markdown", "txt");
    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());
    private static final String BAD_CHARS = "\\/:*?\"<>|";

    private final Kind kind;
    private final String defaultExt;
    private final Consumer<File> onChoose;
    private final List<Entry> entries = new ArrayList<>();
    private final StringBuilder name = new StringBuilder();
    private File dir;
    private int sel;
    private int top;
    private boolean listFocus;
    private String message;

    public FileOverlay(App app, Kind kind, File startDir, String defaultName, String defaultExt, Consumer<File> onChoose) {
        super(app, kind == Kind.OPEN ? "OPEN FILE" : "SAVE FILE");
        this.kind = kind;
        this.defaultExt = defaultExt;
        this.onChoose = onChoose;
        if (defaultName != null) name.append(defaultName);
        listFocus = kind == Kind.OPEN;
        File d = startDir;
        while (d != null && !d.isDirectory()) d = d.getParentFile();
        if (d == null) d = new File(System.getProperty("user.home"));
        load(d, null);
    }

    @Override
    public void opened() {
        if (kind == Kind.SAVE) startBlinking();
    }

    private void load(File d, File reselect) {
        dir = d;
        entries.clear();
        sel = 0;
        top = 0;
        message = null;
        if (d == null) {
            File[] roots = File.listRoots();
            if (roots != null) for (File r : roots) entries.add(new Entry(r, r.getPath(), true, false, true));
        } else {
            entries.add(new Entry(d.getParentFile(), "..", true, true, false));
            File[] fs = d.listFiles();
            if (fs == null) {
                message = "ACCESS DENIED";
            } else {
                Comparator<File> byName = Comparator.comparing(f -> f.getName().toLowerCase(Locale.ROOT));
                List<File> dirs = new ArrayList<>();
                List<File> files = new ArrayList<>();
                for (File f : fs) {
                    if (f.isHidden() || f.getName().startsWith(".")) continue;
                    if (f.isDirectory()) dirs.add(f);
                    else if (accept(f)) files.add(f);
                }
                dirs.sort(byName);
                files.sort(byName);
                for (File f : dirs) entries.add(new Entry(f, f.getName(), true, false, false));
                for (File f : files) entries.add(new Entry(f, f.getName(), false, false, false));
            }
        }
        if (reselect != null) {
            for (int i = 0; i < entries.size(); i++) {
                if (!entries.get(i).up() && reselect.equals(entries.get(i).file())) sel = i;
            }
        }
        ensureVisible();
        repaint();
    }

    private static boolean accept(File f) {
        String n = f.getName();
        int dot = n.lastIndexOf('.');
        return dot > 0 && EXTENSIONS.contains(n.substring(dot + 1).toLowerCase(Locale.ROOT));
    }

    // ------------------------------------------------------------------ layout

    @Override
    protected int cols() {
        return 76;
    }

    @Override
    protected int rows() {
        return Math.max(14, Math.min(28, screenRows()));
    }

    private int listRows() {
        return rows() - (kind == Kind.SAVE ? 8 : 7);
    }

    private int listTop() {
        return 3;
    }

    private void ensureVisible() {
        int lr = Math.max(1, listRows());
        if (sel < top) top = sel;
        if (sel >= top + lr) top = sel - lr + 1;
        top = Math.max(0, top);
    }

    @Override
    protected void paintContent(Graphics2D g) {
        Theme t = theme();
        int cols = cols();
        String path = dir == null ? "MY COMPUTER" : dir.getAbsolutePath();
        int room = cols - 10;
        if (path.length() > room) path = "..." + path.substring(path.length() - room + 3);
        text(g, 3, 1, "DIR:", t.dim);
        text(g, 8, 1, path.toUpperCase(Locale.ROOT), t.bright);
        hline(g, 2);

        int lr = listRows();
        ensureVisible();
        int nameW = cols - 36;
        for (int i = 0; i < lr; i++) {
            int idx = top + i;
            int row = listTop() + i;
            if (idx >= entries.size()) break;
            Entry e = entries.get(idx);
            boolean s = idx == sel;
            boolean active = s && (listFocus || kind == Kind.OPEN);
            if (s) bar(g, 2, row, cols - 4, active ? t.fg : t.faint);
            java.awt.Color c = s ? java.awt.Color.BLACK : (e.dir() ? t.bright : t.fg);
            String nm = e.dir() && !e.up() && !e.drive() ? e.name() + "\\" : e.name();
            text(g, 3, row, pad(nm.toUpperCase(Locale.ROOT), nameW), c);
            String size;
            String date = "";
            if (e.drive()) size = "<DRIVE>";
            else if (e.up()) size = "<UP>";
            else if (e.dir()) size = "<DIR>";
            else size = String.format("%,d", e.file().length());
            if (!e.up() && !e.drive() && e.file() != null) date = DATE.format(Instant.ofEpochMilli(e.file().lastModified()));
            text(g, 3 + nameW + 1, row, String.format("%12s", size), c);
            text(g, 3 + nameW + 14, row, date, c);
        }
        if (entries.size() > lr) {
            String sc = (top > 0 ? "^" : " ") + (top + lr < entries.size() ? "v" : " ");
            text(g, cols - 4, listTop() + lr - 1, sc, t.dim);
        }
        int row = listTop() + lr;
        hline(g, row);
        row++;
        if (kind == Kind.SAVE) {
            text(g, 3, row, "NAME:", t.bright);
            bar(g, 9, row, cols - 12, Theme.scale(t.fg, listFocus ? 0.08 : 0.18));
            String n = name.toString();
            int nroom = cols - 13;
            String shown = n.length() > nroom ? n.substring(n.length() - nroom) : n;
            text(g, 9, row, shown, t.fg);
            if (!listFocus && blinkOn()) bar(g, 9 + shown.length(), row, 1, t.fg);
            row++;
        }
        String help = message != null ? "*** " + message + " ***"
                : kind == Kind.OPEN ? "ARROWS MOVE  ENTER OPEN  BKSP UP  A-Z JUMP  ESC CANCEL"
                : "TYPE A NAME  ENTER SAVE  ARROWS BROWSE  BKSP UP  ESC CANCEL";
        text(g, 3, row, help, message != null ? t.bright : t.dim);
    }

    // ------------------------------------------------------------------ input

    private Entry current() {
        return sel >= 0 && sel < entries.size() ? entries.get(sel) : null;
    }

    private void moveSel(int d) {
        if (entries.isEmpty()) return;
        sel = Math.max(0, Math.min(entries.size() - 1, sel + d));
        listFocus = true;
        Entry e = current();
        if (kind == Kind.SAVE && e != null && !e.dir()) {
            name.setLength(0);
            name.append(e.name());
        }
        ensureVisible();
        repaint();
    }

    private void goInto(Entry e) {
        if (e.up()) goUp();
        else load(e.file(), null);
    }

    private void goUp() {
        if (dir == null) return;
        load(dir.getParentFile(), dir);
    }

    private void enter() {
        Entry e = current();
        if (kind == Kind.OPEN) {
            if (e == null) return;
            if (e.dir()) goInto(e);
            else choose(e.file());
            return;
        }
        if (e != null && e.dir() && (listFocus || name.toString().isBlank())) {
            goInto(e);
            return;
        }
        String n = name.toString().trim();
        if (n.isEmpty()) return;
        if (dir == null) {
            message = "CHOOSE A FOLDER FIRST";
            repaint();
            return;
        }
        if (n.indexOf('.') < 0 && defaultExt != null) n = n + "." + defaultExt;
        File target = new File(dir, n);
        if (target.isDirectory()) {
            load(target, null);
            return;
        }
        if (target.exists()) {
            app.screen().showOverlay(new PromptOverlay(app, "FILE EXISTS",
                    new String[]{"OVERWRITE " + target.getName().toUpperCase(Locale.ROOT) + "?"},
                    List.of(new PromptOverlay.Option(KeyEvent.VK_Y, "Y", "YES", () -> choose(target)),
                            new PromptOverlay.Option(KeyEvent.VK_N, "N", "NO", null))));
            return;
        }
        choose(target);
    }

    private void choose(File f) {
        close();
        onChoose.accept(f);
    }

    @Override
    protected void onKey(KeyEvent e) {
        int lr = Math.max(1, listRows());
        switch (e.getKeyCode()) {
            case KeyEvent.VK_UP -> moveSel(-1);
            case KeyEvent.VK_DOWN -> moveSel(1);
            case KeyEvent.VK_PAGE_UP -> moveSel(-lr);
            case KeyEvent.VK_PAGE_DOWN -> moveSel(lr);
            case KeyEvent.VK_HOME -> moveSel(-entries.size());
            case KeyEvent.VK_END -> moveSel(entries.size());
            case KeyEvent.VK_ENTER -> enter();
            case KeyEvent.VK_ESCAPE -> cancel();
            case KeyEvent.VK_TAB -> {
                listFocus = !listFocus;
                repaint();
            }
            case KeyEvent.VK_BACK_SPACE -> {
                if (kind == Kind.SAVE && !listFocus && !name.isEmpty()) {
                    name.setLength(name.length() - 1);
                    repaint();
                } else {
                    goUp();
                }
            }
            default -> {
            }
        }
    }

    @Override
    protected void onChar(char c) {
        if (kind == Kind.SAVE) {
            if (BAD_CHARS.indexOf(c) >= 0) return;
            if (listFocus) {
                listFocus = false;
            }
            if (name.length() < 120) name.append(c);
            repaint();
            return;
        }
        char up = Character.toUpperCase(c);
        int n = entries.size();
        for (int k = 1; k <= n; k++) {
            int i = (sel + k) % n;
            String nm = entries.get(i).name();
            if (!nm.isEmpty() && Character.toUpperCase(nm.charAt(0)) == up) {
                sel = i;
                ensureVisible();
                repaint();
                return;
            }
        }
    }

    @Override
    protected void onMouse(Point cell, int clicks) {
        if (cell == null) {
            cancel();
            return;
        }
        int i = cell.y - listTop();
        if (i >= 0 && i < listRows() && top + i < entries.size()) {
            moveSel(top + i - sel);
            Entry e = current();
            if (clicks >= 2 && e != null) {
                if (e.dir()) goInto(e);
                else if (kind == Kind.OPEN) choose(e.file());
                else {
                    listFocus = false;
                    enter();
                }
            }
        } else if (kind == Kind.SAVE && cell.y == listTop() + listRows() + 1) {
            listFocus = false;
            repaint();
        }
    }

    @Override
    protected void onWheel(int rotation) {
        moveSel(rotation * 3);
    }
}
