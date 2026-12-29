package com.keymacro;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public class MacroConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("keymacro.json");
    private static MacroConfig instance = new MacroConfig();

    public boolean globalEnabled = true;
    public int masterKey = KeyUtil.NONE;   // schaltet ALLE Makros an/aus
    public boolean showMessages = true;    // Meldung über der Hotbar
    public int theme = 0;                  // Farbthema im Menü
    public List<Macro> macros = new ArrayList<>();

    public transient boolean masterWasDown;

    public static MacroConfig get() {
        return instance;
    }

    public static void load() {
        try {
            if (Files.exists(FILE)) {
                MacroConfig c = GSON.fromJson(Files.readString(FILE), MacroConfig.class);
                if (c != null) {
                    if (c.macros == null) c.macros = new ArrayList<>();
                    for (Macro m : c.macros) sanitize(m);
                    instance = c;
                    return;
                }
            }
        } catch (Exception e) {
            System.err.println("[Prxnc Mod] Konfig konnte nicht gelesen werden: " + e);
        }
        instance = new MacroConfig();
        Macro demo = new Macro();
        demo.name = "Q = Linksklick";
        demo.trigger = 81; // Q
        demo.mode = MacroMode.HOLD;
        demo.steps.add(new Step(-100, 100));
        instance.macros.add(demo);
        save();
    }

    public static void sanitize(Macro m) {
        if (m.name == null) m.name = "Makro";
        if (m.mode == null) m.mode = MacroMode.HOLD;
        if (m.requireItem == null) m.requireItem = "";
        if (m.steps == null) m.steps = new ArrayList<>();
        if (m.steps.isEmpty()) m.steps.add(new Step(-100, 100));
        if (m.held == null) m.held = new ArrayList<>();
    }

    public static void save() {
        try {
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, GSON.toJson(instance));
        } catch (IOException e) {
            System.err.println("[Prxnc Mod] Konfig konnte nicht gespeichert werden: " + e);
        }
    }
}
