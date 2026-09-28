// B1 translation spec s2.2, s3.6. Replaces the 1.21 SyncCannonPacket (H common/network/SyncCannonPacket.java):
// one C2S packet carries the driver's aim/power/fire request; aim, power and ammo shown to all clients ride
// SynchedEntityData instead (no S2C packet of our own).
package com.temog.contraband.content.cannonboat;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record ServerBoundCannonBoatControlPacket(int entityId, float localYaw, float pitch, byte power, byte flags,
                                                  int sequence) {
    public static final byte AIM = 1, POWER = 2, FIRE = 4;

    public boolean has(byte flag) {
        return (flags & flag) != 0;
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(entityId);
        buf.writeFloat(localYaw);
        buf.writeFloat(pitch);
        buf.writeByte(power);
        buf.writeByte(flags);
        buf.writeVarInt(sequence);
    }

    public static ServerBoundCannonBoatControlPacket decode(FriendlyByteBuf buf) {
        return new ServerBoundCannonBoatControlPacket(buf.readVarInt(), buf.readFloat(), buf.readFloat(),
                buf.readByte(), buf.readByte(), buf.readVarInt());
    }

    /**
     * Registered via {@code consumerMainThread} (ContrabandNetwork), which already runs this on the main thread
     * and calls {@code setPacketHandled(true)}; nothing further to enqueue here. All trust decisions
     * (driver-or-menu-user, finite/clamped values, one aim per tick, rate limiting via readiness) live in
     * {@link CannonBoatEntity#handleControl}; this packet carries no trusted result.
     */
    public void handle(Supplier<NetworkEvent.Context> ctx) {
        ServerPlayer sender = ctx.get().getSender();
        if (sender != null && sender.level().getEntity(entityId) instanceof CannonBoatEntity boat) {
            boat.handleControl(sender, this);
        }
    }
}
