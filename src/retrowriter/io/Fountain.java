package retrowriter.io;

import retrowriter.model.ElementType;
import retrowriter.model.Paragraph;
import retrowriter.model.ScriptRules;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Reads and writes the plain-text Fountain screenplay format (https://fountain.io).
 * Supports the common subset: title page, scene headings, action, character cues,
 * parentheticals, dialogue, transitions and the forcing prefixes . ! @ &gt;
 */
public final class Fountain {
    private static final Set<String> TITLE_KEYS = Set.of("title", "credit", "author", "authors", "source",
            "draft date", "date", "contact", "copyright", "notes", "revision", "series", "episode");

    public record Result(String titlePage, List<Paragraph> paragraphs) {
    }

    private Fountain() {
    }

    public static boolean looksLikeScreenplay(String text) {
        for (String line : lines(text)) {
            if (ScriptRules.isSceneHeading(line)) return true;
        }
        return false;
    }

    private static String[] lines(String text) {
        return text.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
    }

    private static boolean isTitleKey(String line) {
        int c = line.indexOf(':');
        if (c <= 0) return false;
        return TITLE_KEYS.contains(line.substring(0, c).strip().toLowerCase(Locale.ROOT));
    }

    public static Result parse(String text) {
        String[] lines = lines(text);
        int i = 0;
        StringBuilder title = new StringBuilder();
        if (lines.length > 0 && isTitleKey(lines[0])) {
            while (i < lines.length && !lines[i].isBlank()) {
                title.append(lines[i]).append('\n');
                i++;
            }
        }
        List<Paragraph> out = new ArrayList<>();
        boolean prevBlank = true;
        boolean inDialogue = false;
        boolean boneyard = false;
        for (; i < lines.length; i++) {
            String t = lines[i].strip();
            if (boneyard) {
                if (t.contains("*/")) boneyard = false;
                continue;
            }
            if (t.startsWith("/*")) {
                if (!t.contains("*/")) boneyard = true;
                continue;
            }
            t = t.replaceAll("\\[\\[.*?]]", "").strip();
            if (t.isEmpty()) {
                prevBlank = true;
                inDialogue = false;
                continue;
            }
            if (t.startsWith("#") || t.startsWith("=")) {
                prevBlank = true;
                continue;
            }
            boolean nextBlank = i + 1 >= lines.length || lines[i + 1].isBlank();
            ElementType type;
            String body = t;
            if (inDialogue) {
                type = t.startsWith("(") && t.endsWith(")") ? ElementType.PARENTHETICAL : ElementType.DIALOGUE;
            } else if (t.startsWith(".") && !t.startsWith("..")) {
                type = ElementType.SCENE_HEADING;
                body = t.substring(1).strip();
            } else if (t.startsWith("!")) {
                type = ElementType.ACTION;
                body = t.substring(1);
            } else if (t.startsWith("@")) {
                type = ElementType.CHARACTER;
                body = t.substring(1).strip();
                inDialogue = true;
            } else if (t.startsWith(">") && t.endsWith("<")) {
                type = ElementType.ACTION;
                body = t.substring(1, Math.max(1, t.length() - 1)).strip();
            } else if (t.startsWith(">")) {
                type = ElementType.TRANSITION;
                body = t.substring(1).strip();
            } else if (prevBlank && ScriptRules.isSceneHeading(t)) {
                type = ElementType.SCENE_HEADING;
            } else if (prevBlank && nextBlank && ScriptRules.isTransition(t)) {
                type = ElementType.TRANSITION;
            } else if (prevBlank && !nextBlank && ScriptRules.isAllCaps(ScriptRules.characterName(t))) {
                type = ElementType.CHARACTER;
                inDialogue = true;
            } else {
                type = ElementType.ACTION;
            }
            if (type == ElementType.SCENE_HEADING) body = body.replaceAll("\\s*#[^#]*#\\s*$", "");
            out.add(new Paragraph(type, body));
            prevBlank = false;
        }
        return new Result(title.toString(), out);
    }

    public static String write(String titlePage, List<Paragraph> paragraphs) {
        StringBuilder sb = new StringBuilder();
        if (titlePage != null && !titlePage.isBlank()) sb.append(titlePage.strip()).append("\n\n");
        ElementType prev = null;
        for (Paragraph p : paragraphs) {
            String t = p.text().strip();
            if (t.isEmpty()) continue;
            ElementType ty = p.type();
            boolean tight = (ty == ElementType.DIALOGUE || ty == ElementType.PARENTHETICAL)
                    && (prev == ElementType.CHARACTER || prev == ElementType.DIALOGUE || prev == ElementType.PARENTHETICAL);
            if (prev != null && !tight) sb.append('\n');
            switch (ty) {
                case SCENE_HEADING -> sb.append(ScriptRules.isSceneHeading(t) ? t : "." + t);
                case ACTION -> sb.append(needsForcedAction(t) ? "!" + t : t);
                case CHARACTER -> sb.append(ScriptRules.isAllCaps(ScriptRules.characterName(t)) ? t : "@" + t);
                case PARENTHETICAL -> {
                    String s = t.startsWith("(") ? t : "(" + t;
                    sb.append(s.endsWith(")") ? s : s + ")");
                }
                case TRANSITION -> sb.append(t.endsWith("TO:") && ScriptRules.isAllCaps(t) ? t : "> " + t);
                default -> sb.append(t);
            }
            sb.append('\n');
            prev = ty;
        }
        return sb.toString();
    }

    private static boolean needsForcedAction(String t) {
        if (ScriptRules.isSceneHeading(t) || ScriptRules.isAllCaps(ScriptRules.characterName(t))) return true;
        char c = t.charAt(0);
        return c == '.' || c == '!' || c == '@' || c == '>' || c == '#' || c == '=' || c == '~';
    }
}
