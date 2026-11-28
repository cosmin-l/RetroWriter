package retrowriter.crt;

import retrowriter.Settings;
import retrowriter.Theme;

import javax.swing.JComponent;
import javax.swing.SwingUtilities;
import javax.swing.plaf.LayerUI;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.Arrays;
import java.util.Random;

/**
 * Renders the wrapped component into an off-screen frame buffer and post-processes
 * it like a cathode ray tube: barrel curvature, phosphor bloom, vignette, flicker
 * with a rolling refresh bar, static, phosphor persistence and scanlines.
 */
public class CRTLayerUI extends LayerUI<JComponent> {
    private static final int GLOW_DIV = 4;
    private static final int GLOW_GAIN = 205;   // /256
    private static final int PERSISTENCE = 150; // /256 decay per frame
    private static final int SCANLINE = 150;    // /256 brightness of the dark scanline rows
    private static final double CURVE = 0.045;
    private static final int GHOST_FRAMES = 20;
    private static final long ON_MS = 700;
    private static final long OFF_MS = 450;

    private final Settings s;
    private final Random rnd = new Random();
    private final byte[] noise = new byte[1 << 16];

    private BufferedImage srcImg, outImg, smallImg, glowImg;
    private int[] src, out, small, glow, prev, map, mask, shine;
    private int[] accR, accG, accB, tmp;
    private int bw, bh, sw, sh, ps = 1;
    private boolean dirty = true;
    private boolean hasPrev;
    private int idleFrames;

    private int animDir;          // +1 powering on, -1 powering off, 0 idle
    private long animStart;
    private boolean poweredOff;
    private Runnable animDone;

    public CRTLayerUI(Settings settings) {
        this.s = settings;
        for (int i = 0; i < noise.length; i++) {
            double r = rnd.nextDouble();
            noise[i] = (byte) (r * r * r * r * 34);
        }
    }

    /** Forces the next frame to re-render the Swing components. */
    public void markDirty() {
        dirty = true;
    }

    /** Call after any effect setting changed. */
    public void settingsChanged() {
        dirty = true;
        hasPrev = false;
        map = null;
    }

    /**
     * Whether the screen changes on its own right now (flicker, static, power animation,
     * a fading afterglow). If not, there is no need to drive frames from a timer.
     */
    public boolean wantsFrame() {
        if (!s.crt) return false;
        if (animDir != 0 || s.flicker || s.noise) return true;
        return s.ghosting && idleFrames < GHOST_FRAMES;
    }

    public void powerOn() {
        poweredOff = false;
        animDir = 1;
        animStart = System.currentTimeMillis();
    }

    public void powerOff(Runnable done) {
        animDir = -1;
        animDone = done;
        animStart = System.currentTimeMillis();
    }

    // ------------------------------------------------------------------ painting

