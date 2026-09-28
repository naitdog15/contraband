// D2: S2C packet both sides execute (approach C, H12). Replaces H's ClientBoundPulleyAttemptPacket
// (H common/network/ClientBoundPulleyAttemptPacket.java): the server already resolved and ran the step, the client
// re-resolves with the same inputs and runs the same one-step mover. Registered at fixed index 3 in
// ContrabandNetwork (HEAD pass). translation/D2.md s3a.
package com.temog.contraband.content.pulley;

import com.temog.contraband.client.network.ClientPacketHandlers;
import com.temog.contraband.network.ContrabandNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;
import io.netty.handler.codec.DecoderException;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

/** S2C only, so there is no C2S validation to write (CONVENTIONS s7); the decoder still bounds sizes. */
public record PulleyStepPacket(ResourceKey<Level> dimension, List<BlockPos> pulleys, ResourceLocation ropeBlock,
                                boolean extending, int animationTicks, int totalPullLimit) {
    public static final int MAX_PULLEYS = 64;

    public void encode(FriendlyByteBuf buf) {
        buf.writeResourceKey(dimension);
        buf.writeCollection(pulleys, FriendlyByteBuf::writeBlockPos);   // pulleys.get(0) = primary
        buf.writeResourceLocation(ropeBlock);
        buf.writeBoolean(extending);
        buf.writeVarInt(animationTicks);
        buf.writeVarInt(totalPullLimit);
    }

    public static PulleyStepPacket decode(FriendlyByteBuf buf) {
        ResourceKey<Level> dim = buf.readResourceKey(Registries.DIMENSION);
        List<BlockPos> pulleys = buf.readList(FriendlyByteBuf::readBlockPos);
        if (pulleys.isEmpty() || pulleys.size() > MAX_PULLEYS) throw new DecoderException("bad pulley count " + pulleys.size());
        return new PulleyStepPacket(dim, List.copyOf(pulleys), buf.readResourceLocation(), buf.readBoolean(),
                Mth.clamp(buf.readVarInt(), 2, 127), Mth.clamp(buf.readVarInt(), 1, MAX_PULLEYS * 128));
    }

    /** consumerMainThread already enqueues and marks handled (translation/M0b.md:419-421). */
    public void handle(Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPacketHandlers.pulleyStep(this));
    }

    static void sendToTrackers(ServerLevel level, PulleyStepPacket msg) {
        Set<ServerPlayer> players = new LinkedHashSet<>();
        for (BlockPos p : msg.pulleys()) players.addAll(level.getChunkSource().chunkMap.getPlayers(new ChunkPos(p), false));
        for (ServerPlayer sp : players) {
            ContrabandNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> sp), msg);
        }
    }
}
