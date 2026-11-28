package retrowriter.model;

/** One paragraph of a document: its element type and its text (no line breaks). */
public record Paragraph(ElementType type, String text) {
}
