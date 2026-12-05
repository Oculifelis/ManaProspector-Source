package dev.oculifelis.manaprospector;

import com.gregtechceu.gtceu.api.gui.misc.ProspectorMode;
import com.gregtechceu.gtceu.api.item.ComponentItem;
import com.gregtechceu.gtceu.config.ConfigHolder;
import com.mojang.serialization.Codec;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(ManaProspector.MOD_ID)
public final class ManaProspector {
    public static final String MOD_ID = "manaprospector";
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MOD_ID);
    private static final DeferredRegister<DataComponentType<?>> COMPONENTS =
            DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, MOD_ID);

    /** Index of the selected prospector mode, saved on the stack and synced to the client. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> MODE = COMPONENTS.register("mode",
            () -> DataComponentType.<Integer>builder().persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT).build());

    public static final DeferredItem<ComponentItem> MANASTEEL_PROSPECTOR = ITEMS.register("manasteel_prospector",
            () -> prospector(Rarity.UNCOMMON, ProspectorTier.MANASTEEL, ProspectorMode.ORE));
    public static final DeferredItem<ComponentItem> TERRASTEEL_PROSPECTOR = ITEMS.register("terrasteel_prospector",
            () -> prospector(Rarity.RARE, ProspectorTier.TERRASTEEL, ProspectorMode.ORE, ProspectorMode.FLUID,
                    ConfigHolder.INSTANCE.machines.doBedrockOres ? ProspectorMode.BEDROCK_ORE : null));

    public ManaProspector(IEventBus bus, ModContainer container) {
        ITEMS.register(bus);
        COMPONENTS.register(bus);
        bus.addListener(ManaProspector::addToTabs);
        container.registerConfig(ModConfig.Type.SERVER, ProspectorConfig.SPEC);
    }

    private static ComponentItem prospector(Rarity rarity, ProspectorTier tier, ProspectorMode<?>... modes) {
        ComponentItem item = new ComponentItem(new Item.Properties().stacksTo(1).rarity(rarity));
        item.attachComponents(new ManaProspectorBehavior(tier, modes));
        return item;
    }

    private static void addToTabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(MANASTEEL_PROSPECTOR);
            event.accept(TERRASTEEL_PROSPECTOR);
        }
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
