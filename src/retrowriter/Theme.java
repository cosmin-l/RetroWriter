package retrowriter;

import java.awt.Color;

/** Phosphor colour schemes. Every theme sits on a pure black screen. */
public enum Theme {
    GREEN("P1 GREEN", 0x33FF66),
    AMBER("P3 AMBER", 0xFFB000),
    WHITE("P4 WHITE", 0xDCE6EE),
    CYAN("CYAN TERMINAL", 0x33E6FF),
    BLUE("ICE BLUE", 0x7AA8FF),
    VIOLET("VIOLET VECTOR", 0xC08CFF),
    RED("PLASMA RED", 0xFF5A36),
    MATRIX("DEEP GREEN", 0x00C83C);

    public final String label;
    /** Normal text. */
    public final Color fg;
    /** Highlighted text (scene headings, character names). */
    public final Color bright;
    /** Secondary text (parentheticals, transitions). */
    public final Color dim;
    /** Very faint decoration (guides, hints). */
    public final Color faint;
    /** Selection background. */
    public final Color selection;

    Theme(String label, int rgb) {
        this.label = label;
        this.fg = new Color(rgb);
        this.bright = mix(fg, Color.WHITE, 0.45);
        this.dim = scale(fg, 0.62);
        this.faint = scale(fg, 0.30);
        this.selection = scale(fg, 0.38);
    }

    public Theme next() {
        Theme[] v = values();
        return v[(ordinal() + 1) % v.length];
    }

    public static Color scale(Color c, double f) {
        return new Color(clamp(c.getRed() * f), clamp(c.getGreen() * f), clamp(c.getBlue() * f));
    }

    public static Color mix(Color a, Color b, double t) {
        return new Color(clamp(a.getRed() + (b.getRed() - a.getRed()) * t),
                clamp(a.getGreen() + (b.getGreen() - a.getGreen()) * t),
                clamp(a.getBlue() + (b.getBlue() - a.getBlue()) * t));
    }

    public static Color alpha(Color c, int a) {
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.max(0, Math.min(255, a)));
    }

    private static int clamp(double v) {
        return (int) Math.max(0, Math.min(255, Math.round(v)));
    }
}
