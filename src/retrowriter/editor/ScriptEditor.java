package retrowriter.editor;

import retrowriter.Theme;
import retrowriter.model.ElementType;
import retrowriter.model.Mode;
import retrowriter.model.Paragraph;
import retrowriter.model.ScriptRules;

import javax.swing.AbstractAction;
import javax.swing.Action;
import javax.swing.ActionMap;
import javax.swing.BorderFactory;
import javax.swing.InputMap;
import javax.swing.JTextPane;
import javax.swing.JViewport;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.AbstractDocument;
import javax.swing.text.AttributeSet;
import javax.swing.text.BadLocationException;
import javax.swing.text.DocumentFilter;
import javax.swing.text.Element;
import javax.swing.text.MutableAttributeSet;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * The writing surface. Every paragraph carries an {@link ElementType}; formatting
 * (indents, case, colour, spacing) is derived from it, so a screenplay is laid out
 * like a real script page while you type.
 */
public class ScriptEditor extends JTextPane {
    /** Paragraph attribute holding the element type. */
    public static final Object ELEMENT_KEY = new Object() {
        @Override
        public String toString() {
            return "retro.element";
        }
    };

    private static final float LINE_SPACING = 0.12f;
    private static final String[] SCENE_PREFIXES = {"INT. ", "EXT. ", "INT./EXT. "};
    private static final String[] TIMES = {"DAY", "NIGHT", "MORNING", "EVENING", "DAWN", "DUSK",
            "CONTINUOUS", "LATER", "MOMENTS LATER"};

    private Mode mode = Mode.SCREENPLAY;
    private Theme theme = Theme.GREEN;
    private String fontFamily = Font.MONOSPACED;
    private int fontSize = 20;
    private int cw = 12;
    private int lineH = 22;
    private boolean blockCursor = true;
    private boolean typewriter;
    private boolean bypassFilter;
    private boolean internalChange;
    private boolean viewportHooked;
    private String hint;

    private final GroupingUndoManager undo = new GroupingUndoManager();
    private Runnable onUserChange = () -> { };
    private Runnable onCaretMoved = () -> { };

