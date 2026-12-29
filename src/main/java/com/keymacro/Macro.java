package com.keymacro;

import com.mojang.blaze3d.platform.InputConstants;

import java.util.ArrayList;
import java.util.List;

/** Ein Makro. Alles ausser "transient" wird in keymacro.json gespeichert. */
public class Macro {
    public String name = "Neues Makro";
    public boolean enabled = true;

    public int trigger = KeyUtil.NONE;     // Taste, die das Makro startet
    public int switchKey = KeyUtil.NONE;   // Taste, die dieses Makro an/aus schaltet
    public MacroMode mode = MacroMode.HOLD;
    public List<Step> steps = new ArrayList<>();

    public int jitterMs = 0;       // zufällige Abweichung +/- in ms
    public int holdMs = 50;        // wie lange jede Taste pro Schritt gedrückt bleibt
    public int maxRepeats = 0;     // 0 = unbegrenzt (zählt komplette Sequenz-Durchläufe)
    public int maxSeconds = 0;     // 0 = unbegrenzt
    public boolean blockOriginal = true;
    public String requireItem = ""; // z. B. "minecraft:mace": Makro nur aktiv, solange Item in der Hotbar ist

    public static class Held {
        public InputConstants.Key key;
        public long releaseTick;
        public boolean forever;
    }

    // ---- Laufzeit (nicht gespeichert) ----
    public transient boolean wasDown, wasSwitch, running, finished, lastCond;
    public transient long nextFire, startMs;
    public transient int repeats, stepIndex;
    public transient List<Held> held = new ArrayList<>();
}
