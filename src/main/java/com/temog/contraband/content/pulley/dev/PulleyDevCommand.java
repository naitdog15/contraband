// D5 dev-only trigger (REVIEWED-PLAN D5, no upstream counterpart): exercises a single MovingPulleyBlock move
// without D2's continuous mover. Registered only when ENABLED (translation/D5.md s3a item 6).
package com.temog.contraband.content.pulley.dev;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.temog.contraband.network.ContrabandNetwork;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.network.PacketDistributor;

import java.util.Arrays;
import java.util.Locale;

/**
 * {@code /contraband_dev pulley_move <pos> <direction> <ticks 2..127> [none|leading|phantom]}, permission level 2.
 * Registered on {@code MinecraftForge.EVENT_BUS} by {@code PulleyFeature.init} only when {@link #ENABLED}.
 */
public final class PulleyDevCommand {
    private PulleyDevCommand() {}

    /** {@code FMLEnvironment.production} is standard Forge 47 API (not present in the vendored MC source snapshot,
     *  see D5.md s3a item 6 / s7 "Unverified"). Always on off of runClient; on a production jar only with the flag. */
    public static final boolean ENABLED = !FMLEnvironment.production || Boolean.getBoolean("contraband.dev");

    private static final String[] DIRECTION_NAMES = {"up", "down", "north", "south", "east", "west"};
    private static final String[] MODE_NAMES = {"none", "leading", "phantom"};

    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(
                Commands.literal("contraband_dev")
                        .requires(src -> src.hasPermission(2))
                        .then(Commands.literal("pulley_move")
                                .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                        .then(Commands.argument("direction", StringArgumentType.word())
                                                .suggests((ctx, b) -> SharedSuggestionProvider.suggest(Arrays.stream(DIRECTION_NAMES), b))
                                                .then(Commands.argument("ticks", IntegerArgumentType.integer(2, 127))
                                                        .executes(ctx -> execute(ctx, DevPulleyMove.Mode.NONE))
                                                        .then(Commands.argument("mode", StringArgumentType.word())
                                                                .suggests((ctx, b) -> SharedSuggestionProvider.suggest(Arrays.stream(MODE_NAMES), b))
                                                                .executes(PulleyDevCommand::executeWithMode)))))));
    }

    private static int executeWithMode(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        String modeName = StringArgumentType.getString(ctx, "mode");
        DevPulleyMove.Mode mode = parseMode(modeName);
        if (mode == null) {
            ctx.getSource().sendFailure(Component.literal("Unknown mode: " + modeName + " (expected none, leading or phantom)"));
            return 0;
        }
        return execute(ctx, mode);
    }

    private static int execute(CommandContext<CommandSourceStack> ctx, DevPulleyMove.Mode mode) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        ServerLevel level = source.getLevel();
        BlockPos pos = BlockPosArgument.getLoadedBlockPos(ctx, "pos");
        String dirName = StringArgumentType.getString(ctx, "direction");
        Direction dir = Direction.byName(dirName);
        if (dir == null) {
            source.sendFailure(Component.literal("Unknown direction: " + dirName));
            return 0;
        }
        int ticks = IntegerArgumentType.getInteger(ctx, "ticks");

        if (!DevPulleyMove.canMove(level, pos, dir)) {
            source.sendFailure(Component.literal("Cannot move the block at " + pos.toShortString()));
            return 0;
        }
        BlockState moved = level.getBlockState(pos);

        // Send first: the packet reaches the client's connection before this tick's batched block changes (the
        // source going to air, flag 82), so the client's own DevPulleyMove.run still sees the source block (D5.md s3a item 6).
        ContrabandNetwork.CHANNEL.send(PacketDistributor.TRACKING_CHUNK.with(() -> level.getChunkAt(pos)),
                new ClientBoundDevPulleyMovePacket(pos, dir, ticks, mode));

        DevPulleyMove.run(level, pos, dir, ticks, mode);

        source.sendSuccess(() -> Component.literal("moved " + moved + " " + dir.getName() + " over " + ticks + " ticks"), true);
        return 1;
    }

    private static DevPulleyMove.Mode parseMode(String s) {
        return switch (s.toLowerCase(Locale.ROOT)) {
            case "none" -> DevPulleyMove.Mode.NONE;
            case "leading" -> DevPulleyMove.Mode.LEADING;
            case "phantom" -> DevPulleyMove.Mode.PHANTOM;
            default -> null;
        };
    }
}
