package retrowriter.model;

import java.util.regex.Pattern;

/** Small text heuristics shared by the editor and the file formats. */
public final class ScriptRules {
    private static final Pattern SCENE =
            Pattern.compile("^(INT|EXT|EST|INT\\.?/EXT|I/E)[.\\s].*", Pattern.CASE_INSENSITIVE);

    private ScriptRules() {
    }

    public static boolean isSceneHeading(String s) {
        return SCENE.matcher(s.strip()).matches();
    }

    public static boolean isTransition(String s) {
        String t = s.strip();
        if (t.length() < 4 || !isAllCaps(t)) return false;
        return t.endsWith("TO:") || t.equals("FADE IN:") || t.equals("FADE OUT.")
                || t.equals("FADE TO BLACK.") || t.equals("CUT TO BLACK.");
    }

    /** True if the string has at least one letter and no lowercase letters. */
    public static boolean isAllCaps(String s) {
        boolean letter = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isLetter(c)) {
                letter = true;
                if (Character.isLowerCase(c)) return false;
            }
        }
        return letter;
    }

    /** "JOHN (V.O.)" -> "JOHN". */
    public static String characterName(String s) {
        int i = s.indexOf('(');
        String n = i >= 0 ? s.substring(0, i) : s;
        return n.replace("^", "").strip();
    }

    public static int countWords(String s) {
        int n = 0;
        boolean in = false;
        for (int i = 0; i < s.length(); i++) {
            boolean ws = Character.isWhitespace(s.charAt(i));
            if (!ws && !in) n++;
            in = !ws;
        }
        return n;
    }
}
