package dev.oculifelis.manaprospector;

import com.sinthoras.visualprospecting.VP;
import com.sinthoras.visualprospecting.VisualProspecting_API.LogicalClient;
import com.sinthoras.visualprospecting.Utils;
import com.sinthoras.visualprospecting.database.UndergroundFluidPosition;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import java.util.Collections;

final class ClientVisualProspecting {
    static void record(int dimension, int cx, int cz, SurveyEntry entry) {
        Fluid fluid = FluidRegistry.getFluid(entry.id);
        if (fluid == null) return;
        int cornerX = Utils.mapToCornerUndergroundFluidChunkCoord(cx);
        int cornerZ = Utils.mapToCornerUndergroundFluidChunkCoord(cz);
        UndergroundFluidPosition previous = LogicalClient.getUndergroundFluid(dimension, cx << 4, cz << 4);
        int[][] amounts = new int[VP.undergroundFluidSizeChunkX][VP.undergroundFluidSizeChunkZ];
        if (previous != null && previous.fluid == fluid && previous.chunks != null) {
            for (int i = 0; i < amounts.length; i++) amounts[i] = previous.chunks[i].clone();
        }
        int x = cx - cornerX, z = cz - cornerZ;
        if (amounts[x][z] == entry.amount) return;
        amounts[x][z] = entry.amount;
        UndergroundFluidPosition update = new UndergroundFluidPosition(dimension, cornerX, cornerZ, fluid, amounts);
        LogicalClient.putProspectionResults(Collections.emptyList(), Collections.singletonList(update));
    }
}
