package com.vcraft.glass;

import com.vcraft.glass.core.*;
import com.vcraft.glass.ui.Canvas;
import com.vcraft.glass.ui.GlassUi;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.*;
import java.util.ArrayDeque;
import java.util.Deque;

/** Headless renderer + input simulator for GlassUi. Writes PNG screenshots and asserts behaviour. */
public final class UiHarness {
    static final int W = 854, H = 480, SCALE = 2;
    static int failures, checks;

    static void check(boolean ok, String what) { checks++; if (!ok) { failures++; System.err.println("FAIL: " + what); } }

    static final class AwtCanvas implements Canvas {
        final BufferedImage img = new BufferedImage(W * SCALE, H * SCALE, BufferedImage.TYPE_INT_ARGB);
        final Graphics2D g = img.createGraphics();
        final Deque<Shape> clips = new ArrayDeque<>();
        final Font font = new Font(Font.SANS_SERIF, Font.PLAIN, 9);
        AwtCanvas() {
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
            g.scale(SCALE, SCALE);
            g.setFont(font);
            // fake game background: a dirt-ish gradient so transparency is visible
            for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) {
                int n = ((x / 16 + y / 16) % 2 == 0) ? 0x5B7A3A : 0x4E6B31;
                int j = ((x * 7 + y * 13) % 9) - 4;
                g.setColor(new Color(Math.max(0, (n >> 16 & 255) + j), Math.max(0, (n >> 8 & 255) + j), Math.max(0, (n & 255) + j)));
                g.fillRect(x, y, 1, 1);
            }
        }
        public void fill(int x1, int y1, int x2, int y2, int argb) {
            if (x2 <= x1 || y2 <= y1) return;
            g.setColor(new Color(argb, true));
            g.fillRect(x1, y1, x2 - x1, y2 - y1);
        }
        public void text(String s, int x, int y, int argb, boolean shadow) {
            g.setColor(new Color(argb, true));
            g.drawString(s, x, y + 8);
        }
        public int textWidth(String s) { return Math.round(g.getFontMetrics().stringWidth(s)); }
        public int fontHeight() { return 9; }
        public void pushClip(int x1, int y1, int x2, int y2) {
            clips.push(g.getClip() == null ? new Rectangle(0, 0, W, H) : g.getClip());
            g.clipRect(x1, y1, x2 - x1, y2 - y1);
        }
        public void popClip() { g.setClip(clips.pop()); }
    }

    static AwtCanvas frame(GlassUi ui, int mx, int my, int frames) {
        AwtCanvas c = null;
        for (int i = 0; i < frames; i++) {
            c = new AwtCanvas();
            ui.beginFrame(0.05f);
            ui.render(c, mx, my, 0.05f);
        }
        return c;
    }

    static void save(AwtCanvas c, String dir, String name) throws Exception {
        ImageIO.write(c.img, "png", new File(dir, name + ".png"));
    }

    static void click(GlassUi ui, int x, int y) {
        ui.mouseClicked(x, y, 0);
        ui.mouseReleased();
        frame(ui, x, y, 3); // let state settle & rebuild hits
    }

    public static void main(String[] args) throws Exception {
        System.setProperty("java.awt.headless", "true");
        String out = args[0];
        Files.createDirectories(Path.of(out));
        GlassConfig cfg = new GlassConfig(Files.createTempDirectory("ui").resolve("c.json"));
        cfg.load();
        boolean[] closed = {false};
        GlassUi ui = new GlassUi(cfg, W, H, () -> closed[0] = true, () -> "VCraft Lite: connected");

        // 1. default page
        AwtCanvas c = frame(ui, 400, 200, 12);
        save(c, out, "01-dark-default");

        // 2. toggle first card (Sparks) off via click on its toggle
        FeatureDef sparks = Features.byId("crit_spark");
        check(cfg.state(sparks).enabled(), "sparks starts enabled");
        click(ui, 225, 82);
        check(!cfg.state(sparks).enabled(), "click on toggle disables feature");
        click(ui, 225, 82);
        check(cfg.state(sparks).enabled(), "second click re-enables");

        // 3. expand first card by clicking its body, check slider drag changes intensity
        click(ui, 400, 82);
        check(ui.isExpanded(sparks), "card expands on click");
        c = frame(ui, 400, 200, 20);
        save(c, out, "02-dark-expanded");
        float before = cfg.state(sparks).get(Param.INTENSITY);
        // intensity slider: first param row. y = card top(62)+44+2 + desc lines*11 + 8 ; find by scanning
        boolean changed = false;
        for (int y = 120; y < 200 && !changed; y += 2) {
            ui.mouseClicked(560, y, 0);
            ui.mouseDragged(600, y);
            ui.mouseReleased();
            frame(ui, 560, y, 2);
            if (cfg.state(sparks).get(Param.INTENSITY) != before) changed = true;
        }
        check(changed, "dragging the slider changes intensity");
        check(cfg.isModified(sparks), "feature marked modified");
        check(cfg.state(sparks).get(Param.INTENSITY) >= Param.INTENSITY.min && cfg.state(sparks).get(Param.INTENSITY) <= Param.INTENSITY.max, "slider value in range");

        // 4. presets
        click(ui, 205 + 560 - 14 - 232 + 40, 62 - 38 + 12); // 'Low' segment region approx
        // 5. search
        ui.setQuery("totem");
        c = frame(ui, 400, 200, 10);
        save(c, out, "03-search");
        ui.charTyped('s');
        check(ui.query().equals("totems"), "typing appends to query");
        ui.keyPressed(259, false);
        check(ui.query().equals("totem"), "backspace removes");
        ui.setQuery("");

        // 6. category pages & appearance, theme switch
        ui.setPage(GlassUi.Page.ANIM_UI);
        c = frame(ui, 400, 200, 10);
        save(c, out, "04-anim-page");
        ui.setPage(GlassUi.Page.APPEARANCE);
        c = frame(ui, 400, 200, 10);
        save(c, out, "05-appearance");
        cfg.setTheme(Theme.LIGHT);
        ui.setPage(GlassUi.Page.ALL);
        ui.setExpanded(Features.byId("tnt_explosion_blast"), true);
        ui.setExpanded(sparks, false);
        c = frame(ui, 400, 200, 20);
        save(c, out, "06-light");
        cfg.setTheme(Theme.DARK);

        // 7. scrolling
        for (int i = 0; i < 5; i++) ui.mouseScrolled(-3);
        c = frame(ui, 400, 200, 30);
        save(c, out, "07-scrolled");

        // 8. every feature expanded renders without throwing, at several window sizes
        for (FeatureDef d : Features.ALL) ui.setExpanded(d, true);
        for (int[] sz : new int[][]{{854, 480}, {640, 360}, {427, 240}, {1280, 720}}) {
            ui.resize(sz[0], sz[1]);
            try { frame(ui, 100, 100, 3); check(true, "renders at " + sz[0] + "x" + sz[1]); }
            catch (RuntimeException e) { e.printStackTrace(); check(false, "renders at " + sz[0] + "x" + sz[1]); }
        }
        ui.resize(W, H);

        // 9. close animation
        ui.requestClose();
        for (int i = 0; i < 10 && !closed[0]; i++) frame(ui, 0, 0, 1);
        check(closed[0], "close animation finishes and calls close action");

        // 10. close with animations off is immediate
        cfg.setUiAnimations(false);
        boolean[] c2 = {false};
        GlassUi ui2 = new GlassUi(cfg, W, H, () -> c2[0] = true, null);
        ui2.requestClose();
        check(c2[0], "no-animation close is immediate");

        System.out.println(checks + " ui checks, " + failures + " failures");
        System.exit(failures == 0 ? 0 : 1);
    }
  }
