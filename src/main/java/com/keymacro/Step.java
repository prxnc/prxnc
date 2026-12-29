package com.keymacro;

/** Ein Schritt einer Sequenz: eine Taste/Maustaste drücken, danach delayMs warten. */
public class Step {
    public int key = -100;     // -100 = Linksklick, -99 = Rechtsklick, sonst GLFW-Tastencode
    public int delayMs = 100;  // Wartezeit NACH diesem Schritt

    public Step() {}

    public Step(int key, int delayMs) {
        this.key = key;
        this.delayMs = delayMs;
    }
}