    @Override
    public void paint(Graphics g, JComponent c) {
        if (!s.crt) {
            super.paint(g, c);
            return;
        }
        int w = c.getWidth();
        int h = c.getHeight();
        if (w <= 0 || h <= 0) return;
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            Rectangle clip = g2.getClipBounds();
            if (clip != null && (clip.width < w || clip.height < h)) dirty = true;

            int nps = s.lowRes ? 2 : 1;
            int nbw = Math.max(1, (w + nps - 1) / nps);
            int nbh = Math.max(1, (h + nps - 1) / nps);
            if (nbw != bw || nbh != bh || nps != ps || src == null) allocate(nbw, nbh, nps);
            if (map == null) buildGeometry();

            if (dirty) {
                dirty = false;
                idleFrames = 0;
                renderSource(c);
                if (s.glow) computeGlow();
            } else {
                idleFrames++;
            }
            composite();
            present(g2, w, h);
        } finally {
            g2.dispose();
        }
    }

    private static int[] data(BufferedImage img) {
        return ((DataBufferInt) img.getRaster().getDataBuffer()).getData();
    }

    private void allocate(int nbw, int nbh, int nps) {
        bw = nbw;
        bh = nbh;
        ps = nps;
        srcImg = new BufferedImage(bw, bh, BufferedImage.TYPE_INT_RGB);
        outImg = new BufferedImage(bw, bh * ps, BufferedImage.TYPE_INT_RGB);
        glowImg = new BufferedImage(bw, bh, BufferedImage.TYPE_INT_RGB);
        src = data(srcImg);
        out = data(outImg);
        glow = data(glowImg);
        sw = Math.max(1, bw / GLOW_DIV);
        sh = Math.max(1, bh / GLOW_DIV);
        smallImg = new BufferedImage(sw, sh, BufferedImage.TYPE_INT_RGB);
        small = data(smallImg);
        accR = new int[sw * sh];
        accG = new int[sw * sh];
        accB = new int[sw * sh];
        tmp = new int[sw * sh];
        prev = new int[bw * bh];
        hasPrev = false;
        map = null;
        dirty = true;
    }

    /** Precomputes the curvature lookup table, the vignette / edge mask and the glass reflection. */
    private void buildGeometry() {
        int n = bw * bh;
        map = new int[n];
        mask = new int[n];
        shine = new int[n];
        double rx = bw * 0.28;
        double ry = bh * 0.10;
        double rr = Math.max(1, bw * 0.75);
        boolean cv = s.curvature;
        double hx = bw * 0.5;
        double hy = bh * 0.5;
        double radius = cv ? 40.0 / ps : 0;
        double fade = 6.0 / ps;
        for (int y = 0; y < bh; y++) {
            double v = (y + 0.5) / bh * 2 - 1;
            for (int x = 0; x < bw; x++) {
                double u = (x + 0.5) / bw * 2 - 1;
                double su = u;
                double sv = v;
                if (cv) {
                    su = u * (1 + CURVE * v * v);
                    sv = v * (1 + CURVE * 1.3 * u * u);
                }
                int i = y * bw + x;
                double px = Math.abs(su) * hx;
                double py = Math.abs(sv) * hy;
                double dx = Math.max(0, px - (hx - radius));
                double dy = Math.max(0, py - (hy - radius));
                double edge = (dx > 0 && dy > 0) ? radius - Math.sqrt(dx * dx + dy * dy) : Math.min(hx - px, hy - py);
                if (edge <= 0) {
                    map[i] = -1;
                    mask[i] = 0;
                    continue;
                }
                int sx = Math.min(bw - 1, (int) ((su + 1) * hx));
                int sy = Math.min(bh - 1, (int) ((sv + 1) * hy));
                map[i] = sy * bw + sx;
                double vig = 1.0 - 0.10 * (u * u + v * v) - 0.20 * (u * u * u * u + v * v * v * v);
                vig *= Math.min(1.0, edge / fade);
                mask[i] = (int) Math.max(0, Math.min(256, vig * 256));
                double d = Math.hypot(x - rx, y - ry) / rr;
                shine[i] = d < 1 ? (int) Math.round(12 * (1 - d) * (1 - d)) : 0;
            }
        }
    }

    private void renderSource(JComponent c) {
        Graphics2D bg = srcImg.createGraphics();
        try {
            bg.setColor(Color.BLACK);
            bg.fillRect(0, 0, bw, bh);
            if (ps != 1) bg.scale(1.0 / ps, 1.0 / ps);
            c.paint(bg);
        } finally {
            bg.dispose();
        }
    }

    /** Bloom: 4x box downsample, separable blur, bilinear upsample. */
    private void computeGlow() {
        Arrays.fill(accR, 0);
        Arrays.fill(accG, 0);
        Arrays.fill(accB, 0);
        int maxY = sh * GLOW_DIV;
        int maxX = sw * GLOW_DIV;
        for (int y = 0; y < maxY; y++) {
            int row = y * bw;
            int srow = (y / GLOW_DIV) * sw;
            for (int x = 0; x < maxX; x++) {
                int p = src[row + x];
                int si = srow + x / GLOW_DIV;
                accR[si] += (p >> 16) & 255;
                accG[si] += (p >> 8) & 255;
                accB[si] += p & 255;
            }
        }
        int shift = 4; // 16 samples per cell
        for (int i = 0; i < accR.length; i++) {
            accR[i] >>= shift;
            accG[i] >>= shift;
            accB[i] >>= shift;
        }
        blur(accR);
        blur(accG);
        blur(accB);
        for (int i = 0; i < small.length; i++) {
            small[i] = (Math.min(255, accR[i]) << 16) | (Math.min(255, accG[i]) << 8) | Math.min(255, accB[i]);
        }
        Graphics2D gg = glowImg.createGraphics();
        try {
            gg.setColor(Color.BLACK);
            gg.fillRect(0, 0, bw, bh);
            gg.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            gg.drawImage(smallImg, 0, 0, maxX, maxY, null);
        } finally {
            gg.dispose();
        }
    }

    private void blur(int[] ch) {
        for (int pass = 0; pass < 2; pass++) {
            boxH(ch, tmp, 2);
            boxV(tmp, ch, 2);
        }
    }

    private void boxH(int[] in, int[] o, int r) {
        int div = 2 * r + 1;
        for (int y = 0; y < sh; y++) {
            int row = y * sw;
            for (int x = 0; x < sw; x++) {
                int sum = 0;
                for (int k = -r; k <= r; k++) {
                    int xx = Math.max(0, Math.min(sw - 1, x + k));
                    sum += in[row + xx];
                }
                o[row + x] = sum / div;
            }
        }
    }

    private void boxV(int[] in, int[] o, int r) {
        int div = 2 * r + 1;
        for (int y = 0; y < sh; y++) {
            for (int x = 0; x < sw; x++) {
                int sum = 0;
                for (int k = -r; k <= r; k++) {
                    int yy = Math.max(0, Math.min(sh - 1, y + k));
                    sum += in[yy * sw + x];
                }
                o[y * sw + x] = sum / div;
            }
        }
    }

    /**
     * Per-pixel pass: curvature, bloom, vignette, glass reflection, flicker, noise,
     * persistence and scanlines. The output has one row per logical pixel row so
     * scanlines can darken every other row even in low-res mode.
     */
    private void composite() {
        boolean gl = s.glow;
        boolean gh = s.ghosting;
        boolean usePrev = gh && hasPrev;
        boolean nz = s.noise;
        boolean cv = s.curvature;
        boolean fl = s.flicker;
        int scan = s.scanlines ? SCANLINE : 256;
        int flick = fl ? 242 + rnd.nextInt(15) : 256;
        long now = System.currentTimeMillis();
        int bandH = Math.max(8, bh / 6);
        long period = 8000;
        int bandPos = (int) ((now % period) * (bh + bandH) / period) - bandH;
        Theme th = s.theme;
        int tr = th.fg.getRed();
        int tg = th.fg.getGreen();
        int tb = th.fg.getBlue();
        int off = rnd.nextInt(1 << 16);

        for (int y = 0; y < bh; y++) {
            int rowMul = flick;
            if (fl) {
                int d = y - bandPos;
                if (d >= 0 && d < bandH) rowMul += (int) (16 * Math.sin(Math.PI * d / bandH));
            }
            int base = y * bw;
            int o0 = y * ps * bw;
            boolean darkRow = ps == 1 && (y & 1) == 1;
            for (int x = 0; x < bw; x++) {
                int i = base + x;
                int si = cv ? map[i] : i;
                int r;
                int g;
                int b;
                if (si < 0) {
                    r = 0;
                    g = 0;
                    b = 0;
                } else {
                    int p = src[si];
                    r = (p >> 16) & 255;
                    g = (p >> 8) & 255;
                    b = p & 255;
                    if (gl) {
                        int q = glow[si];
                        r += (((q >> 16) & 255) * GLOW_GAIN) >> 8;
                        g += (((q >> 8) & 255) * GLOW_GAIN) >> 8;
                        b += ((q & 255) * GLOW_GAIN) >> 8;
                    }
                    int m = (mask[i] * rowMul) >> 8;
                    int gloss = shine[i];
                    r = ((r * m) >> 8) + gloss;
                    g = ((g * m) >> 8) + gloss;
                    b = ((b * m) >> 8) + gloss;
                    if (nz) {
                        int nv = noise[(i + off) & 0xFFFF];
                        if (nv != 0) {
                            r += (nv * tr) >> 8;
                            g += (nv * tg) >> 8;
                            b += (nv * tb) >> 8;
                        }
                    }
                }
                if (usePrev) {
                    int q = prev[i];
                    int pr = (((q >> 16) & 255) * PERSISTENCE) >> 8;
                    int pg = (((q >> 8) & 255) * PERSISTENCE) >> 8;
                    int pb = ((q & 255) * PERSISTENCE) >> 8;
                    if (pr > r) r = pr;
                    if (pg > g) g = pg;
                    if (pb > b) b = pb;
                }
                if (r > 255) r = 255;
                if (g > 255) g = 255;
                if (b > 255) b = 255;
                int px = (r << 16) | (g << 8) | b;
                if (gh) prev[i] = px;
                int dim = (((r * scan) >> 8) << 16) | (((g * scan) >> 8) << 8) | ((b * scan) >> 8);
                if (ps == 1) {
                    out[o0 + x] = darkRow ? dim : px;
                } else {
                    out[o0 + x] = px;
                    out[o0 + bw + x] = dim;
                }
            }
        }
        hasPrev = gh;
    }

    private void present(Graphics2D g, int w, int h) {
        int dw = bw * ps;
        int dh = bh * ps;
        double p = poweredOff ? 0 : animProgress();
        g.setColor(Color.BLACK);
        if (poweredOff || p < 1) {
            g.fillRect(0, 0, w, h);
            if (poweredOff) return;
        } else {
            if (dw < w) g.fillRect(dw, 0, w - dw, h);
            if (dh < h) g.fillRect(0, dh, w, h - dh);
        }
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, ps > 1
                ? RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR
                : RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        if (p >= 1) g.drawImage(outImg, 0, 0, dw, dh, null);
        else drawPowerAnimation(g, w, h, dw, p);
    }

    private double animProgress() {
        if (animDir == 0) return 1;
        long el = System.currentTimeMillis() - animStart;
        if (animDir > 0) {
            double t = el / (double) ON_MS;
            if (t >= 1) {
                animDir = 0;
                return 1;
            }
            return t;
        }
        double t = 1 - el / (double) OFF_MS;
        if (t <= 0) {
            animDir = 0;
            poweredOff = true;
            Runnable done = animDone;
            animDone = null;
            if (done != null) SwingUtilities.invokeLater(done);
            return 0;
        }
        return t;
    }

    private static double ease(double t) {
        double k = 1 - Math.max(0, Math.min(1, t));
        return 1 - k * k * k;
    }

    /** Power on: a dot stretches into a line, then the picture rolls open. Power off reverses it. */
    private void drawPowerAnimation(Graphics2D g, int w, int h, int dw, double p) {
        Theme th = s.theme;
        int cx = w / 2;
        int cy = h / 2;
        if (p < 0.3) {
            int lw = Math.max(4, (int) (w * ease(p / 0.3)));
            g.setColor(Theme.alpha(th.fg, 70));
            g.fillRect(cx - lw / 2, cy - 5, lw, 11);
            g.setColor(th.bright);
            g.fillRect(cx - lw / 2, cy - 1, lw, 3);
            g.setColor(Color.WHITE);
            g.fillRect(cx - lw / 6, cy - 1, lw / 3, 2);
        } else {
            double b = (p - 0.3) / 0.7;
            int ih = Math.max(3, (int) (h * ease(b)));
            int top = cy - ih / 2;
            g.drawImage(outImg, 0, top, dw, ih, null);
            g.setColor(new Color(255, 255, 255, (int) (190 * (1 - b))));
            g.fillRect(0, top, w, ih);
        }
    }
}
