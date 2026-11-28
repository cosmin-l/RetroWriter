package retrowriter.io;

import retrowriter.model.ElementType;
import retrowriter.model.Mode;
import retrowriter.model.Paragraph;

import javax.swing.text.StyleConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Lays a document out on a fixed character grid; used for page counts and .txt export. */
public final class PlainText {
    public static final int LINES_PER_PAGE = 55;

    /** Laid-out lines plus the line index where each paragraph starts. */
    public record Layout(List<String> lines, int[] paragraphStart) {
        public int pages() {
            return Math.max(1, (lines.size() + LINES_PER_PAGE - 1) / LINES_PER_PAGE);
        }

        public int pageOf(int paragraph) {
            if (paragraph < 0 || paragraph >= paragraphStart.length) return 1;
            return paragraphStart[paragraph] / LINES_PER_PAGE + 1;
        }
    }

    private PlainText() {
    }

    public static Layout layout(List<Paragraph> paragraphs) {
        List<String> lines = new ArrayList<>();
        int[] starts = new int[paragraphs.size()];
        for (int i = 0; i < paragraphs.size(); i++) {
            Paragraph p = paragraphs.get(i);
            ElementType t = p.type();
            if (i > 0) for (int k = 0; k < t.spaceAbove; k++) lines.add("");
            starts[i] = lines.size();
            String txt = t.upper ? p.text().toUpperCase(Locale.ROOT) : p.text();
            if (txt.isBlank()) {
                lines.add("");
                continue;
            }
            List<String> wrapped = wrap(txt.strip(), t.width, t.firstIndent);
            for (int j = 0; j < wrapped.size(); j++) {
                String w = wrapped.get(j);
                int pad = t.indent + (j == 0 ? t.firstIndent : 0);
                if (t.align == StyleConstants.ALIGN_RIGHT) pad = t.indent + Math.max(0, t.width - w.length());
                else if (t.align == StyleConstants.ALIGN_CENTER) pad = t.indent + Math.max(0, (t.width - w.length()) / 2);
                lines.add(" ".repeat(pad) + w);
            }
        }
        return new Layout(lines, starts);
    }

    static List<String> wrap(String s, int width, int firstIndent) {
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        int room = Math.max(1, width - firstIndent);
        for (String word : s.split("\\s+")) {
            while (word.length() > room) {
                if (!line.isEmpty()) {
                    out.add(line.toString());
                    line.setLength(0);
                    room = width;
                }
                out.add(word.substring(0, room));
                word = word.substring(room);
                room = width;
            }
            if (line.isEmpty()) {
                line.append(word);
            } else if (line.length() + 1 + word.length() <= room) {
                line.append(' ').append(word);
            } else {
                out.add(line.toString());
                line.setLength(0);
                line.append(word);
                room = width;
            }
        }
        if (!line.isEmpty()) out.add(line.toString());
        return out;
    }

    /** A print-ready text rendition with page numbers, like a typewritten draft. */
    public static String export(Mode mode, List<Paragraph> paragraphs) {
        Layout l = layout(paragraphs);
        StringBuilder sb = new StringBuilder();
        List<String> lines = l.lines();
        for (int i = 0; i < lines.size(); i++) {
            if (i > 0 && i % LINES_PER_PAGE == 0) {
                String num = (i / LINES_PER_PAGE + 1) + ".";
                sb.append("\n\n").append(" ".repeat(Math.max(0, mode.columns - num.length()))).append(num).append("\n\n");
            }
            sb.append(lines.get(i).stripTrailing()).append('\n');
        }
        return sb.toString();
    }
}
