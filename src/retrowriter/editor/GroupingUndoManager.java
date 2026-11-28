package retrowriter.editor;

import javax.swing.event.UndoableEditEvent;
import javax.swing.undo.CompoundEdit;
import javax.swing.undo.UndoManager;

/** Undo manager that merges rapid keystrokes into word-sized undo steps. */
final class GroupingUndoManager extends UndoManager {
    private static final long GROUP_MS = 900;

    private CompoundEdit group;
    private long last;
    private boolean breakNext;
    private boolean enabled = true;

    void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    void breakGroup() {
        breakNext = true;
    }

    @Override
    public synchronized void undoableEditHappened(UndoableEditEvent e) {
        if (!enabled) return;
        long now = System.currentTimeMillis();
        if (group == null || breakNext || now - last > GROUP_MS) {
            closeGroup();
            group = new CompoundEdit();
            super.addEdit(group);
            breakNext = false;
        }
        group.addEdit(e.getEdit());
        last = now;
    }

    private void closeGroup() {
        if (group != null) {
            group.end();
            group = null;
        }
    }

    synchronized boolean undoStep() {
        closeGroup();
        if (!canUndo()) return false;
        undo();
        return true;
    }

    synchronized boolean redoStep() {
        closeGroup();
        if (!canRedo()) return false;
        redo();
        return true;
    }

    @Override
    public synchronized void discardAllEdits() {
        closeGroup();
        super.discardAllEdits();
    }
}
