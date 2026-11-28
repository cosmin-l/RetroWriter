package retrowriter.io;

import retrowriter.model.ElementType;
import retrowriter.model.Paragraph;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Book manuscripts are stored as simple Markdown: "# " chapter headings, body
 * paragraphs separated by blank lines, and centred lines written as &gt;text&lt;.
 */
public final class Manuscript {
    private static final Pattern BREAK = Pattern.compile("^([*\\-]\\s*){3,}$");

    private Manuscript() {
    }

    public static List<Paragraph> parse(String text) {
        String norm = text.replace("\r\n", "\n").replace('\r', '\n');
        boolean blankSeparated = norm.contains("\n\n");
        List<Paragraph> out = new ArrayList<>();
        StringBuilder cur = null;
        for (String line : norm.split("\n", -1)) {
            String t = line.strip();
            if (t.isEmpty()) {
                cur = flush(out, cur);
                continue;
            }
            if (t.startsWith("#")) {
                cur = flush(out, cur);
                out.add(new Paragraph(ElementType.CHAPTER, t.replaceFirst("^#+\\s*", "")));
                continue;
            }
            if (t.length() >= 2 && t.startsWith(">") && t.endsWith("<")) {
                cur = flush(out, cur);
                out.add(new Paragraph(ElementType.CENTERED, t.substring(1, t.length() - 1).strip()));
                continue;
            }
            if (BREAK.matcher(t).matches()) {
                cur = flush(out, cur);
                out.add(new Paragraph(ElementType.CENTERED, "* * *"));
                continue;
            }
            if (!blankSeparated) {
                out.add(new Paragraph(ElementType.BODY, t));
                continue;
            }
            if (cur == null) cur = new StringBuilder(t);
            else cur.append(' ').append(t);
        }
        flush(out, cur);
        return out;
    }

    private static StringBuilder flush(List<Paragraph> out, StringBuilder cur) {
        if (cur != null && !cur.isEmpty()) out.add(new Paragraph(ElementType.BODY, cur.toString()));
        return null;
    }

    public static String write(List<Paragraph> paragraphs) {
        StringBuilder sb = new StringBuilder();
        for (Paragraph p : paragraphs) {
            String t = p.text().strip();
            if (t.isEmpty()) continue;
            if (!sb.isEmpty()) sb.append("\n");
            switch (p.type()) {
                case CHAPTER -> sb.append("# ").append(t);
                case CENTERED -> sb.append(BREAK.matcher(t.replace(" ", "")).matches() ? "* * *" : ">" + t + "<");
                default -> sb.append(t);
            }
            sb.append('\n');
        }
        return sb.toString();
    }
}
