package retrowriter.editor;

import javax.swing.text.BadLocationException;
import javax.swing.text.DefaultCaret;
import javax.swing.text.JTextComponent;
import javax.swing.text.StyledDocument;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.Rectangle2D;

/** A blinking terminal cursor: a solid block (with the character inverted) or an underscore. */
final class RetroCaret extends DefaultCaret {
    private final ScriptEditor editor;

    RetroCaret(ScriptEditor editor) {
        this.editor = editor;
        setBlinkRate(530);
    }

    @Override
    protected synchronized void damage(Rectangle r) {
        if (r == null) return;
        x = r.x - 1;
        y = r.y - 1;
        width = editor.charWidth() + 4;
        height = r.height + 3;
        repaint();
    }

    @Override
    public void paint(Graphics g) {
        JTextComponent c = getComponent();
        if (c == null || !isVisible()) return;
        try {
            int dot = getDot();
            Rectangle2D r = c.modelToView2D(dot);
            if (r == null) return;
            StyledDocument doc = editor.getStyledDocument();
            Font font = doc.getFont(doc.getCharacterElement(dot).getAttributes());
            FontMetrics fm = c.getFontMetrics(font);
            int w = fm.charWidth('M');
            int x0 = (int) Math.round(r.getX());
            int y0 = (int) Math.round(r.getY());
            int h = (int) Math.round(r.getHeight());
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                g2.setColor(c.getCaretColor());
                if (editor.isBlockCursor()) {
                    int bh = Math.min(h, fm.getHeight());
                    g2.fillRect(x0, y0, w, bh);
                    String ch = dot < doc.getLength() ? doc.getText(dot, 1) : "";
                    if (!ch.isEmpty() && !Character.isWhitespace(ch.charAt(0))) {
                        Object aa = c.getClientProperty(RenderingHints.KEY_TEXT_ANTIALIASING);
                        if (aa != null) g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, aa);
                        g2.setFont(font);
                        g2.setColor(Color.BLACK);
                        g2.drawString(ch, x0, y0 + fm.getAscent());
                    }
                } else {
                    int uh = Math.max(2, fm.getHeight() / 7);
                    g2.fillRect(x0, y0 + fm.getAscent() + 1, w, uh);
                }
            } finally {
                g2.dispose();
            }
        } catch (BadLocationException ignored) {
            // caret is between updates; nothing to draw
        }
    }
}
