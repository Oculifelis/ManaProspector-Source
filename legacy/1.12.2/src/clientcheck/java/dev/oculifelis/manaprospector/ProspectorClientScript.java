package dev.oculifelis.manaprospector;

import gregtech.api.gui.Widget;
import gregtech.api.gui.impl.ModularUIGui;
import gregtech.api.unification.material.Materials;
import gregtech.api.unification.ore.StoneTypes;
import gregtech.common.blocks.BlockOre;
import gregtech.common.blocks.MetaBlocks;
import gregtech.common.terminal.app.prospector.widget.WidgetOreList;
import hiddentest.Harness;
import hiddentest.HiddenScript;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiIngame;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.ContainerWorkbench;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.oredict.OreDictionary;
import vazkii.botania.api.mana.IManaItem;
import vazkii.botania.common.item.ModItems;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Locale;

/** Survival playtest of both prospectors on a hidden GTCEu 1.12.2 client. Run by the hiddentest-legacy kit. */
public final class ProspectorClientScript implements HiddenScript {
    private static final int TABLET_SLOT = 8;
    private Harness h;

    @Override
    public void run(Harness h) throws Exception {
        this.h = h;
        h.check("world is survival", h.server(() -> !h.serverPlayer().capabilities.isCreativeMode
            && !h.serverPlayer().isCreative()), "");
        models();
        BlockPos table = h.server(() -> {
            EntityPlayerMP p = h.serverPlayer();
            BlockPos feet = new BlockPos(p);
            BlockPos t = feet.north(2);
            p.world.setBlockState(t, Blocks.CRAFTING_TABLE.getDefaultState());
            BlockOre copper = MetaBlocks.ORES.stream().filter(b -> b.material == Materials.Copper).findFirst().orElse(null);
            if (copper != null) p.world.setBlockState(feet.east(3).down(2), copper.getOreBlock(StoneTypes.STONE));
            return t;
        });
        h.check("GT copper ore placed", h.server(() -> h.serverPlayer().world.getBlockState(table.south(2).east(3).down(2))
            .getBlock() instanceof BlockOre), "");

        craft(ManaProspector.MANASTEEL, table);
        craft(ManaProspector.TERRASTEEL, table);

        // Hotbar: 0 manasteel, 1 the crafted terrasteel, 8 a tablet with 20000 mana.
        h.serverDo(() -> {
            EntityPlayerMP p = h.serverPlayer();
            ItemStack terra = ItemStack.EMPTY;
            for (ItemStack s : p.inventory.mainInventory) if (s.getItem() == ManaProspector.TERRASTEEL) terra = s.copy();
            p.inventory.clear();
            p.inventory.setInventorySlotContents(0, new ItemStack(ManaProspector.MANASTEEL));
            p.inventory.setInventorySlotContents(1, terra);
            ItemStack tablet = new ItemStack(ModItems.manaTablet);
            ((IManaItem) tablet.getItem()).addMana(tablet, 20000);
            p.inventory.setInventorySlotContents(TABLET_SLOT, tablet);
            p.inventoryContainer.detectAndSendChanges();
        });
        h.ticks(10);
        h.check("crafted terrasteel prospector in hand slot", h.server(() ->
            h.serverPlayer().inventory.getStackInSlot(1).getItem() == ManaProspector.TERRASTEEL), "");

        // Manasteel scan: map opens, 2000 mana spent, the placed copper shows in the ore list.
        String overlayBefore = overlay();
        boolean opened = use(0);
        h.check("manasteel scan opens the map", opened, screenName());
        h.check("manasteel scan spends 2000 mana", mana() == 18000, "tablet " + mana());
        boolean copper = h.waitFor(300, () -> oreList().toLowerCase(Locale.ROOT).contains("copper"));
        h.check("ore list shows the placed copper", copper, oreList());
        h.ticks(20);
        h.screenshot("manaprospector_manasteel");
        close();

        // Sneak and use the terrasteel: mode switches to fluid, no mana spent, no map.
        setSneak(true);
        boolean sneaking = h.waitFor(40, () -> { setSneakNow(true); return h.server(() -> h.serverPlayer().isSneaking()); });
        h.check("server sees the player sneaking", sneaking, "");
        h.clientDo(() -> h.mc().player.inventory.currentItem = 1);
        h.ticks(2);
        h.clientDo(() -> h.mc().playerController.processRightClick(h.mc().player, h.mc().world, EnumHand.MAIN_HAND));
        h.ticks(10);
        setSneak(false);
        int modeAfter = h.server(() -> {
            ItemStack s = h.serverPlayer().inventory.getStackInSlot(1);
            return s.hasTagCompound() ? s.getTagCompound().getInteger("Mode") : 0;
        });
        h.check("sneak-use switches the terrasteel to fluid mode", modeAfter == 1, "Mode=" + modeAfter);
        h.check("mode switch is free", mana() == 18000, "tablet " + mana());
        h.check("mode switch opens no map", h.client(() -> !(h.mc().currentScreen instanceof ModularUIGui)), screenName());
        h.check("mode switch shows a status line", !overlay().isEmpty() && !overlay().equals(overlayBefore), overlay());
        h.ticks(20);

        // Terrasteel fluid scan: 8000 mana.
        opened = use(1);
        h.check("terrasteel fluid scan opens the map", opened, screenName());
        h.check("terrasteel scan spends 8000 mana", mana() == 10000, "tablet " + mana());
        h.ticks(40);
        h.screenshot("manaprospector_terrasteel_fluid");
        close();

        // Not enough mana: no map, no debit, a message.
        h.serverDo(() -> {
            ItemStack tablet = h.serverPlayer().inventory.getStackInSlot(TABLET_SLOT);
            IManaItem item = (IManaItem) tablet.getItem();
            item.addMana(tablet, -item.getMana(tablet));
            h.serverPlayer().inventoryContainer.detectAndSendChanges();
        });
        h.ticks(5);
        h.clientDo(() -> h.mc().player.inventory.currentItem = 0);
        h.ticks(2);
        h.clientDo(() -> h.mc().playerController.processRightClick(h.mc().player, h.mc().world, EnumHand.MAIN_HAND));
        boolean said = h.waitFor(40, () -> overlay().contains("Not enough mana"));
        h.check("empty tablet gives the not enough mana message", said, overlay());
        h.check("empty tablet opens no map", h.client(() -> !(h.mc().currentScreen instanceof ModularUIGui)), screenName());

        tooltips();
    }

