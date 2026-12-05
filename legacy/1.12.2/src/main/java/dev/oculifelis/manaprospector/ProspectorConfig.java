package dev.oculifelis.manaprospector;

import java.io.File;
import net.minecraftforge.common.config.Configuration;

public final class ProspectorConfig {
    private static volatile ProspectorConfig server = new ProspectorConfig(2, 2000, 4, 8000);
    private static volatile ProspectorConfig client = server;
    final int manasteelRadius, manasteelCost, terrasteelRadius, terrasteelCost;

    ProspectorConfig(int mr, int mc, int tr, int tc) {
        manasteelRadius = Math.max(1, Math.min(8, mr));
        terrasteelRadius = Math.max(1, Math.min(8, tr));
        manasteelCost = Math.max(0, Math.min(1000000, mc));
        terrasteelCost = Math.max(0, Math.min(1000000, tc));
    }

    static void load(File path) {
        Configuration cfg = new Configuration(path);
        cfg.load();
        server = new ProspectorConfig(
            cfg.getInt("radius", "manasteel", 2, 1, 8, "Chunks from the center of the scan."),
            cfg.getInt("manaPerScan", "manasteel", 2000, 0, 1000000, "Mana drawn when the map opens."),
            cfg.getInt("radius", "terrasteel", 4, 1, 8, "Chunks from the center of the scan."),
            cfg.getInt("manaPerScan", "terrasteel", 8000, 0, 1000000, "Mana drawn when the map opens."));
        if (cfg.hasChanged()) cfg.save();
        client = server;
    }

    static ProspectorConfig server() { return server; }
    static ProspectorConfig forSide(boolean remote) { return remote ? client : server; }
    static void receive(ProspectorConfig settings) { client = settings; }
    int radius(boolean terra) { return terra ? terrasteelRadius : manasteelRadius; }
    int cost(boolean terra) { return terra ? terrasteelCost : manasteelCost; }
}
