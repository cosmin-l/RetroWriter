package retrowriter.model;

/** The two kinds of documents RetroWriter knows how to format. */
public enum Mode {
    SCREENPLAY("SCREENPLAY", 61, "fountain"),
    BOOK("MANUSCRIPT", 66, "md");

    /** Display name. */
    public final String label;
    /** Width of the text column in characters. */
    public final int columns;
    /** Default file extension (without dot). */
    public final String extension;

    Mode(String label, int columns, String extension) {
        this.label = label;
        this.columns = columns;
        this.extension = extension;
    }

    /** Element used for plain paragraphs in this mode. */
    public ElementType defaultType() {
        return this == SCREENPLAY ? ElementType.ACTION : ElementType.BODY;
    }

    /** Element a brand-new document starts with. */
    public ElementType firstType() {
        return this == SCREENPLAY ? ElementType.SCENE_HEADING : ElementType.CHAPTER;
    }

    /** Order used by TAB / SHIFT+TAB to cycle element types. */
    public ElementType[] cycle() {
        return this == SCREENPLAY
                ? new ElementType[]{ElementType.ACTION, ElementType.CHARACTER, ElementType.PARENTHETICAL,
                        ElementType.DIALOGUE, ElementType.TRANSITION, ElementType.SCENE_HEADING}
                : new ElementType[]{ElementType.BODY, ElementType.CHAPTER, ElementType.CENTERED};
    }

    /** Order used by CTRL+1..n shortcuts. */
    public ElementType[] shortcuts() {
        return this == SCREENPLAY
                ? new ElementType[]{ElementType.SCENE_HEADING, ElementType.ACTION, ElementType.CHARACTER,
                        ElementType.PARENTHETICAL, ElementType.DIALOGUE, ElementType.TRANSITION}
                : new ElementType[]{ElementType.CHAPTER, ElementType.BODY, ElementType.CENTERED};
    }
}