    private void models() throws Exception {
        for (Item item : new Item[]{ManaProspector.MANASTEEL, ManaProspector.TERRASTEEL}) {
            String detail = h.client(() -> {
                Minecraft mc = h.mc();
                IBakedModel model = mc.getRenderItem().getItemModelMesher().getItemModel(new ItemStack(item));
                boolean missing = model == mc.getRenderItem().getItemModelMesher().getModelManager().getMissingModel();
                String sprite = model.getParticleTexture().getIconName();
                return (missing ? "MISSING " : "") + sprite;
            });
            h.check(item.getRegistryName() + " model and texture load", !detail.startsWith("MISSING") && !detail.contains("missingno"), detail);
        }
    }

    private void craft(Item result, BlockPos table) throws Exception {
        IRecipe recipe = ForgeRegistries.RECIPES.getValue(result.getRegistryName());
        List<Ingredient> ingredients = recipe.getIngredients();
        h.serverDo(() -> {
            EntityPlayerMP p = h.serverPlayer();
            List<ItemStack> keep = new java.util.ArrayList<>();
            for (ItemStack s : p.inventory.mainInventory) if (s.getItem() == ManaProspector.MANASTEEL) keep.add(s.copy());
            p.inventory.clear();
            for (Ingredient ing : ingredients) {
                if (ing == Ingredient.EMPTY || ing.getMatchingStacks().length == 0) continue;
                boolean have = false;
                for (ItemStack k : keep) if (ing.apply(k)) { p.inventory.addItemStackToInventory(k.copy()); keep.remove(k); have = true; break; }
                if (have) continue;
                ItemStack give = ing.getMatchingStacks()[0].copy();
                if (give.getMetadata() == OreDictionary.WILDCARD_VALUE) give.setItemDamage(0);
                give.setCount(1);
                p.inventory.addItemStackToInventory(give);
            }
            p.inventoryContainer.detectAndSendChanges();
        });
        h.ticks(10);
        h.clientDo(() -> {
            Minecraft mc = h.mc();
            mc.player.inventory.currentItem = 8;
            mc.playerController.processRightClickBlock(mc.player, mc.world, table, EnumFacing.UP,
                new Vec3d(table.getX() + 0.5, table.getY() + 1, table.getZ() + 0.5), EnumHand.MAIN_HAND);
        });
        boolean open = h.waitFor(60, () -> h.mc().player.openContainer instanceof ContainerWorkbench);
        if (!h.check("crafting table opens for " + result.getRegistryName(), open, "")) return;
        String placed = h.client(() -> {
            Minecraft mc = h.mc();
            Container c = mc.player.openContainer;
            StringBuilder missing = new StringBuilder();
            for (int i = 0; i < 9 && i < ingredients.size(); i++) {
                Ingredient ing = ingredients.get(i);
                if (ing == Ingredient.EMPTY || ing.getMatchingStacks().length == 0) continue;
                int from = -1;
                for (int s = 10; s <= 45; s++) {
                    ItemStack st = c.getSlot(s).getStack();
                    if (!st.isEmpty() && ing.apply(st)) { from = s; break; }
                }
                if (from < 0) { missing.append(i).append(' '); continue; }
                mc.playerController.windowClick(c.windowId, from, 0, ClickType.PICKUP, mc.player);
                mc.playerController.windowClick(c.windowId, 1 + i, 1, ClickType.PICKUP, mc.player);
                mc.playerController.windowClick(c.windowId, from, 0, ClickType.PICKUP, mc.player);
            }
            return missing.toString();
        });
        h.ticks(10);
        boolean ready = h.waitFor(40, () -> h.mc().player.openContainer.getSlot(0).getStack().getItem() == result);
        h.check("recipe for " + result.getRegistryName() + " shows its result", ready && placed.isEmpty(),
            placed.isEmpty() ? "" : "no stack for grid slots " + placed);
        h.clientDo(() -> {
            Minecraft mc = h.mc();
            mc.playerController.windowClick(mc.player.openContainer.windowId, 0, 0, ClickType.QUICK_MOVE, mc.player);
        });
        h.ticks(10);
        h.clientDo(() -> h.mc().player.closeScreen());
        h.ticks(10);
        boolean got = h.server(() -> {
            for (ItemStack s : h.serverPlayer().inventory.mainInventory) if (s.getItem() == result) return true;
            return false;
        });
        h.check("crafted " + result.getRegistryName() + " in survival", got, "");
    }

