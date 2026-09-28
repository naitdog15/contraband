// Ported from Supplementaries 3.9.9 common/block/tiles/MovingPulleyBlockEntity.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits).
package com.temog.contraband.content.pulley;

import com.temog.contraband.Contraband;
import net.mehvahdjukaar.moonlight.api.block.IPistonMotionReact;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.piston.MovingPistonBlock;
import net.minecraft.world.level.block.piston.PistonMovingBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import org.jetbrains.annotations.Nullable;

/**
 * Per-instance speed, leading phantom rope, carried BE NBT (persisted), landing (tick and finalTick), orphan spill,
 * Moonlight piston-react parity, and a cached client render BE.
 */
public class MovingPulleyBlockEntity extends PistonMovingBlockEntity {
    // upstream key names (CONVENTIONS s5 "upstream key names where a port")
    private static final String KEY_STEP = "supp_progress_step";      // H :71
    private static final String KEY_LEADING = "supp_leading_state";   // H :73
    private static final String KEY_PHANTOM = "supp_extend_phantom";  // H :75
    private static final String KEY_CARRIED = "supp_carried_be";      // H/mixins/PistonMovingBlockEntityMixin.java:93
    private static final String KEY_VERSION = "ContrabandDataVersion";
    private static final int DATA_VERSION = 1;

    private float progressStep = 0.5F;
    @Nullable private BlockState leadingState;
    private boolean extendPhantom;
    @Nullable private CompoundTag carriedNbt;
    // client render cache (common type only; no client classes here, CONVENTIONS s14)
    @Nullable private BlockEntity renderBlockEntity;
    private boolean renderBlockEntityBroken;

    /** Type factory + chunk-load ctor. Safe defaults: direction must never be null (vanilla 2-arg ctor leaves it null). */
    public MovingPulleyBlockEntity(BlockPos pos, BlockState state) {
        super(pos, state, Blocks.AIR.defaultBlockState(), facingOf(state), true, false);
    }

    public MovingPulleyBlockEntity(BlockPos pos, BlockState state, BlockState movedState, Direction direction,
                                    boolean extending, boolean isSourcePiston) {
        super(pos, state, movedState, direction, extending, isSourcePiston);
    }

    private static Direction facingOf(BlockState s) {
        return s.hasProperty(MovingPistonBlock.FACING) ? s.getValue(MovingPistonBlock.FACING) : Direction.UP;
    }

    // --- API used by D2's mover and the dev trigger (H :37-56 + D3 carry) ---
    public void setAnimationDuration(int ticks) { this.progressStep = ticks > 1 ? 1.0F / ticks : 0.5F; } // H :37-39; D2 caps at 127
    public void setLeadingState(@Nullable BlockState s) { this.leadingState = s; }
    @Nullable public BlockState getLeadingState() { return this.leadingState; }
    public void setExtendPhantom(boolean v) { this.extendPhantom = v; }
    public boolean isExtendPhantom() { return this.extendPhantom; }
    public void setCarriedBlockEntityNbt(@Nullable CompoundTag nbt) {
        this.carriedNbt = nbt;
        this.renderBlockEntity = null;
        this.renderBlockEntityBroken = false;
    }
    @Nullable public CompoundTag getCarriedBlockEntityNbt() { return this.carriedNbt; }

    @Override public BlockEntityType<?> getType() { return PulleyRegistry.MOVING_PULLEY_BLOCK_ENTITY.get(); }

