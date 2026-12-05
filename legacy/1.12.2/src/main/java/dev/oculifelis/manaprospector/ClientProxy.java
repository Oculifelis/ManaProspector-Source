package dev.oculifelis.manaprospector;

import gregtech.common.terminal.app.prospector.widget.WidgetProspectingMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;
import net.minecraftforge.fml.relauncher.Side;

@Mod.EventBusSubscriber(modid = ManaProspector.ID, value = Side.CLIENT)
public final class ClientProxy extends CommonProxy {
    private static boolean dark;

    @SubscribeEvent public static void registerModels(ModelRegistryEvent event) {
        for (ItemManaProspector item : new ItemManaProspector[]{ManaProspector.MANASTEEL, ManaProspector.TERRASTEEL})
            ModelLoader.setCustomModelResourceLocation(item, 0, new ModelResourceLocation(item.getRegistryName(), "inventory"));
    }

    @Override public void receiveSettings(ProspectorConfig settings) {
        Minecraft.getMinecraft().addScheduledTask(() -> ProspectorConfig.receive(settings));
    }

    @SubscribeEvent public static void onDisconnect(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
        Minecraft.getMinecraft().addScheduledTask(() -> ProspectorConfig.receive(ProspectorConfig.server()));
    }

    @Override public void configureMap(WidgetProspectingMap map) { map.setDarkMode(dark); }
    @Override public void toggleDark(WidgetProspectingMap map) {
        dark = !map.getDarkMode();
        map.setDarkMode(dark);
    }
}
