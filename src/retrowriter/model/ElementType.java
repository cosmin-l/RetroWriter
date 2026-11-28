package retrowriter.model;

import javax.swing.text.StyleConstants;

/**
 * A paragraph type. Geometry is expressed in character cells so the layout
 * matches a classic monospaced screenplay page (10 characters per inch).
 */
public enum ElementType {
    //            label            mode               indent width align                     upper  above first tone         bold
    SCENE_HEADING("SCENE HEADING", Mode.SCREENPLAY,  0, 61, StyleConstants.ALIGN_LEFT,   true,  1, 0, Tone.BRIGHT, true),
    ACTION       ("ACTION",        Mode.SCREENPLAY,  0, 61, StyleConstants.ALIGN_LEFT,   false, 1, 0, Tone.NORMAL, false),
    CHARACTER    ("CHARACTER",     Mode.SCREENPLAY, 22, 38, StyleConstants.ALIGN_LEFT,   true,  1, 0, Tone.BRIGHT, false),
    PARENTHETICAL("PARENTHETICAL", Mode.SCREENPLAY, 16, 25, StyleConstants.ALIGN_LEFT,   false, 0, 0, Tone.DIM,    false),
    DIALOGUE     ("DIALOGUE",      Mode.SCREENPLAY, 10, 35, StyleConstants.ALIGN_LEFT,   false, 0, 0, Tone.NORMAL, false),
    TRANSITION   ("TRANSITION",    Mode.SCREENPLAY, 40, 21, StyleConstants.ALIGN_RIGHT,  true,  1, 0, Tone.DIM,    false),

    CHAPTER      ("CHAPTER",       Mode.BOOK,        0, 66, StyleConstants.ALIGN_CENTER, true,  2, 0, Tone.BRIGHT, true),
    BODY         ("BODY",          Mode.BOOK,        0, 66, StyleConstants.ALIGN_LEFT,   false, 0, 4, Tone.NORMAL, false),
    CENTERED     ("CENTERED",      Mode.BOOK,        0, 66, StyleConstants.ALIGN_CENTER, false, 1, 0, Tone.DIM,    false);

    public enum Tone { NORMAL, BRIGHT, DIM }

    public final String label;
    public final Mode mode;
    public final int indent;
    public final int width;
    public final int align;
    public final boolean upper;
    public final int spaceAbove;
    public final int firstIndent;
    public final Tone tone;
    public final boolean bold;

    ElementType(String label, Mode mode, int indent, int width, int align, boolean upper,
                int spaceAbove, int firstIndent, Tone tone, boolean bold) {
        this.label = label;
        this.mode = mode;
        this.indent = indent;
        this.width = width;
        this.align = align;
        this.upper = upper;
        this.spaceAbove = spaceAbove;
        this.firstIndent = firstIndent;
        this.tone = tone;
        this.bold = bold;
    }

    /** The element that ENTER creates after this one. */
    public ElementType next() {
        return switch (this) {
            case SCENE_HEADING, ACTION, DIALOGUE -> ACTION;
            case CHARACTER, PARENTHETICAL -> DIALOGUE;
            case TRANSITION -> SCENE_HEADING;
            case CHAPTER, BODY, CENTERED -> BODY;
        };
    }

    /** Maps an element to its closest equivalent in another mode. */
    public ElementType convertTo(Mode target) {
        if (mode == target) return this;
        if (target == Mode.BOOK) {
            return switch (this) {
                case SCENE_HEADING -> CHAPTER;
                case TRANSITION -> CENTERED;
                default -> BODY;
            };
        }
        return switch (this) {
            case CHAPTER -> SCENE_HEADING;
            case CENTERED -> TRANSITION;
            default -> ACTION;
        };
    }
}
