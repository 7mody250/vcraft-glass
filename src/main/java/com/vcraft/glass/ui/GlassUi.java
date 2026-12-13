package com.vcraft.glass.ui;

import com.vcraft.glass.core.*;

import java.util.*;
import java.util.function.DoubleConsumer;
import java.util.function.Supplier;

/**
 * The Liquid Glass settings interface: layout, painting, animation and input, with no Minecraft
 * dependency. The Minecraft screen feeds it events and a {@link Canvas}.
 */
public final class GlassUi {
    public enum Page {
        ALL("All features", "All features"), COMBAT("Combat & Particles", Category.COMBAT.title),
        ITEM_ENV("Items & Environment", Category.ITEM_ENV.title), ANIM_UI("Animations & UI", Category.ANIM_UI.title),
        APPEARANCE("Appearance", "Appearance");

        final String nav, title;
        Page(String nav, String t) { this.nav = nav; title = t; }

        Category category() {
            return switch (this) {
                case COMBAT -> Category.COMBAT;
                case ITEM_ENV -> Category.ITEM_ENV;
                case ANIM_UI -> Category.ANIM_UI;
                default -> null;
            };
        }
    }

    private static final int[] SWATCHES = {0xFFFFFF, 0xFF5555, 0xFFAA00, 0xFFEE55, 0x55FF77, 0x55E6FF, 0x5599FF, 0xAA66FF, 0xFF77CC};
    private static final int SIDEBAR_W = 150, PAD = 14, CARD_H = 44, CARD_GAP = 8, ROW_H = 24;

    private record Hit(int x, int y, int w, int h, Runnable click, DoubleConsumer drag, int dragX, int dragW) {
        boolean contains(double mx, double my) { return mx >= x && mx < x + w && my >= y && my < y + h; }
    }

    // ---- inputs
    private final GlassConfig cfg;
    private final Runnable closeAction;
    private final Supplier<String> statusLine;
    private int width, height;

    // ---- state
    private Page page = Page.ALL;
    private final StringBuilder query = new StringBuilder();
    private boolean searchFocused;
    private final Set<String> expanded = new HashSet<>();
    private final Map<String, Float> anim = new HashMap<>();
    private float scrollTarget, scrollShown, contentHeight, viewHeight;
    private float time, openT, closeT;
    private boolean closing, closed;

    // ---- per-frame hit regions (built while rendering, used by the next input event)
    private List<Hit> hits = new ArrayList<>(), nextHits = new ArrayList<>();
    private Hit dragging;
    private int mouseX, mouseY;
    private int clipTop = Integer.MIN_VALUE, clipBottom = Integer.MAX_VALUE;

    public GlassUi(GlassConfig cfg, int width, int height, Runnable closeAction, Supplier<String> statusLine) {
        this.cfg = cfg;
        this.width = width;
        this.height = height;
        this.closeAction = closeAction;
        this.statusLine = statusLine;
        if (!cfg.uiAnimations()) openT = 1f;
    }

    public void resize(int w, int h) { width = w; height = h; }

    public Page page() { return page; }
    public void setPage(Page p) { page = p; scrollTarget = scrollShown = 0; }
    public void setQuery(String q) { query.setLength(0); query.append(q); scrollTarget = 0; }
    public String query() { return query.toString(); }
    public boolean isExpanded(FeatureDef d) { return expanded.contains(d.id()); }
    public void setExpanded(FeatureDef d, boolean e) { if (e) expanded.add(d.id()); else expanded.remove(d.id()); }
    public int hitCount() { return hits.size(); }

    // ================================================================= events

