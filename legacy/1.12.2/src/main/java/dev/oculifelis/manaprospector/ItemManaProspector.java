package dev.oculifelis.manaprospector;

import gregtech.api.gui.GuiTextures;
import gregtech.api.gui.ModularUI;
import gregtech.api.gui.widgets.ClickButtonWidget;
import gregtech.api.items.gui.ItemUIFactory;
import gregtech.api.items.gui.PlayerInventoryHolder;
import gregtech.common.terminal.app.prospector.ProspectorMode;
import gregtech.common.terminal.app.prospector.widget.WidgetOreList;
import gregtech.common.terminal.app.prospector.widget.WidgetProspectingMap;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import vazkii.botania.api.mana.ManaItemHandler;
import java.util.List;

public final class ItemManaProspector extends Item implements ItemUIFactory {
    private final boolean terrasteel;

    ItemManaProspector(String metal, boolean terrasteel) {
        this.terrasteel = terrasteel;
        String id = metal + "_prospector";
        setRegistryName(ManaProspector.ID, id);
        setTranslationKey(ManaProspector.ID + "." + id);
        setCreativeTab(CreativeTabs.TOOLS);
        setMaxStackSize(1);
    }

    ProspectorMode mode(ItemStack stack) {
        return terrasteel && stack.hasTagCompound() && stack.getTagCompound().getInteger("Mode") == 1
            ? ProspectorMode.FLUID : ProspectorMode.ORE;
    }

    private void cycleMode(ItemStack stack) {
        if (!terrasteel) return;
        int next = mode(stack) == ProspectorMode.ORE ? 1 : 0;
        if (!stack.hasTagCompound()) stack.setTagCompound(new NBTTagCompound());
        stack.getTagCompound().setInteger("Mode", next);
    }

    boolean spendMana(ItemStack stack, EntityPlayer player) {
        int cost = ProspectorConfig.server().cost(terrasteel);
        return player.capabilities.isCreativeMode || cost == 0 || ManaItemHandler.requestManaExactForTool(stack, player, cost, true);
    }

    @Override public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
        ItemStack stack = player.getHeldItem(hand);
        if (!world.isRemote) {
            if (player.isSneaking()) {
                cycleMode(stack);
                player.sendStatusMessage(new TextComponentTranslation(mode(stack).unlocalizedName), true);
            } else if (spendMana(stack, player)) {
                PlayerInventoryHolder.openHandItemUI(player, hand);
            } else {
                player.sendStatusMessage(new TextComponentTranslation("message.manaprospector.not_enough_mana",
                    ProspectorConfig.server().cost(terrasteel)), true);
                return new ActionResult<>(EnumActionResult.FAIL, stack);
            }
        }
        return new ActionResult<>(EnumActionResult.SUCCESS, stack);
    }

    @Override public ModularUI createUI(PlayerInventoryHolder holder, EntityPlayer player) {
        int radius = ProspectorConfig.forSide(player.world.isRemote).radius(terrasteel);
        int pixels = 16 * (2 * radius + 1);
        int height = Math.max(160, pixels + 36);
        int width = pixels + 128;
        WidgetOreList ores = new WidgetOreList(pixels + 15, 19, 107, height - 28);
        WidgetProspectingMap map = new WidgetProspectingMap(7, 21, radius + 1, ores, mode(holder.getCurrentItem()), 1);
        if (player.world.isRemote) ManaProspector.proxy.configureMap(map);
        return ModularUI.builder(GuiTextures.BACKGROUND, width, height)
            .label(6, 5, getTranslationKey() + ".name")
            .label(6 + pixels / 2, 13, "N").label(6 + pixels / 2, 22 + pixels, "S")
            .widget(ores).widget(map)
            .widget(new ClickButtonWidget(width - 76, 3, 69, 13, "gui.manaprospector.dark",
                click -> { if (click.isClient) ManaProspector.proxy.toggleDark(map); }).setShouldClientCallback(true))
            .build(holder, player);
    }

    @SideOnly(Side.CLIENT)
    @Override public void addInformation(ItemStack stack, World world, List<String> lines, ITooltipFlag flags) {
        ProspectorConfig settings = ProspectorConfig.forSide(true);
        int chunks = 2 * settings.radius(terrasteel) + 1;
        lines.add(I18n.format("tooltip.manaprospector.area", chunks, chunks));
        lines.add(I18n.format("tooltip.manaprospector.cost", settings.cost(terrasteel)));
        if (terrasteel) {
            lines.add(I18n.format(mode(stack).unlocalizedName));
            lines.add(I18n.format("tooltip.manaprospector.switch"));
        }
    }
}
