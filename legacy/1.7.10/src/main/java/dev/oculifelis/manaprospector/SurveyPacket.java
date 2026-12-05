package dev.oculifelis.manaprospector;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class SurveyPacket implements IMessage {
    static final int SETTINGS = 0, OPEN = 1, CELL = 2, PAGE_SIZE = 64;
    private static SimpleNetworkWrapper channel;
    int kind, id, dimension, x, z, radius;
    boolean fluid, loaded, center;
    ProspectorConfig config;
    List<SurveyEntry> entries = Collections.emptyList();

    public SurveyPacket() {}

    static void register() {
        channel = NetworkRegistry.INSTANCE.newSimpleChannel(ManaProspector.ID);
        channel.registerMessage(Handler.class, SurveyPacket.class, 0, Side.CLIENT);
    }

    static void send(EntityPlayerMP player, SurveyPacket packet) { channel.sendTo(packet, player); }

    static SurveyPacket settings(ProspectorConfig config) {
        SurveyPacket p = new SurveyPacket();
        p.kind = SETTINGS;
        p.config = config;
        return p;
    }

    static SurveyPacket open(int id, int dimension, int x, int z, int radius, boolean fluid) {
        SurveyPacket p = new SurveyPacket();
        p.kind = OPEN;
        p.id = id;
        p.dimension = dimension;
        p.x = x;
        p.z = z;
        p.radius = radius;
        p.fluid = fluid;
        return p;
    }

    static SurveyPacket cell(int id, int x, int z, boolean loaded, boolean center, List<SurveyEntry> entries) {
        SurveyPacket p = new SurveyPacket();
        p.kind = CELL;
        p.id = id;
        p.x = x;
        p.z = z;
        p.loaded = loaded;
        p.center = center;
        p.entries = entries;
        return p;
    }

    @Override
    public void toBytes(ByteBuf out) {
        out.writeByte(kind);
        if (kind == SETTINGS) {
            out.writeByte(config.manasteelRadius).writeInt(config.manasteelCost);
            out.writeByte(config.terrasteelRadius).writeInt(config.terrasteelCost);
            out.writeByte(config.chunksPerTick).writeBoolean(config.showSmallOres).writeBoolean(config.recipes);
            return;
        }
        out.writeInt(id).writeInt(x).writeInt(z);
        if (kind == OPEN) {
            out.writeInt(dimension).writeByte(radius).writeBoolean(fluid);
            return;
        }
        out.writeBoolean(loaded).writeBoolean(center).writeByte(entries.size());
        for (SurveyEntry entry : entries) {
            ByteBufUtils.writeUTF8String(out, entry.id);
            ByteBufUtils.writeUTF8String(out, entry.languageKey);
            ByteBufUtils.writeUTF8String(out, entry.fallback);
            out.writeInt(entry.color).writeInt(entry.amount);
        }
    }

    @Override
    public void fromBytes(ByteBuf in) {
        kind = in.readUnsignedByte();
        if (kind == SETTINGS) {
            config = new ProspectorConfig(in.readUnsignedByte(), in.readInt(), in.readUnsignedByte(), in.readInt(),
                in.readUnsignedByte(), in.readBoolean(), in.readBoolean());
            return;
        }
        if (kind != OPEN && kind != CELL) throw new IllegalArgumentException("Unknown survey message");
        id = in.readInt();
        x = in.readInt();
        z = in.readInt();
        if (kind == OPEN) {
            dimension = in.readInt();
            radius = in.readUnsignedByte();
            if (radius < 1 || radius > 8) throw new IllegalArgumentException("Invalid survey radius");
            fluid = in.readBoolean();
            return;
        }
        loaded = in.readBoolean();
        center = in.readBoolean();
        int count = in.readUnsignedByte();
        if (count > PAGE_SIZE) throw new IllegalArgumentException("Invalid survey page");
        entries = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            entries.add(new SurveyEntry(ByteBufUtils.readUTF8String(in), ByteBufUtils.readUTF8String(in), ByteBufUtils.readUTF8String(in),
                in.readInt(), in.readInt()));
        }
    }

    public static final class Handler implements IMessageHandler<SurveyPacket, IMessage> {
        @Override
        public IMessage onMessage(SurveyPacket packet, MessageContext context) {
            ManaProspector.proxy.receive(packet);
            return null;
        }
    }
}
