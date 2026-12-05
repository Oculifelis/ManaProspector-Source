package dev.oculifelis.manaprospector;

import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLServerStartedEvent;
import gregtech.api.enums.Materials;
import gregtech.common.blocks.TileEntityOres;
import gregtech.common.ores.GTOreAdapter;
import com.gtnewhorizon.gtnhlib.util.data.ImmutableBlockMeta;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.oredict.ShapedOreRecipe;
import vazkii.botania.api.mana.IManaItem;
import vazkii.botania.common.item.ModItems;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.List;

@Mod(modid = "manaprospectorchecks", name = "Mana Prospector Dedicated Checks", version = "1.0", dependencies = "required-after:manaprospector")
public final class ProspectorBootChecks {
    @Mod.EventHandler
    public void ready(FMLServerStartedEvent event) throws Exception {
        MinecraftServer server = MinecraftServer.getServer();
        WorldServer world = server.worldServerForDimension(0);
        try {
            recipes();
            mana(world);
            ores(world);
            packets();
            Files.write(Paths.get("prospector.passed"), Collections.singletonList("GT5u 1.7.10 survival checks passed"), StandardCharsets.UTF_8);
        } finally {
            server.initiateShutdown();
        }
    }

    private static void recipes() {
        int found = 0;
        for (Object value : CraftingManager.getInstance().getRecipeList()) {
            IRecipe recipe = (IRecipe) value;
            ItemStack out = recipe.getRecipeOutput();
            if (out == null || !(out.getItem() instanceof ItemManaProspector)) continue;
            require(recipe instanceof ShapedOreRecipe, "Expected OreDictionary recipe");
            for (Object ingredient : ((ShapedOreRecipe) recipe).getInput()) {
                require(ingredient instanceof ItemStack || (ingredient instanceof List && !((List<?>) ingredient).isEmpty()), "Missing recipe ingredient");
            }
            found++;
        }
        require(found == (ProspectorConfig.server().recipes ? 2 : 0), "Recipe count " + found);
    }

    private static void mana(WorldServer world) {
        FakePlayer player = FakePlayerFactory.getMinecraft(world);
        for (int i = 0; i < player.inventory.getSizeInventory(); i++) player.inventory.setInventorySlotContents(i, null);
        player.capabilities.isCreativeMode = false;
        ItemStack steel = new ItemStack(ManaProspector.manasteel);
        ItemStack terra = new ItemStack(ManaProspector.terrasteel);
        require(!ManaProspector.manasteel.spendMana(steel, player), "Empty inventory allowed a scan");
        ItemStack tablet = new ItemStack(ModItems.manaTablet);
        IManaItem storage = (IManaItem) tablet.getItem();
        storage.addMana(tablet, 20000);
        player.inventory.setInventorySlotContents(2, tablet);
        require(ManaProspector.manasteel.spendMana(steel, player) && storage.getMana(tablet) == 18000, "Manasteel mana debit");
        require(ManaProspector.terrasteel.spendMana(terra, player) && storage.getMana(tablet) == 10000, "Terrasteel mana debit");
        player.setSneaking(true);
        ManaProspector.terrasteel.onItemRightClick(terra, world, player);
        require(ManaProspector.terrasteel.fluid(ItemStack.loadItemStackFromNBT(terra.writeToNBT(new NBTTagCompound()))), "Persistent fluid mode");
        ManaProspector.manasteel.onItemRightClick(steel, world, player);
        require(!ManaProspector.manasteel.fluid(steel) && storage.getMana(tablet) == 10000, "Mode switch cost or tier");
        player.capabilities.isCreativeMode = true;
        require(ManaProspector.terrasteel.spendMana(terra, player) && storage.getMana(tablet) == 10000, "Creative mana debit");
    }

