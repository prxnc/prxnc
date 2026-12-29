package com.keymacro;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.Iterator;
import java.util.concurrent.ThreadLocalRandom;

public final class MacroEngine {
    /** true, solange wir selbst Tasten simulieren (damit unser Mixin das nicht blockiert). */
    public static boolean injecting = false;
    private static long tickCounter = 0;

    private MacroEngine() {}

    public static void tick(Minecraft mc) {
        tickCounter++;
        MacroConfig cfg = MacroConfig.get();
        if (mc.player == null || mc.level == null) {
            for (Macro m : cfg.macros) stop(m);
            return;
        }

        boolean inGame = mc.screen == null;

        boolean mDown = KeyUtil.isDown(cfg.masterKey);
        if (mDown && !cfg.masterWasDown && inGame) {
            cfg.globalEnabled = !cfg.globalEnabled;
            MacroConfig.save();
            msg(mc, cfg.globalEnabled ? "§aPrxnc Mod: Alle Makros AN" : "§cPrxnc Mod: Alle Makros AUS");
        }
        cfg.masterWasDown = mDown;

        long now = System.currentTimeMillis();
        for (Macro m : cfg.macros) {
            releaseDue(m);

            boolean down = KeyUtil.isDown(m.trigger);
            boolean sw = KeyUtil.isDown(m.switchKey);
            boolean downEdge = down && !m.wasDown;
            boolean swEdge = sw && !m.wasSwitch;
            m.wasDown = down;
            m.wasSwitch = sw;

            if (!cfg.globalEnabled) {
                stop(m);
                continue;
            }
            if (!inGame) { // Menü/Chat offen: nichts auslösen, gehaltene Tasten loslassen
                release(m);
                continue;
            }

            if (swEdge) {
                m.enabled = !m.enabled;
                MacroConfig.save();
                msg(mc, (m.enabled ? "§a" : "§c") + m.name + (m.enabled ? ": AN" : ": AUS"));
            }

            // Item-Bedingung (z. B. Mace in der Hotbar)
            boolean cond = conditionMet(mc, m);
            if (cond != m.lastCond) {
                m.lastCond = cond;
                if (m.enabled && !m.requireItem.isBlank()) {
                    String item = shortName(m.requireItem);
                    msg(mc, cond ? "§a" + m.name + ": " + item + " in Hotbar, AN"
                                 : "§c" + m.name + ": " + item + " weg, AUS");
                }
            }
            if (!m.enabled || !cond) {
                stop(m);
                continue;
            }

            if (m.mode == MacroMode.AUTO) {
                if (!m.running && !m.finished) begin(m, now);
            } else if (m.trigger != KeyUtil.NONE) {
                switch (m.mode) {
                    case CLICK -> {
                        if (downEdge) begin(m, now);
                    }
                    case HOLD -> {
                        if (downEdge) begin(m, now);
                        if (!down && m.running) stop(m);
                    }
                    case TOGGLE -> {
                        if (downEdge) {
                            if (m.running) {
                                stop(m);
                                msg(mc, "§c" + m.name + ": AUS");
                            } else {
                                begin(m, now);
                                msg(mc, "§a" + m.name + ": läuft");
                            }
                        }
                    }
                    case HOLD_KEY -> {
                        if (down) {
                            InputConstants.Key k = KeyUtil.toKey(m.steps.get(0).key);
                            press(m, k, downEdge, Long.MAX_VALUE, true);
                        } else {
                            release(m);
                        }
                    }
                    default -> { }
                }
            }

            if (m.running) pump(mc, m, now);
        }
    }

    private static void begin(Macro m, long now) {
        m.running = true;
        m.finished = false;
        m.repeats = 0;
        m.stepIndex = 0;
        m.startMs = now;
        m.nextFire = now;
    }

