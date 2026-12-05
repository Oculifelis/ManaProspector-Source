package dev.oculifelis.manaprospector;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;
import vazkii.botania.api.mana.ManaItemHandler;

import java.util.List;

public final class ItemManaProspector extends Item {
    private final boolean terra;

    ItemManaProspector(String key, boolean terra) {
        this.terra = terra;
        setMaxStackSize(1);
        setUnlocalizedName(ManaProspector.ID + "." + key);
        setTextureName(ManaProspector.ID + ":" + key);
        setCreativeTab(CreativeTabs.tabTools);
    }

    boolean fluid(ItemStack stack) {
        return terra && stack.hasTagCompound() && stack.getTagCompound().getByte("Mode") == 1;
    }

    boolean spendMana(ItemStack stack, EntityPlayer player) {
        int cost = ProspectorConfig.server().cost(terra);
        return cost == 0 || player.capabilities.isCreativeMode
            || ManaItemHandler.requestManaExactForTool(stack, player, cost, true);
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (world.isRemote || !(player instanceof EntityPlayerMP)) return stack;
        if (player.isSneaking()) {
            if (terra) {
                boolean next = !fluid(stack);
                if (!stack.hasTagCompound()) stack.setTagCompound(new NBTTagCompound());
                stack.getTagCompound().setByte("Mode", (byte) (next ? 1 : 0));
                player.addChatMessage(new ChatComponentTranslation(next ? "manaprospector.fluid" : "manaprospector.ore"));
            }
            return stack;
        }
        if (spendMana(stack, player)) {
            ManaProspector.scans.start((EntityPlayerMP) player, fluid(stack), ProspectorConfig.server().radius(terra));
        } else {
            player.addChatMessage(new ChatComponentTranslation("manaprospector.no_mana"));
        }
        return stack;
    }

    @Override
    @SideOnly(Side.CLIENT)
    @SuppressWarnings({"rawtypes", "unchecked"})
    public void addInformation(ItemStack stack, EntityPlayer player, List lines, boolean advanced) {
        ProspectorConfig config = ProspectorConfig.forSide(true);
        lines.add(StatCollector.translateToLocalFormatted("manaprospector.tooltip", config.radius(terra) * 2 + 1, config.cost(terra)));
        lines.add(StatCollector.translateToLocal(fluid(stack) ? "manaprospector.fluid" : "manaprospector.ore"));
        if (terra) lines.add(StatCollector.translateToLocal("manaprospector.switch"));
    }
}