    public ScriptEditor() {
        setOpaque(true);
        setBackground(Color.BLACK);
        setBorder(BorderFactory.createEmptyBorder());
        setFocusTraversalKeysEnabled(false);
        setDragEnabled(false);
        setCaret(new RetroCaret(this));

        AbstractDocument doc = (AbstractDocument) getDocument();
        doc.setDocumentFilter(new CaseFilter());
        doc.addUndoableEditListener(undo);
        doc.addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                if (!internalChange) onUserChange.run();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                if (!internalChange) onUserChange.run();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                // attribute-only changes are reported explicitly by setTypeAt
            }
        });
        addCaretListener(e -> SwingUtilities.invokeLater(() -> {
            updateHint();
            if (typewriter) centerCaret();
            onCaretMoved.run();
        }));
        installKeys();
    }

    // ------------------------------------------------------------------ configuration

    public void setOnUserChange(Runnable r) {
        onUserChange = Objects.requireNonNull(r);
    }

    public void setOnCaretMoved(Runnable r) {
        onCaretMoved = Objects.requireNonNull(r);
    }

    public Mode getMode() {
        return mode;
    }

    public boolean isBlockCursor() {
        return blockCursor;
    }

    public void setBlockCursor(boolean b) {
        blockCursor = b;
        repaint();
    }

    public void setTypewriter(boolean b) {
        typewriter = b;
        updateMargins();
        if (b) SwingUtilities.invokeLater(this::centerCaret);
    }

    int charWidth() {
        return cw;
    }

    public void applyTheme(Theme t) {
        theme = t;
        setForeground(t.fg);
        setCaretColor(t.fg);
        setSelectionColor(t.selection);
        setSelectedTextColor(t.bright);
        reformatAll();
    }

    public void applyFont(String family, int size) {
        fontFamily = family;
        fontSize = size;
        Font f = new Font(family, Font.PLAIN, size);
        setFont(f);
        FontMetrics fm = getFontMetrics(f);
        cw = Math.max(1, fm.charWidth('M'));
        lineH = fm.getHeight();
        reformatAll();
    }

    @Override
    public void addNotify() {
        super.addNotify();
        JViewport vp = viewport();
        if (vp != null && !viewportHooked) {
            viewportHooked = true;
            vp.addComponentListener(new ComponentAdapter() {
                @Override
                public void componentResized(ComponentEvent e) {
                    updateMargins();
                }
            });
        }
    }

    private JViewport viewport() {
        return (JViewport) SwingUtilities.getAncestorOfClass(JViewport.class, this);
    }

    /** Centres the text column inside the viewport, like a page on a desk. */
    public void updateMargins() {
        JViewport vp = viewport();
        if (vp == null || vp.getWidth() <= 0) return;
        int vw = vp.getWidth();
        int vh = vp.getHeight();
        int column = mode.columns * cw + 6;
        int side = Math.max(cw * 2, (vw - column) / 2);
        int top = typewriter ? Math.max(lineH, vh / 2 - lineH) : lineH;
        int bottom = typewriter ? Math.max(lineH, vh / 2) : lineH * 3;
        Insets in = getInsets();
        if (in.left != side || in.right != side || in.top != top || in.bottom != bottom) {
            setBorder(BorderFactory.createEmptyBorder(top, side, bottom, side));
            revalidate();
        }
    }

    /** Typewriter scrolling: keep the line being written in the middle of the screen. */
    public void centerCaret() {
        JViewport vp = viewport();
        if (vp == null) return;
        try {
            Rectangle2D r = modelToView2D(getCaretPosition());
            if (r == null) return;
            int y = (int) (r.getCenterY() - vp.getHeight() / 2.0);
            y = Math.max(0, Math.min(y, getHeight() - vp.getHeight()));
            Point p = vp.getViewPosition();
            if (p.y != y) vp.setViewPosition(new Point(p.x, y));
        } catch (BadLocationException ignored) {
            // ignore
        }
    }

    // ------------------------------------------------------------------ formatting

    private MutableAttributeSet attrsFor(ElementType t) {
        SimpleAttributeSet a = new SimpleAttributeSet();
        a.addAttribute(ELEMENT_KEY, t);
        StyleConstants.setFontFamily(a, fontFamily);
        StyleConstants.setFontSize(a, fontSize);
        StyleConstants.setBold(a, t.bold);
        StyleConstants.setItalic(a, false);
        StyleConstants.setForeground(a, switch (t.tone) {
            case BRIGHT -> theme.bright;
            case DIM -> theme.dim;
            case NORMAL -> theme.fg;
        });
        StyleConstants.setLeftIndent(a, t.indent * cw);
        StyleConstants.setRightIndent(a, Math.max(0, mode.columns - t.indent - t.width) * cw);
        StyleConstants.setFirstLineIndent(a, t.firstIndent * cw);
        StyleConstants.setAlignment(a, t.align);
        StyleConstants.setSpaceAbove(a, t.spaceAbove * lineH * (1 + LINE_SPACING));
        StyleConstants.setSpaceBelow(a, 0);
        StyleConstants.setLineSpacing(a, LINE_SPACING);
        return a;
    }

    /** Re-derives the formatting of every paragraph from its element type. */
    public void reformatAll() {
        internalChange = true;
        undo.setEnabled(false);
        try {
            StyledDocument d = getStyledDocument();
            Element root = d.getDefaultRootElement();
            for (int i = 0; i < root.getElementCount(); i++) {
                Element p = root.getElement(i);
                d.setParagraphAttributes(p.getStartOffset(), 0, attrsFor(typeOf(p)), false);
            }
        } finally {
            undo.setEnabled(true);
            internalChange = false;
        }
        updateMargins();
        repaint();
    }

    public ElementType typeOf(Element p) {
        Object o = p.getAttributes().getAttribute(ELEMENT_KEY);
        if (o instanceof ElementType t && t.mode == mode) return t;
        return mode.defaultType();
    }

    private String textOf(Element p) {
        try {
            int s = p.getStartOffset();
            int e = Math.min(p.getEndOffset() - 1, getDocument().getLength());
            return getDocument().getText(s, Math.max(0, e - s));
        } catch (BadLocationException ex) {
            return "";
        }
    }

    private Element paragraphAt(int offset) {
        return getStyledDocument().getParagraphElement(offset);
    }

    public ElementType currentType() {
        return typeOf(paragraphAt(getCaretPosition()));
    }

    public int paragraphIndexAtCaret() {
        return getStyledDocument().getDefaultRootElement().getElementIndex(getCaretPosition());
    }

    /** Changes the element type of the paragraph containing {@code offset}. */
    public void setTypeAt(int offset, ElementType t) {
        StyledDocument d = getStyledDocument();
        Element p = paragraphAt(offset);
        if (t.upper) {
            String txt = textOf(p);
            String up = txt.toUpperCase(Locale.ROOT);
            if (!txt.equals(up)) {
                int caret = getCaretPosition();
                try {
                    bypassFilter = true;
                    ((AbstractDocument) d).replace(p.getStartOffset(), txt.length(), up, null);
                } catch (BadLocationException ignored) {
                    // ignore
                } finally {
                    bypassFilter = false;
                }
                setCaretPosition(Math.min(caret, d.getLength()));
                p = paragraphAt(offset);
            }
        }
        d.setParagraphAttributes(p.getStartOffset(), 0, attrsFor(t), false);
        if (t == ElementType.PARENTHETICAL && textOf(p).isEmpty()) {
            try {
                int s = p.getStartOffset();
                d.insertString(s, "()", null);
                setCaretPosition(s + 1);
            } catch (BadLocationException ignored) {
                // ignore
            }
        }
        onUserChange.run();
        updateHint();
        repaint();
    }

    public void setCurrentType(ElementType t) {
        undo.breakGroup();
        setTypeAt(getCaretPosition(), t);
        undo.breakGroup();
    }

    private void cycleType(int dir) {
        ElementType[] order = mode.cycle();
        ElementType cur = currentType();
        int idx = 0;
        for (int i = 0; i < order.length; i++) if (order[i] == cur) idx = i;
        setCurrentType(order[(idx + dir + order.length) % order.length]);
    }

    // ------------------------------------------------------------------ content

    public List<Paragraph> getParagraphs() {
        List<Paragraph> out = new ArrayList<>();
        Element root = getStyledDocument().getDefaultRootElement();
        for (int i = 0; i < root.getElementCount(); i++) {
            Element p = root.getElement(i);
            out.add(new Paragraph(typeOf(p), textOf(p)));
        }
        return out;
    }

    public boolean isBlank() {
        return getDocument().getLength() == 0 || getText().isBlank();
    }

    /** Replaces the whole document. Clears undo history. */
    public void setContent(Mode m, List<Paragraph> paragraphs) {
        mode = m;
        List<Paragraph> ps = paragraphs.isEmpty() ? List.of(new Paragraph(m.firstType(), "")) : paragraphs;
        internalChange = true;
        undo.setEnabled(false);
        bypassFilter = true;
        try {
            AbstractDocument d = (AbstractDocument) getDocument();
            d.remove(0, d.getLength());
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < ps.size(); i++) {
                if (i > 0) sb.append('\n');
                Paragraph p = ps.get(i);
                String t = p.text().replace('\r', ' ').replace('\n', ' ');
                sb.append(p.type().upper ? t.toUpperCase(Locale.ROOT) : t);
            }
            d.insertString(0, sb.toString(), null);
            StyledDocument sd = getStyledDocument();
            Element root = sd.getDefaultRootElement();
            for (int i = 0; i < root.getElementCount() && i < ps.size(); i++) {
                ElementType t = ps.get(i).type();
                if (t.mode != m) t = t.convertTo(m);
                Element p = root.getElement(i);
                sd.setParagraphAttributes(p.getStartOffset(), 0, attrsFor(t), false);
            }
        } catch (BadLocationException e) {
            throw new IllegalStateException(e);
        } finally {
            bypassFilter = false;
            undo.setEnabled(true);
            internalChange = false;
        }
        undo.discardAllEdits();
        setCaretPosition(0);
        updateMargins();
        updateHint();
        repaint();
    }

    public void undo() {
        if (undo.undoStep()) reformatAll();
    }

    public void redo() {
        if (undo.redoStep()) reformatAll();
    }

    /** Case-insensitive search forward from the selection, wrapping around. */
    public boolean find(String query) {
        if (query == null || query.isEmpty()) return false;
        try {
            String all = getDocument().getText(0, getDocument().getLength()).toLowerCase(Locale.ROOT);
            String needle = query.toLowerCase(Locale.ROOT);
            int idx = all.indexOf(needle, getSelectionEnd());
            if (idx < 0) idx = all.indexOf(needle);
            if (idx < 0) return false;
            setCaretPosition(idx);
            moveCaretPosition(idx + needle.length());
            return true;
        } catch (BadLocationException e) {
            return false;
        }
    }

    // ------------------------------------------------------------------ keys

    private void installKeys() {
        InputMap im = getInputMap(WHEN_FOCUSED);
        ActionMap am = getActionMap();
        bind(im, am, "ENTER", "retro-enter", this::enter);
        bind(im, am, "shift ENTER", "retro-soft-enter", this::softEnter);
        bind(im, am, "TAB", "retro-next-type", () -> cycleType(1));
        bind(im, am, "shift TAB", "retro-prev-type", () -> cycleType(-1));
        for (int i = 1; i <= 6; i++) {
            final int n = i - 1;
            bind(im, am, "ctrl " + i, "retro-type-" + i, () -> {
                ElementType[] s = mode.shortcuts();
                if (n < s.length) setCurrentType(s[n]);
            });
        }
        bind(im, am, "ctrl Z", "retro-undo", this::undo);
        bind(im, am, "ctrl Y", "retro-redo", this::redo);
        bind(im, am, "ctrl shift Z", "retro-redo2", this::redo);
        wrapWithHint(im, am, "RIGHT");
        wrapWithHint(im, am, "END");
    }

    private static void bind(InputMap im, ActionMap am, String key, String name, Runnable r) {
        im.put(KeyStroke.getKeyStroke(key), name);
        am.put(name, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                r.run();
            }
        });
    }

    /** RIGHT / END accept an autocomplete hint, otherwise behave normally. */
    private void wrapWithHint(InputMap im, ActionMap am, String key) {
        KeyStroke ks = KeyStroke.getKeyStroke(key);
        Object old = im.get(ks);
        Action fallback = old == null ? null : am.get(old);
        String name = "retro-hint-" + key;
        im.put(ks, name);
        am.put(name, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                if (hint != null) acceptHint();
                else if (fallback != null) fallback.actionPerformed(e);
            }
        });
    }

    private void softEnter() {
        undo.breakGroup();
        replaceSelection("\n");
        undo.breakGroup();
    }

    /** Smart ENTER: finishes the element and starts the one that usually follows. */
    private void enter() {
        if (!isEditable()) return;
        undo.breakGroup();
        if (getSelectionStart() != getSelectionEnd()) replaceSelection("");
        if (hint != null) acceptHint();

        Element p = paragraphAt(getCaretPosition());
        ElementType cur = typeOf(p);
        String txt = textOf(p);
        int end = p.getEndOffset() - 1;

        if (mode == Mode.SCREENPLAY) {
            if (cur == ElementType.PARENTHETICAL) {
                if (txt.equals("()")) {
                    replaceRange(p.getStartOffset(), 2, "");
                    setTypeAt(getCaretPosition(), ElementType.DIALOGUE);
                    undo.breakGroup();
                    return;
                }
                if (txt.endsWith(")") && getCaretPosition() == end - 1) setCaretPosition(end);
            }
            if (txt.isBlank() && cur != ElementType.ACTION) {
                setTypeAt(getCaretPosition(), ElementType.ACTION);
                undo.breakGroup();
                return;
            }
            if (cur == ElementType.ACTION && getCaretPosition() == end) {
                if (ScriptRules.isSceneHeading(txt)) {
                    setTypeAt(end, ElementType.SCENE_HEADING);
                    cur = ElementType.SCENE_HEADING;
                } else if (ScriptRules.isTransition(txt)) {
                    setTypeAt(end, ElementType.TRANSITION);
                    cur = ElementType.TRANSITION;
                }
            }
        }

        p = paragraphAt(getCaretPosition());
        boolean atEnd = getCaretPosition() == p.getEndOffset() - 1;
        replaceSelection("\n");
        setTypeAt(getCaretPosition(), atEnd ? cur.next() : cur);
        undo.breakGroup();
    }

    private void replaceRange(int start, int len, String s) {
        try {
            ((AbstractDocument) getDocument()).replace(start, len, s, null);
        } catch (BadLocationException ignored) {
            // ignore
        }
    }

    // ------------------------------------------------------------------ autocomplete

    private void acceptHint() {
        String h = hint;
        hint = null;
        if (h != null) replaceSelection(h);
    }

    private void updateHint() {
        String old = hint;
        hint = computeHint();
        if (!Objects.equals(old, hint)) repaint();
    }

    private String computeHint() {
        if (mode != Mode.SCREENPLAY || getSelectionStart() != getSelectionEnd()) return null;
        Element p = paragraphAt(getCaretPosition());
        ElementType t = typeOf(p);
        if (t != ElementType.CHARACTER && t != ElementType.SCENE_HEADING) return null;
        if (getCaretPosition() != p.getEndOffset() - 1) return null;
        String txt = textOf(p);
        if (txt.isEmpty()) return null;
        for (String cand : candidates(t, p, txt)) {
            if (cand.length() > txt.length() && cand.startsWith(txt)) return cand.substring(txt.length());
        }
        return null;
    }

    private List<String> candidates(ElementType t, Element current, String typed) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        Element root = getStyledDocument().getDefaultRootElement();
        for (int i = 0; i < root.getElementCount(); i++) {
            Element p = root.getElement(i);
            if (p == current || typeOf(p) != t) continue;
            String s = textOf(p).strip();
            if (t == ElementType.CHARACTER) s = ScriptRules.characterName(s);
            if (!s.isEmpty()) counts.merge(s, 1, Integer::sum);
        }
        List<String> out = new ArrayList<>(counts.keySet());
        out.sort((a, b) -> counts.get(b) - counts.get(a));
        if (t == ElementType.SCENE_HEADING) {
            int dash = typed.lastIndexOf(" - ");
            if (dash >= 0) {
                String base = typed.substring(0, dash + 3);
                for (String time : TIMES) out.add(base + time);
            } else if (typed.endsWith(" -")) {
                for (String time : TIMES) out.add(typed + " " + time);
            }
            for (String s : SCENE_PREFIXES) out.add(s);
        }
        return out;
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        if (hint == null || !isFocusOwner()) return;
        try {
            int dot = getCaretPosition();
            Rectangle2D r = modelToView2D(dot);
            if (r == null) return;
            StyledDocument d = getStyledDocument();
            AttributeSet a = d.getCharacterElement(Math.max(0, dot - 1)).getAttributes();
            Font f = d.getFont(a);
            Graphics2D g2 = (Graphics2D) g.create();
            Object aa = getClientProperty(RenderingHints.KEY_TEXT_ANTIALIASING);
            if (aa != null) g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, aa);
            g2.setFont(f);
            g2.setColor(theme.faint);
            g2.drawString(hint, (float) r.getX(), (float) r.getY() + g2.getFontMetrics().getAscent());
            g2.dispose();
        } catch (BadLocationException ignored) {
            // ignore
        }
    }

    // ------------------------------------------------------------------ filter

    /** Forces upper case in scene headings, character cues and transitions. */
    private final class CaseFilter extends DocumentFilter {
        @Override
        public void insertString(FilterBypass fb, int offset, String s, AttributeSet attr) throws BadLocationException {
            fb.insertString(offset, transform(offset, s), attr);
        }

        @Override
        public void replace(FilterBypass fb, int offset, int length, String s, AttributeSet attrs) throws BadLocationException {
            fb.replace(offset, length, transform(offset, s), attrs);
        }

        private String transform(int offset, String s) {
            if (bypassFilter || s == null || s.isEmpty()) return s;
            if (!typeOf(paragraphAt(offset)).upper) return s;
            int nl = s.indexOf('\n');
            if (nl < 0) return s.toUpperCase(Locale.ROOT);
            return s.substring(0, nl).toUpperCase(Locale.ROOT) + s.substring(nl);
        }
    }
}
