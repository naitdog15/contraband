package com.temog.contraband.content.plunderer.weapon;

import javax.annotation.Nullable;

import com.temog.contraband.content.plunderer.goal.CaptainFx;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Shared blink routine for the player's cutlass, the Captain, the (unregistered since plunderer v2) crew spawner and the Gunner's retreat. Nobody calls
 * {@link #isSafeStand} on a raw position: everybody goes through {@link #findStand}, which snaps to the floor first.
 */
public final class ShadowStep {
    private ShadowStep() {}

    /** Floor-snapped feet position at (x, z) near yHint, or null if it is not a safe dry stand for {@code user}. */
    @Nullable
    public static Vec3 findStand(Level level, LivingEntity user, double x, double yHint, double z) {
        int cx = net.minecraft.util.Mth.floor(x);
        int cz = net.minecraft.util.Mth.floor(z);
        int top = net.minecraft.util.Mth.floor(yHint) + 1;
        for (int y = top; y >= top - 3; y--) {
            BlockPos pos = new BlockPos(cx, y, cz);
            if (!level.hasChunkAt(pos)) return null;
            VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);
            if (shape.isEmpty()) continue;
            double floorY = y + shape.max(Direction.Axis.Y);
            double rise = floorY - yHint;
            if (rise < -2.0 || rise > 1.1) return null;
            Vec3 feet = new Vec3(x, floorY, z);
            return isSafeStand(level, feet, user) ? feet : null;
        }
        return null;
    }

    public static boolean isSafeStand(Level level, Vec3 feet, LivingEntity user) {
        if (feet.y < level.getMinBuildHeight() + 1 || feet.y > level.getMaxBuildHeight() - 2) return false;
        AABB box = user.getDimensions(user.getPose()).makeBoundingBox(feet.x, feet.y + 1.0E-3, feet.z);
        if (!level.hasChunkAt(BlockPos.containing(feet)) || !level.noCollision(user, box) || level.containsAnyLiquid(box)) return false;
        if (level.noCollision(user, box.move(0, -0.1, 0))) return false;   // nothing to stand on
        BlockPos support = BlockPos.containing(feet.x, feet.y - 0.5, feet.z);
        if (!level.getFluidState(support).isEmpty() || isHazard(level.getBlockState(support))) return false;
        for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY, box.minZ),
                BlockPos.containing(box.maxX, box.maxY, box.maxZ))) {
            if (isHazard(level.getBlockState(p))) return false;
        }
        return true;
    }

    private static boolean isHazard(BlockState s) {
        return s.is(BlockTags.FIRE) || s.is(BlockTags.CAMPFIRES) || s.is(Blocks.MAGMA_BLOCK) || s.is(Blocks.CACTUS)
                || s.is(Blocks.SWEET_BERRY_BUSH) || s.is(Blocks.WITHER_ROSE) || s.is(Blocks.POWDER_SNOW);
    }

    /** Furthest safe landing up to maxDist along a horizontal dir; shortens automatically at walls. Null if none. */
    @Nullable
    public static Vec3 findLanding(Level level, LivingEntity user, Vec3 dir, double maxDist) {
        for (double d = maxDist; d >= 1.0; d -= 0.5) {
            double x = user.getX() + dir.x * d;
            double z = user.getZ() + dir.z * d;
            Vec3 stand = findStand(level, user, x, user.getY(), z);
            if (stand == null) continue;
            boolean blocked = false;
            // Rays at the higher of the two floors, so a drop does not start the ray inside the block the user stands on.
            double base = Math.max(user.getY(), stand.y);
            for (double h : new double[] {0.3, 1.6}) {
                Vec3 from = new Vec3(user.getX(), base + h, user.getZ());
                Vec3 to = new Vec3(x, base + h, z);
                if (level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, user))
                        .getType() != HitResult.Type.MISS) {
                    blocked = true;
                    break;
                }
            }
            if (blocked) continue;
            if (stand.y > user.getY() + 0.05 && !level.noCollision(user, user.getBoundingBox().move(0, stand.y - user.getY(), 0))) continue;
            return stand;
        }
        return null;
    }

    /** Teleports {@code user} to the feet position {@code dest} with bursts and sound at both ends. */
    public static void blink(ServerLevel level, LivingEntity user, Vec3 dest, boolean invisible) {
        blink(level, user, dest, invisible, true);
    }

    /** As above; {@code bursts=false} is the Plunderlord's silent Mirage teleport (Astra lord-vfx: no E6 on the Mirage relocation). */
    public static void blink(ServerLevel level, LivingEntity user, Vec3 dest, boolean invisible, boolean bursts) {
        if (user.isPassenger() || user.isVehicle()) return;
        if (bursts) burst(level, user, user.getX(), user.getY(), user.getZ());
        if (user instanceof ServerPlayer player) {
            player.connection.teleport(dest.x, dest.y, dest.z, player.getYRot(), player.getXRot());
        } else {
            user.moveTo(dest.x, dest.y, dest.z, user.getYRot(), user.getXRot());
            user.setDeltaMovement(Vec3.ZERO);
            if (user instanceof net.minecraft.world.entity.Mob mob) mob.getNavigation().stop();
        }
        user.resetFallDistance();
        if (bursts) burst(level, user, dest.x, dest.y, dest.z);
        if (invisible) {
            user.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 30, 0, false, false, false));
        }
    }

    private static void burst(ServerLevel level, LivingEntity user, double x, double y, double z) {
        CaptainFx.blinkBurst(level, x, y, z, user instanceof Player ? SoundSource.PLAYERS : SoundSource.HOSTILE);
    }
}
