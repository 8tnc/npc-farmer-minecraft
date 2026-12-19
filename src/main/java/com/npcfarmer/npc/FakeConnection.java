package com.npcfarmer.npc;

import io.netty.channel.Channel;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;

import javax.annotation.Nullable;
import java.lang.reflect.Field;

/**
 * Conexión falsa sin cliente real detrás. Usa un EmbeddedChannel (en memoria)
 * para que Forge y el código vanilla que consultan el canal funcionen, y
 * descarta todos los paquetes salientes.
 */
public class FakeConnection extends Connection {
    private static final Field CHANNEL_FIELD = findChannelField();

    public FakeConnection() {
        super(PacketFlow.SERVERBOUND);
        try {
            CHANNEL_FIELD.set(this, new EmbeddedChannel());
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("No se pudo crear la conexión falsa", e);
        }
    }

    // Se busca por tipo y no por nombre, así funciona igual en desarrollo (nombres Mojang) y en producción (SRG)
    private static Field findChannelField() {
        for (Field field : Connection.class.getDeclaredFields()) {
            if (field.getType() == Channel.class) {
                field.setAccessible(true);
                return field;
            }
        }
        throw new IllegalStateException("No se encontró el campo Channel en Connection");
    }

    @Override
    public void send(Packet<?> packet) {
    }

    @Override
    public void send(Packet<?> packet, @Nullable PacketSendListener listener) {
        // Simula un envío correcto: necesario para que la desconexión (kick, /stop) se complete
        if (listener != null) {
            listener.onSuccess();
        }
    }

    @Override
    public void setReadOnly() {
    }

    @Override
    public void tick() {
    }
}
