package dev.oculifelis.manaprospector;

import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;

public final class ConfigSync implements IMessage {
    private ProspectorConfig settings;

    public ConfigSync() {}
    ConfigSync(ProspectorConfig settings) { this.settings = settings; }

    @Override public void fromBytes(ByteBuf buf) {
        settings = new ProspectorConfig(buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt());
    }

    @Override public void toBytes(ByteBuf buf) {
        buf.writeInt(settings.manasteelRadius).writeInt(settings.manasteelCost)
            .writeInt(settings.terrasteelRadius).writeInt(settings.terrasteelCost);
    }

    public static final class Handler implements IMessageHandler<ConfigSync, IMessage> {
        @Override public IMessage onMessage(ConfigSync packet, MessageContext context) {
            ManaProspector.proxy.receiveSettings(packet.settings);
            return null;
        }
    }
}
