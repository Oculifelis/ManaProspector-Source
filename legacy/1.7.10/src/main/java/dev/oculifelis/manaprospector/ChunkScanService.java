package dev.oculifelis.manaprospector;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import gregtech.common.GTWorldgenerator;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.MathHelper;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class ChunkScanService {
    private final ArrayDeque<Request> active = new ArrayDeque<>();
    private int sequence;

    void start(EntityPlayerMP player, boolean fluid, int radius) {
        cancel(player);
        Request request = new Request(++sequence, player, fluid, radius);
        active.addLast(request);
        SurveyPacket.send(player, SurveyPacket.open(request.id, request.world.provider.dimensionId, request.x, request.z, radius, fluid));
    }

    @SubscribeEvent
    public void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.player instanceof EntityPlayerMP) {
            SurveyPacket.send((EntityPlayerMP) event.player, SurveyPacket.settings(ProspectorConfig.server()));
        }
    }

    @SubscribeEvent
    public void leave(PlayerEvent.PlayerLoggedOutEvent event) { cancel(event.player); }

    @SubscribeEvent
    public void moveWorld(PlayerEvent.PlayerChangedDimensionEvent event) { cancel(event.player); }

    private void cancel(EntityPlayer player) {
        active.removeIf(request -> request.player.getUniqueID().equals(player.getUniqueID()));
    }

    void clear() {
        active.clear();
        ChunkSurvey.clearTypes();
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || active.isEmpty()) return;
        long deadline = System.nanoTime() + 4000000L;
        int budget = ProspectorConfig.server().chunksPerTick;
        for (int i = 0; i < budget && !active.isEmpty(); i++) {
            Request r = active.removeFirst();
            if (!r.player.isDead && r.player.worldObj == r.world && !r.advance(deadline)) active.addLast(r);
            if (System.nanoTime() >= deadline) break;
        }
    }

    private static final class Request {
        final int id, x, z, radius, width;
        final boolean fluid;
        final EntityPlayerMP player;
        final WorldServer world;
        int index;
        ChunkSurvey survey;

        Request(int id, EntityPlayerMP player, boolean fluid, int radius) {
            this.id = id;
            this.player = player;
            this.world = (WorldServer) player.worldObj;
            this.fluid = fluid;
            this.radius = radius;
            this.width = radius * 2 + 1;
            this.x = MathHelper.floor_double(player.posX) >> 4;
            this.z = MathHelper.floor_double(player.posZ) >> 4;
        }

        boolean advance(long deadline) {
            int cx = x - radius + index % width;
            int cz = z - radius + index / width;
            Chunk chunk = ChunkSurvey.loaded(world, cx, cz);
            if (chunk != null) {
                if (survey == null || survey.chunk != chunk) survey = new ChunkSurvey(chunk, fluid, ProspectorConfig.server().showSmallOres);
                if (!survey.advance(deadline)) return false;
            }
            List<SurveyEntry> found = chunk == null ? Collections.emptyList() : new ArrayList<>(survey.entries.values());
            boolean center = !fluid && GTWorldgenerator.isOreChunk(cx, cz);
            if (center && !found.isEmpty() && Loader.isModLoaded("visualprospecting")) {
                VisualProspectingCompat.sendOre(player, cx, cz);
            }
            for (int from = 0; from < Math.max(1, found.size()); from += SurveyPacket.PAGE_SIZE) {
                int to = Math.min(from + SurveyPacket.PAGE_SIZE, found.size());
                SurveyPacket.send(player, SurveyPacket.cell(id, cx, cz, chunk != null, center, found.subList(from, to)));
            }
            survey = null;
            return ++index == width * width;
        }
    }
}