    @SuppressWarnings("unchecked")
    private static void ores(WorldServer world) {
        int before = world.theChunkProviderServer.getLoadedChunkCount();
        require(ChunkSurvey.loaded(world, -990000, 990000) == null, "Unexpected distant chunk");
        require(world.theChunkProviderServer.getLoadedChunkCount() == before, "Scanning an absent chunk loaded terrain");

        Chunk chunk = new Chunk(world, 0, 0);
        int copper = Materials.Copper.mMetaItemSubID;
        ImmutableBlockMeta regular = GTOreAdapter.INSTANCE.transform(copper, true);
        ImmutableBlockMeta little = GTOreAdapter.INSTANCE.transform(16000 + copper, true);
        ImmutableBlockMeta placed = GTOreAdapter.INSTANCE.transform(copper, false);
        require(chunk.func_150807_a(1, 22, 1, regular.getBlock(), regular.getBlockMeta()), "Could not place natural ore");
        require(chunk.func_150807_a(2, 22, 1, little.getBlock(), little.getBlockMeta()), "Could not place small ore");
        require(chunk.func_150807_a(3, 22, 1, placed.getBlock(), placed.getBlockMeta()), "Could not place decorative ore");
        TileEntityOres legacy = new TileEntityOres();
        legacy.mNatural = true;
        legacy.mMetaData = (short) (1000 + copper);
        chunk.chunkTileEntityMap.put(new net.minecraft.world.ChunkPosition(4, 22, 1), legacy);
        for (boolean small : new boolean[]{false, true}) {
            ChunkSurvey scan = new ChunkSurvey(chunk, false, small);
            while (!scan.advance(0L)) { /* Resume the same section cursor on the next slice. */ }
            SurveyEntry entry = scan.entries.get(Materials.Copper.getInternalName());
            require(entry != null && entry.amount == (small ? 3 : 2), "Natural, small and legacy ore counts");
        }
        Chunk center = ChunkSurvey.loaded(world, 0, 0);
        if (center != null) {
            ChunkSurvey first = new ChunkSurvey(center, true, false);
            ChunkSurvey second = new ChunkSurvey(center, true, false);
            require(first.advance(Long.MAX_VALUE) && second.advance(Long.MAX_VALUE), "Fluid survey incomplete");
            require(first.entries.keySet().equals(second.entries.keySet()), "Fluid survey changed the deposit");
            for (SurveyEntry entry : first.entries.values()) require(second.entries.get(entry.id).amount == entry.amount, "Fluid survey drained the deposit");
        }
    }

    private static SurveyPacket roundTrip(SurveyPacket packet) {
        ByteBuf wire = Unpooled.buffer();
        try {
            packet.toBytes(wire);
            SurveyPacket read = new SurveyPacket();
            read.fromBytes(wire);
            require(!wire.isReadable(), "Unread packet bytes");
            return read;
        } finally {
            wire.release();
        }
    }

    private static void packets() {
        ProspectorConfig config = new ProspectorConfig(3, 333, 5, 777, 2, true, false);
        ProspectorConfig copy = roundTrip(SurveyPacket.settings(config)).config;
        require(copy.radius(false) == 3 && copy.cost(false) == 333 && copy.radius(true) == 5 && copy.cost(true) == 777
            && copy.chunksPerTick == 2 && copy.showSmallOres && !copy.recipes, "Server settings packet");
        SurveyPacket open = roundTrip(SurveyPacket.open(51, -1, -2, 3, 4, true));
        require(open.id == 51 && open.dimension == -1 && open.x == -2 && open.z == 3 && open.radius == 4 && open.fluid, "Open packet");
        SurveyEntry entry = new SurveyEntry("Copper", "Material.copper", "Copper", 0xc87832, 6);
        SurveyPacket cell = roundTrip(SurveyPacket.cell(51, -2, 4, true, true, Collections.singletonList(entry)));
        require(cell.id == 51 && cell.loaded && cell.center && cell.x == -2 && cell.z == 4 && cell.entries.get(0).amount == 6, "Cell packet");
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
