package dev.oculifelis.manaprospector;

import gregtech.api.GregTechAPI;
import gregtech.api.enums.Materials;
import gregtech.api.interfaces.IOreMaterial;
import gregtech.common.UndergroundOil;
import gregtech.common.blocks.BlockOresAbstractLegacy;
import gregtech.common.blocks.TileEntityOres;
import gregtech.common.ores.OreInfo;
import gregtech.common.ores.OreManager;
import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import net.minecraftforge.fluids.FluidStack;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;

final class ChunkSurvey {
    private static final Map<Block, Map<Integer, Ore>> types = new IdentityHashMap<>();
    private static final Ore EMPTY = new Ore(null, false);
    final Map<String, SurveyEntry> entries = new LinkedHashMap<>();
    final Chunk chunk;
    private final boolean smallOres, fluid;
    private int nextSection;

    ChunkSurvey(Chunk chunk, boolean fluid, boolean smallOres) {
        this.chunk = chunk;
        this.fluid = fluid;
        this.smallOres = smallOres;
    }

    static Chunk loaded(WorldServer world, int x, int z) {
        // Both operations run on the server thread. An absent chunk never reaches provideChunk.
        return world.theChunkProviderServer.chunkExists(x, z) ? world.theChunkProviderServer.provideChunk(x, z) : null;
    }

    boolean advance(long deadline) {
        if (fluid) {
            FluidStack find = UndergroundOil.undergroundOilReadInformation(chunk);
            if (find != null && find.amount > 0 && find.getFluid() != null) {
                SurveyEntry entry = SurveyEntry.fluid(find);
                entries.put(entry.id, entry);
            }
            return true;
        }
        ExtendedBlockStorage[] sections = chunk.getBlockStorageArray();
        while (nextSection < sections.length) {
            int section = nextSection++;
            if (sections[section] != null && !sections[section].isEmpty()) scanSection(section);
            if (nextSection < sections.length && System.nanoTime() >= deadline) return false;
        }
        for (Object value : chunk.chunkTileEntityMap.values()) {
            if (value instanceof TileEntityOres) {
                TileEntityOres ore = (TileEntityOres) value;
                int meta = ore.mMetaData;
                if (!ore.mNatural || meta < 0 || (meta >= 16000 && !smallOres)) continue;
                Materials material = GregTechAPI.sGeneratedMaterials[meta % 1000];
                if (material != null) count(SurveyEntry.ore(material));
            }
        }
        return true;
    }

    private void scanSection(int section) {
        Block previous = null;
        int previousMeta = -1;
        Ore ore = EMPTY;
        int top = (section + 1) << 4;
        for (int y = section << 4; y < top; y++) {
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    Block block = chunk.getBlock(x, y, z);
                    if (block == Blocks.air || block instanceof BlockOresAbstractLegacy) continue;
                    int meta = chunk.getBlockMetadata(x, y, z);
                    if (block != previous || meta != previousMeta) {
                        Map<Integer, Ore> byMeta = types.computeIfAbsent(block, ignored -> new HashMap<>());
                        ore = byMeta.get(meta);
                        if (ore == null) {
                            try (OreInfo<IOreMaterial> info = OreManager.getOreInfo(block, meta)) {
                                ore = info != null && info.isNatural && info.material != null
                                    ? new Ore(SurveyEntry.ore(info.material), info.isSmall) : EMPTY;
                            }
                            byMeta.put(meta, ore);
                        }
                        previous = block;
                        previousMeta = meta;
                    }
                    if (ore != EMPTY && (!ore.small || smallOres)) count(ore.entry);
                }
            }
        }
    }

    private void count(SurveyEntry type) {
        SurveyEntry entry = entries.get(type.id);
        if (entry == null) entries.put(type.id, type.copy());
        else entry.amount++;
    }

    static void clearTypes() { types.clear(); }

    private static final class Ore {
        final SurveyEntry entry;
        final boolean small;
        Ore(SurveyEntry entry, boolean small) { this.entry = entry; this.small = small; }
    }
}
