package retrowriter;

import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;

/** User preferences, persisted with java.util.prefs. */
public final class Settings {
    /** The node can be overridden with -Dretrowriter.prefs=name (handy for testing). */
    private static final Preferences P =
            Preferences.userRoot().node(System.getProperty("retrowriter.prefs", "retrowriter"));

    /** Monospaced fonts we look for, in order of preference. */
    private static final String[] FONT_CANDIDATES = {
            "Lucida Console", "Consolas", "Courier New", "Cascadia Mono", "IBM Plex Mono",
            "JetBrains Mono", "DejaVu Sans Mono", "Liberation Mono", "Fira Code", "Source Code Pro",
            "Menlo", "Monaco", "Courier Prime", "Courier"
    };

    public Theme theme = Theme.GREEN;

    // CRT effects
    public boolean crt = false;
    public boolean scanlines = true;
    public boolean glow = true;
    public boolean curvature = true;
    public boolean flicker = true;
    public boolean noise = true;
    public boolean ghosting = true;
    public boolean lowRes = false;

    // Behaviour
    public boolean blockCursor = true;
    public boolean typewriter = false;
    public boolean sound = true;
    public boolean boot = true;
    public boolean autosave = false;

    public String fontName = defaultFont();
    public int fontSize = 20;

    public String lastDir = System.getProperty("user.home");
    public String lastFile = "";
    public boolean firstRun = true;

    public void load() {
        try {
            theme = Theme.valueOf(P.get("theme", theme.name()));
        } catch (IllegalArgumentException ignored) {
            theme = Theme.GREEN;
        }
        crt = P.getBoolean("crt", crt);
        scanlines = P.getBoolean("scanlines", scanlines);
        glow = P.getBoolean("glow", glow);
        curvature = P.getBoolean("curvature", curvature);
        flicker = P.getBoolean("flicker", flicker);
        noise = P.getBoolean("noise", noise);
        ghosting = P.getBoolean("ghosting", ghosting);
        lowRes = P.getBoolean("lowRes", lowRes);
        blockCursor = P.getBoolean("blockCursor", blockCursor);
        typewriter = P.getBoolean("typewriter", typewriter);
        sound = P.getBoolean("sound", sound);
        boot = P.getBoolean("boot", boot);
        autosave = P.getBoolean("autosave", autosave);
        fontName = P.get("fontName", fontName);
        if (!availableFonts().contains(fontName)) fontName = defaultFont();
        fontSize = Math.max(10, Math.min(48, P.getInt("fontSize", fontSize)));
        lastDir = P.get("lastDir", lastDir);
        lastFile = P.get("lastFile", lastFile);
        firstRun = P.getBoolean("firstRun", firstRun);
    }

    public void save() {
        P.put("theme", theme.name());
        P.putBoolean("crt", crt);
        P.putBoolean("scanlines", scanlines);
        P.putBoolean("glow", glow);
        P.putBoolean("curvature", curvature);
        P.putBoolean("flicker", flicker);
        P.putBoolean("noise", noise);
        P.putBoolean("ghosting", ghosting);
        P.putBoolean("lowRes", lowRes);
        P.putBoolean("blockCursor", blockCursor);
        P.putBoolean("typewriter", typewriter);
        P.putBoolean("sound", sound);
        P.putBoolean("boot", boot);
        P.putBoolean("autosave", autosave);
        P.put("fontName", fontName);
        P.putInt("fontSize", fontSize);
        P.put("lastDir", lastDir == null ? "" : lastDir);
        P.put("lastFile", lastFile == null ? "" : lastFile);
        P.putBoolean("firstRun", firstRun);
        try {
            P.flush();
        } catch (BackingStoreException ignored) {
            // preferences are a convenience; never fail because of them
        }
    }

    private static List<String> fonts;

    /** Installed monospaced fonts from our candidate list, plus Java's logical "Monospaced". */
    public static synchronized List<String> availableFonts() {
        if (fonts == null) {
            Set<String> installed = new HashSet<>(Arrays.asList(
                    GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames()));
            fonts = new ArrayList<>();
            for (String f : FONT_CANDIDATES) if (installed.contains(f)) fonts.add(f);
            fonts.add(Font.MONOSPACED);
        }
        return fonts;
    }

    private static String defaultFont() {
        return availableFonts().get(0);
    }
}
