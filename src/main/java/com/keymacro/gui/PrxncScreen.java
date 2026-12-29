package com.keymacro.gui;

import com.keymacro.KeyUtil;
import com.keymacro.Macro;
import com.keymacro.MacroConfig;
import com.keymacro.MacroEngine;
import com.keymacro.MacroMode;
import com.keymacro.Step;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

/** Das ganze Menü: Rail links (Makros / Einstellungen), Inhalt rechts, Header oben, Footer unten. */
public class PrxncScreen extends Screen {
    private static final int MARGIN = 12;
    private static final int HEADER_H = 38;
    private static final int FOOTER_H = 28;
    private static final int RAIL_W = 104;
    private static final int ROW_H = 34;
    private static final int GAP = 6;
    private static final int STEP_H = 24;

    private record Hit(int x, int y, int w, int h, Runnable action) {
        boolean contains(int px, int py) {
            return px >= x && px < x + w && py >= y && py < y + h;
        }
    }

    private record BoxRect(EditBox box, int x, int y, int w, int h) {}

    private final Screen parent;
    private final List<Hit> hits = new ArrayList<>();
    private final List<BoxRect> boxes = new ArrayList<>();

    private int tab = 0;      // 0 = Makros, 1 = Editor, 2 = Einstellungen
    private int sub = 0;      // Editor: 0 = Allgemein, 1 = Sequenz, 2 = Limits
    private Macro editing;
    private int listScroll = 0;
    private int stepScroll = 0;

    private IntConsumer listenTarget;
    private boolean armed;
    private Runnable pending;
    private boolean wasDown;
    private int mx, my;

    private int wx, wy, ww, wh, cx, cy, cw, ch;

    public PrxncScreen(Screen parent) {
        super(Component.literal("Prxnc Mod"));
        this.parent = parent;
    }

    // ------------------------------------------------------------------ Aufbau

    @Override
    protected void init() {
        ww = Math.min(this.width - 16, 540);
        wh = Math.min(this.height - 16, 320);
        wx = (this.width - ww) / 2;
        wy = (this.height - wh) / 2;
        cx = wx + RAIL_W;
        cy = wy + HEADER_H;
        cw = ww - RAIL_W;
        ch = wh - HEADER_H - FOOTER_H;
        boxes.clear();
        if (tab == 1 && editing != null) buildEditorWidgets();
    }

    private EditBox addBox(int x, int y, int w, String value, int maxLen, boolean digits,
                           java.util.function.Consumer<String> onChange, String hint) {
        EditBox b = new EditBox(this.font, x + 5, y + 1, w - 10, 16, Component.literal(""));
        b.setBordered(false);
        b.setMaxLength(maxLen);
        b.setTextColor(Theme.TEXT);
        if (digits) b.setFilter(s -> s.matches("\\d*"));
        if (hint != null) b.setHint(Component.literal(hint).withStyle(ChatFormatting.DARK_GRAY));
        b.setValue(value);
        b.setResponder(onChange);
        addRenderableWidget(b);
        boxes.add(new BoxRect(b, x, y, w, 18));
        return b;
    }

