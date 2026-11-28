package retrowriter;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.awt.Color;

/** Entry point. Usage: java -jar RetroWriter.jar [file.fountain | file.md | file.txt] */
public final class Main {
    private Main() {
    }

    public static void main(String[] args) {
        System.setProperty("awt.useSystemAAFontSettings", "on");
        try {
            UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
        } catch (Exception ignored) {
            // the default look and feel is fine too
        }
        UIManager.put("Panel.background", Color.BLACK);
        UIManager.put("Viewport.background", Color.BLACK);
        UIManager.put("ScrollPane.background", Color.BLACK);
        SwingUtilities.invokeLater(() -> new App().start(args));
    }
}
