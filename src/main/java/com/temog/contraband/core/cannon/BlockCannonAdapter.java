// A2c: CannonMount over Supplementaries 3.1.43's CannonBlockTile public surface (REVIEWED-PLAN A2c card).
package com.temog.contraband.core.cannon;

import net.mehvahdjukaar.supplementaries.common.block.fire_behaviors.IBallisticBehavior;
import net.mehvahdjukaar.supplementaries.common.block.tiles.CannonBlockTile;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

public final class BlockCannonAdapter implements CannonMount {
    private static final float SYNC_EPSILON_DEG = 0.5F;
    private static final int SYNC_MIN_INTERVAL = 2;
    private static final double PLAYER_USE_RANGE_SQR = 8.0D * 8.0D;

    private final ServerLevel level;
    private final BlockPos pos;
    private final CannonBlockTile tile;
    private final Id id;

    private float syncedYaw;
    private float syncedPitch;
    private byte syncedPower;
    private long lastSync = Long.MIN_VALUE / 2L;
    private boolean dirty;

    private BlockCannonAdapter(ServerLevel level, CannonBlockTile tile) {
        this.level = level;
        this.tile = tile;
        this.pos = tile.getBlockPos().immutable();
        this.id = Id.ofBlock(level, this.pos);
        this.markSynced();
    }

    /**
     * Returns null when the chunk is not loaded or the block entity at {@code pos} is not a cannon.
     * This method never loads a chunk.
     */
    @Nullable
    public static BlockCannonAdapter of(ServerLevel level, BlockPos pos) {
        if (!level.hasChunkAt(pos)) return null;
        if (level.getBlockEntity(pos) instanceof CannonBlockTile tile) {
            return new BlockCannonAdapter(level, tile);
        }
        return null;
    }

    @Override
    public Id mountId() {
        return this.id;
    }

    @Override
    public Level level() {
        return this.level;
    }

    @Override
    public boolean isMountValid() {
        return !this.tile.isRemoved()
                && this.level.hasChunkAt(this.pos)
                && this.level.getBlockEntity(this.pos) == this.tile;
    }

    public BlockPos blockPos() {
        return this.pos;
    }

    @Override
    public Vec3 pivotPosition() {
        return Vec3.atCenterOf(this.pos);
    }

    @Override
    public Vec3 muzzlePosition() {
        return this.pivotPosition().add(this.aimDirection().scale(0.5D));
    }

    @Override
    public float aimYaw() {
        return Mth.wrapDegrees(this.tile.getYaw() + 180.0F);
    }

    @Override
    public float aimPitch() {
        return -this.tile.getPitch();
    }

    @Override
    public AimLimits aimLimits() {
        CannonBlockTile.Restraint restraint = this.tile.getPitchAndYawRestrains();
        boolean fullYaw = restraint.maxYaw() - restraint.minYaw() >= 360.0F;

        float minPitch = Mth.clamp(-Math.min(restraint.maxPitch(), 180.0F), -90.0F, 90.0F);
        float maxPitch = Mth.clamp(-restraint.minPitch(), -90.0F, 90.0F);

        return new AimLimits(
                fullYaw ? -180.0F : restraint.minYaw() + 180.0F,
                fullYaw ? 180.0F : restraint.maxYaw() + 180.0F,
                minPitch,
                maxPitch
        );
    }

    /**
     * C7 (Astra consult): CannonBlockTile.setRestrainedYaw/-Pitch wrap the incoming degrees into (-180, 180] with
     * Mth.wrapDegrees *before* clamping to the tile's own restraint range - a range that, for several facings
     * (e.g. NORTH's tile-space 70..290), spans outside (-180, 180]. A valid world yaw that lands on tile yaw 270
     * wraps to -90 first and then clamps down to 70, silently rejecting a direction the restraint actually allows
     * and preventing firing independently of range/fuel (AIM_TOLERANCE_DEG then never matches). aimLimits() already
     * expresses the same restraint correctly in world space and its clampYaw/clampPitch handle the wraparound
     * properly (centre +/- half-span), so clamp there first and write the already-valid result straight through
     * setAttributes, bypassing the tile's own broken restrained setters.
     */
    @Override
    public boolean setAim(float yawDeg, float pitchDeg) {
        float oldYaw = this.tile.getYaw();
        float oldPitch = this.tile.getPitch();

        AimLimits limits = this.aimLimits();
        float clampedYaw = limits.clampYaw(yawDeg);
        float clampedPitch = limits.clampPitch(pitchDeg);

        this.tile.setAttributes(
                Mth.wrapDegrees(clampedYaw - 180.0F),
                -clampedPitch,
                this.tile.getPowerLevel(),
                false,
                null
        );

        boolean changed = this.tile.getYaw() != oldYaw || this.tile.getPitch() != oldPitch;
        if (changed) {
            this.tile.setChanged();
            this.dirty = true;
        }
        return changed;
    }

    @Override
    public int powerLevel() {
        return this.tile.getPowerLevel();
    }

    @Override
    public boolean setPowerLevel(int power) {
        byte restrainedPower = (byte) Mth.clamp(power, MIN_POWER, MAX_POWER);
        if (restrainedPower == this.tile.getPowerLevel()) return false;

        this.tile.setAttributes(
                this.tile.getYaw(),
                this.tile.getPitch(),
                restrainedPower,
                false,
                null
        );
        this.tile.setChanged();
        this.dirty = true;
        return true;
    }