    private static int num(String s) {
        try {
            return s.isEmpty() ? 0 : Math.min(Integer.parseInt(s), 999999);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private int colW() {
        return (cw - MARGIN * 3) / 2;
    }

    private int editorTop() {
        return cy + MARGIN + 28;
    }

    private int stepRows() {
        int availH = (cy + ch - MARGIN) - (editorTop() + 10) - 26;
        return Math.max(1, availH / STEP_H);
    }

    private void buildEditorWidgets() {
        Macro m = editing;
        int top = editorTop();
        int lx = cx + MARGIN;
        int rx = lx + colW() + MARGIN;
        int cwid = colW();

        if (sub == 0) {
            addBox(lx, top + 10, cwid, m.name, 24, false, s -> m.name = s.isBlank() ? "Makro" : s, null);
            addBox(rx, top + ROW_H + 10, cwid - 60, m.requireItem, 40, false,
                s -> m.requireItem = s.trim(), "minecraft:mace");
        } else if (sub == 1) {
            int rows = stepRows();
            int w = cw - MARGIN * 2;
            int delayX = lx + 16 + 156;
            for (int i = 0; i < rows; i++) {
                int idx = stepScroll + i;
                if (idx >= m.steps.size()) break;
                Step st = m.steps.get(idx);
                int y = top + 10 + i * STEP_H;
                addBox(delayX, y, 58, Integer.toString(st.delayMs), 6, true, s -> st.delayMs = num(s), null);
            }
        } else {
            int lx2 = lx;
            int w = colW();
            addBox(lx2, top + 10, w, Integer.toString(m.holdMs), 5, true, s -> m.holdMs = num(s), null);
            addBox(rx, top + 10, w, Integer.toString(m.jitterMs), 5, true, s -> m.jitterMs = num(s), null);
            addBox(lx2, top + ROW_H + 10, w, Integer.toString(m.maxRepeats), 6, true, s -> m.maxRepeats = num(s), null);
            addBox(rx, top + ROW_H + 10, w, Integer.toString(m.maxSeconds), 6, true, s -> m.maxSeconds = num(s), null);
        }
    }

    // ------------------------------------------------------------------ Logik pro Tick

    @Override
    public void tick() {
        if (pending != null) {
            Runnable r = pending;
            pending = null;
            r.run();
        }
        if (listenTarget != null) {
            if (!armed) {
                if (!KeyUtil.anyDown()) armed = true;
                return;
            }
            int c = KeyUtil.pollPressed();
            if (c != KeyUtil.NOTHING_PRESSED) {
                IntConsumer t = listenTarget;
                listenTarget = null;
                t.accept(c);
                MacroConfig.save();
            }
        }
    }

    @Override
    public void onClose() {
        if (listenTarget != null) { // ESC bricht nur das Belegen ab
            listenTarget = null;
            return;
        }
        MacroConfig.save();
        this.minecraft.setScreen(parent);
    }

    private void listen(IntConsumer target) {
        listenTarget = target;
        armed = false;
    }

    private void go(int newTab, Macro m) {
        MacroConfig.save();
        tab = newTab;
        editing = m;
        sub = 0;
        stepScroll = 0;
        listenTarget = null;
        rebuildWidgets();
    }

    // ------------------------------------------------------------------ Zeichen-Helfer

    private boolean hover(int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void box(GuiGraphics g, int x, int y, int w, int h, int fill, int border) {
        g.fill(x + 1, y, x + w - 1, y + h, border);
        g.fill(x, y + 1, x + w, y + h - 1, border);
        g.fill(x + 2, y + 1, x + w - 2, y + h - 1, fill);
        g.fill(x + 1, y + 2, x + w - 1, y + h - 2, fill);
    }

    private void text(GuiGraphics g, String s, int x, int y, int color) {
        g.drawString(this.font, s, x, y, color, false);
    }

    private void label(GuiGraphics g, String s, int x, int y) {
        text(g, s, x, y, Theme.DIM);
    }

    private String trim(String s, int maxPx) {
        if (this.font.width(s) <= maxPx) return s;
        while (s.length() > 1 && this.font.width(s + "..") > maxPx) s = s.substring(0, s.length() - 1);
        return s + "..";
    }

    private void button(GuiGraphics g, int x, int y, int w, int h, String label, boolean primary, Runnable r) {
        boolean hv = hover(x, y, w, h);
        int bg = primary ? (hv ? Theme.bright() : Theme.accent()) : (hv ? Theme.HOVER : Theme.SURFACE2);
        box(g, x, y, w, h, bg, primary ? bg : Theme.BORDER);
        int tc = primary ? Theme.ON_ACCENT : Theme.TEXT;
        g.drawString(this.font, label, x + (w - this.font.width(label)) / 2, y + (h - 8) / 2, tc, false);
        hits.add(new Hit(x, y, w, h, r));
    }

    private void toggle(GuiGraphics g, int x, int y, boolean on, Runnable r) {
        box(g, x, y, 26, 14, on ? Theme.accent() : Theme.SURFACE2, on ? Theme.accent() : Theme.BORDER);
        int kx = on ? x + 14 : x + 2;
        g.fill(kx, y + 2, kx + 10, y + 12, on ? Theme.ON_ACCENT : Theme.SOFT);
        hits.add(new Hit(x, y, 26, 14, r));
    }

    private void keyButton(GuiGraphics g, int x, int y, int w, int code, IntConsumer setter, int id) {
        boolean listening = listenTarget != null && currentListenId == id;
        boolean hv = hover(x, y, w, 18);
        box(g, x, y, w, 18, hv ? Theme.HOVER : Theme.SURFACE2, listening ? Theme.GOLD : Theme.BORDER);
        String s = listening ? "Taste drücken..." : KeyUtil.name(code);
        g.drawString(this.font, trim(s, w - 8), x + (w - this.font.width(trim(s, w - 8))) / 2, y + 5,
            listening ? Theme.GOLD : Theme.TEXT, false);
        hits.add(new Hit(x, y, w, 18, () -> {
            currentListenId = id;
            listen(setter);
        }));
    }

    private int currentListenId = 0;

    // ------------------------------------------------------------------ Hintergrund (Rahmen, Flächen, Eingabefelder)

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        mx = mouseX;
        my = mouseY;
        g.fill(wx - 1, wy - 1, wx + ww + 1, wy + wh + 1, Theme.BORDER_DIM);
        g.fill(wx, wy, wx + ww, wy + wh, Theme.FRAME);
        g.fill(wx, wy, wx + ww, wy + HEADER_H, Theme.HEADER);
        g.fill(wx, wy + HEADER_H - 1, wx + ww, wy + HEADER_H, Theme.BORDER_DIM);
        g.fill(wx, wy + HEADER_H, wx + RAIL_W, wy + wh - FOOTER_H, Theme.RAIL);
        g.fill(wx + RAIL_W - 1, wy + HEADER_H, wx + RAIL_W, wy + wh - FOOTER_H, Theme.BORDER_DIM);
        g.fill(wx, wy + wh - FOOTER_H, wx + ww, wy + wh, Theme.FOOTER);
        g.fill(wx, wy + wh - FOOTER_H, wx + ww, wy + wh - FOOTER_H + 1, Theme.BORDER_DIM);

        for (BoxRect b : boxes) {
            boolean focus = b.box().isFocused();
            box(g, b.x(), b.y(), b.w(), b.h(), Theme.SURFACE, focus ? Theme.accent() : Theme.BORDER);
        }
    }

    // ------------------------------------------------------------------ Vordergrund

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        mx = mouseX;
        my = mouseY;
        hits.clear();
        super.render(g, mouseX, mouseY, partialTick);

        drawHeader(g);
        drawRail(g);
        if (tab == 0) drawMacroList(g);
        else if (tab == 1 && editing != null) drawEditor(g);
        else if (tab == 2) drawSettings(g);
        drawFooter(g);

        boolean down = GLFW.glfwGetMouseButton(GLFW.glfwGetCurrentContext(), GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        if (down && !wasDown && listenTarget == null) {
            for (int i = hits.size() - 1; i >= 0; i--) {
                if (hits.get(i).contains(mx, my)) {
                    pending = hits.get(i).action();
                    break;
                }
            }
        }
        wasDown = down;
    }

    private void drawHeader(GuiGraphics g) {
        int lx = wx + MARGIN;
        int ly = wy + 8;
        box(g, lx, ly, 22, 22, Theme.accent(), Theme.accent());
        g.drawString(this.font, "P", lx + 11 - this.font.width("P") / 2, ly + 7, Theme.ON_ACCENT, false);
        g.drawString(this.font, Component.literal("Prxnc Mod").withStyle(ChatFormatting.BOLD), lx + 30, wy + 9, Theme.TEXT, false);
        text(g, "Tasten-Makros & Sequenzen", lx + 30, wy + 21, Theme.DIM);
        int x = wx + ww - MARGIN - 20;
        button(g, x, wy + 9, 20, 20, "X", false, this::onClose);
    }

    private void drawRail(GuiGraphics g) {
        int x = wx + 8;
        int y = wy + HEADER_H + 10;
        label(g, "MENÜ", x + 4, y);
        y += 14;
        railItem(g, x, y, "Makros", tab == 0 || tab == 1, () -> go(0, null));
        railItem(g, x, y + 28, "Einstellungen", tab == 2, () -> go(2, null));
        label(g, "v1.1", x + 4, wy + wh - FOOTER_H - 14);
    }

    private void railItem(GuiGraphics g, int x, int y, String s, boolean active, Runnable r) {
        int w = RAIL_W - 16;
        boolean hv = hover(x, y, w, 24);
        if (active) {
            box(g, x, y, w, 24, Theme.tint(0x33), Theme.tint(0x55));
            g.fill(x, y + 4, x + 2, y + 20, Theme.accent());
        } else if (hv) {
            box(g, x, y, w, 24, Theme.HOVER, Theme.HOVER);
        }
        text(g, s, x + 10, y + 8, active ? Theme.TEXT : Theme.SOFT);
        hits.add(new Hit(x, y, w, 24, r));
    }

    private void drawFooter(GuiGraphics g) {
        MacroConfig cfg = MacroConfig.get();
        int y = wy + wh - FOOTER_H + 10;
        String left = cfg.macros.size() + " Makros  |  " + (cfg.globalEnabled ? "Alle AN" : "Alle AUS");
        text(g, left, wx + MARGIN, y, cfg.globalEnabled ? Theme.SOFT : Theme.RED);
        String right = "Rechte Shift = Menü  |  Esc = Schließen";
        text(g, right, wx + ww - MARGIN - this.font.width(right), y, Theme.DIM);
    }

    // ------------------------------------------------------------------ Tab: Makro-Liste

    private String summary(Macro m) {
        StringBuilder sb = new StringBuilder();
        sb.append(m.mode == MacroMode.AUTO ? "Auto" : KeyUtil.name(m.trigger)).append(" > ");
        int n = Math.min(4, m.steps.size());
        for (int i = 0; i < n; i++) {
            if (i > 0) sb.append(", ");
            sb.append(KeyUtil.name(m.steps.get(i).key));
        }
        if (m.steps.size() > n) sb.append(" +").append(m.steps.size() - n);
        if (m.requireItem != null && !m.requireItem.isBlank()) {
            sb.append("  |  Hotbar: ").append(MacroEngine.shortName(m.requireItem));
        }
        return sb.toString();
    }

    private void drawMacroList(GuiGraphics g) {
        MacroConfig cfg = MacroConfig.get();
        List<Macro> ms = cfg.macros;
        int x = cx + MARGIN;
        int y = cy + MARGIN;
        int w = cw - MARGIN * 2;

        label(g, "MAKROS", x, y + 5);
        button(g, x + w - 92, y, 92, 18, "+ Neues Makro", true, () -> {
            Macro m = new Macro();
            m.steps.add(new Step(-100, 100));
            ms.add(m);
            MacroConfig.save();
            go(1, m);
        });
        int rows = Math.max(1, (ch - MARGIN * 2 - 24) / (ROW_H + GAP));
        int maxScroll = Math.max(0, ms.size() - rows);
        if (listScroll > maxScroll) listScroll = maxScroll;
        button(g, x + w - 92 - 22, y, 18, 18, "^", false, () -> listScroll = Math.max(0, listScroll - 1));
        button(g, x + w - 92 - 44, y, 18, 18, "v", false, () -> listScroll = Math.min(maxScroll, listScroll + 1));

        int ly = y + 17 + GAP + 2;
        if (ms.isEmpty()) {
            String s = "Noch keine Makros. Klicke auf \"+ Neues Makro\".";
            text(g, s, x + (w - this.font.width(s)) / 2, ly + 30, Theme.DIM);
        }
        for (int i = 0; i < rows; i++) {
            int idx = listScroll + i;
            if (idx >= ms.size()) break;
            Macro m = ms.get(idx);
            int ry = ly + i * (ROW_H + GAP);
            boolean hv = hover(x, ry, w, ROW_H);
            boolean active = m.enabled && MacroEngine.conditionMet(minecraft, m);
            box(g, x, ry, w, ROW_H, hv ? Theme.HOVER : Theme.SURFACE, Theme.BORDER);
            g.fill(x + 1, ry + 4, x + 3, ry + ROW_H - 4, active ? Theme.accent() : Theme.BORDER);
            text(g, trim(m.name, w - 110), x + 12, ry + 7, Theme.TEXT);
            text(g, trim(summary(m), w - 110), x + 12, ry + 20, Theme.DIM);
            hits.add(new Hit(x, ry, w, ROW_H, () -> go(1, m)));
            toggle(g, x + w - 26 - 30, ry + 10, m.enabled, () -> {
                m.enabled = !m.enabled;
                MacroConfig.save();
            });
            button(g, x + w - 24, ry + 8, 18, 18, "x", false, () -> {
                ms.remove(m);
                MacroConfig.save();
            });
        }
    }

    // ------------------------------------------------------------------ Tab: Editor

    private void drawEditor(GuiGraphics g) {
        Macro m = editing;
        int lx = cx + MARGIN;
        int y0 = cy + MARGIN;
        int top = editorTop();
        int cwid = colW();
        int rx = lx + cwid + MARGIN;

        button(g, lx, y0, 62, 18, "< Zurück", false, () -> go(0, null));
        String[] subs = {"Allgemein", "Sequenz", "Timing & Limits"};
        int sx = lx + 70;
        for (int i = 0; i < subs.length; i++) {
            final int idx = i;
            int sw = this.font.width(subs[i]) + 18;
            boolean act = sub == i;
            boolean hv = hover(sx, y0, sw, 18);
            box(g, sx, y0, sw, 18, act ? Theme.tint(0x33) : (hv ? Theme.HOVER : Theme.SURFACE),
                act ? Theme.accent() : Theme.BORDER);
            text(g, subs[i], sx + 9, y0 + 5, act ? Theme.TEXT : Theme.SOFT);
            hits.add(new Hit(sx, y0, sw, 18, () -> {
                if (sub != idx) {
                    MacroConfig.save();
                    sub = idx;
                    rebuildWidgets();
                }
            }));
            sx += sw + 4;
        }

        if (sub == 0) {
            label(g, "NAME", lx, top);
            label(g, "AUSLÖSER-TASTE", lx, top + ROW_H);
            keyButton(g, lx, top + ROW_H + 10, cwid, m.trigger, c -> m.trigger = c, 1);
            label(g, "MODUS", lx, top + ROW_H * 2);
            button(g, lx, top + ROW_H * 2 + 10, cwid, 18, m.mode.label, false, () -> m.mode = m.mode.next());
            text(g, trim(m.mode.help, cwid), lx, top + ROW_H * 2 + 31, Theme.DIM);

            label(g, "MAKRO AN/AUS MIT TASTE", rx, top);
            keyButton(g, rx, top + 10, cwid, m.switchKey, c -> m.switchKey = c, 2);
            label(g, "NUR AKTIV MIT ITEM IN DER HOTBAR", rx, top + ROW_H);
            button(g, rx + cwid - 56, top + ROW_H + 10, 34, 18, "Mace", false, () -> {
                m.requireItem = "minecraft:mace";
                rebuildWidgets();
            });
            button(g, rx + cwid - 20, top + ROW_H + 10, 20, 18, "x", false, () -> {
                m.requireItem = "";
                rebuildWidgets();
            });
            label(g, "ORIGINAL-TASTE SPERREN", rx, top + ROW_H * 2);
            toggle(g, rx + cwid - 26, top + ROW_H * 2 + 12, m.blockOriginal, () -> m.blockOriginal = !m.blockOriginal);
            text(g, trim("Z. B. Q wirft dann kein Item mehr", cwid - 34), rx, top + ROW_H * 2 + 14, Theme.DIM);
        } else if (sub == 1) {
            drawSequence(g, m, lx, top);
        } else {
            label(g, "HALTEZEIT PRO TASTE (MS)", lx, top);
            label(g, "ZUFALL +/- (MS)", rx, top);
            label(g, "MAX. DURCHLÄUFE (0 = UNBEGRENZT)", lx, top + ROW_H);
            label(g, "MAX. DAUER IN SEK. (0 = UNBEGRENZT)", rx, top + ROW_H);
            text(g, "Kürzester Abstand: 1 Tick = 50 ms (max. 20 Schritte pro Sekunde).", lx, top + ROW_H * 2 + 2, Theme.DIM);
        }
    }

    private void drawSequence(GuiGraphics g, Macro m, int lx, int top) {
        int w = cw - MARGIN * 2;
        int rows = stepRows();
        int maxScroll = Math.max(0, m.steps.size() - rows);
        if (stepScroll > maxScroll) stepScroll = maxScroll;

        label(g, "#", lx, top);
        label(g, "TASTE / MAUSTASTE", lx + 16, top);
        label(g, "DELAY DANACH (MS)", lx + 16 + 156, top);

        for (int i = 0; i < rows; i++) {
            int idx = stepScroll + i;
            if (idx >= m.steps.size()) break;
            Step st = m.steps.get(idx);
            int y = top + 10 + i * STEP_H;
            text(g, Integer.toString(idx + 1), lx, y + 5, Theme.SOFT);
            keyButton(g, lx + 16, y, 150, st.key, c -> st.key = c, 100 + idx);
            text(g, "ms", lx + 16 + 156 + 62, y + 5, Theme.DIM);
            int bx = lx + w - 60;
            button(g, bx, y, 18, 18, "^", false, () -> {
                if (idx > 0) {
                    m.steps.remove(idx);
                    m.steps.add(idx - 1, st);
                    rebuildWidgets();
                }
            });
            button(g, bx + 20, y, 18, 18, "v", false, () -> {
                if (idx < m.steps.size() - 1) {
                    m.steps.remove(idx);
                    m.steps.add(idx + 1, st);
                    rebuildWidgets();
                }
            });
            button(g, bx + 40, y, 18, 18, "x", false, () -> {
                if (m.steps.size() > 1) {
                    m.steps.remove(idx);
                    rebuildWidgets();
                }
            });
        }

        int by = cy + ch - MARGIN - 18;
        button(g, lx, by, 90, 18, "+ Schritt", true, () -> {
            if (m.steps.size() < 64) {
                int last = m.steps.isEmpty() ? 100 : m.steps.get(m.steps.size() - 1).delayMs;
                m.steps.add(new Step(-100, last));
                stepScroll = Math.max(0, m.steps.size() - stepRows());
                rebuildWidgets();
            }
        });
        if (m.steps.size() > rows) {
            String info = "Schritt " + (stepScroll + 1) + "-" + Math.min(m.steps.size(), stepScroll + rows)
                + " von " + m.steps.size();
            text(g, info, lx + 100, by + 5, Theme.DIM);
            button(g, lx + w - 40, by, 18, 18, "^", false, () -> {
                stepScroll = Math.max(0, stepScroll - 1);
                rebuildWidgets();
            });
            button(g, lx + w - 20, by, 18, 18, "v", false, () -> {
                stepScroll = Math.min(maxScroll, stepScroll + 1);
                rebuildWidgets();
            });
        } else {
            text(g, "Sequenz: Schritt 1, dann Delay, dann Schritt 2 ...", lx + 100, by + 5, Theme.DIM);
        }
    }

    // ------------------------------------------------------------------ Tab: Einstellungen

    private void drawSettings(GuiGraphics g) {
        MacroConfig cfg = MacroConfig.get();
        int x = cx + MARGIN;
        int y = cy + MARGIN;
        int w = cw - MARGIN * 2;

        label(g, "DESIGN", x, y);
        int sw = 24;
        for (int i = 0; i < Theme.ACCENTS.length; i++) {
            final int idx = i;
            int sx = x + i * (sw + 6);
            boolean sel = Math.floorMod(cfg.theme, Theme.ACCENTS.length) == i;
            box(g, sx - 2, y + 10, sw + 4, sw + 4, sel ? Theme.TEXT : Theme.BORDER, sel ? Theme.TEXT : Theme.BORDER);
            box(g, sx, y + 12, sw, sw, Theme.ACCENTS[i], Theme.ACCENTS[i]);
            hits.add(new Hit(sx, y + 12, sw, sw, () -> {
                cfg.theme = idx;
                MacroConfig.save();
            }));
        }
        text(g, Theme.NAMES[Math.floorMod(cfg.theme, Theme.NAMES.length)], x, y + 12 + sw + 8, Theme.SOFT);

        int gy = y + 12 + sw + 30;
        label(g, "ALLGEMEIN", x, gy);
        int r1 = gy + 14;
        text(g, "Alle Makros aktiv", x, r1 + 3, Theme.TEXT);
        toggle(g, x + w - 26, r1, cfg.globalEnabled, () -> {
            cfg.globalEnabled = !cfg.globalEnabled;
            MacroConfig.save();
        });
        int r2 = r1 + 24;
        text(g, "Meldungen über der Hotbar", x, r2 + 3, Theme.TEXT);
        toggle(g, x + w - 26, r2, cfg.showMessages, () -> {
            cfg.showMessages = !cfg.showMessages;
            MacroConfig.save();
        });
        int r3 = r2 + 24;
        text(g, "Master-Taste (alle An/Aus)", x, r3 + 5, Theme.TEXT);
        keyButton(g, x + w - 130, r3, 130, cfg.masterKey, c -> cfg.masterKey = c, 3);
        int r4 = r3 + 26;
        text(g, trim("Die Taste zum Öffnen dieses Menüs stellst du unter Steuerung ein.", w), x, r4 + 3, Theme.DIM);
    }
}
