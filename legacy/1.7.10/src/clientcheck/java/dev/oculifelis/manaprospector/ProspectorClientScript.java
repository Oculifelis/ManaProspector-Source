package dev.oculifelis.manaprospector;

import com.gtnewhorizon.gtnhlib.util.data.ImmutableBlockMeta;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import gregtech.api.enums.Materials;
import gregtech.common.ores.GTOreAdapter;
import hiddentest.Harness;
import hiddentest.HiddenScript;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.ContainerWorkbench;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.util.IIcon;
import net.minecraft.util.Vec3;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.oredict.OreDictionary;
import net.minecraftforge.oredict.ShapedOreRecipe;
import vazkii.botania.api.mana.IManaItem;
import vazkii.botania.common.item.ModItems;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

/** Survival playtest of both prospectors on a hidden GT5u 1.7.10 client. Run by the hiddentest-legacy kit. */
public final class ProspectorClientScript implements HiddenScript {
    private static final int TABLET_SLOT = 8;
    private Harness h;

    public static final class Chat {
        final List<String> lines = new CopyOnWriteArrayList<>();
        @SubscribeEvent public void chat(ClientChatReceivedEvent e) { lines.add(e.message.getUnformattedText()); }
        String all() { return String.join(" / ", lines); }
    }

    private final Chat chat = new Chat();

    @Override
    public void run(Harness h) throws Exception {
        this.h = h;
        h.clientDo(() -> MinecraftForge.EVENT_BUS.register(chat));
        h.check("world is survival", h.server(() -> !h.serverPlayer().capabilities.isCreativeMode), "");
        icons();
        int[] table = h.server(() -> {
            EntityPlayerMP p = h.serverPlayer();
            int x = (int) Math.floor(p.posX), y = (int) Math.floor(p.posY), z = (int) Math.floor(p.posZ);
            p.worldObj.setBlock(x, y, z - 2, Blocks.crafting_table, 0, 3);
            ImmutableBlockMeta ore = GTOreAdapter.INSTANCE.transform(Materials.Copper.mMetaItemSubID, true);
            p.worldObj.setBlock(x + 3, y - 2, z, ore.getBlock(), ore.getBlockMeta(), 3);
            return new int[]{x, y, z - 2, x + 3, y - 2, z};
        });
        h.check("GT copper ore placed", h.server(() -> {
            ImmutableBlockMeta ore = GTOreAdapter.INSTANCE.transform(Materials.Copper.mMetaItemSubID, true);
            return h.serverPlayer().worldObj.getBlock(table[3], table[4], table[5]) == ore.getBlock();
        }), "");

        craft(ManaProspector.manasteel, table);
        craft(ManaProspector.terrasteel, table);

        h.serverDo(() -> {
            EntityPlayerMP p = h.serverPlayer();
            ItemStack terra = null;
            for (ItemStack s : p.inventory.mainInventory) if (s != null && s.getItem() == ManaProspector.terrasteel) terra = s.copy();
            clear(p);
            p.inventory.setInventorySlotContents(0, new ItemStack(ManaProspector.manasteel));
            p.inventory.setInventorySlotContents(1, terra);
            ItemStack tablet = new ItemStack(ModItems.manaTablet);
            ((IManaItem) tablet.getItem()).addMana(tablet, 20000);
            p.inventory.setInventorySlotContents(TABLET_SLOT, tablet);
            p.inventoryContainer.detectAndSendChanges();
        });
        h.ticks(10);
        h.check("crafted terrasteel prospector in hand slot", h.server(() -> {
            ItemStack s = h.serverPlayer().inventory.getStackInSlot(1);
            return s != null && s.getItem() == ManaProspector.terrasteel;
        }), "");

        // Manasteel ore scan.
        boolean opened = use(0);
        h.check("manasteel scan opens the map", opened, screenName());
        h.check("manasteel scan spends 2000 mana", mana() == 18000, "tablet " + mana());
        boolean copper = h.waitFor(400, () -> totals().contains("Copper"));
        h.check("survey lists the placed copper", copper, totals());
        h.check("survey received chunk results", h.client(() -> received() >= 25), "received " + h.client(this::received));
        h.ticks(10);
        h.screenshot("manaprospector_manasteel");
        close();

        // Sneak-use the terrasteel: fluid mode, free, no map.
        h.clientDo(() -> h.mc().thePlayer.inventory.currentItem = 1);
        boolean sneaking = h.waitFor(40, () -> { sneak(true); return h.server(() -> h.serverPlayer().isSneaking()); });
        h.check("server sees the player sneaking", sneaking, "");
        int chatBefore = chat.lines.size();
        h.clientDo(() -> h.mc().playerController.sendUseItem(h.mc().thePlayer, h.mc().theWorld, h.mc().thePlayer.getHeldItem()));
        h.ticks(10);
        h.clientDo(() -> sneak(false));
        int mode = h.server(() -> {
            ItemStack s = h.serverPlayer().inventory.getStackInSlot(1);
            return s != null && s.hasTagCompound() ? (int) s.getTagCompound().getByte("Mode") : 0;
        });
        h.check("sneak-use switches the terrasteel to fluid mode", mode == 1, "Mode=" + mode);
        h.check("mode switch is free", mana() == 18000, "tablet " + mana());
        h.check("mode switch opens no map", h.client(() -> !(h.mc().currentScreen instanceof GuiManaProspector)), screenName());
        h.check("mode switch says fluid prospecting", h.waitFor(20, () -> chat.lines.size() > chatBefore
            && chat.all().contains("Underground fluid prospecting")), chat.all());
        h.ticks(20);

        // Terrasteel fluid scan.
        opened = use(1);
        h.check("terrasteel fluid scan opens the map", opened && h.client(() -> h.mc().currentScreen instanceof GuiManaProspector
            && ((GuiManaProspector) h.mc().currentScreen).fluid), screenName());
        h.check("terrasteel scan spends 8000 mana", mana() == 10000, "tablet " + mana());
        h.check("fluid survey received chunk results", h.waitFor(400, () -> received() >= 81), "received " + h.client(this::received));
        h.screenshot("manaprospector_terrasteel_fluid");
        close();

        // Not enough mana.
        h.serverDo(() -> {
            ItemStack tablet = h.serverPlayer().inventory.getStackInSlot(TABLET_SLOT);
            IManaItem item = (IManaItem) tablet.getItem();
            item.addMana(tablet, -item.getMana(tablet));
            h.serverPlayer().inventoryContainer.detectAndSendChanges();
        });
        h.ticks(5);
        h.check("tablet emptied", mana() == 0, "tablet " + mana());
        opened = use(0);
        h.check("empty tablet opens no map", !opened, screenName());
        h.check("empty tablet says there is not enough mana", h.waitFor(20, () -> chat.all().contains("not enough mana")), chat.all());

        tooltips();
        h.clientDo(() -> MinecraftForge.EVENT_BUS.unregister(chat));
    }

