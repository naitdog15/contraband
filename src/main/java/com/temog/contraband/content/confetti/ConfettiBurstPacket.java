// E3, T6/T2. S2C only: no C2S validation needed. Replaces the 1.21 ClientBoundParticlePacket.Kind.CONFETTI path
// (H/common/network/ClientBoundParticlePacket.java:58,108); Supplementaries' own 1.20.1 packet carries only one
// Integer extraData, not an array of colours, so this is its own packet type (E3.md s2, ClientBoundParticlePacket row).
package com.temog.contraband.content.confetti;

import com.temog.contraband.client.network.ClientPacketHandlers;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.Arrays;
import java.util.function.Supplier;

/** HEAD-created shared type: referenced from ContrabandNetwork (s4.2) and from both content and client E3 code. */
public record ConfettiBurstPacket(Vec3 pos, Vec3 dir, float scale, int[] colors) {
    public static final int MAX_COLORS = 64;

    /** Truncates to MAX_COLORS so decode never throws on a pack with a huge configured max_colors. */
    public static ConfettiBurstPacket of(Vec3 pos, Vec3 dir, float scale, int[] colors) {
        return new ConfettiBurstPacket(pos, dir, scale, colors.length > MAX_COLORS ? Arrays.copyOf(colors, MAX_COLORS) : colors);
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeDouble(pos.x);
        buf.writeDouble(pos.y);
        buf.writeDouble(pos.z);
        buf.writeDouble(dir.x);
        buf.writeDouble(dir.y);
        buf.writeDouble(dir.z);
        buf.writeFloat(scale);
        buf.writeVarIntArray(colors);
    }

    public static ConfettiBurstPacket decode(FriendlyByteBuf buf) {
        Vec3 pos = new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
        Vec3 dir = new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
        float scale = buf.readFloat();
        return new ConfettiBurstPacket(pos, dir, scale, buf.readVarIntArray(MAX_COLORS));
    }

    /** consumerMainThread already enqueues on the main thread and marks handled. Also the entry point for the
     *  local (user's own client) spawn in ConfettiPopperUse, so both paths share one body. */
    public void handle(Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPacketHandlers.confettiBurst(this));
    }
}
