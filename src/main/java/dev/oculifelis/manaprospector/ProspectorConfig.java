package dev.oculifelis.manaprospector;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Server config, synced to clients so the map size matches on both sides. */
public final class ProspectorConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.IntValue MANASTEEL_RADIUS;
    public static final ModConfigSpec.IntValue MANASTEEL_COST;
    public static final ModConfigSpec.IntValue TERRASTEEL_RADIUS;
    public static final ModConfigSpec.IntValue TERRASTEEL_COST;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.push("manasteel");
        MANASTEEL_RADIUS = b.comment("Chunks scanned out from the player's chunk. 2 matches GregTech's LV prospector (a 5x5 chunk map).")
                .defineInRange("radius", 2, 1, 8);
        MANASTEEL_COST = b.comment("Mana drawn from the player's mana items each time the map is opened. A mana tablet holds 500000.")
                .defineInRange("manaPerScan", 2000, 0, 1_000_000);
        b.pop();
        b.push("terrasteel");
        TERRASTEEL_RADIUS = b.comment("Chunks scanned out from the player's chunk. GregTech's HV prospector uses 3, LuV uses 5.")
                .defineInRange("radius", 4, 1, 8);
        TERRASTEEL_COST = b.comment("Mana drawn from the player's mana items each time the map is opened.")
                .defineInRange("manaPerScan", 8000, 0, 1_000_000);
        b.pop();
        SPEC = b.build();
    }

    private ProspectorConfig() {}

    static int get(ModConfigSpec.IntValue value) {
        return SPEC.isLoaded() ? value.get() : value.getDefault();
    }
}
