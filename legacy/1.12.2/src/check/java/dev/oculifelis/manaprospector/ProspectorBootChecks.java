package dev.oculifelis.manaprospector;

import gregtech.api.items.gui.PlayerInventoryHolder;
import gregtech.common.terminal.app.prospector.ProspectorMode;
import gregtech.common.terminal.app.prospector.widget.WidgetProspectingMap;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.EnumHand;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLServerStartedEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import vazkii.botania.api.mana.IManaItem;
import vazkii.botania.common.item.ModItems;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Collections;

@Mod(modid = "manaprospectorchecks", name = "Mana Prospector Dedicated Checks", version = "1.0", dependencies = "required-after:manaprospector")
public final class ProspectorBootChecks {
    @Mod.EventHandler
    public void serverReady(FMLServerStartedEvent event) throws Throwable {
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        try {
            FakePlayer player = FakePlayerFactory.getMinecraft(server.getWorld(0));
            player.inventory.clear();
            player.capabilities.isCreativeMode = false;
            for (ItemManaProspector item : new ItemManaProspector[]{ManaProspector.MANASTEEL, ManaProspector.TERRASTEEL}) {
                IRecipe recipe = ForgeRegistries.RECIPES.getValue(item.getRegistryName());
                require(recipe != null && recipe.getRecipeOutput().getItem() == item, "Recipe output " + item.getRegistryName());
                require(recipe.getIngredients().stream().noneMatch(ingredient -> ingredient.getMatchingStacks().length == 0),
                    "Unresolved recipe ingredient " + item.getRegistryName());
            }
            ItemStack steel = new ItemStack(ManaProspector.MANASTEEL);
            ItemStack terra = new ItemStack(ManaProspector.TERRASTEEL);
            player.setHeldItem(EnumHand.OFF_HAND, terra);
            require(!ManaProspector.TERRASTEEL.spendMana(terra, player), "Empty inventory allowed a scan");
            ItemStack tablet = new ItemStack(ModItems.manaTablet);
            IManaItem storage = (IManaItem) tablet.getItem();
            storage.addMana(tablet, 24000);
            player.inventory.setInventorySlotContents(2, tablet);
            require(ManaProspector.TERRASTEEL.spendMana(terra, player) && storage.getMana(tablet) == 16000, "Terrasteel mana debit");
            player.setSneaking(true);
            ManaProspector.TERRASTEEL.onItemRightClick(player.world, player, EnumHand.OFF_HAND);
            require(ManaProspector.TERRASTEEL.mode(terra) == ProspectorMode.FLUID && storage.getMana(tablet) == 16000, "Free mode switch");
            ItemStack restored = new ItemStack(terra.serializeNBT());
            require(ManaProspector.TERRASTEEL.mode(restored) == ProspectorMode.FLUID, "Saved mode");
            checkMap(ManaProspector.TERRASTEEL, player, EnumHand.OFF_HAND, 144);
            player.setHeldItem(EnumHand.MAIN_HAND, steel);
            ManaProspector.MANASTEEL.onItemRightClick(player.world, player, EnumHand.MAIN_HAND);
            require(ManaProspector.MANASTEEL.mode(steel) == ProspectorMode.ORE, "Manasteel must be ore-only");
            require(ManaProspector.MANASTEEL.spendMana(steel, player) && storage.getMana(tablet) == 14000, "Manasteel mana debit");
            checkMap(ManaProspector.MANASTEEL, player, EnumHand.MAIN_HAND, 80);
            require(storage.getMana(tablet) == 14000, "Building the map charged a second time");
            player.capabilities.isCreativeMode = true;
            require(ManaProspector.TERRASTEEL.spendMana(terra, player) && storage.getMana(tablet) == 14000, "Creative mana debit");
            ByteBuf wire = Unpooled.buffer();
            try {
                new ConfigSync(new ProspectorConfig(3, 301, 6, 601)).toBytes(wire);
                ConfigSync decoded = new ConfigSync();
                decoded.fromBytes(wire);
                ByteBuf copy = Unpooled.buffer();
                try {
                    decoded.toBytes(copy);
                    require(copy.readInt() == 3 && copy.readInt() == 301 && copy.readInt() == 6 && copy.readInt() == 601, "Config packet round trip");
                } finally { copy.release(); }
            } finally { wire.release(); }
            Files.write(Paths.get("prospector.passed"), Collections.singletonList("GTCEu 1.12.2 survival checks passed"), StandardCharsets.UTF_8);
        } catch (Throwable failure) {
            // The Gradle check stops this server once a receipt exists; a failed check leaves its reason here.
            Files.write(Paths.get("prospector.failed"), Collections.singletonList(String.valueOf(failure)), StandardCharsets.UTF_8);
            throw failure;
        }
    }

    private static void checkMap(ItemManaProspector item, FakePlayer player, EnumHand hand, int width) {
        PlayerInventoryHolder holder = new PlayerInventoryHolder(player, hand);
        boolean expected = item.createUI(holder, player).guiWidgets.values().stream()
            .filter(widget -> widget instanceof WidgetProspectingMap).anyMatch(widget -> widget.getSize().width == width);
        require(expected, "GregTech map width " + width);
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
