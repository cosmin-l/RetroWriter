package retrowriter;

import retrowriter.audio.KeySound;
import retrowriter.crt.CRTLayerUI;
import retrowriter.editor.ScriptEditor;
import retrowriter.io.Fountain;
import retrowriter.io.Manuscript;
import retrowriter.io.PlainText;
import retrowriter.model.ElementType;
import retrowriter.model.Mode;
import retrowriter.model.Paragraph;
import retrowriter.model.ScriptRules;
import retrowriter.ui.BootOverlay;
import retrowriter.ui.FileOverlay;
import retrowriter.ui.HeaderBar;
import retrowriter.ui.InputOverlay;
import retrowriter.ui.MenuOverlay;
import retrowriter.ui.PromptOverlay;
import retrowriter.ui.RetroScrollBarUI;
import retrowriter.ui.ScreenPanel;
import retrowriter.ui.StatusBar;
import retrowriter.ui.TextOverlay;

import javax.swing.AbstractAction;
import javax.swing.ActionMap;
import javax.swing.BorderFactory;
import javax.swing.InputMap;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLayer;
import javax.swing.JPanel;
import javax.swing.JRootPane;
import javax.swing.JScrollPane;
import javax.swing.JViewport;
import javax.swing.KeyStroke;
import javax.swing.RepaintManager;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.WindowConstants;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.GraphicsConfiguration;
import java.awt.Image;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Application controller: builds the window and implements every command. */
public final class App {
    private final Settings settings = new Settings();
    private JFrame frame;
    private CRTLayerUI crt;
    private JLayer<JComponent> layer;
    private JPanel main;
    private ScreenPanel screen;
    private ScriptEditor editor;
    private HeaderBar header;
    private StatusBar status;
    private KeySound sound;
    private Font uiFont;

    private File file;
    private boolean dirty;
    private String titlePage = "";
    private String lastQuery = "";

    private int words;
    private int pages = 1;
    private int pageAtCaret = 1;
    private int scenes;
    private int sceneAtCaret;
    private int paraIndex = 1;
    private int paraCount = 1;

    private String flashMessage;
    private long flashUntil;

    private Timer statsTimer;
    private boolean fullscreen;
    private Rectangle windowedBounds;
    private boolean quitting;

    // ================================================================== start-up

    public void start(String[] args) {
        settings.load();
        sound = new KeySound();
        buildUI();
        installGlobalKeys();

        File initial = null;
        if (args.length > 0) initial = new File(args[0]);
        else if (!settings.lastFile.isEmpty()) initial = new File(settings.lastFile);
        boolean loaded = initial != null && initial.isFile() && loadFile(initial);
        if (!loaded) {
            if (settings.firstRun) loadSample();
            else newDocument(Mode.SCREENPLAY);
        }
        settings.firstRun = false;
        settings.save();

        frame.setVisible(true);
        editor.requestFocusInWindow();
        if (settings.crt) crt.powerOn();
        if (settings.boot) screen.showOverlay(new BootOverlay(this));
        startTimers();
    }

