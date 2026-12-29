package com.keymacro;

public enum MacroMode {
    HOLD("Halten = Sequenz wiederholen", "Läuft in Schleife, solange die Taste gehalten wird"),
    TOGGLE("Umschalten An/Aus", "Taste startet bzw. stoppt die Sequenz"),
    CLICK("Einmal pro Druck", "Sequenz läuft pro Tastendruck einmal durch"),
    AUTO("Automatisch (ohne Taste)", "Läuft dauerhaft, solange das Makro aktiv ist"),
    HOLD_KEY("Taste gedrückt halten", "Hält Schritt 1 gedrückt, solange die Taste gehalten wird");

    public final String label;
    public final String help;

    MacroMode(String label, String help) {
        this.label = label;
        this.help = help;
    }

    public MacroMode next() {
        MacroMode[] v = values();
        return v[(ordinal() + 1) % v.length];
    }
}
