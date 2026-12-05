package dev.oculifelis.manaprospector;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.SidedProxy;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent.PlayerLoggedInEvent;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.relauncher.Side;

@Mod(modid = ManaProspector.ID, name = "Mana Prospector", version = "0.2.0", acceptedMinecraftVersions = "[1.12.2]",
    dependencies = "required-after:gregtech@[2.8.0,2.9);required-after:botania;after:thaumcraft")
@Mod.EventBusSubscriber(modid = ManaProspector.ID)
public final class ManaProspector {
    public static final String ID = "manaprospector";
    public static final ItemManaProspector MANASTEEL = new ItemManaProspector("manasteel", false);
    public static final ItemManaProspector TERRASTEEL = new ItemManaProspector("terrasteel", true);
    private static final SimpleNetworkWrapper NETWORK = NetworkRegistry.INSTANCE.newSimpleChannel(ID);

    @SidedProxy(clientSide = "dev.oculifelis.manaprospector.ClientProxy", serverSide = "dev.oculifelis.manaprospector.CommonProxy")
    public static CommonProxy proxy;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        ProspectorConfig.load(event.getSuggestedConfigurationFile());
        NETWORK.registerMessage(ConfigSync.Handler.class, ConfigSync.class, 0, Side.CLIENT);
        if (Loader.isModLoaded("thaumcraft")) MinecraftForge.EVENT_BUS.register(new ThaumcraftCompat());
    }

    @SubscribeEvent
    public static void registerItems(RegistryEvent.Register<Item> event) {
        event.getRegistry().registerAll(MANASTEEL, TERRASTEEL);
    }

    @SubscribeEvent
    public static void onLogin(PlayerLoggedInEvent event) {
        if (event.player instanceof EntityPlayerMP)
            NETWORK.sendTo(new ConfigSync(ProspectorConfig.server()), (EntityPlayerMP) event.player);
    }
}
