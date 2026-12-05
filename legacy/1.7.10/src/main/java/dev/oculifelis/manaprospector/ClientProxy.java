package dev.oculifelis.manaprospector;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.FMLNetworkEvent;
import net.minecraft.client.Minecraft;

import java.util.concurrent.ConcurrentLinkedQueue;

public final class ClientProxy extends CommonProxy {
    private final ConcurrentLinkedQueue<SurveyPacket> incoming = new ConcurrentLinkedQueue<>();
    private GuiManaProspector survey;
    static boolean dark = true;

    @Override
    public void init() { FMLCommonHandler.instance().bus().register(this); }

    @Override
    public void receive(SurveyPacket packet) { incoming.offer(packet); }

    @SubscribeEvent
    public void disconnect(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
        incoming.clear();
        // Apply the reset on the same thread that owns the screen.
        incoming.offer(new SurveyPacket());
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        SurveyPacket p;
        while ((p = incoming.poll()) != null) {
            if (p.kind == SurveyPacket.SETTINGS) {
                if (p.config == null) survey = null;
                ProspectorConfig.receive(p.config == null ? ProspectorConfig.server() : p.config);
            } else if (p.kind == SurveyPacket.OPEN) {
                if (mc.theWorld == null || mc.theWorld.provider.dimensionId != p.dimension) continue;
                survey = new GuiManaProspector(p);
                mc.displayGuiScreen(survey);
            } else if (survey != null && mc.theWorld != null && survey.dimension == mc.theWorld.provider.dimensionId && survey.accepts(p)) {
                survey.update(p);
                if (survey.fluid && p.loaded && Loader.isModLoaded("visualprospecting")) {
                    for (SurveyEntry e : p.entries) ClientVisualProspecting.record(survey.dimension, p.x, p.z, e);
                }
            }
        }
    }
}
