package retrowriter.audio;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import java.awt.event.KeyEvent;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Synthesised mechanical-keyboard clicks (no audio files needed). All audio work
 * runs on one background thread so typing never waits for the sound system.
 */
public final class KeySound {
    private static final float RATE = 22050f;

    private final ExecutorService exec = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "retrowriter-keysound");
        t.setDaemon(true);
        return t;
    });
    private Clip[] keys = new Clip[0];
    private Clip[] enters = new Clip[0];
    private int ki;
    private int ei;

    public KeySound() {
        exec.execute(this::init);
    }

    private void init() {
        try {
            AudioFormat fmt = new AudioFormat(RATE, 16, 1, true, false);
            Random r = new Random(1987);
            Clip[] k = new Clip[8];
            for (int i = 0; i < k.length; i++) k[i] = clip(fmt, synth(r, 0.85 + r.nextDouble() * 0.3, false));
            Clip[] e = new Clip[3];
            for (int i = 0; i < e.length; i++) e[i] = clip(fmt, synth(r, 0.9 + r.nextDouble() * 0.2, true));
            keys = k;
            enters = e;
        } catch (Exception | LinkageError ex) {
            keys = new Clip[0];
            enters = new Clip[0];
        }
    }

    private static Clip clip(AudioFormat fmt, byte[] data) throws Exception {
        Clip c = AudioSystem.getClip();
        c.open(fmt, data, 0, data.length);
        return c;
    }

    private static byte[] synth(Random r, double pitch, boolean heavy) {
        int n = (int) (RATE * (heavy ? 0.11 : 0.05));
        byte[] out = new byte[n * 2];
        double lp = 0;
        for (int i = 0; i < n; i++) {
            double t = i / RATE;
            double white = r.nextDouble() * 2 - 1;
            lp += (white - lp) * 0.38;
            double tick = (lp * 0.75 + Math.sin(2 * Math.PI * 2300 * pitch * t) * 0.25) * Math.exp(-t / 0.0035);
            double t2 = t - (heavy ? 0.028 : 0.017);
            double tick2 = t2 > 0 ? lp * 0.45 * Math.exp(-t2 / 0.003) : 0;
            double body = heavy
                    ? Math.sin(2 * Math.PI * 92 * t) * Math.exp(-t / 0.03) * 0.9
                    : Math.sin(2 * Math.PI * 170 * pitch * t) * Math.exp(-t / 0.009) * 0.35;
            double v = (tick + tick2 + body) * 0.26;
            short sv = (short) (Math.max(-1, Math.min(1, v)) * 32767);
            out[2 * i] = (byte) sv;
            out[2 * i + 1] = (byte) (sv >> 8);
        }
        return out;
    }

    public void onKey(KeyEvent e) {
        if (e.isControlDown() || e.isAltDown() || e.isMetaDown()) return;
        int c = e.getKeyCode();
        if (c == KeyEvent.VK_SHIFT || c == KeyEvent.VK_CONTROL || c == KeyEvent.VK_ALT || c == KeyEvent.VK_META
                || c == KeyEvent.VK_CAPS_LOCK || c == KeyEvent.VK_ESCAPE || c == KeyEvent.VK_WINDOWS
                || (c >= KeyEvent.VK_F1 && c <= KeyEvent.VK_F12)) return;
        boolean enter = c == KeyEvent.VK_ENTER;
        exec.execute(() -> play(enter));
    }

    private void play(boolean enter) {
        Clip[] pool = enter ? enters : keys;
        if (pool.length == 0) return;
        Clip c = pool[(enter ? ei++ : ki++) % pool.length];
        c.stop();
        c.setFramePosition(0);
        c.start();
    }
}