    /** Selects a hotbar slot, uses the item and waits for the GT map screen. */
    private boolean use(int slot) throws Exception {
        h.clientDo(() -> h.mc().player.inventory.currentItem = slot);
        h.ticks(2);
        h.clientDo(() -> h.mc().playerController.processRightClick(h.mc().player, h.mc().world, EnumHand.MAIN_HAND));
        return h.waitFor(100, () -> h.mc().currentScreen instanceof ModularUIGui);
    }

    private void close() throws Exception {
        h.clientDo(() -> h.mc().player.closeScreen());
        h.ticks(10);
    }

    private int mana() throws Exception {
        return h.server(() -> {
            ItemStack tablet = h.serverPlayer().inventory.getStackInSlot(TABLET_SLOT);
            return tablet.getItem() instanceof IManaItem ? ((IManaItem) tablet.getItem()).getMana(tablet) : -1;
        });
    }

    private String oreList() throws Exception {
        return h.client(() -> {
            if (!(h.mc().currentScreen instanceof ModularUIGui)) return "";
            for (Widget w : ((ModularUIGui) h.mc().currentScreen).getModularUI().guiWidgets.values())
                if (w instanceof WidgetOreList) return String.valueOf(((WidgetOreList) w).ores);
            return "no ore list widget";
        });
    }

    private String screenName() throws Exception {
        return h.client(() -> h.mc().currentScreen == null ? "no screen" : h.mc().currentScreen.getClass().getSimpleName());
    }

    private String overlay() throws Exception {
        return h.client(() -> {
            Field f = GuiIngame.class.getDeclaredField("overlayMessage");
            f.setAccessible(true);
            return String.valueOf(f.get(h.mc().ingameGUI));
        });
    }

    private void setSneak(boolean down) throws Exception { h.clientDo(() -> setSneakNow(down)); }

    private void setSneakNow(boolean down) {
        KeyBinding.setKeyBindState(h.mc().gameSettings.keyBindSneak.getKeyCode(), down);
    }

    private void tooltips() throws Exception {
        String steel = h.client(() -> String.join(" / ", new ItemStack(ManaProspector.MANASTEEL)
            .getTooltip(h.mc().player, ITooltipFlag.TooltipFlags.NORMAL)));
        String terra = h.client(() -> String.join(" / ", new ItemStack(ManaProspector.TERRASTEEL)
            .getTooltip(h.mc().player, ITooltipFlag.TooltipFlags.NORMAL)));
        h.check("manasteel name and tooltip", steel.contains("Manasteel Prospector") && steel.contains("5x5")
            && steel.contains("2000 mana") && !steel.contains("manaprospector."), steel);
        h.check("terrasteel name and tooltip", terra.contains("Terrasteel Prospector") && terra.contains("9x9")
            && terra.contains("8000 mana") && terra.contains("Sneak and use") && !terra.contains("manaprospector."), terra);
    }
}