    public boolean mouseClicked(double mx, double my, int button) {
        if (closing) return true;
        boolean hitSearch = false;
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (!h.contains(mx, my)) continue;
            if (button != 0) return true;
            if (h.drag != null) {
                dragging = h;
                h.drag.accept(norm(mx, h));
            }
            if (h.click != null) h.click.run();
            return true;
        }
        searchFocused = hitSearch;
        return true;
    }

    public boolean mouseDragged(double mx, double my) {
        if (dragging == null) return false;
        dragging.drag.accept(norm(mx, dragging));
        return true;
    }

    public boolean mouseReleased() {
        boolean was = dragging != null;
        dragging = null;
        return was;
    }

    public boolean mouseScrolled(double delta) {
        scrollTarget = clamp(scrollTarget - (float) delta * 38f, 0, Math.max(0, contentHeight - viewHeight));
        return true;
    }

    public boolean keyPressed(int key, boolean escape) {
        if (escape) { requestClose(); return true; }
        if (key == 259 && query.length() > 0) { // backspace
            query.setLength(query.length() - 1);
            scrollTarget = 0;
            return true;
        }
        return false;
    }

    public boolean charTyped(int codepoint) {
        if (codepoint < 32 || codepoint == 127 || query.length() >= 32) return false;
        query.appendCodePoint(codepoint);
        searchFocused = true;
        scrollTarget = 0;
        return true;
    }

    public void requestClose() {
        if (closing) return;
        if (!cfg.uiAnimations()) { finishClose(); return; }
        closing = true;
    }

    private void finishClose() {
        if (closed) return;
        closed = true;
        cfg.flush();
        closeAction.run();
    }

    private static double norm(double mx, Hit h) { return Math.max(0, Math.min(1, (mx - h.dragX) / (double) Math.max(1, h.dragW))); }

    // ================================================================= render

    public void render(Canvas base, int mx, int my, float dt) {
        dt = Math.max(0f, Math.min(dt, 0.1f));
        time += dt;
        mouseX = mx;
        mouseY = my;
        boolean anims = cfg.uiAnimations();
        if (anims) {
            if (!closing) openT = Math.min(1f, openT + dt / 0.24f);
            else closeT = Math.min(1f, closeT + dt / 0.16f);
        } else { openT = 1f; closeT = closing ? 1f : 0f; }
        if (closing && closeT >= 1f) { finishClose(); return; }

        float ease = Easing.outCubic(openT) * (1f - Easing.clamp01(closeT));
        Canvas c = ease >= 0.999f ? base : new AlphaCanvas(base, ease);
        Palette p = Palette.of(cfg.theme());
        float opacity = cfg.glassOpacity();

        nextHits.clear();

        // backdrop
        c.fill(0, 0, width, height, 0);
        gradientRect(c, 0, 0, width, height, p.backdropTop, p.backdropBottom);

        int pw = Math.min(width - 24, 800), ph = Math.min(height - 20, 470);
        int px = (width - pw) / 2;
        int py = (height - ph) / 2 + Math.round((1f - Easing.outCubic(openT)) * 14f + closeT * 10f);
        Painter.glass(c, px, py, pw, ph, 18, p, opacity, true);

        drawSidebar(c, p, px + PAD, py + PAD, SIDEBAR_W, ph - 2 * PAD);

        int cx = px + PAD + SIDEBAR_W + 14, cw = pw - (cx - px) - PAD;
        // divider
        c.fill(cx - 8, py + PAD, cx - 7, py + ph - PAD, Painter.argb(p.dark ? 0xFFFFFF : 0x000000, 0.10f));

        if (page == Page.APPEARANCE) drawAppearance(c, p, cx, py + PAD, cw, ph - 2 * PAD);
        else drawFeatures(c, p, cx, py + PAD, cw, ph - 2 * PAD);

        // swap hit buffers
        List<Hit> t = hits; hits = nextHits; nextHits = t;
        nextHits.clear();
    }

    // ----------------------------------------------------------------- sidebar

    private void drawSidebar(Canvas c, Palette p, int x, int y, int w, int h) {
        c.text("VCraft Glass", x + 2, y + 2, p.text, false);
        c.text("Visual effects", x + 2, y + 14, p.sub, false);

        // search field
        int sy = y + 34, sh = 22;
        boolean sfHover = inside(x, sy, w, sh);
        float sf = smooth("search", searchFocused || sfHover ? 1f : 0f, 14f);
        Painter.roundRect(c, x, sy, w, sh, 11, Painter.mulAlpha(p.track, 0.8f + 0.4f * sf));
        Painter.roundOutline(c, x, sy, w, sh, 11, Easing.lerpColor(Painter.argb(p.dark ? 0xFFFFFF : 0x000000, 0.12f), Painter.argb(p.accent, 0.9f), searchFocused ? 1f : 0f),
                Painter.argb(p.dark ? 0xFFFFFF : 0x000000, 0.05f));
        String q = query.toString();
        boolean blink = searchFocused && ((int) (time * 2f) % 2 == 0);
        if (q.isEmpty()) c.text(searchFocused ? (blink ? "|" : "") : "Search features...", x + 10, sy + 7, searchFocused ? p.text : p.sub, false);
        else c.text(Painter.ellipsize(c, q, w - 24) + (blink ? "|" : ""), x + 10, sy + 7, p.text, false);
        if (!q.isEmpty()) {
            int bx = x + w - 18;
            boolean hv = inside(bx, sy + 3, 16, 16);
            c.text("x", bx + 5, sy + 7, hv ? p.text : p.sub, false);
            addHit(bx, sy + 3, 16, 16, () -> setQuery(""), null, 0, 0);
        }
        addHit(x, sy, w, sh, () -> searchFocused = true, null, 0, 0);

        // navigation
        int ny = sy + sh + 14;
        Page[] pages = Page.values();
        for (Page pg : pages) {
            if (pg == Page.APPEARANCE) {
                c.fill(x, ny + 2, x + w, ny + 3, Painter.argb(p.dark ? 0xFFFFFF : 0x000000, 0.10f));
                ny += 10;
            }
            boolean sel = pg == page && q.isEmpty();
            boolean hv = inside(x, ny, w, 26);
            float a = smooth("nav:" + pg.name(), sel ? 1f : (hv ? 0.45f : 0f), 16f);
            if (a > 0.01f) {
                Painter.roundRectV(c, x, ny, w, 26, 9,
                        Painter.argb(p.accent, 0.30f * a), Painter.argb(p.accent2, 0.20f * a));
                if (sel) Painter.roundOutline(c, x, ny, w, 26, 9, Painter.argb(p.accent, 0.8f), Painter.argb(p.accent, 0.25f));
            }
            String label = pg.nav;
            String count = countLabel(pg);
            int cw = count.isEmpty() ? 0 : c.textWidth(count) + 6;
            c.text(Painter.ellipsize(c, label, w - 16 - cw), x + 8, ny + 9, sel ? p.text : p.sub, false);
            if (!count.isEmpty()) c.text(count, x + w - 8 - c.textWidth(count), ny + 9, p.sub, false);
            final Page target = pg;
            addHit(x, ny, w, 26, () -> { setQuery(""); setPage(target); searchFocused = false; }, null, 0, 0);
            ny += 30;
        }

        // footer: status + reset all
        int by = y + h - 24;
        button(c, p, "resetAll", x, by, w, 24, "Reset all settings", true, this::resetAllConfirmed);
        String st = statusLine == null ? "" : statusLine.get();
        if (!st.isEmpty()) c.text(Painter.ellipsize(c, st, w), x + 2, by - 14, p.sub, false);
    }

    private void resetAllConfirmed() {
        // two-step: first click arms, second click (within 3s) resets
        if (time - armedAt < 3f) { armedAt = -10f; cfg.resetAll(); expanded.clear(); }
        else armedAt = time;
    }
    private float armedAt = -10f;

    private String countLabel(Page pg) {
        if (pg == Page.APPEARANCE) return "";
        int on = 0, total = 0;
        for (FeatureDef d : Features.ALL) {
            if (pg.category() != null && d.category() != pg.category()) continue;
            total++;
            if (cfg.state(d).enabled()) on++;
        }
        return on + "/" + total;
    }

    // ----------------------------------------------------------------- feature list

    private List<FeatureDef> visible() {
        String q = query.toString().trim().toLowerCase(Locale.ROOT);
        List<FeatureDef> out = new ArrayList<>();
        for (FeatureDef d : Features.ALL) {
            if (q.isEmpty()) {
                if (page.category() != null && d.category() != page.category()) continue;
            } else {
                String hay = (d.name() + " " + d.description() + " " + d.id().replace('_', ' ') + " " + d.category().title).toLowerCase(Locale.ROOT);
                boolean all = true;
                for (String tok : q.split("\\s+")) if (!hay.contains(tok)) { all = false; break; }
                if (!all) continue;
            }
            out.add(d);
        }
        return out;
    }

    private void drawFeatures(Canvas c, Palette p, int x, int y, int w, int h) {
        boolean searching = query.length() > 0;
        List<FeatureDef> list = visible();
        c.text(searching ? "Search results" : page.title, x + 2, y + 2, p.text, false);
        int on = 0;
        for (FeatureDef d : list) if (cfg.state(d).enabled()) on++;
        String sub = list.size() + (list.size() == 1 ? " feature" : " features") + " - " + on + " enabled"
                + (cfg.customised() ? " - Custom" : " - " + cfg.preset().title + " preset");
        c.text(sub, x + 2, y + 15, p.sub, false);

        // preset segmented control
        int segW = 232;
        Preset[] ps = Preset.values();
        String[] labels = new String[ps.length];
        for (int i = 0; i < ps.length; i++) labels[i] = ps[i].title;
        int sel = cfg.customised() ? -1 : cfg.preset().ordinal();
        segmented(c, p, "preset", x + w - segW, y, segW, 24, labels, sel, i -> cfg.applyPreset(ps[i]));

        int top = y + 38, bottom = y + h;
        viewHeight = bottom - top;
        float total = 0;
        scrollShown = cfg.uiAnimations() ? Easing.damp(scrollShown, scrollTarget, 16f, lastDt()) : scrollTarget;

        int cardW = w - 10;
        c.pushClip(x - 2, top, x + w + 2, bottom);
        clipTop = top; clipBottom = bottom;
        int cy = top - Math.round(scrollShown);
        for (FeatureDef d : list) {
            float ea = smooth("exp:" + d.id(), expanded.contains(d.id()) ? 1f : 0f, 14f);
            int full = expandedHeight(c, d, cardW);
            int ch = CARD_H + Math.round(full * ea);
            if (cy + ch > top && cy < bottom) drawCard(c, p, d, x, cy, cardW, ch, ea, full);
            cy += ch + CARD_GAP;
            total += ch + CARD_GAP;
        }
        if (list.isEmpty()) c.text("No features match \"" + query + "\".", x + 4, top + 12, p.sub, false);
        clipTop = Integer.MIN_VALUE; clipBottom = Integer.MAX_VALUE;
        c.popClip();

        contentHeight = total;
        float max = Math.max(0, contentHeight - viewHeight);
        scrollTarget = clamp(scrollTarget, 0, max);
        if (max > 0) { // scrollbar
            int trackH = bottom - top;
            int thumbH = Math.max(24, Math.round(trackH * (viewHeight / contentHeight)));
            int thumbY = top + Math.round((trackH - thumbH) * (scrollShown / max));
            Painter.roundRect(c, x + w - 4, thumbY, 3, thumbH, 1, Painter.argb(p.dark ? 0xFFFFFF : 0x000000, 0.28f));
        }
    }

    private float lastDtVal = 0.016f;
    private float lastDt() { return lastDtVal; }

    private int expandedHeight(Canvas c, FeatureDef d, int cardW) {
        int descLines = Painter.wrap(c, d.description(), cardW - 24).size();
        int h = 6 + descLines * 11 + 8;
        h += d.params().size() * ROW_H;
        if (d.colorable()) h += 26;
        h += 26;       // quality
        h += 6 + 56;   // preview
        h += 8 + 20 + 8; // footer
        return h;
    }

    private void drawCard(Canvas c, Palette p, FeatureDef d, int x, int y, int w, int h, float ea, int fullExpand) {
        FeatureState st = cfg.state(d);
        boolean hoverHead = inside(x, y, w, CARD_H) && mouseY >= clipTop && mouseY < clipBottom;
        float hv = smooth("hov:" + d.id(), hoverHead ? 1f : 0f, 16f);
        float on = smooth("on:" + d.id(), st.enabled() ? 1f : 0f, 18f);

        int fill = Easing.lerpColor(p.card, p.cardHover, hv);
        Painter.roundRect(c, x, y, w, h, 12, fill);
        int edgeA = Easing.lerpColor(Painter.argb(p.dark ? 0xFFFFFF : 0x000000, 0.10f), Painter.argb(p.accent, 0.55f), on * 0.6f + ea * 0.4f);
        Painter.roundOutline(c, x, y, w, h, 12, Easing.lerpColor(edgeA, 0x40FFFFFF, 0.25f), edgeA & 0x00FFFFFF | 0x10000000);

        // toggle
        toggle(c, p, "tg:" + d.id(), x + 12, y + 14, st.enabled());
        addHit(x + 8, y + 8, 40, 28, () -> cfg.setEnabled(d, !st.enabled()), null, 0, 0);

        int tx = x + 54, textW = w - 54 - 40;
        c.text(Painter.ellipsize(c, d.name(), textW), tx, y + 9, st.enabled() ? p.text : p.sub, false);
        if (ea < 0.95f) c.text(Painter.ellipsize(c, d.description(), textW), tx, y + 23, Painter.mulAlpha(p.sub, 1f - ea), false);
        if (cfg.isModified(d)) {
            Painter.roundRect(c, x + w - 38, y + 20, 5, 5, 2, Painter.argb(p.accent, 0.95f));
        }
        chevron(c, p, x + w - 20, y + 20, ea);
        final String id = d.id();
        addHit(x + 48, y, w - 48, CARD_H, () -> { if (!expanded.remove(id)) expanded.add(id); }, null, 0, 0);

        if (ea < 0.02f) return;
        // ---- expanded content, clipped to the card, fading in
        c.pushClip(x, y + CARD_H - 2, x + w, y + h);
        Canvas cc = new AlphaCanvas(c, ea);
        int cx = x + 12, cwid = w - 24, cy = y + CARD_H + 2;
        boolean live = ea > 0.6f;

        List<String> lines = Painter.wrap(c, d.description(), cwid);
        for (String ln : lines) { cc.text(ln, cx, cy, p.sub, false); cy += 11; }
        cy += 8;

        int labelW = 112, valW = 56, sliderX = cx + labelW, sliderW = cwid - labelW - valW - 24;
        for (Param pr : Param.values()) {
            if (!d.has(pr)) continue;
            float v = st.get(pr);
            cc.text(pr.title, cx, cy + 6, p.text, false);
            slider(cc, p, "sl:" + d.id() + pr.name(), sliderX, cy + 4, sliderW, (v - pr.min) / (pr.max - pr.min), live,
                    n -> cfg.set(d, pr, snap(pr.min + (float) n * (pr.max - pr.min))));
            String val = pr == Param.OPACITY ? Math.round(v * 100) + "%" : String.format(Locale.ROOT, "%.2fx", v);
            cc.text(val, sliderX + sliderW + 8, cy + 6, p.sub, false);
            if (cfg.isModified(d, pr)) {
                int rx = x + w - 12 - 14;
                boolean rh = inside(rx, cy + 3, 14, 14);
                cc.text("R", rx + 4, cy + 6, rh ? p.text : p.accent | 0xFF000000, false);
                if (live) addHit(rx, cy + 3, 14, 14, () -> cfg.resetParam(d, pr), null, 0, 0);
            }
            cy += ROW_H;
        }
        if (d.colorable()) {
            cc.text("Color", cx, cy + 6, p.text, false);
            int sx = sliderX;
            boolean none = st.color() == FeatureState.NO_COLOR;
            swatch(cc, p, sx, cy + 3, 0, true, none);
            if (live) addHit(sx, cy + 3, 16, 16, () -> cfg.setColor(d, FeatureState.NO_COLOR), null, 0, 0);
            sx += 22;
            for (int col : SWATCHES) {
                swatch(cc, p, sx, cy + 3, col, false, st.color() == col);
                final int cc2 = col;
                if (live) addHit(sx, cy + 3, 16, 16, () -> cfg.setColor(d, cc2), null, 0, 0);
                sx += 22;
            }
            cy += 26;
        }
        cc.text("Quality", cx, cy + 6, p.text, false);
        Preset[] ps = Preset.values();
        String[] ql = new String[4];
        for (int i = 0; i < 4; i++) ql[i] = ps[i].title;
        segmentedLive(cc, p, "q:" + d.id(), sliderX, cy + 1, Math.min(260, cwid - labelW), 20, ql, st.quality().ordinal(), live, i -> cfg.setQuality(d, ps[i]));
        cy += 26;

        cy += 6;
        drawPreview(cc, p, d, st, cx, cy, cwid, 56);
        cy += 56 + 8;

        int bw = 110;
        boolean mod = cfg.isModified(d);
        Canvas fc = mod ? cc : new AlphaCanvas(cc, 0.4f);
        button(fc, p, "rf:" + d.id(), x + w - 12 - bw, cy, bw, 20, "Reset feature", false, live && mod ? () -> cfg.resetFeature(d) : null);
        c.popClip();
    }

    private static float snap(float v) { return Math.round(v * 20f) / 20f; }

    // ----------------------------------------------------------------- appearance page

    private void drawAppearance(Canvas c, Palette p, int x, int y, int w, int h) {
        c.text("Appearance", x + 2, y + 2, p.text, false);
        c.text("How this settings screen looks and behaves", x + 2, y + 15, p.sub, false);
        scrollTarget = scrollShown = 0; contentHeight = 0; viewHeight = h;
        int cy = y + 38, cardW = w - 10;

        // Theme
        card(c, p, x, cy, cardW, 54);
        c.text("Theme", x + 14, cy + 10, p.text, false);
        c.text("Light or dark liquid glass", x + 14, cy + 24, p.sub, false);
        segmented(c, p, "theme", x + cardW - 14 - 160, cy + 15, 160, 24, new String[]{"Dark", "Light"}, cfg.theme().ordinal(),
                i -> cfg.setTheme(i == 0 ? Theme.DARK : Theme.LIGHT));
        cy += 54 + CARD_GAP;

        // Glass opacity
        card(c, p, x, cy, cardW, 54);
        c.text("Glass opacity", x + 14, cy + 10, p.text, false);
        c.text("How see-through the panel is", x + 14, cy + 24, p.sub, false);
        float o = cfg.glassOpacity();
        slider(c, p, "glassOp", x + cardW - 14 - 200, cy + 20, 150, (o - 0.15f) / 0.8f, true, n -> cfg.setGlassOpacity(snap((0.15f + (float) n * 0.8f) * 1f)));
        c.text(Math.round(o * 100) + "%", x + cardW - 14 - 40 + 10, cy + 22, p.sub, false);
        cy += 54 + CARD_GAP;

        // UI animations
        card(c, p, x, cy, cardW, 54);
        c.text("Interface animations", x + 14, cy + 10, p.text, false);
        c.text("Open/close, scrolling and hover transitions", x + 14, cy + 24, p.sub, false);
        toggle(c, p, "uiAnim", x + cardW - 14 - 30, cy + 19, cfg.uiAnimations());
        addHit(x + cardW - 14 - 38, cy + 12, 46, 30, () -> cfg.setUiAnimations(!cfg.uiAnimations()), null, 0, 0);
        cy += 54 + CARD_GAP;

        // Info
        card(c, p, x, cy, cardW, 70);
        c.text("Autosave", x + 14, cy + 10, p.text, false);
        c.text("Every change is applied instantly and saved automatically.", x + 14, cy + 24, p.sub, false);
        c.text("Settings file: config/vcraft-glass.json", x + 14, cy + 38, p.sub, false);
        c.text("Per-feature reset buttons appear on any feature you change.", x + 14, cy + 52, p.sub, false);
    }

    private void card(Canvas c, Palette p, int x, int y, int w, int h) {
        Painter.roundRect(c, x, y, w, h, 12, p.card);
        Painter.roundOutline(c, x, y, w, h, 12, Painter.argb(p.dark ? 0xFFFFFF : 0x000000, 0.12f), Painter.argb(p.dark ? 0xFFFFFF : 0x000000, 0.04f));
    }

    // ================================================================= widgets

    private void toggle(Canvas c, Palette p, String key, int x, int y, boolean on) {
        float a = smooth(key, on ? 1f : 0f, 18f);
        int w = 30, h = 16;
        int off = Painter.argb(p.dark ? 0xFFFFFF : 0x000000, p.dark ? 0.20f : 0.18f);
        Painter.roundRectV(c, x, y, w, h, 8, Easing.lerpColor(off, Painter.argb(p.accent, 0.95f), a), Easing.lerpColor(off, Painter.argb(p.accent2, 0.90f), a));
        Painter.roundOutline(c, x, y, w, h, 8, Painter.argb(0xFFFFFF, 0.35f), Painter.argb(0xFFFFFF, 0.08f));
        int kx = x + 2 + Math.round(a * (w - h));
        Painter.roundRect(c, kx, y + 2, 12, 12, 6, 0xFFFFFFFF);
        Painter.roundRectV(c, kx + 1, y + 3, 10, 5, 3, 0x66FFFFFF, 0x00FFFFFF);
    }

    private void slider(Canvas c, Palette p, String key, int x, int y, int w, float norm, boolean live, DoubleConsumer onNorm) {
        norm = clamp(norm, 0f, 1f);
        float a = smooth(key, norm, 24f);
        int th = 6, ty = y + 5;
        Painter.roundRect(c, x, ty, w, th, 3, p.track);
        int fw = Math.max(th, Math.round(a * w));
        Painter.roundRectV(c, x, ty, fw, th, 3, Painter.argb(p.accent, 0.95f), Painter.argb(p.accent2, 0.95f));
        boolean hv = inside(x - 4, y, w + 8, 16) || (dragging != null && dragging.dragX == x);
        int kx = x + Math.round(a * (w - 12));
        int ky = y + 2;
        if (hv) Painter.roundRect(c, kx - 2, ky - 2, 16, 16, 8, Painter.argb(p.accent, 0.22f));
        Painter.roundRect(c, kx, ky, 12, 12, 6, 0xFFFFFFFF);
        Painter.roundRectV(c, kx + 1, ky + 1, 10, 5, 3, 0x70FFFFFF, 0x00FFFFFF);
        Painter.roundOutline(c, kx, ky, 12, 12, 6, Painter.argb(p.accent, 0.8f), Painter.argb(p.accent, 0.3f));
        if (live) addHit(x - 4, y - 2, w + 8, 20, null, onNorm, x + 6, Math.max(1, w - 12));
    }

    private void button(Canvas c, Palette p, String key, int x, int y, int w, int h, String label, boolean danger, Runnable click) {
        boolean armed = key.equals("resetAll") && time - armedAt < 3f;
        boolean hv = inside(x, y, w, h);
        float a = smooth("btn:" + key, hv ? 1f : 0f, 18f);
        int base = danger ? p.danger : p.accent;
        float armA = armed ? 0.55f : 0f;
        Painter.roundRectV(c, x, y, w, h, h / 2 > 10 ? 10 : h / 2, Painter.argb(base, 0.16f + 0.18f * a + armA), Painter.argb(base, 0.08f + 0.12f * a + armA));
        Painter.roundOutline(c, x, y, w, h, h / 2 > 10 ? 10 : h / 2, Painter.argb(base, 0.55f + 0.3f * a), Painter.argb(base, 0.18f));
        String s = armed ? "Click again to confirm" : label;
        c.text(s, x + (w - c.textWidth(s)) / 2, y + (h - 8) / 2, danger ? Easing.lerpColor(p.text, 0xFF000000 | p.danger, 0.4f + armA) : p.text, false);
        if (click != null) addHit(x, y, w, h, click, null, 0, 0);
    }

    private void segmented(Canvas c, Palette p, String key, int x, int y, int w, int h, String[] labels, int sel, java.util.function.IntConsumer onSelect) {
        segmentedLive(c, p, key, x, y, w, h, labels, sel, true, onSelect);
    }

    private void segmentedLive(Canvas c, Palette p, String key, int x, int y, int w, int h, String[] labels, int sel, boolean live, java.util.function.IntConsumer onSelect) {
        Painter.roundRect(c, x, y, w, h, h / 2, p.track);
        Painter.roundOutline(c, x, y, w, h, h / 2, Painter.argb(p.dark ? 0xFFFFFF : 0x000000, 0.12f), Painter.argb(p.dark ? 0xFFFFFF : 0x000000, 0.04f));
        int n = labels.length, sw = (w - 4) / n;
        // sliding thumb
        float target = sel < 0 ? 0f : sel;
        float pos = smooth("seg:" + key, target, 16f);
        float vis = smooth("segv:" + key, sel < 0 ? 0f : 1f, 14f);
        if (vis > 0.01f) {
            int tx = x + 2 + Math.round(pos * sw);
            Painter.roundRectV(c, tx, y + 2, sw, h - 4, (h - 4) / 2, Painter.argb(p.accent, 0.85f * vis), Painter.argb(p.accent2, 0.75f * vis));
            Painter.roundRectV(c, tx + 2, y + 3, sw - 4, Math.max(2, (h - 4) / 2 - 1), Math.max(1, (h - 4) / 4), Painter.argb(0xFFFFFF, 0.30f * vis), Painter.argb(0xFFFFFF, 0f));
        }
        for (int i = 0; i < n; i++) {
            int bx = x + 2 + i * sw;
            boolean hv = inside(bx, y, sw, h);
            int col = i == sel ? 0xFFFFFFFF : (hv ? p.text : p.sub);
            c.text(labels[i], bx + (sw - c.textWidth(labels[i])) / 2, y + (h - 8) / 2, col, false);
            final int idx = i;
            if (live) addHit(bx, y, sw, h, () -> onSelect.accept(idx), null, 0, 0);
        }
    }

    private void swatch(Canvas c, Palette p, int x, int y, int rgb, boolean none, boolean selected) {
        if (selected) Painter.roundRect(c, x - 2, y - 2, 20, 20, 10, Painter.argb(p.accent, 0.55f));
        if (none) {
            Painter.roundRect(c, x, y, 16, 16, 8, p.track);
            c.text("A", x + 5, y + 4, p.text, false);
        } else {
            Painter.roundRect(c, x, y, 16, 16, 8, 0xFF000000 | rgb);
            Painter.roundRectV(c, x + 2, y + 1, 12, 6, 3, 0x66FFFFFF, 0x00FFFFFF);
        }
        Painter.roundOutline(c, x, y, 16, 16, 8, Painter.argb(0xFFFFFF, 0.45f), Painter.argb(0xFFFFFF, 0.10f));
    }

    private void chevron(Canvas c, Palette p, int cx, int cy, float open) {
        int col = p.sub;
        boolean up = open > 0.5f;
        for (int i = 0; i < 4; i++) {
            int dy = up ? 2 - i : i - 1;
            c.fill(cx - 4 + i, cy + dy, cx - 3 + i, cy + dy + 1, col);
            c.fill(cx + 3 - i, cy + dy, cx + 4 - i, cy + dy + 1, col);
        }
    }

    // ----------------------------------------------------------------- live preview

    /** Draws a small animated demo driven by the feature's *current* settings, so edits are visible instantly. */
    private void drawPreview(Canvas c, Palette p, FeatureDef d, FeatureState st, int x, int y, int w, int h) {
        Painter.roundRectV(c, x, y, w, h, 10, Painter.argb(0x000000, p.dark ? 0.35f : 0.22f), Painter.argb(0x000000, p.dark ? 0.15f : 0.08f));
        Painter.roundOutline(c, x, y, w, h, 10, Painter.argb(0xFFFFFF, 0.10f), Painter.argb(0xFFFFFF, 0.03f));
        c.pushClip(x + 1, y + 1, x + w - 1, y + h - 1);
        boolean on = st.enabled();
        float alphaMul = on ? 1f : 0.25f;
        float speed = d.has(Param.SPEED) ? st.get(Param.SPEED) : 1f;
        float dur = d.has(Param.DURATION) ? st.get(Param.DURATION) : 1f;
        float inten = d.has(Param.INTENSITY) ? st.get(Param.INTENSITY) : 1f;
        float size = d.has(Param.SIZE) ? st.get(Param.SIZE) : 1f;
        float opa = d.has(Param.OPACITY) ? st.get(Param.OPACITY) : 1f;
        int qual = st.quality().ordinal();
        float qmul = st.quality().intensity;
        int base = st.color() != FeatureState.NO_COLOR ? st.color() : Painter.hsv(d.index() * 47f, 0.55f, 1f);
        int cxm = x + w / 2, cym = y + h / 2;
        float t = time;

        if (d.category() == Category.ANIM_UI && d.params().isEmpty()) {
            // hotbar wrap: selection glides 1..9 then wraps
            int slot = 20, gap = 3, n = 9, totalW = n * slot + (n - 1) * gap, sx = cxm - totalW / 2, sy = cym - slot / 2;
            for (int i = 0; i < n; i++) {
                Painter.roundRect(c, sx + i * (slot + gap), sy, slot, slot, 4, Painter.mulAlpha(Painter.argb(0xFFFFFF, 0.12f), alphaMul));
            }
            float phase = (t * 1.2f) % n;
            int i0 = (int) phase;
            float fr = Easing.inOutCubic(Math.min(1f, (phase - i0) * 3f));
            float a = i0 + fr;
            int sxp = sx + Math.round(a * (slot + gap));
            Painter.roundRectV(c, sxp - 1, sy - 1, slot + 2, slot + 2, 5, Painter.argb(p.accent, 0.8f * alphaMul), Painter.argb(p.accent2, 0.6f * alphaMul));
        } else if (d.category() == Category.ANIM_UI) {
            // bouncing / wiggling item tile
            float period = 1.6f / speed, ph = (t % period) / period;
            float pulse = Math.max(0f, 1f - ph / Math.min(0.9f, 0.45f * dur));
            float bob = (float) Math.sin(ph * Math.PI * 2) * 3f * inten;
            float bounce = Easing.outBack(Math.min(1f, ph * 2.2f / Math.max(0.25f, dur)));
            int s = Math.round(20 + 6 * pulse * inten + 4 * (bounce - 1f));
            int ox = Math.round((float) Math.sin(t * speed * 9f) * 3f * pulse * inten);
            int bx = cxm - s / 2 + ox, by = cym - s / 2 - Math.round(bob);
            Painter.roundRectV(c, bx, by, s, s, 5, Painter.argb(base, 0.85f * alphaMul), Painter.argb(p.accent2, 0.75f * alphaMul));
            Painter.roundOutline(c, bx, by, s, s, 5, Painter.argb(0xFFFFFF, 0.6f * alphaMul), Painter.argb(0xFFFFFF, 0.1f * alphaMul));
            c.fill(bx + 4, by + 3, bx + s - 4, by + 5, Painter.argb(0xFFFFFF, 0.35f * alphaMul));
        } else if (!d.has(Param.SPEED) && d.has(Param.DURATION)) {
            // trail: a head travels across, leaving a fading dotted trail
            float period = 2.0f, ph = (t % period) / period;
            int n = Math.min(40, Math.max(1, Math.round(16 * inten * qmul)));
            float headX = x + 14 + ph * (w - 28);
            float len = 60f * dur;
            for (int i = 0; i < n; i++) {
                float f = (i + 1f) / n;
                float tx = headX - f * len;
                if (tx < x + 4) continue;
                float jitter = (float) Math.sin(i * 12.9898f) * 3f;
                float alpha = (1f - f) * opa * alphaMul;
                int s = Math.max(1, Math.round((4f - 2.5f * f) * size));
                int a = Painter.argb(base, alpha);
                c.fill(Math.round(tx), Math.round(cym + jitter) - s / 2, Math.round(tx) + s, Math.round(cym + jitter) + s - s / 2, a);
            }
            int hs = Math.max(3, Math.round(5 * size));
            c.fill(Math.round(headX) - hs / 2, cym - hs / 2, Math.round(headX) + hs - hs / 2, cym + hs - hs / 2, Painter.argb(0xFFFFFF, 0.95f * alphaMul));
        } else if (d.id().startsWith("flat_")) {
            // flat sprite flying across
            float period = 1.8f / speed, ph = (t % period) / period;
            int ax = x + 10 + Math.round(ph * (w - 40)), ay = cym + Math.round((float) Math.sin(ph * 6.28f) * 6f);
            c.fill(ax, ay - 1, ax + 18, ay + 1, Painter.argb(0xC8A06A, alphaMul));
            c.fill(ax + 18, ay - 3, ax + 21, ay + 3, Painter.argb(0xE8E8E8, alphaMul));
            c.fill(ax - 3, ay - 3, ax, ay + 3, Painter.argb(0xFFFFFF, 0.8f * alphaMul));
        } else {
            // radial particle burst, restarting continuously
            float period = 1.9f / speed, ph = (t % period) / period;
            int n = Math.min(64, Math.max(1, Math.round(18 * inten * qmul)));
            float life = Math.min(1f, 0.35f + 0.5f * dur);
            if (qual == 0) n = Math.max(1, n * 2 / 3);
            float maxR = Math.min(h * 0.46f, 24f) * (0.7f + 0.3f * Math.min(size, 2f)) * (0.6f + 0.4f * dur);
            for (int i = 0; i < n; i++) {
                double ang = (i * 2.399963) + (i % 3) * 0.4;
                float v = 0.45f + 0.55f * (((i * 7919) % 100) / 100f);
                float pr = ph / life;
                if (pr > 1f) continue;
                float e = Easing.outCubic(pr);
                int px2 = cxm + Math.round((float) Math.cos(ang) * maxR * v * e * 1.9f);
                int py2 = cym + Math.round((float) Math.sin(ang) * maxR * v * e);
                int s = Math.max(1, Math.round((3.2f - 2f * pr) * size));
                c.fill(px2 - s / 2, py2 - s / 2, px2 - s / 2 + s, py2 - s / 2 + s, Painter.argb(base, (1f - pr) * opa * alphaMul));
            }
            int core = Math.round(4 * size * (1f - Math.min(1f, ph * 3f)));
            if (core > 0) c.fill(cxm - core, cym - core, cxm + core, cym + core, Painter.argb(0xFFFFFF, 0.8f * opa * alphaMul * (1f - Math.min(1f, ph * 3f))));
        }
        if (!on) {
            String s = "Disabled";
            c.text(s, cxm - c.textWidth(s) / 2, cym - 4, p.sub, false);
        }
        c.text("Preview", x + 8, y + 6, Painter.mulAlpha(p.sub, 0.8f), false);
        c.popClip();
    }

    // ================================================================= helpers

    private boolean inside(int x, int y, int w, int h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h && mouseY >= clipTop && mouseY < clipBottom
                && !closing;
    }

    private void addHit(int x, int y, int w, int h, Runnable click, DoubleConsumer drag, int dragX, int dragW) {
        // trim to the visible list area so scrolled-out content is not clickable
        int y1 = Math.max(y, clipTop), y2 = Math.min(y + h, clipBottom);
        if (y2 <= y1) return;
        nextHits.add(new Hit(x, y1, w, y2 - y1, click, drag, dragX, dragW));
    }

    private float smooth(String key, float target, float sharpness) {
        Float cur = anim.get(key);
        if (cur == null || !cfg.uiAnimations()) { anim.put(key, target); return target; }
        float v = Easing.damp(cur, target, sharpness, lastDtVal);
        if (Math.abs(v - target) < 0.002f) v = target;
        anim.put(key, v);
        return v;
    }

    /** Must be called by the host once per frame before {@link #render}. */
    public void beginFrame(float dt) { lastDtVal = Math.max(0.001f, Math.min(dt, 0.1f)); }

    private static float clamp(float v, float lo, float hi) { return v < lo ? lo : Math.min(v, hi); }

    private static void gradientRect(Canvas c, int x, int y, int w, int h, int top, int bottom) {
        int strips = Math.max(1, Math.min(48, h / 8));
        for (int i = 0; i < strips; i++) {
            int y1 = y + h * i / strips, y2 = y + h * (i + 1) / strips;
            c.fill(x, y1, x + w, y2, Easing.lerpColor(top, bottom, (i + 0.5f) / strips));
        }
    }

    /** Decorator multiplying every alpha by a constant (used for open/close fade and expand fade). */
    private static final class AlphaCanvas implements Canvas {
        private final Canvas d;
        private final float m;
        AlphaCanvas(Canvas d, float m) { this.d = d; this.m = m; }
        public void fill(int x1, int y1, int x2, int y2, int argb) { d.fill(x1, y1, x2, y2, Painter.mulAlpha(argb, m)); }
        public void text(String s, int x, int y, int argb, boolean shadow) { d.text(s, x, y, Painter.mulAlpha(argb, m), shadow); }
        public int textWidth(String s) { return d.textWidth(s); }
        public int fontHeight() { return d.fontHeight(); }
        public void pushClip(int a, int b, int c, int e) { d.pushClip(a, b, c, e); }
        public void popClip() { d.popClip(); }
    }
}
