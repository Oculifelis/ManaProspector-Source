package dev.oculifelis.manaprospector;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.SidedProxy;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPostInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.event.FMLServerStoppingEvent;
import cpw.mods.fml.common.registry.GameRegistry;
import gregtech.api.enums.ItemList;
import gregtech.api.enums.Materials;
import gregtech.api.enums.OrePrefixes;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.ShapedOreRecipe;

@Mod(modid = ManaProspector.ID, name = "Mana Prospector", version = "0.2.0", acceptedMinecraftVersions = "[1.7.10]",
    dependencies = "required-after:gregtech@[5.09.52.594,);required-after:Botania;after:visualprospecting;after:Thaumcraft")
public final class ManaProspector {
    public static final String ID = "manaprospector";
    static ItemManaProspector manasteel;
    static ItemManaProspector terrasteel;
    static final ChunkScanService scans = new ChunkScanService();

    @SidedProxy(clientSide = "dev.oculifelis.manaprospector.ClientProxy", serverSide = "dev.oculifelis.manaprospector.CommonProxy")
    public static CommonProxy proxy;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        ProspectorConfig.load(event.getSuggestedConfigurationFile());
        manasteel = new ItemManaProspector("manasteel_prospector", false);
        terrasteel = new ItemManaProspector("terrasteel_prospector", true);
        GameRegistry.registerItem(manasteel, "manasteel_prospector");
        GameRegistry.registerItem(terrasteel, "terrasteel_prospector");
        SurveyPacket.register();
        FMLCommonHandler.instance().bus().register(scans);
        proxy.init();
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        if (!ProspectorConfig.server().recipes) return;
        GameRegistry.addRecipe(new ShapedOreRecipe(new ItemStack(manasteel), "EPS", "MCM", "MGM",
            'E', ItemList.Emitter_LV.get(1), 'P', "manaPearl", 'S', ItemList.Sensor_LV.get(1),
            'M', "ingotManasteel", 'C', OrePrefixes.circuit.get(Materials.LV).toString(), 'G', Blocks.glass_pane));
        GameRegistry.addRecipe(new ShapedOreRecipe(new ItemStack(terrasteel), "EDS", "TCT", "TPT",
            'E', ItemList.Emitter_HV.get(1), 'D', "manaDiamond", 'S', ItemList.Sensor_HV.get(1),
            'T', "ingotTerrasteel", 'C', OrePrefixes.circuit.get(Materials.HV).toString(), 'P', manasteel));
    }

    @Mod.EventHandler
    public void postInit(FMLPostInitializationEvent event) {
        if (Loader.isModLoaded("Thaumcraft")) ThaumcraftCompat.register();
    }

    @Mod.EventHandler
    public void stop(FMLServerStoppingEvent event) {
        scans.clear();
    }
}