    private void buildUI() {
        frame = new JFrame("RetroWriter");
        frame.setIconImages(List.of(icon(16), icon(32), icon(48), icon(64)));
        frame.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        frame.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                requestQuit();
            }
        });
        frame.setBackground(Color.BLACK);
        frame.getRootPane().setBackground(Color.BLACK);

        editor = new ScriptEditor();
        editor.setOnUserChange(this::contentChanged);
        editor.setOnCaretMoved(this::scheduleStats);
        editor.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (settings.sound) sound.onKey(e);
            }
        });
        bindEditor("ESCAPE", "retro-menu", this::mainMenu);

        JScrollPane scroll = new JScrollPane(editor,
                JScrollPane.VERTICAL_SCROLLBAR_ALWAYS, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setViewportBorder(null);
        scroll.setBackground(Color.BLACK);
        scroll.getViewport().setBackground(Color.BLACK);
        // Blitting would copy screen pixels behind the CRT layer's back; always repaint instead.
        scroll.getViewport().setScrollMode(JViewport.SIMPLE_SCROLL_MODE);
        scroll.getVerticalScrollBar().setUI(new RetroScrollBarUI(this::theme));
        scroll.getVerticalScrollBar().setUnitIncrement(24);

        header = new HeaderBar(this);
        status = new StatusBar(this);
        main = new JPanel(new BorderLayout());
        main.setBackground(Color.BLACK);
        main.add(header, BorderLayout.NORTH);
        main.add(scroll, BorderLayout.CENTER);
        main.add(status, BorderLayout.SOUTH);

        screen = new ScreenPanel(main, this::focusEditor);
        crt = new CRTLayerUI(settings);
        layer = new JLayer<>(screen, crt);
        frame.setContentPane(layer);

        // Tell the CRT layer whenever anything inside it asks to be repainted, so idle
        // frames can reuse the last rendering and only re-run the cheap effect pass.
        RepaintManager.setCurrentManager(new RepaintManager() {
            @Override
            public void addDirtyRegion(JComponent c, int x, int y, int w, int h) {
                if (layer != null && c != layer && SwingUtilities.isDescendingFrom(c, layer)) crt.markDirty();
                super.addDirtyRegion(c, x, y, w, h);
            }
        });

        applySettings();
        frame.setMinimumSize(new Dimension(820, 560));
        frame.setSize(1280, 880);
        frame.setLocationRelativeTo(null);
    }

    private void startTimers() {
        new Timer(33, e -> {
            if (crt.wantsFrame()) layer.repaint();
            if (flashMessage != null && System.currentTimeMillis() > flashUntil) {
                flashMessage = null;
                status.repaint();
            }
        }).start();
        new Timer(1000, e -> header.repaint()).start();
        new Timer(60_000, e -> {
            if (settings.autosave && dirty && file != null && !screen.hasOverlay() && writeFile(file)) {
                flash("AUTOSAVED");
            }
        }).start();
        statsTimer = new Timer(150, e -> computeStats());
        statsTimer.setRepeats(false);
        computeStats();
    }

    private void bindEditor(String key, String name, Runnable r) {
        editor.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke(key), name);
        editor.getActionMap().put(name, action(r));
    }

    private static AbstractAction action(Runnable r) {
        return new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                r.run();
            }
        };
    }

    private void installGlobalKeys() {
        JRootPane rp = frame.getRootPane();
        InputMap im = rp.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW);
        ActionMap am = rp.getActionMap();
        for (int i = 1; i <= 11; i++) {
            final int n = i;
            global(im, am, "F" + i, () -> functionKey(n));
        }
        global(im, am, "ctrl N", this::newMenu);
        global(im, am, "ctrl O", this::open);
        global(im, am, "ctrl S", () -> save(null));
        global(im, am, "ctrl shift S", () -> saveAs(null));
        global(im, am, "ctrl E", this::exportTxt);
        global(im, am, "ctrl Q", this::requestQuit);
        global(im, am, "ctrl F", this::find);
        global(im, am, "ctrl G", this::findNext);
        global(im, am, "ctrl EQUALS", () -> changeFontSize(2));
        global(im, am, "ctrl PLUS", () -> changeFontSize(2));
        global(im, am, "ctrl ADD", () -> changeFontSize(2));
        global(im, am, "ctrl MINUS", () -> changeFontSize(-2));
        global(im, am, "ctrl SUBTRACT", () -> changeFontSize(-2));
    }

    private void global(InputMap im, ActionMap am, String key, Runnable r) {
        String name = "retro-global-" + key;
        im.put(KeyStroke.getKeyStroke(key), name);
        am.put(name, action(() -> {
            if (!screen.hasOverlay() && !quitting) r.run();
        }));
    }

    /** F1..F11, also triggered by clicking the function-key bar. */
    public void functionKey(int n) {
        if (screen.hasOverlay() || quitting) return;
        switch (n) {
            case 1 -> showHelp();
            case 2 -> save(null);
            case 3 -> open();
            case 4 -> toggleMode();
            case 5 -> themeMenu();
            case 6 -> effectsMenu();
            case 7 -> {
                settings.sound = !settings.sound;
                settings.save();
                flash("KEY CLICK " + (settings.sound ? "ON" : "OFF"));
            }
            case 8 -> fontMenu();
            case 9 -> {
                setTheme(settings.theme.next());
                flash(settings.theme.label);
            }
            case 10 -> mainMenu();
            case 11 -> toggleFullscreen();
            default -> {
            }
        }
    }

    // ================================================================== accessors used by the UI

    public Theme theme() {
        return settings.theme;
    }

    public Font uiFont() {
        if (uiFont == null) uiFont = new Font(settings.fontName, Font.PLAIN, 16);
        return uiFont;
    }

    public ScreenPanel screen() {
        return screen;
    }

    public Mode mode() {
        return editor.getMode();
    }

    public boolean isDirty() {
        return dirty;
    }

    public String docName() {
        return file == null ? "UNTITLED" : file.getName().toUpperCase(Locale.ROOT);
    }

    private boolean pixelText() {
        return settings.crt && settings.lowRes;
    }

    public void applyTextHints(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, pixelText()
                ? RenderingHints.VALUE_TEXT_ANTIALIAS_OFF : RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    }

    public String currentElementLabel() {
        return editor.currentType().label;
    }

    public String statusText() {
        StringBuilder sb = new StringBuilder();
        if (mode() == Mode.SCREENPLAY) sb.append("SC ").append(sceneAtCaret).append('/').append(scenes).append("   ");
        sb.append("PG ").append(pageAtCaret).append('/').append(pages);
        sb.append("   ").append(String.format("%,d", words)).append(" WORDS");
        sb.append("   ¶ ").append(paraIndex).append('/').append(paraCount);
        return sb.toString();
    }

    public String statusMessage() {
        return flashMessage;
    }

    private void flash(String msg) {
        flashMessage = msg;
        flashUntil = System.currentTimeMillis() + 3000;
        status.repaint();
    }

    private void focusEditor() {
        editor.requestFocusInWindow();
    }

    // ================================================================== settings

    private void applySettings() {
        uiFont = null;
        editor.applyTheme(settings.theme);
        editor.applyFont(settings.fontName, settings.fontSize);
        editor.setBlockCursor(settings.blockCursor);
        editor.setTypewriter(settings.typewriter);
        editor.putClientProperty(RenderingHints.KEY_TEXT_ANTIALIASING, pixelText()
                ? RenderingHints.VALUE_TEXT_ANTIALIAS_OFF : RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        boolean curved = settings.crt && settings.curvature;
        main.setBorder(curved ? BorderFactory.createEmptyBorder(46, 44, 40, 44)
                : BorderFactory.createEmptyBorder(14, 16, 12, 16));
        crt.settingsChanged();
        header.revalidate();
        status.revalidate();
        main.revalidate();
        layer.repaint();
    }

    private void settingChanged() {
        applySettings();
        settings.save();
    }

    private void setTheme(Theme t) {
        setTheme(t, true);
    }

    private void setTheme(Theme t, boolean persist) {
        settings.theme = t;
        editor.applyTheme(t);
        crt.settingsChanged();
        layer.repaint();
        if (persist) settings.save();
    }

    private void setFont(String family, int size, boolean persist) {
        settings.fontName = family;
        settings.fontSize = Math.max(10, Math.min(48, size));
        uiFont = null;
        editor.applyFont(settings.fontName, settings.fontSize);
        header.revalidate();
        status.revalidate();
        main.revalidate();
        layer.repaint();
        if (persist) settings.save();
    }

    private void changeFontSize(int delta) {
        setFont(settings.fontName, settings.fontSize + delta, true);
        flash("FONT SIZE " + settings.fontSize);
    }

    // ================================================================== documents

    private void contentChanged() {
        if (!dirty) {
            dirty = true;
            header.repaint();
        }
        scheduleStats();
    }

    private void scheduleStats() {
        if (statsTimer != null) statsTimer.restart();
        status.repaint();
    }

    private void computeStats() {
        List<Paragraph> ps = editor.getParagraphs();
        int caretPara = editor.paragraphIndexAtCaret();
        words = 0;
        scenes = 0;
        sceneAtCaret = 0;
        int wordsBefore = 0;
        for (int i = 0; i < ps.size(); i++) {
            Paragraph p = ps.get(i);
            int w = ScriptRules.countWords(p.text());
            words += w;
            if (i < caretPara) wordsBefore += w;
            if (p.type() == ElementType.SCENE_HEADING) {
                scenes++;
                if (i <= caretPara) sceneAtCaret = scenes;
            }
        }
        if (mode() == Mode.SCREENPLAY) {
            PlainText.Layout l = PlainText.layout(ps);
            pages = l.pages();
            pageAtCaret = l.pageOf(caretPara);
        } else {
            pages = Math.max(1, (words + 249) / 250);
            pageAtCaret = wordsBefore / 250 + 1;
        }
        paraIndex = caretPara + 1;
        paraCount = ps.size();
        status.repaint();
    }

    private void newDocument(Mode m) {
        editor.setContent(m, List.of(new Paragraph(m.firstType(), "")));
        file = null;
        dirty = false;
        titlePage = "";
        afterDocumentChange();
    }

    private void afterDocumentChange() {
        header.repaint();
        computeStats();
        editor.requestFocusInWindow();
    }

    private boolean loadFile(File f) {
        try {
            byte[] bytes = Files.readAllBytes(f.toPath());
            String text;
            try {
                text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
            } catch (CharacterCodingException notUtf8) {
                text = new String(bytes, StandardCharsets.ISO_8859_1);
            }
            if (!text.isEmpty() && text.charAt(0) == '﻿') text = text.substring(1);
            String name = f.getName().toLowerCase(Locale.ROOT);
            Mode m;
            if (name.endsWith(".fountain") || name.endsWith(".spmd")) m = Mode.SCREENPLAY;
            else if (name.endsWith(".md") || name.endsWith(".markdown")) m = Mode.BOOK;
            else m = Fountain.looksLikeScreenplay(text) ? Mode.SCREENPLAY : Mode.BOOK;
            List<Paragraph> ps;
            if (m == Mode.SCREENPLAY) {
                Fountain.Result r = Fountain.parse(text);
                ps = r.paragraphs();
                titlePage = r.titlePage();
            } else {
                ps = Manuscript.parse(text);
                titlePage = "";
            }
            editor.setContent(m, ps);
            file = f;
            dirty = false;
            rememberFile(f);
            afterDocumentChange();
            flash("LOADED " + f.getName().toUpperCase(Locale.ROOT));
            return true;
        } catch (IOException | RuntimeException ex) {
            alert("READ ERROR", "CANNOT OPEN " + f.getName().toUpperCase(Locale.ROOT), String.valueOf(ex.getMessage()));
            return false;
        }
    }

    private void rememberFile(File f) {
        settings.lastFile = f.getAbsolutePath();
        File parent = f.getAbsoluteFile().getParentFile();
        if (parent != null) settings.lastDir = parent.getAbsolutePath();
        settings.save();
    }

    private String serialize() {
        List<Paragraph> ps = editor.getParagraphs();
        return mode() == Mode.SCREENPLAY ? Fountain.write(titlePage, ps) : Manuscript.write(ps);
    }

    private boolean writeFile(File f) {
        try {
            Files.writeString(f.toPath(), serialize(), StandardCharsets.UTF_8);
            dirty = false;
            header.repaint();
            return true;
        } catch (IOException | RuntimeException ex) {
            alert("WRITE ERROR", "CANNOT SAVE " + f.getName().toUpperCase(Locale.ROOT), String.valueOf(ex.getMessage()));
            return false;
        }
    }

    private File startDir() {
        if (file != null && file.getAbsoluteFile().getParentFile() != null) return file.getAbsoluteFile().getParentFile();
        return new File(settings.lastDir == null || settings.lastDir.isEmpty() ? System.getProperty("user.home") : settings.lastDir);
    }

    private void save(Runnable then) {
        if (file == null) {
            saveAs(then);
            return;
        }
        if (writeFile(file)) {
            flash("SAVED " + docName());
            if (then != null) then.run();
        }
    }

    private void saveAs(Runnable then) {
        String def = file != null ? file.getName() : "UNTITLED." + mode().extension;
        screen.showOverlay(new FileOverlay(this, FileOverlay.Kind.SAVE, startDir(), def, mode().extension, f -> {
            if (writeFile(f)) {
                file = f;
                rememberFile(f);
                header.repaint();
                flash("SAVED " + docName());
                if (then != null) then.run();
            }
        }));
    }

    private void open() {
        confirmUnsaved(() -> screen.showOverlay(new FileOverlay(this, FileOverlay.Kind.OPEN, startDir(), null, null, this::loadFile)));
    }

    private void exportTxt() {
        String base = file != null ? file.getName().replaceFirst("\\.[^.]+$", "") : "UNTITLED";
        screen.showOverlay(new FileOverlay(this, FileOverlay.Kind.SAVE, startDir(), base + ".txt", "txt", f -> {
            try {
                Files.writeString(f.toPath(), PlainText.export(mode(), editor.getParagraphs()), StandardCharsets.UTF_8);
                flash("EXPORTED " + f.getName().toUpperCase(Locale.ROOT));
            } catch (IOException ex) {
                alert("WRITE ERROR", "CANNOT EXPORT " + f.getName().toUpperCase(Locale.ROOT), String.valueOf(ex.getMessage()));
            }
        }));
    }

    private void confirmUnsaved(Runnable then) {
        if (!dirty) {
            then.run();
            return;
        }
        screen.showOverlay(new PromptOverlay(this, "UNSAVED CHANGES",
                new String[]{"SAVE CHANGES TO " + docName() + "?"},
                List.of(new PromptOverlay.Option(KeyEvent.VK_Y, "Y", "YES", () -> save(then)),
                        new PromptOverlay.Option(KeyEvent.VK_N, "N", "NO", then),
                        new PromptOverlay.Option(KeyEvent.VK_ESCAPE, "ESC", "CANCEL", null))));
    }

    private void alert(String title, String... lines) {
        screen.showOverlay(PromptOverlay.alert(this, title, lines));
    }

    private void newMenu() {
        confirmUnsaved(() -> screen.showOverlay(new MenuOverlay(this, "NEW DOCUMENT", List.of(
                MenuOverlay.item("SCREENPLAY", ".FOUNTAIN", () -> newDocument(Mode.SCREENPLAY)),
                MenuOverlay.item("BOOK MANUSCRIPT", ".MD", () -> newDocument(Mode.BOOK))))));
    }

    private void toggleMode() {
        Mode target = mode() == Mode.SCREENPLAY ? Mode.BOOK : Mode.SCREENPLAY;
        if (editor.isBlank()) {
            boolean keepDirty = dirty;
            newDocument(target);
            dirty = keepDirty;
            flash(target.label + " MODE");
            return;
        }
        screen.showOverlay(new PromptOverlay(this, "SWITCH MODE",
                new String[]{"CONVERT THIS DOCUMENT TO " + target.label + "?",
                        "ELEMENT TYPES WILL BE MAPPED; THE COPY WILL BE UNTITLED."},
                List.of(new PromptOverlay.Option(KeyEvent.VK_Y, "Y", "CONVERT", () -> {
                            List<Paragraph> ps = new ArrayList<>();
                            for (Paragraph p : editor.getParagraphs()) ps.add(new Paragraph(p.type().convertTo(target), p.text()));
                            editor.setContent(target, ps);
                            file = null;
                            dirty = true;
                            titlePage = "";
                            afterDocumentChange();
                        }),
                        new PromptOverlay.Option(KeyEvent.VK_N, "N", "CANCEL", null))));
    }

    private void find() {
        screen.showOverlay(new InputOverlay(this, "FIND", "SEARCH FOR:", lastQuery, q -> {
            lastQuery = q;
            findNext();
        }));
    }

    private void findNext() {
        if (lastQuery.isEmpty()) {
            find();
            return;
        }
        if (!editor.find(lastQuery)) flash("NOT FOUND: " + lastQuery.toUpperCase(Locale.ROOT));
    }

    private void requestQuit() {
        if (quitting) return;
        confirmUnsaved(() -> {
            quitting = true;
            settings.save();
            if (settings.crt && frame.isShowing()) {
                crt.powerOff(() -> {
                    frame.dispose();
                    System.exit(0);
                });
            } else {
                frame.dispose();
                System.exit(0);
            }
        });
    }

    private void toggleFullscreen() {
        fullscreen = !fullscreen;
        frame.dispose();
        frame.setUndecorated(fullscreen);
        if (fullscreen) {
            windowedBounds = frame.getBounds();
            GraphicsConfiguration gc = frame.getGraphicsConfiguration();
            frame.setBounds(gc.getBounds());
        } else if (windowedBounds != null) {
            frame.setBounds(windowedBounds);
        }
        frame.setVisible(true);
        editor.requestFocusInWindow();
    }

    // ================================================================== menus

    private void mainMenu() {
        if (screen.hasOverlay()) return;
        screen.showOverlay(new MenuOverlay(this, "RETROWRITER", List.of(
                MenuOverlay.item("NEW...", "CTRL+N", this::newMenu),
                MenuOverlay.item("OPEN...", "F3", this::open),
                MenuOverlay.item("SAVE", "F2", () -> save(null)),
                MenuOverlay.item("SAVE AS...", "CTRL+SHIFT+S", () -> saveAs(null)),
                MenuOverlay.item("EXPORT FORMATTED TEXT...", "CTRL+E", this::exportTxt),
                MenuOverlay.separator(),
                MenuOverlay.item("FIND...", "CTRL+F", this::find),
                MenuOverlay.item("MODE: " + mode().label, "F4", this::toggleMode),
                MenuOverlay.item("PHOSPHOR THEME...", "F5", this::themeMenu),
                MenuOverlay.item("CRT & OPTIONS...", "F6", this::effectsMenu),
                MenuOverlay.item("FONT...", "F8", this::fontMenu),
                MenuOverlay.item("FULL SCREEN", "F11", this::toggleFullscreen),
                MenuOverlay.separator(),
                MenuOverlay.item("HELP", "F1", this::showHelp),
                MenuOverlay.item("QUIT", "CTRL+Q", this::requestQuit))));
    }

    private void themeMenu() {
        Theme original = settings.theme;
        Theme[] all = Theme.values();
        List<MenuOverlay.Item> items = new ArrayList<>();
        for (Theme t : all) items.add(new MenuOverlay.Item(t.label, () -> t == original ? "◄" : "", () -> setTheme(t), false));
        screen.showOverlay(new MenuOverlay(this, "PHOSPHOR", items)
                .select(original.ordinal())
                .onHighlight(i -> setTheme(all[i], false))
                .onCancel(() -> setTheme(original)));
    }

    private void effectsMenu() {
        screen.showOverlay(new MenuOverlay(this, "CRT & OPTIONS", List.of(
                MenuOverlay.toggle("CRT EFFECTS (MASTER)", () -> settings.crt, () -> flip(() -> settings.crt = !settings.crt)),
                MenuOverlay.toggle("SCANLINES", () -> settings.scanlines, () -> flip(() -> settings.scanlines = !settings.scanlines)),
                MenuOverlay.toggle("PHOSPHOR GLOW", () -> settings.glow, () -> flip(() -> settings.glow = !settings.glow)),
                MenuOverlay.toggle("SCREEN CURVATURE", () -> settings.curvature, () -> flip(() -> settings.curvature = !settings.curvature)),
                MenuOverlay.toggle("FLICKER & ROLL BAR", () -> settings.flicker, () -> flip(() -> settings.flicker = !settings.flicker)),
                MenuOverlay.toggle("STATIC NOISE", () -> settings.noise, () -> flip(() -> settings.noise = !settings.noise)),
                MenuOverlay.toggle("PHOSPHOR PERSISTENCE", () -> settings.ghosting, () -> flip(() -> settings.ghosting = !settings.ghosting)),
                MenuOverlay.toggle("LOW-RES CHUNKY PIXELS", () -> settings.lowRes, () -> flip(() -> settings.lowRes = !settings.lowRes)),
                MenuOverlay.separator(),
                MenuOverlay.toggle("BLOCK CURSOR", () -> settings.blockCursor, () -> flip(() -> settings.blockCursor = !settings.blockCursor)),
                MenuOverlay.toggle("TYPEWRITER SCROLLING", () -> settings.typewriter, () -> flip(() -> settings.typewriter = !settings.typewriter)),
                MenuOverlay.toggle("KEY CLICK SOUND", () -> settings.sound, () -> flip(() -> settings.sound = !settings.sound)),
                MenuOverlay.toggle("BOOT SEQUENCE", () -> settings.boot, () -> flip(() -> settings.boot = !settings.boot)),
                MenuOverlay.toggle("AUTOSAVE EVERY MINUTE", () -> settings.autosave, () -> flip(() -> settings.autosave = !settings.autosave)))));
    }

    private void flip(Runnable change) {
        change.run();
        settingChanged();
    }

    private void fontMenu() {
        String originalFont = settings.fontName;
        List<String> fonts = Settings.availableFonts();
        List<MenuOverlay.Item> items = new ArrayList<>();
        for (String f : fonts) {
            items.add(new MenuOverlay.Item(f.toUpperCase(Locale.ROOT), () -> f.equals(originalFont) ? "◄" : "",
                    () -> setFont(f, settings.fontSize, true), false));
        }
        items.add(MenuOverlay.separator());
        items.add(MenuOverlay.live("LARGER", () -> settings.fontSize + " PT", () -> setFont(settings.fontName, settings.fontSize + 2, true)));
        items.add(MenuOverlay.live("SMALLER", () -> settings.fontSize + " PT", () -> setFont(settings.fontName, settings.fontSize - 2, true)));
        screen.showOverlay(new MenuOverlay(this, "FONT", items)
                .select(Math.max(0, fonts.indexOf(originalFont)))
                .onHighlight(i -> {
                    if (i < fonts.size()) setFont(fonts.get(i), settings.fontSize, false);
                })
                .onCancel(() -> setFont(originalFont, settings.fontSize, true)));
    }

    private void showHelp() {
        screen.showOverlay(new TextOverlay(this, "HELP", List.of(
                "FILE",
                "  CTRL+N            NEW SCREENPLAY OR MANUSCRIPT",
                "  F3   / CTRL+O     OPEN  (.FOUNTAIN .MD .TXT)",
                "  F2   / CTRL+S     SAVE",
                "  CTRL+SHIFT+S      SAVE AS",
                "  CTRL+E            EXPORT A PRINT-READY .TXT WITH PAGE NUMBERS",
                "  CTRL+Q            QUIT",
                "",
                "SCREENPLAY ELEMENTS",
                "  ENTER             NEXT ELEMENT  (SCENE > ACTION, CHARACTER > DIALOGUE ...)",
                "  ENTER ON EMPTY    TURN THE ELEMENT INTO ACTION",
                "  SHIFT+ENTER       LINE BREAK, SAME ELEMENT",
                "  TAB / SHIFT+TAB   CYCLE ELEMENT TYPE",
                "  CTRL+1 .. 6       SCENE / ACTION / CHARACTER / PAREN / DIALOGUE / TRANS",
                "  RIGHT / END       ACCEPT THE GREY AUTOCOMPLETE SUGGESTION",
                "  TYPING INT. OR EXT. IN ACTION THEN ENTER MAKES A SCENE HEADING",
                "",
                "MANUSCRIPT ELEMENTS",
                "  CTRL+1 .. 3       CHAPTER / BODY / CENTERED  (TAB CYCLES)",
                "",
                "EDITING",
                "  CTRL+Z / CTRL+Y   UNDO / REDO",
                "  CTRL+F / CTRL+G   FIND / FIND NEXT",
                "  CTRL+PLUS/MINUS   FONT SIZE",
                "",
                "DISPLAY",
                "  F4  MODE          F5  THEME         F6  CRT & OPTIONS",
                "  F7  KEY CLICK     F8  FONT          F9  NEXT THEME",
                "  F10 / ESC  MENU   F11 FULL SCREEN",
                "",
                "FILES",
                "  SCREENPLAYS ARE SAVED AS FOUNTAIN, A PLAIN-TEXT FORMAT READ BY",
                "  MOST SCREENWRITING TOOLS. MANUSCRIPTS ARE SAVED AS MARKDOWN."
        )));
    }

    // ================================================================== misc

    private void loadSample() {
        List<Paragraph> ps = List.of(
                new Paragraph(ElementType.TRANSITION, "FADE IN:"),
                new Paragraph(ElementType.SCENE_HEADING, "INT. BASEMENT APARTMENT - NIGHT"),
                new Paragraph(ElementType.ACTION, "A single monochrome monitor bathes the room in green light. "
                        + "Empty coffee mugs form a skyline across the desk."),
                new Paragraph(ElementType.ACTION, "MAYA (30s), sleeves rolled up, stares at a blinking cursor."),
                new Paragraph(ElementType.CHARACTER, "MAYA"),
                new Paragraph(ElementType.PARENTHETICAL, "(to herself)"),
                new Paragraph(ElementType.DIALOGUE, "Okay. Page one. Just write the first line."),
                new Paragraph(ElementType.ACTION, "The cursor blinks. And blinks."),
                new Paragraph(ElementType.CHARACTER, "MAYA"),
                new Paragraph(ElementType.DIALOGUE, "You're not helping."),
                new Paragraph(ElementType.ACTION, "Press F1 for help, ESC for the menu, F5 to change phosphor."),
                new Paragraph(ElementType.TRANSITION, "CUT TO:"),
                new Paragraph(ElementType.SCENE_HEADING, "EXT. ROOFTOP - DAWN"),
                new Paragraph(ElementType.ACTION, "")
        );
        editor.setContent(Mode.SCREENPLAY, ps);
        file = null;
        dirty = false;
        titlePage = "Title: Untitled\nAuthor: You";
        afterDocumentChange();
        editor.setCaretPosition(editor.getDocument().getLength());
    }

    /** A tiny green-screen monitor icon, drawn in code. */
    private static Image icon(int size) {
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        int m = Math.max(1, size / 16);
        g.setColor(new Color(0x3a3a36));
        g.fillRoundRect(m, m, size - 2 * m, size - 3 * m, size / 4, size / 4);
        g.setColor(Color.BLACK);
        int sx = size / 6;
        int sy = size / 7;
        int sw = size - 2 * sx;
        int sh = size - 3 * m - 2 * sy;
        g.fillRoundRect(sx, sy, sw, sh, size / 6, size / 6);
        g.setColor(new Color(0x33FF66));
        int line = Math.max(1, size / 16);
        for (int i = 0; i < 3; i++) {
            int y = sy + sh / 5 + i * (sh / 4);
            int w = i == 2 ? sw / 3 : sw * (5 - i) / 7;
            g.fillRect(sx + sw / 8, y, w, line);
        }
        g.fillRect(sx + sw / 8 + sw / 3 + line, sy + sh / 5 + 2 * (sh / 4) - line, Math.max(2, size / 10), line * 2);
        g.dispose();
        return img;
    }
}
