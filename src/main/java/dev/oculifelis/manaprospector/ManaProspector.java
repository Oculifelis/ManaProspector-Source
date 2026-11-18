package dev.oculifelis.manaprospector;

import com.gregtechceu.gtceu.api.gui.misc.ProspectorMode;
import com.gregtechceu.gtceu.api.item.ComponentItem;
import com.gregtechceu.gtceu.config.ConfigHolder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

@Mod(ManaProspector.MOD_ID)
public final class ManaProspector {
    public static final String MOD_ID = "manaprospector";
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, MOD_ID);

    public static final RegistryObject<ComponentItem> MANASTEEL_PROSPECTOR = ITEMS.register("manasteel_prospector",
            () -> prospector(Rarity.UNCOMMON, ProspectorTier.MANASTEEL, ProspectorMode.ORE));
    public static final RegistryObject<ComponentItem> TERRASTEEL_PROSPECTOR = ITEMS.register("terrasteel_prospector",
            () -> prospector(Rarity.RARE, ProspectorTier.TERRASTEEL, ProspectorMode.ORE, ProspectorMode.FLUID,
                    ConfigHolder.INSTANCE.machines.doBedrockOres ? ProspectorMode.BEDROCK_ORE : null));

    public ManaProspector() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        ITEMS.register(bus);
        bus.addListener(ManaProspector::addToTabs);
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, ProspectorConfig.SPEC);
    }

    private static ComponentItem prospector(Rarity rarity, ProspectorTier tier, ProspectorMode<?>... modes) {
        ComponentItem item = ComponentItem.create(new Item.Properties().stacksTo(1).rarity(rarity));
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
        return new ResourceLocation(MOD_ID, path);
    }
}