    private static void pump(Minecraft mc, Macro m, long now) {
        if (m.steps.isEmpty()) {
            m.running = false;
            return;
        }
        if (now >= m.nextFire) {
            if (m.stepIndex >= m.steps.size()) m.stepIndex = 0;
            Step s = m.steps.get(m.stepIndex);
            long releaseAt = tickCounter + Math.max(1, (m.holdMs + 49) / 50);
            press(m, KeyUtil.toKey(s.key), true, releaseAt, false);
            int jitter = m.jitterMs > 0 ? ThreadLocalRandom.current().nextInt(-m.jitterMs, m.jitterMs + 1) : 0;
            m.nextFire = now + Math.max(0, s.delayMs + jitter);
            m.stepIndex++;
            if (m.stepIndex >= m.steps.size()) {
                m.stepIndex = 0;
                m.repeats++;
                if (m.mode == MacroMode.CLICK) { // CLICK = genau ein Durchlauf
                    m.running = false;
                    return;
                }
            }
        }
        boolean repLimit = m.maxRepeats > 0 && m.repeats >= m.maxRepeats;
        boolean timeLimit = m.maxSeconds > 0 && now - m.startMs >= m.maxSeconds * 1000L;
        if (repLimit || timeLimit) {
            m.running = false;
            m.finished = true;
            if (m.mode == MacroMode.TOGGLE) msg(mc, "§e" + m.name + ": Limit erreicht, gestoppt");
        }
    }

    /** Drückt eine Taste per Minecraft-Tastensystem (wirkt auf alles, was auf dieser Taste liegt). */
    private static void press(Macro m, InputConstants.Key key, boolean click, long releaseTick, boolean forever) {
        injecting = true;
        try {
            if (click) KeyMapping.click(key);
            KeyMapping.set(key, true);
        } finally {
            injecting = false;
        }
        Macro.Held existing = null;
        for (Macro.Held h : m.held) {
            if (h.key.equals(key)) existing = h;
        }
        if (existing == null) {
            existing = new Macro.Held();
            existing.key = key;
            m.held.add(existing);
        }
        existing.releaseTick = releaseTick;
        existing.forever = forever;
    }

    private static void releaseDue(Macro m) {
        Iterator<Macro.Held> it = m.held.iterator();
        while (it.hasNext()) {
            Macro.Held h = it.next();
            if (!h.forever && tickCounter >= h.releaseTick) {
                setKey(h.key, false);
                it.remove();
            }
        }
    }

    private static void release(Macro m) {
        for (Macro.Held h : m.held) setKey(h.key, false);
        m.held.clear();
    }

    private static void setKey(InputConstants.Key key, boolean down) {
        injecting = true;
        try {
            KeyMapping.set(key, down);
        } finally {
            injecting = false;
        }
    }

    private static void stop(Macro m) {
        m.running = false;
        m.finished = false;
        m.stepIndex = 0;
        release(m);
    }

    /** true, wenn keine Item-Bedingung gesetzt ist oder das Item in der Hotbar (Slot 1-9) liegt. */
    public static boolean conditionMet(Minecraft mc, Macro m) {
        String id = m.requireItem == null ? "" : m.requireItem.trim().toLowerCase();
        if (id.isEmpty()) return true;
        if (mc.player == null) return false;
        if (!id.contains(":")) id = "minecraft:" + id;
        for (int i = 0; i < 9; i++) {
            ItemStack st = mc.player.getInventory().getItem(i);
            if (!st.isEmpty() && BuiltInRegistries.ITEM.getKey(st.getItem()).toString().equals(id)) return true;
        }
        return false;
    }

    public static String shortName(String id) {
        int i = id.indexOf(':');
        return i >= 0 ? id.substring(i + 1) : id;
    }

    /** Wird vom Mixin gefragt: Soll das normale Drücken dieser Taste unterdrückt werden? */
    public static boolean shouldBlock(InputConstants.Key key) {
        if (injecting) return false;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null) return false;
        MacroConfig cfg = MacroConfig.get();
        if (!cfg.globalEnabled) return false;
        int code = KeyUtil.fromKey(key);
        for (Macro m : cfg.macros) {
            if (m.enabled && m.blockOriginal && m.trigger != KeyUtil.NONE && m.trigger == code
                && conditionMet(mc, m)) return true;
        }
        return false;
    }

    public static void msg(Minecraft mc, String text) {
        if (MacroConfig.get().showMessages && mc.player != null) {
            mc.player.displayClientMessage(Component.literal(text), true);
        }
    }
}