    private void icons() throws Exception {
        for (Item item : new Item[]{ManaProspector.manasteel, ManaProspector.terrasteel}) {
            String name = h.client(() -> {
                IIcon icon = item.getIconFromDamage(0);
                return icon == null ? "null" : icon.getIconName() + " " + icon.getIconWidth() + "x" + icon.getIconHeight();
            });
            h.check(item.getUnlocalizedName() + " icon registered", name.startsWith("manaprospector:") && !name.endsWith(" 0x0"), name);
        }
    }

    private static void clear(EntityPlayerMP p) {
        for (int i = 0; i < p.inventory.mainInventory.length; i++) p.inventory.mainInventory[i] = null;
    }

    private static boolean matches(Object input, ItemStack stack) {
        if (stack == null || input == null) return false;
        if (input instanceof ItemStack) return OreDictionary.itemMatches((ItemStack) input, stack, false);
        if (input instanceof List) {
            for (Object o : (List<?>) input) if (o instanceof ItemStack && OreDictionary.itemMatches((ItemStack) o, stack, false)) return true;
        }
        return false;
    }

    private static ItemStack first(Object input) {
        ItemStack s = null;
        if (input instanceof ItemStack) s = (ItemStack) input;
        else if (input instanceof List && !((List<?>) input).isEmpty()) s = (ItemStack) ((List<?>) input).get(0);
        if (s == null) return null;
        s = s.copy();
        if (s.getItemDamage() == OreDictionary.WILDCARD_VALUE) s.setItemDamage(0);
        s.stackSize = 1;
        return s;
    }