    @Override
    public ItemStack fuel() {
        return this.tile.getFuel();
    }

    @Override
    public ItemStack projectile() {
        return this.tile.getProjectile();
    }

    @Override
    public void setFuel(ItemStack stack) {
        this.tile.setFuel(stack);
    }

    /**
     * Merges {@code stack} into the projectile slot, respecting {@code CannonBlockTile.canPlaceItem(1, ...)}
     * (CANNON_BLACKLIST) and the slot's max stack size. Returns the leftover (EMPTY on a full insert, or
     * {@code stack} itself unchanged when the slot rejects the item or already holds an incompatible one).
     */
    public ItemStack insertProjectile(ItemStack stack) {
        if (stack.isEmpty()) return ItemStack.EMPTY;
        if (!this.tile.canPlaceItem(1, stack)) return stack;

        ItemStack existing = this.tile.getProjectile();
        int max = Math.min(stack.getMaxStackSize(), this.tile.getMaxStackSize());

        if (existing.isEmpty()) {
            int move = Math.min(stack.getCount(), max);
            this.tile.setProjectile(stack.copyWithCount(move));
            return move == stack.getCount() ? ItemStack.EMPTY : stack.copyWithCount(stack.getCount() - move);
        }

        if (!ItemStack.isSameItemSameTags(existing, stack)) return stack;

        int room = max - existing.getCount();
        if (room <= 0) return stack;

        int move = Math.min(room, stack.getCount());
        existing.grow(move);
        this.tile.setChanged();

        return move == stack.getCount() ? ItemStack.EMPTY : stack.copyWithCount(stack.getCount() - move);
    }

    @Override
    public IBallisticBehavior.Data ballisticData() {
        return this.tile.getTrajectoryData();
    }

    @Override
    public boolean isOnCooldown() {
        return this.tile.getCooldownAnimation(0.0F) > 0.0F;
    }

    @Override
    public boolean isFiring() {
        return this.tile.isFiring();
    }

    @Override
    public boolean readyToFire() {
        return this.tile.readyToFire();
    }

    /**
     * Lights the tile's own fuse. The tile consumes its ammunition when the fuse ends (topping a fuel-ignoring
     * shooter's real fuel up to cover the deficit only at that instant - CannonBlockTileMixin, C3 Astra consult),
     * while CannonBlockTileMixin also assigns {@code shooter} as the spawned projectile's owner. Q-RS: a
     * fuel-ignoring shooter (Plunderer) may ignite on projectile alone, without real fuel present yet, matching
     * {@link CannonMount#canBeFiredBy}'s gate; every other shooter still needs {@link #readyToFire()} up front.
     */
    @Override
    public boolean fire(@Nullable Entity shooter) {
        boolean ignoresFuel = shooter instanceof LivingEntity living && MobCannonSupply.mobIgnoresFuel(living);
        boolean ready = ignoresFuel
                ? !this.isOnCooldown() && !this.isFiring() && !this.projectile().isEmpty()
                : this.readyToFire();
        if (!ready) return false;

        this.tile.ignite(shooter);
        this.markSynced();
        return this.tile.isFiring();
    }

    /**
     * Unlike CannonBlockTile.hasFuelAndProjectiles(), this does not require enough fuel for the
     * tile's current power because the AI may lower the power before firing.
     */
    public boolean hasSomeFuelAndProjectile() {
        return !this.projectile().isEmpty() && !this.fuel().isEmpty();
    }

    /**
     * Read-only mirror of IOnePlayerInteractable's editing-player validation. This deliberately
     * never calls CannonBlockTile.setPlayerWhoMayEdit.
     */
    public boolean isPlayerUsing() {
        UUID editor = this.tile.getPlayerWhoMayEdit();
        if (editor == null) return false;

        Player player = this.level.getPlayerByUUID(editor);
        return player != null
                && player.distanceToSqr(Vec3.atCenterOf(this.pos)) <= PLAYER_USE_RANGE_SQR;
    }

    /**
     * Makes the tile recompute ballistic data if its loaded projectile has changed.
     */
    public void refreshBallisticData() {
        this.tile.setChanged();
    }

    /**
     * Sends at most one ordinary update every two ticks. Sub-epsilon changes remain dirty so they
     * accumulate against the last synchronized values. A forced flush is used when the goal stops.
     */
    public void flushSync(boolean force) {
        if (!this.dirty) return;

        long now = this.level.getGameTime();
        if (!force && now - this.lastSync < SYNC_MIN_INTERVAL) return;

        boolean moved = Math.abs(Mth.wrapDegrees(this.tile.getYaw() - this.syncedYaw)) >= SYNC_EPSILON_DEG
                || Math.abs(Mth.wrapDegrees(this.tile.getPitch() - this.syncedPitch)) >= SYNC_EPSILON_DEG
                || this.tile.getPowerLevel() != this.syncedPower;
        if (!moved && !force) return;

        BlockState state = this.tile.getBlockState();
        this.level.sendBlockUpdated(this.pos, state, state, Block.UPDATE_CLIENTS);
        this.lastSync = now;
        this.markSynced();
    }

    private void markSynced() {
        this.syncedYaw = this.tile.getYaw();
        this.syncedPitch = this.tile.getPitch();
        this.syncedPower = this.tile.getPowerLevel();
        this.dirty = false;
    }
}

