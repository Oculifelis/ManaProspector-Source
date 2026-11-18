package dev.oculifelis.manaprospector;

/** The two prospectors. Radius and mana cost are read from the server config each time they are needed. */
public enum ProspectorTier {
    MANASTEEL,
    TERRASTEEL;

    public int radius() {
        return ProspectorConfig.get(this == MANASTEEL ? ProspectorConfig.MANASTEEL_RADIUS : ProspectorConfig.TERRASTEEL_RADIUS);
    }

    public int manaPerScan() {
        return ProspectorConfig.get(this == MANASTEEL ? ProspectorConfig.MANASTEEL_COST : ProspectorConfig.TERRASTEEL_COST);
    }
}