    private void craft(Item result, int[] t) throws Exception {
        ShapedOreRecipe recipe = null;
        for (Object o : CraftingManager.getInstance().getRecipeList()) {
            IRecipe r = (IRecipe) o;
            if (r instanceof ShapedOreRecipe && r.getRecipeOutput() != null && r.getRecipeOutput().getItem() == result) recipe = (ShapedOreRecipe) r;
        }
        if (!h.check("recipe registered for " + result.getUnlocalizedName(), recipe != null, "")) return;
        Object[] input = recipe.getInput();
        h.serverDo(() -> {
            EntityPlayerMP p = h.serverPlayer();
            ItemStack keep = null;
            for (ItemStack s : p.inventory.mainInventory) if (s != null && s.getItem() == ManaProspector.manasteel) keep = s.copy();
            clear(p);
            for (Object in : input) {
                if (in == null) continue;
                if (keep != null && matches(in, keep)) { p.inventory.addItemStackToInventory(keep); keep = null; continue; }
                ItemStack give = first(in);
                if (give != null) p.inventory.addItemStackToInventory(give);
            }
            p.inventoryContainer.detectAndSendChanges();
        });
        h.ticks(10);
        h.clientDo(() -> {
            Minecraft mc = h.mc();
            mc.thePlayer.inventory.currentItem = 8;
            mc.playerController.onPlayerRightClick(mc.thePlayer, mc.theWorld, null, t[0], t[1], t[2], 1,
                Vec3.createVectorHelper(t[0] + 0.5, t[1] + 1, t[2] + 0.5));
        });
        boolean open = h.waitFor(60, () -> h.mc().thePlayer.openContainer instanceof ContainerWorkbench);
        if (!h.check("crafting table opens for " + result.getUnlocalizedName(), open, "")) return;
        String missing = h.client(() -> {
            Minecraft mc = h.mc();
            Container c = mc.thePlayer.openContainer;
            StringBuilder miss = new StringBuilder();
            for (int i = 0; i < 9 && i < input.length; i++) {
                if (input[i] == null) continue;
                int from = -1;
                for (int s = 10; s <= 45; s++) if (matches(input[i], c.getSlot(s).getStack())) { from = s; break; }
                if (from < 0) { miss.append(i).append(' '); continue; }
                mc.playerController.windowClick(c.windowId, from, 0, 0, mc.thePlayer);
                mc.playerController.windowClick(c.windowId, 1 + i, 1, 0, mc.thePlayer);
                mc.playerController.windowClick(c.windowId, from, 0, 0, mc.thePlayer);
            }
            return miss.toString();
        });
        boolean ready = h.waitFor(40, () -> {
            ItemStack out = h.mc().thePlayer.openContainer.getSlot(0).getStack();
            return out != null && out.getItem() == result;
        });
        h.check("recipe for " + result.getUnlocalizedName() + " shows its result", ready && missing.isEmpty(),
            missing.isEmpty() ? "" : "no stack for grid slots " + missing);
        h.clientDo(() -> h.mc().playerController.windowClick(h.mc().thePlayer.openContainer.windowId, 0, 0, 1, h.mc().thePlayer));
        h.ticks(10);
        h.clientDo(() -> h.mc().thePlayer.closeScreen());
        h.ticks(10);
        h.check("crafted " + result.getUnlocalizedName() + " in survival", h.server(() -> {
            for (ItemStack s : h.serverPlayer().inventory.mainInventory) if (s != null && s.getItem() == result) return true;
            return false;
        }), "");
    }

    private boolean use(int slot) throws Exception {
        h.clientDo(() -> h.mc().thePlayer.inventory.currentItem = slot);
        h.ticks(3);
        h.clientDo(() -> h.mc().playerController.sendUseItem(h.mc().thePlayer, h.mc().theWorld, h.mc().thePlayer.getHeldItem()));
        return h.waitFor(100, () -> h.mc().currentScreen instanceof GuiManaProspector);
    }

    private void close() throws Exception {
        h.clientDo(() -> h.mc().thePlayer.closeScreen());
        h.ticks(10);
    }

    private int mana() throws Exception {
        return h.server(() -> {
            ItemStack tablet = h.serverPlayer().inventory.getStackInSlot(TABLET_SLOT);
            return tablet != null && tablet.getItem() instanceof IManaItem ? ((IManaItem) tablet.getItem()).getMana(tablet) : -1;
        });
    }

    private Object field(String name) throws Exception {
        if (!(h.mc().currentScreen instanceof GuiManaProspector)) return null;
        Field f = GuiManaProspector.class.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(h.mc().currentScreen);
    }

    private String totals() throws Exception {
        return h.client(() -> {
            Object m = field("totals");
            return m == null ? "no survey screen" : String.valueOf(((Map<?, ?>) m).keySet());
        });
    }

    private int received() throws Exception {
        Object r = field("received");
        return r == null ? -1 : (Integer) r;
    }

    private String screenName() throws Exception {
        return h.client(() -> h.mc().currentScreen == null ? "no screen" : h.mc().currentScreen.getClass().getSimpleName());
    }

    private void sneak(boolean down) {
        KeyBinding.setKeyBindState(h.mc().gameSettings.keyBindSneak.getKeyCode(), down);
    }

    @SuppressWarnings("unchecked")
    private void tooltips() throws Exception {
        String steel = h.client(() -> String.join(" / ", (List<String>) new ItemStack(ManaProspector.manasteel).getTooltip(h.mc().thePlayer, false)));
        String terra = h.client(() -> String.join(" / ", (List<String>) new ItemStack(ManaProspector.terrasteel).getTooltip(h.mc().thePlayer, false)));
        h.check("manasteel name and tooltip", steel.contains("Manasteel Prospector") && steel.contains("5 × 5 chunks")
            && steel.contains("2000 mana per scan") && !steel.contains("manaprospector."), steel);
        h.check("terrasteel name and tooltip", terra.contains("Terrasteel Prospector") && terra.contains("9 × 9 chunks")
            && terra.contains("8000 mana per scan") && terra.contains("Sneak and use") && !terra.contains("manaprospector."), terra);
    }
}
