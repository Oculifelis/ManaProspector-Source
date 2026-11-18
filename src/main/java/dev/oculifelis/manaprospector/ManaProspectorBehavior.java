package dev.oculifelis.manaprospector;

import com.gregtechceu.gtceu.api.gui.GuiTextures;
import com.gregtechceu.gtceu.api.gui.misc.ProspectorMode;
import com.gregtechceu.gtceu.api.gui.widget.ProspectingMapWidget;
import com.gregtechceu.gtceu.api.item.component.IAddInformation;
import com.gregtechceu.gtceu.api.item.component.IItemUIFactory;
import com.lowdragmc.lowdraglib.gui.factory.HeldItemUIFactory;
import com.lowdragmc.lowdraglib.gui.modular.ModularUI;
import com.lowdragmc.lowdraglib.gui.texture.GuiTextureGroup;
import com.lowdragmc.lowdraglib.gui.widget.SwitchWidget;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import vazkii.botania.api.mana.ManaItemHandler;

/**
 * Opens GregTech's prospecting map, paid for with Botania mana once per scan.
 * The map widget only drains energy from GregTech's own scanner behavior, so nothing is drained per tick here.
 */
public final class ManaProspectorBehavior implements IItemUIFactory, IAddInformation {
    private final ProspectorTier tier;
    private final ProspectorMode<?>[] modes;

    public ManaProspectorBehavior(ProspectorTier tier, ProspectorMode<?>... modes) {
        this.tier = tier;
        this.modes = Arrays.stream(modes).filter(Objects::nonNull).toArray(ProspectorMode[]::new);
    }

    public ProspectorTier tier() {
        return tier;
    }

    public List<ProspectorMode<?>> modes() {
        return List.of(modes);
    }

    public ProspectorMode<?> getMode(ItemStack stack) {
        var tag = stack.getTag();
        return tag == null ? modes[0] : modes[Math.floorMod(tag.getInt("Mode"), modes.length)];
    }

    /** Map radius as GregTech's widget expects it: the player's chunk plus the configured radius. */
    public int widgetRadius() {
        return tier.radius() + 1;
    }

    /** Draws one scan's worth of mana. Creative players scan for free. */
    public boolean payForScan(ItemStack stack, Player player) {
        if (player.isCreative()) return true;
        int cost = tier.manaPerScan();
        return cost <= 0 || ManaItemHandler.instance().requestManaExactForTool(stack, player, cost, true);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Item item, Level level, Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (player.isShiftKeyDown() && modes.length > 1) {
            if (!level.isClientSide) {
                var tag = held.getOrCreateTag();
                tag.putInt("Mode", (tag.getInt("Mode") + 1) % modes.length);
                player.sendSystemMessage(Component.translatable(getMode(held).unlocalizedName));
            }
            return InteractionResultHolder.success(held);
        }
        if (level.isClientSide) return InteractionResultHolder.success(held);
        if (!payForScan(held, player)) {
            player.displayClientMessage(Component.translatable("message.manaprospector.not_enough_mana", tier.manaPerScan())
                    .withStyle(ChatFormatting.RED), true);
            return InteractionResultHolder.fail(held);
        }
        return IItemUIFactory.super.use(item, level, player, hand);
    }

    @Override
    public ModularUI createUI(HeldItemUIFactory.HeldItemHolder holder, Player player) {
        ProspectorMode<?> mode = getMode(player.getItemInHand(InteractionHand.MAIN_HAND));
        ProspectingMapWidget map = new ProspectingMapWidget(4, 4, 324, 192, widgetRadius(), mode, 1);
        return new ModularUI(332, 200, holder, player)
                .background(GuiTextures.BACKGROUND)
                .widget(map)
                .widget(new SwitchWidget(-20, 4, 18, 18, (cd, pressed) -> map.setDarkMode(pressed))
                        .setSupplier(map::isDarkMode)
                        .setTexture(
                                new GuiTextureGroup(GuiTextures.BUTTON, GuiTextures.PROGRESS_BAR_SOLAR_STEAM.get(true).copy()
                                        .getSubTexture(0.0, 0.5, 1.0, 0.5).scale(0.8F)),
                                new GuiTextureGroup(GuiTextures.BUTTON, GuiTextures.PROGRESS_BAR_SOLAR_STEAM.get(true).copy()
                                        .getSubTexture(0.0, 0.0, 1.0, 0.5).scale(0.8F))));
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        int size = tier.radius() * 2 + 1;
        tooltip.add(Component.translatable("tooltip.manaprospector.area", size, size).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.manaprospector.cost", tier.manaPerScan()).withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("metaitem.prospector.tooltip.modes"));
        for (ProspectorMode<?> mode : modes) {
            tooltip.add(Component.literal(" -").append(Component.translatable(mode.unlocalizedName)));
        }
        if (modes.length > 1) {
            tooltip.add(Component.translatable("tooltip.manaprospector.switch").withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}