    // --- persistence (CONVENTIONS s15: carried NBT survives a mid-move save) ---
    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putInt(KEY_VERSION, DATA_VERSION);
        if (this.progressStep != 0.5F) tag.putFloat(KEY_STEP, this.progressStep);
        if (this.leadingState != null) tag.put(KEY_LEADING, NbtUtils.writeBlockState(this.leadingState));
        if (this.extendPhantom) tag.putBoolean(KEY_PHANTOM, true);
        if (this.carriedNbt != null) tag.put(KEY_CARRIED, this.carriedNbt.copy());
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        migrate(tag);
        this.progressStep = tag.contains(KEY_STEP, Tag.TAG_FLOAT) ? tag.getFloat(KEY_STEP) : 0.5F;
        if (tag.contains(KEY_LEADING, Tag.TAG_COMPOUND)) {
            HolderGetter<Block> blocks = this.level != null ? this.level.holderLookup(Registries.BLOCK) : BuiltInRegistries.BLOCK.asLookup();
            this.leadingState = NbtUtils.readBlockState(blocks, tag.getCompound(KEY_LEADING));
        } else {
            this.leadingState = null;
        }
        this.extendPhantom = tag.getBoolean(KEY_PHANTOM);
        // the update tag omits KEY_CARRIED: keep what the client captured itself unless the tag carries one
        if (tag.contains(KEY_CARRIED, Tag.TAG_COMPOUND)) this.setCarriedBlockEntityNbt(tag.getCompound(KEY_CARRIED).copy());
    }

    static void migrate(CompoundTag tag) { /* version 1: nothing to migrate (CONVENTIONS s15) */ }

    /** Chunk packets carry this. Strip the carried inventory: the client never needs item contents to draw, and a
     *  column of full shulker boxes would bloat or overflow the chunk packet. */
    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = super.getUpdateTag(); // vanilla = saveWithoutMetadata(), PistonMovingBlockEntity.java:59-61
        tag.remove(KEY_CARRIED);
        return tag;
    }

    // --- tick (copy of vanilla PistonMovingBlockEntity.tick with progressStep, landing extracted, Moonlight parity) ---
    public static void tick(Level level, BlockPos pos, BlockState state, MovingPulleyBlockEntity be) {
        be.lastTicked = level.getGameTime();
        be.progressO = be.progress;
        if (be.progressO >= 1.0F) {
            if (level.isClientSide && be.deathTicks < 5) {
                ++be.deathTicks;
            } else {
                level.removeBlockEntity(pos);
                be.setRemoved();
                if (level.getBlockState(pos).is(PulleyRegistry.MOVING_PULLEY_BLOCK.get())) {
                    be.land(level, pos);
                }
            }
        } else {
            float f = be.progress + be.progressStep;
            moveCollidedEntities(level, pos, f, be);   // AT: m_155910_
            moveStuckEntities(level, pos, f, be);      // AT: m_155931_
            be.progress = f;
            if (be.progress >= 1.0F) be.progress = 1.0F;
        }
        tickMotionReact(level, pos, be);
    }

    /** Mirrors ML PistonBlockEntityMixin.tickMovedBlock, which only fires for vanilla tick. getExtendedProgress is
     *  private, so compute it here (PistonMovingBlockEntity.java:95-97). */
    private static void tickMotionReact(Level level, BlockPos pos, MovingPulleyBlockEntity be) {
        if (be.progressO >= 1.0F) return;
        BlockState moved = be.getMovedState();
        if (moved.getBlock() instanceof IPistonMotionReact mr && mr.ticksWhileMoved()) {
            float ext = be.isExtending() ? be.progress - 1.0F : 1.0F - be.progress;
            Direction d = be.getDirection();
            AABB box = Shapes.block().bounds().move(pos.getX() + ext * d.getStepX(),
                    pos.getY() + ext * d.getStepY(), pos.getZ() + ext * d.getStepZ());
            mr.moveTick(level, pos, moved, box, be);
        }
    }

    /** Shared by tick and finalTick (head :101-126 plus two fixes: carried BE restored in the air branch before
     *  updateOrDestroy, so a block that cannot survive drops its contents instead of voiding them; and onMoved parity). */
    private void land(Level level, BlockPos pos) {
        BlockState moved = this.getMovedState();
        placePhantomRope(level, pos);                                     // H :103-108
        BlockState after = Block.updateFromNeighbourShapes(moved, level, pos);
        if (after.isAir()) {
            level.setBlock(pos, moved, 84);                               // vanilla flags, PistonMovingBlockEntity.java:286
            restoreCarried(level, pos, moved);                            // FIX: before updateOrDestroy
            Block.updateOrDestroy(moved, after, level, pos, 3);
        } else {
            if (after.hasProperty(BlockStateProperties.WATERLOGGED) && after.getValue(BlockStateProperties.WATERLOGGED)) {
                after = after.setValue(BlockStateProperties.WATERLOGGED, false);
            }
            level.setBlock(pos, after, 67);
            level.neighborChanged(pos, after.getBlock(), pos);
            restoreCarried(level, pos, after);                            // H :120-124
        }
        if (moved.getBlock() instanceof IPistonMotionReact pr) {          // parity with ML PistonBlockEntityMixin
            pr.onMoved(level, pos, moved, this.getDirection(), this.isExtending());
        }
    }

    private void placePhantomRope(Level level, BlockPos pos) {
        if (this.extendPhantom && this.leadingState != null) {
            BlockPos p = pos.relative(this.getDirection().getOpposite());
            if (level.getBlockState(p).isAir()) level.setBlock(p, this.leadingState, 3);
        }
    }

    private void restoreCarried(Level level, BlockPos pos, BlockState placed) {
        CompoundTag nbt = this.carriedNbt;
        this.carriedNbt = null;
        this.renderBlockEntity = null;
        if (nbt != null) CarriedBlockEntities.restore(level, pos, placed, nbt);
    }

    // --- finalTick (lot3 F12; vanilla MC/.../PistonMovingBlockEntity.java:253-272). Do NOT call super.finalTick():
    // it would run Quark's and Moonlight's vanilla-landing injections against our state. ---
    @Override
    public void finalTick() {
        Level level = this.level;
        if (level == null || !(this.progressO < 1.0F || level.isClientSide)) return; // vanilla guard :254
        this.progress = 1.0F;
        this.progressO = 1.0F;
        level.removeBlockEntity(this.worldPosition);
        this.setRemoved();
        if (level.getBlockState(this.worldPosition).is(PulleyRegistry.MOVING_PULLEY_BLOCK.get())) {
            this.land(level, this.worldPosition);           // PistonBaseBlock.triggerEvent path (block still ours)
        } else if (!level.isClientSide) {
            this.spillOrphanedCargo(level);                 // onRemove path: already replaced (explosion, /setblock)
        }
    }

    private void spillOrphanedCargo(Level level) {
        placePhantomRope(level, this.worldPosition);        // keep the rope the pulley already paid out
        CompoundTag nbt = this.carriedNbt;
        this.carriedNbt = null;
        this.renderBlockEntity = null;
        if (nbt != null) CarriedBlockEntities.dropContents(level, this.worldPosition, this.getMovedState(), nbt);
    }

    // --- client render cache (common code, returns a common type; the renderer is its only caller) ---
    /** Lazily builds a detached copy of the carried BE for drawing. Built even without carried NBT (late joiner) so a
     *  chest never renders as a gap; with NBT it loads it when the type matches. */
    @Nullable
    public BlockEntity getOrCreateRenderBlockEntity() {
        if (this.renderBlockEntity != null || this.renderBlockEntityBroken || this.level == null) return this.renderBlockEntity;
        BlockState moved = this.getMovedState();
        if (!(moved.getBlock() instanceof EntityBlock eb)) {
            this.renderBlockEntityBroken = true;
            return null;
        }
        BlockEntity be;
        try {
            be = eb.newBlockEntity(this.worldPosition, moved);
            if (be == null) {
                this.renderBlockEntityBroken = true;
                return null;
            }
            CompoundTag nbt = this.carriedNbt;
            if (nbt != null && CarriedBlockEntities.matchesCapturedType(be, nbt)) be.load(nbt);
            be.setLevel(this.level);          // BlockEntity.java:45
            be.clearRemoved();                // BlockEntity.java:182
        } catch (Exception e) {
            Contraband.LOGGER.warn("[Contraband] could not build render BE at {}", this.worldPosition, e);
            this.renderBlockEntityBroken = true;
            return null;
        }
        this.renderBlockEntity = be;
        return be;
    }

    public void markRenderBlockEntityBroken() {
        this.renderBlockEntityBroken = true;
        this.renderBlockEntity = null;
    }
}
