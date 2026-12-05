package dev.oculifelis.manaprospector;

import com.sinthoras.visualprospecting.VisualProspecting_API.LogicalServer;
import com.sinthoras.visualprospecting.database.OreVeinPosition;
import net.minecraft.entity.player.EntityPlayerMP;
import java.util.Collections;
import java.util.List;

final class VisualProspectingCompat {
    static void sendOre(EntityPlayerMP player, int cx, int cz) {
        List<OreVeinPosition> veins = LogicalServer.prospectOreVeinsWithinRadius(player.dimension, (cx << 4) + 8, (cz << 4) + 8, 0);
        if (!veins.isEmpty()) LogicalServer.sendProspectionResultsToClient(player, veins, Collections.emptyList());
    }
}
