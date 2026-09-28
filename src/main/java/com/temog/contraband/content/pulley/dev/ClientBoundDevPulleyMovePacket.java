// D5 dev-only trigger, no upstream counterpart. Runs the same single-block move on the client that the server
// just ran (translation/D5.md s3a item 8). Registered at fixed index 2 in ContrabandNetwork (HEAD pass).
package com.temog.contraband.content.pulley.dev;

import com.temog.contraband.client.network.ClientPacketHandlers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public record ClientBoundDevPulleyMovePacket(BlockPos src, Direction dir, int ticks, DevPulleyMove.Mode mode) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeBlockPos(src);
        buf.writeEnum(dir);
        buf.writeVarInt(ticks);
        buf.writeEnum(mode);
    }

    public static ClientBoundDevPulleyMovePacket decode(FriendlyByteBuf buf) {
        return new ClientBoundDevPulleyMovePacket(buf.readBlockPos(), buf.readEnum(Direction.class),
                Mth.clamp(buf.readVarInt(), 2, 127), buf.readEnum(DevPulleyMove.Mode.class));
    }

    /** consumerMainThread already enqueues and marks handled (translation/M0b.md:419-421). */
    public void handle(Supplier<NetworkEvent.Context> ctx) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientPacketHandlers.devPulleyMove(this));
    }
}
