// Ported from Supplementaries 3.9.9 common/entities/CannonBoatEntity.java, common/block/tile_entity/
// CannonBlockTile.java (fire/ignite/loot-sort/recoil; 3.1.43 copy consulted for the pre-fuse-time-0 fix) and
// vanilla net/minecraft/world/entity/vehicle/ChestBoat.java (container delegation), (Supplementaries Team License
// 1.5; redistribution permitted by the owner, see README credits). B1 translation spec s3.1, reconciled in
// HEAD-PLAN.md step 0 against the real core.cannon.CannonMount / CannonFireService API (B3).
package com.temog.contraband.content.cannonboat;

import com.temog.contraband.config.ContrabandConfig;
import com.temog.contraband.core.cannon.CannonFireService;
import com.temog.contraband.core.cannon.CannonMount;
import com.temog.contraband.core.cannon.MobCannonSupply;
import net.mehvahdjukaar.supplementaries.common.block.blocks.CannonBlock;
import net.mehvahdjukaar.supplementaries.common.block.fire_behaviors.IBallisticBehavior;
import net.mehvahdjukaar.supplementaries.common.block.fire_behaviors.IFireItemBehavior;
import net.mehvahdjukaar.supplementaries.common.network.ClientBoundSendKnockbackPacket;
import net.mehvahdjukaar.supplementaries.common.network.ModNetwork;
import net.mehvahdjukaar.supplementaries.configs.CommonConfigs;
import net.mehvahdjukaar.supplementaries.reg.ModTags;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializer;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.HasCustomInventoryScreen;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.monster.piglin.PiglinAi;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.entity.vehicle.ContainerEntity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.wrapper.InvWrapper;
import net.minecraftforge.network.NetworkHooks;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public class CannonBoatEntity extends Boat implements HasCustomInventoryScreen, ContainerEntity, CannonMount {
    public static final int DATA_VERSION = 1;
    public static final int MAX_POWER = 4;
    public static final byte EVENT_IGNITE = 64, EVENT_FIRE = 65;   // Entity uses only 53 (Entity.java:2102-2108)
    private static final int CONTAINER_SIZE = 2;

    // Synched (all static: defineSynchedData runs inside the Entity constructor, before field initialisers)
    private static final EntityDataAccessor<Float> AIM_YAW = define(EntityDataSerializers.FLOAT);    // boat-local, deg
    private static final EntityDataAccessor<Float> AIM_PITCH = define(EntityDataSerializers.FLOAT);  // entity convention
    private static final EntityDataAccessor<Byte> POWER = define(EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<ItemStack> FUEL = define(EntityDataSerializers.ITEM_STACK);
    private static final EntityDataAccessor<ItemStack> AMMO = define(EntityDataSerializers.ITEM_STACK);
    private static final EntityDataAccessor<Float> BAL_DRAG = define(EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> BAL_GRAVITY = define(EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> BAL_SPEED = define(EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<ItemStack> BANNER = define(EntityDataSerializers.ITEM_STACK); // Phase 2
    private static <T> EntityDataAccessor<T> define(EntityDataSerializer<T> s) { return SynchedEntityData.defineId(CannonBoatEntity.class, s); }

    private NonNullList<ItemStack> itemStacks = NonNullList.withSize(CONTAINER_SIZE, ItemStack.EMPTY);
    @Nullable private ResourceLocation lootTable; private long lootTableSeed;
    private int fuseTimer, cooldownTimer;                 // server authoritative; client copies driven by entity events
    @Nullable private UUID ignitedBy;
    private boolean ignitedByNonPlayer;                    // S1-1: true iff the igniter existed and was not a Player
    // C3 (Astra consult): equivalent-behavior boat side of the block cannon's CannonBlockTileMixin allowance - see
    // MobCannonSupply's class doc. fuelIgnoringIgnite: this fuse's igniter is a fuel-ignoring shooter (Plunderer),
    // persisted alongside fuseTimer/cooldownTimer so a save/reload mid-fuse doesn't lose it (same reasoning as the
    // block cannon's contraband$fuelIgnoringIgnite). mobFuelPreCount is NOT persisted: it is only ever set and
    // consumed/cleared within one synchronous fireNow() call, never spanning a tick boundary a save could land on.
    private boolean fuelIgnoringIgnite;
    private float aimYawO, aimYawCur, aimPitchO, aimPitchCur;   // interpolation (both sides)
    private boolean clientPredicted; private float predictedYaw, predictedPitch;  // driver's own client only
    private Item ballisticsFor = Items.AIR;               // server
    private static final java.util.concurrent.atomic.AtomicInteger BEHAVIOUR_GENERATION = new java.util.concurrent.atomic.AtomicInteger();
    private int ballisticsGeneration = -1;                 // server; S1-3
    private int lastSequence = Integer.MIN_VALUE; private long lastAimTick = -1; @Nullable private UUID lastDriver; // server
    private LazyOptional<?> itemHandler = LazyOptional.of(() -> new InvWrapper(this));   // ChestBoat.java:207-227

    public CannonBoatEntity(EntityType<? extends CannonBoatEntity> type, Level level) { super(type, level); }
    public CannonBoatEntity(Level level, double x, double y, double z) {
        this(CannonBoatRegistry.CANNON_BOAT.get(), level);
        this.setPos(x, y, z); this.xo = x; this.yo = y; this.zo = z;
    }

    @Override protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(AIM_YAW, 0f); entityData.define(AIM_PITCH, 0f); entityData.define(POWER, (byte) 1);
        entityData.define(FUEL, ItemStack.EMPTY); entityData.define(AMMO, ItemStack.EMPTY);
        entityData.define(BAL_DRAG, IBallisticBehavior.LINE.drag()); entityData.define(BAL_GRAVITY, IBallisticBehavior.LINE.gravity());
        entityData.define(BAL_SPEED, IBallisticBehavior.LINE.initialSpeed()); entityData.define(BANNER, ItemStack.EMPTY);
    }

    @Override protected float getSinglePassengerXOffset() { return 0.15F + 0.125F; }   // upstream :125-127; tune T3
    @Override protected int getMaxPassengers() { return 1; }
    @Override public Item getDropItem() { return CannonBoatRegistry.item(this.getVariant()); }
    public Vec3 getCannonOffset() {                       // upstream :352-360
        return getVariant() == Boat.Type.BAMBOO ? new Vec3(0, 16 / 16f, 6 / 16f) : new Vec3(0, 12 / 16f, 7 / 16f);
    }

    // --- tick (both sides) ---

    @Override public void tick() {
        super.tick();
        aimYawO = aimYawCur; aimPitchO = aimPitchCur;
        if (clientPredicted) { aimYawCur = predictedYaw; aimPitchCur = predictedPitch; }
        else { aimYawCur = entityData.get(AIM_YAW); aimPitchCur = entityData.get(AIM_PITCH); }
        if (cooldownTimer > 0) cooldownTimer--;
        if (fuseTimer > 0 && --fuseTimer == 0 && !level().isClientSide) fireNow();
        if (!level().isClientSide) serverSync();
    }

    /** S1-3: bumped by a TagReloadHooks("B1") registration in CannonBoatFeature.init; only invalidates the cache,
     * the recompute happens lazily on the next serverSync(). */
    public static void invalidateBallistics() { BEHAVIOUR_GENERATION.incrementAndGet(); }

    private void serverSync() {                           // poll: covers menus, hoppers (InvWrapper), loot, commands
        if (getLootTable() != null && getControllingPassenger() instanceof ServerPlayer sp) unpackChestVehicleLootTable(sp);
        // (a player who boards a loot boat must see its ammo on the HUD before first opening the GUI)
        ItemStack fuel = itemStacks.get(0), ammo = itemStacks.get(1);   // raw list: otherwise never unpacks loot here
        if (!ItemStack.matches(fuel, entityData.get(FUEL))) entityData.set(FUEL, fuel.copy());
        if (!ItemStack.matches(ammo, entityData.get(AMMO))) entityData.set(AMMO, ammo.copy());
        int gen = BEHAVIOUR_GENERATION.get();
        if (ammo.getItem() != ballisticsFor || ballisticsGeneration != gen) {   // A/.../CannonBlockTile.java:143-155,210-215
            ballisticsFor = ammo.getItem();
            ballisticsGeneration = gen;                   // S1-3: capture the generation recomputed against
            IFireItemBehavior b = CannonBlock.getCannonBehavior(ammo.getItem());
            IBallisticBehavior.Data d = ammo.isEmpty() || !(b instanceof IBallisticBehavior bb) ? IBallisticBehavior.LINE : bb.calculateData(ammo, level());
            if (d == null) d = IBallisticBehavior.LINE;
            entityData.set(BAL_DRAG, d.drag()); entityData.set(BAL_GRAVITY, d.gravity()); entityData.set(BAL_SPEED, d.initialSpeed());
        }
        LivingEntity driver = getControllingPassenger();
        UUID d = driver == null ? null : driver.getUUID();
        if (!Objects.equals(d, lastDriver)) { lastDriver = d; lastSequence = Integer.MIN_VALUE; }
    }
    // SynchedEntityData.set compares with ObjectUtils.notEqual (identity for ItemStack), so the ItemStack.matches
    // guard above (MC/.../item/ItemStack.java:447) is what prevents a resend every tick. A behaviour map rebuilt by
    // /reload now also invalidates ballisticsFor via BEHAVIOUR_GENERATION (S1-3, TagReloadHooks("B1") in
    // CannonBoatFeature.init): the counter only marks the cache stale, the recompute above runs on the next tick.

    // --- ignite / fire (server) ---

    public static boolean isFeatureEnabled() {            // read at use time, never in a static initialiser
        return ContrabandConfig.CannonBoat.ENABLED.get() && CommonConfigs.Functional.CANNON_ENABLED.get();
    }
    public boolean hasFuelAndProjectiles() {              // server: real stacks (unpack); client: synched copies
        ItemStack fuel = level().isClientSide ? entityData.get(FUEL) : getItem(0);
        ItemStack ammo = level().isClientSide ? entityData.get(AMMO) : getItem(1);
        return !ammo.isEmpty() && fuel.is(Items.GUNPOWDER) && fuel.getCount() >= getPowerLevel();
    }
    @Override public boolean readyToFire() { return cooldownTimer == 0 && fuseTimer == 0 && hasFuelAndProjectiles(); }
    @Override public boolean isFiring() { return fuseTimer > 0; }
    @Override public boolean isOnCooldown() { return cooldownTimer > 0; }

    public boolean ignite(@Nullable Entity igniter) {
        if (level().isClientSide || !isFeatureEnabled()) return false;
        // Q-RS / C3 (Astra consult): a fuel-ignoring shooter (Plunderer) is granted ignition on projectile alone -
        // no cooldown, no fuse already burning - without needing real fuel present yet; fireNow() covers the
        // deficit only at the instant it fires. Every other shooter still needs readyToFire() (real fuel) up front.
        boolean ignoresFuel = igniter instanceof LivingEntity living && MobCannonSupply.mobIgnoresFuel(living);
        boolean ready = ignoresFuel
                ? this.cooldownTimer == 0 && this.fuseTimer == 0 && !getItem(1).isEmpty()
                : readyToFire();
        if (!ready) return false;

        int fuse = CommonConfigs.Functional.CANNON_FUSE_TIME.get();
        this.ignitedBy = igniter == null ? null : igniter.getUUID();
        this.ignitedByNonPlayer = igniter != null && !(igniter instanceof Player);   // S1-1
        this.fuelIgnoringIgnite = ignoresFuel;
        level().broadcastEntityEvent(this, EVENT_IGNITE);
        if (fuse <= 0) { fireNow(); return true; }        // fix: upstream/1.20.1 never fire with fuse_time 0
        this.fuseTimer = fuse;
        return true;
    }
    @Override public boolean fire(@Nullable Entity shooter) { return ignite(shooter); }

    private void fireNow() {                              // A/.../CannonBlockTile.java:375-401 + H :171-208
        if (!(level() instanceof ServerLevel sl)) return;

        // C3 (Astra consult): top the real fuel slot up to exactly getPowerLevel() only here, synchronously inside
        // this one call, only when short and only for a fuel-ignoring ignite - never at ignite() time, where it
        // would sit hopper-extractable for the whole fuse (a renewable gunpowder source).
        boolean toppedUp = false;
        int preFuelCount = 0;
        if (this.fuelIgnoringIgnite) {
            ItemStack fuel = getItem(0);
            int needed = getPowerLevel();
            if (fuel.isEmpty() || fuel.getCount() < needed) {
                preFuelCount = fuel.isEmpty() ? 0 : fuel.getCount();
                toppedUp = true;
                setItem(0, new ItemStack(Items.GUNPOWDER, needed));
            }
        }
        this.fuelIgnoringIgnite = false;   // one allowance per ignite/fireNow cycle, spent either way

        if (hasFuelAndProjectiles()) {
            Entity shooter = ignitedBy == null ? null : sl.getEntity(ignitedBy);
            if (shooter == null && ignitedByNonPlayer) {                      // S1-1: igniter removed before fuse end
                LivingEntity d = getControllingPassenger();
                shooter = (d != null && !(d instanceof Player)) ? d : this;
            }
            Vec3 facing = CannonBoatAim.facing(getYRot() + entityData.get(AIM_YAW), entityData.get(AIM_PITCH));  // S1-5
            Vec3 firePos = cannonPosition(1f).add(facing.scale(0.5));          // IFireItemBehavior.java:14-19
            boolean shot = CannonFireService.shoot(sl, getItem(1).copy(), firePos, facing, firePower(), 0, shooter);
            if (shot) {
                applyRecoil(facing);
                if (CannonFireService.consumesAmmo(shooter)) {
                    getItem(0).shrink(getPowerLevel()); getItem(1).shrink(1);    // raw list mutation, then sync picks it up
                }
                sl.gameEvent(shooter, GameEvent.EXPLODE, cannonPosition(1f));
                sl.broadcastEntityEvent(this, EVENT_FIRE);
            }
        }

        if (toppedUp) {
            // Not consumed above (ammo/behaviour rejected the shot, or the projectile emptied out from under it) -
            // roll back to the real pre-top-up amount so nothing extra is left in the slot to loot.
            ItemStack fuelAfter = getItem(0);
            int needed = getPowerLevel();
            if (!fuelAfter.isEmpty() && fuelAfter.getCount() >= needed) {
                setItem(0, preFuelCount > 0 ? new ItemStack(Items.GUNPOWDER, preFuelCount) : ItemStack.EMPTY);
            }
        }

        this.cooldownTimer = CommonConfigs.Functional.CANNON_COOLDOWN.get();   // always, as both upstreams
    }
    private void applyRecoil(Vec3 facing) {               // H/.../CannonBlockTile.java:165-169 + EntityReferenceFrame.java:42-48
        double k = firePower() * ContrabandConfig.CannonBoat.RECOIL_MULTIPLIER.get();
        Vec3 recoil = new Vec3(-facing.x * k, 0, -facing.z * k);
        if (recoil.lengthSqr() < 1.0E-6) return;
        if (getControllingPassenger() instanceof ServerPlayer sp) {
            ModNetwork.CHANNEL.sendToClientPlayer(sp, new ClientBoundSendKnockbackPacket(recoil, this.getId()));
        } else this.addDeltaMovement(recoil);             // unmanned / mob-driven: server moves the boat
    }

    // --- client entity events (handleEntityEvent runs on the client only) ---

    @Override public void handleEntityEvent(byte id) {
        if (id == EVENT_IGNITE) { fuseTimer = Math.max(1, CommonConfigs.Functional.CANNON_FUSE_TIME.get()); CannonBoatEffects.playIgnite(this); }
        else if (id == EVENT_FIRE) { fuseTimer = 0; cooldownTimer = CommonConfigs.Functional.CANNON_COOLDOWN.get(); CannonBoatEffects.playFire(this); }
        else super.handleEntityEvent(id);
    }
    public float getFiringAnimation(float pt) { int t = Math.max(1, CommonConfigs.Functional.CANNON_FUSE_TIME.get()); return fuseTimer <= 0 ? 0 : (fuseTimer - pt) / t; }
    public float getCooldownAnimation(float pt) { int t = Math.max(1, CommonConfigs.Functional.CANNON_COOLDOWN.get()); return cooldownTimer <= 0 ? 0 : (cooldownTimer - pt) / t; }

    // --- aim and CannonMount (entity convention, degrees) ---
    // HEAD-PLAN step 0 renames vs the original translation draft: mountLevel() -> inherited level() (Entity already
    // declares "Level level()"); mountId() -> CannonMount.Id via Id.ofEntity(this), plus isMountValid();
    // cannonPosition(pt)/muzzlePosition(pt)/facing(pt) keep their partial-tick shape as plain helpers for the
    // renderer, while the interface's pivotPosition()/muzzlePosition() (no partial tick) delegate to pt=1f;
    // aimLimits() uses the interface's UNRESTRICTED record instead of separate min/maxPitch() methods; setAim/
    // setPowerLevel return whether the stored value changed; fuel()/projectile()/ballisticData() are the interface's
    // real names (not ammo()/ballistics()); firePower() and hasFuelAndProjectile() are NOT overridden (the
    // interface's defaults already compute them from powerLevel()/fuel()/projectile()).

    public float getAimYawLocal(float pt) { return Mth.rotLerp(pt, aimYawO, aimYawCur); }
    public float getAimPitch(float pt) { return Mth.lerp(pt, aimPitchO, aimPitchCur); }
    public void setAimLocal(float localYaw, float pitch) {               // server
        entityData.set(AIM_YAW, Mth.wrapDegrees(localYaw)); entityData.set(AIM_PITCH, Mth.clamp(pitch, -90f, 90f));
    }
    public void setClientPredictedAim(float localYaw, float pitch) { clientPredicted = true; predictedYaw = Mth.wrapDegrees(localYaw); predictedPitch = Mth.clamp(pitch, -90f, 90f); }
    public void clearClientPredictedAim() { clientPredicted = false; }

    @Override public CannonMount.Id mountId() { return CannonMount.Id.ofEntity(this); }
    @Override public boolean isMountValid() { return isAlive() && !isRemoved(); }

    /** Renderer helper (partial-tick aware); {@link #pivotPosition()} delegates here with pt=1f. */
    public Vec3 cannonPosition(float pt) { return CannonBoatAim.cannonCenter(this, getCannonOffset(), pt); }
    @Override public Vec3 pivotPosition() { return cannonPosition(1f); }
    /** Renderer helper (partial-tick aware); {@link #muzzlePosition()} delegates here with pt=1f. */
    public Vec3 muzzlePosition(float pt) { return cannonPosition(pt).add(facing(pt).scale(6.501 / 16)); } // BARREL_LENGTH, H :67
    @Override public Vec3 muzzlePosition() { return muzzlePosition(1f); }
    /** Renderer helper; not on CannonMount (the interface has no partial-tick facing). */
    public Vec3 facing(float pt) { return CannonBoatAim.facing(getViewYRot(pt) + getAimYawLocal(pt), getAimPitch(pt)); }

    // S1-5: read the authoritative synched values directly (aimYawCur/aimPitchCur are only refreshed at the start
    // of tick(), so a same-tick aim write followed by a zero-fuse fireNow() would otherwise see the stale angle).
    @Override public float aimYaw() { return getYRot() + entityData.get(AIM_YAW); }
    @Override public float aimPitch() { return entityData.get(AIM_PITCH); }
    @Override public CannonMount.AimLimits aimLimits() { return CannonMount.AimLimits.UNRESTRICTED; }
    @Override public boolean setAim(float worldYaw, float pitch) {
        CannonMount.AimLimits limits = aimLimits();
        float localYaw = limits.clampYaw(worldYaw - getYRot());
        float clampedPitch = limits.clampPitch(pitch);
        boolean changed = localYaw != entityData.get(AIM_YAW) || clampedPitch != entityData.get(AIM_PITCH);
        if (changed) setAimLocal(localYaw, clampedPitch);
        return changed;
    }

    public byte getPowerLevel() { return entityData.get(POWER); }
    @Override public int powerLevel() { return getPowerLevel(); }
    @Override public boolean setPowerLevel(int level) {
        byte clamped = (byte) Mth.clamp(level, MIN_POWER, MAX_POWER);
        if (clamped == getPowerLevel()) return false;
        entityData.set(POWER, clamped);
        return true;
    }
    @Override public ItemStack fuel() { return getItem(0); }
    @Override public ItemStack projectile() { return getItem(1); }
    @Override public void setFuel(ItemStack stack) { setItem(0, stack); }
    /**
     * Boat restock (LEAD-PLAN-r3.md D4, mirrors BlockCannonAdapter.insertProjectile): merges {@code stack} into the
     * projectile slot, respecting {@link #canPlaceItem} (CANNON_BLACKLIST) and the container's max stack size.
     * Returns the leftover (EMPTY on a full insert, or {@code stack} itself unchanged when the slot rejects the item
     * or already holds an incompatible one).
     */
    public ItemStack insertProjectile(ItemStack stack) {
        if (stack.isEmpty()) return ItemStack.EMPTY;
        if (!canPlaceItem(1, stack)) return stack;

        ItemStack existing = getItem(1);
        int max = Math.min(stack.getMaxStackSize(), getMaxStackSize());

        if (existing.isEmpty()) {
            int move = Math.min(stack.getCount(), max);
            setItem(1, stack.copyWithCount(move));
            return move == stack.getCount() ? ItemStack.EMPTY : stack.copyWithCount(stack.getCount() - move);
        }

        if (!ItemStack.isSameItemSameTags(existing, stack)) return stack;

        int room = max - existing.getCount();
        if (room <= 0) return stack;

        int move = Math.min(room, stack.getCount());
        existing.grow(move);
        return move == stack.getCount() ? ItemStack.EMPTY : stack.copyWithCount(stack.getCount() - move);
    }
    public ItemStack getSyncedFuel() { return entityData.get(FUEL); } public ItemStack getSyncedAmmo() { return entityData.get(AMMO); }
    @Override public IBallisticBehavior.Data ballisticData() { return new IBallisticBehavior.Data(entityData.get(BAL_DRAG), entityData.get(BAL_GRAVITY), entityData.get(BAL_SPEED)); }

    // --- control packet handler (server; called by the packet, on the main thread via consumerMainThread, s7) ---

    public void handleControl(ServerPlayer sender, ServerBoundCannonBoatControlPacket p) {
        if (this.isRemoved() || sender.isSpectator() || !isFeatureEnabled()) return;
        boolean driver = getControllingPassenger() == sender;
        boolean menuUser = sender.containerMenu instanceof CannonBoatMenu m && m.getBoat() == this && this.stillValid(sender);
        if (!driver && !menuUser) return;                 // CONVENTIONS s7: sender must control the target
        if (driver) { if (p.sequence() <= lastSequence) return; lastSequence = p.sequence(); }
        if (p.has(ServerBoundCannonBoatControlPacket.POWER)) setPowerLevel(p.power());           // clamped 1..4
        if (driver && p.has(ServerBoundCannonBoatControlPacket.AIM) && fuseTimer == 0
                && Float.isFinite(p.localYaw()) && Float.isFinite(p.pitch())) {
            long now = level().getGameTime();
            if (now != lastAimTick) { lastAimTick = now; setAimLocal(p.localYaw(), p.pitch()); }   // 1 aim / tick
        }
        if (driver && p.has(ServerBoundCannonBoatControlPacket.FIRE)) ignite(sender);           // readiness = rate limit
    }

    // --- container (ChestBoat pattern, MC/.../ChestBoat.java:53-231) ---

    @Override public void clearContent() { clearChestVehicleContent(); }
    @Override public int getContainerSize() { return CONTAINER_SIZE; }
    @Override public ItemStack getItem(int slot) { return getChestVehicleItem(slot); }
    @Override public ItemStack removeItem(int slot, int amount) { return removeChestVehicleItem(slot, amount); }
    @Override public ItemStack removeItemNoUpdate(int slot) { return removeChestVehicleItemNoUpdate(slot); }
    @Override public void setItem(int slot, ItemStack stack) { setChestVehicleItem(slot, stack); }
    @Override public SlotAccess getSlot(int slot) { return getChestVehicleSlot(slot); }
    @Override public void setChanged() {}
    @Override public boolean stillValid(Player player) { return isChestVehicleStillValid(player); }
    @Nullable @Override public ResourceLocation getLootTable() { return lootTable; }
    @Override public void setLootTable(@Nullable ResourceLocation lootTable) { this.lootTable = lootTable; }
    @Override public long getLootTableSeed() { return lootTableSeed; }
    @Override public void setLootTableSeed(long seed) { this.lootTableSeed = seed; }
    @Override public NonNullList<ItemStack> getItemStacks() { return itemStacks; }
    @Override public void clearItemStacks() { itemStacks = NonNullList.withSize(getContainerSize(), ItemStack.EMPTY); }
    @Override public void stopOpen(Player player) { level().gameEvent(GameEvent.CONTAINER_CLOSE, position(), GameEvent.Context.of(player)); }

    @Override public <T> LazyOptional<T> getCapability(Capability<T> capability, @Nullable net.minecraft.core.Direction facing) {
        if (capability == ForgeCapabilities.ITEM_HANDLER && this.isAlive()) return itemHandler.cast();
        return super.getCapability(capability, facing);
    }
    @Override public void invalidateCaps() { super.invalidateCaps(); itemHandler.invalidate(); }
    @Override public void reviveCaps() { super.reviveCaps(); itemHandler = LazyOptional.of(() -> new InvWrapper(this)); }

    @Override public boolean canPlaceItem(int slot, ItemStack stack) {               // A/.../CannonBlockTile.java:307-311
        return slot == 0 ? stack.is(Items.GUNPOWDER) : !stack.is(ModTags.CANNON_BLACKLIST);
    }
    @Override public void unpackChestVehicleLootTable(@Nullable Player player) {    // default method, ContainerEntity.java:96-116
        boolean hadTable = this.getLootTable() != null;
        ContainerEntity.super.unpackChestVehicleLootTable(player);                  // sets lootTable null BEFORE fill (:104,113): no recursion
        if (hadTable && this.getLootTable() == null && !level().isClientSide) sortAfterLootFill();
    }
    private void sortAfterLootFill() {                   // replaces H/.../CannonBlockTile.java:513-541 (typo there)
        // LootTable.fill splits one stack across both empty slots, so gunpowder and ammo can land anywhere.
        ItemStack fuel = ItemStack.EMPTY, ammo = ItemStack.EMPTY; List<ItemStack> overflow = new ArrayList<>();
        for (ItemStack s : itemStacks) {
            if (s.isEmpty()) continue;
            if (s.is(Items.GUNPOWDER)) fuel = merge(fuel, s, overflow);
            else if (canPlaceItem(1, s)) ammo = merge(ammo, s, overflow);
            else overflow.add(s);
        }
        itemStacks.set(0, fuel); itemStacks.set(1, ammo);
        for (ItemStack s : overflow) this.spawnAtLocation(s);   // never delete loot silently
    }
    private static ItemStack merge(ItemStack into, ItemStack s, List<ItemStack> overflow) {
        if (into.isEmpty()) return s;
        if (ItemStack.isSameItemSameTags(into, s)) {
            int move = Math.min(s.getCount(), into.getMaxStackSize() - into.getCount());
            into.grow(move); s.shrink(move);
        }
        if (!s.isEmpty()) overflow.add(s);
        return into;
    }

    // --- interaction, GUI, destruction ---

    @Override public InteractionResult interact(Player player, InteractionHand hand) {   // H :170-201
        if (!player.isSecondaryUseActive()) {
            InteractionResult r = super.interact(player, hand);
            if (r != InteractionResult.PASS) return r;
        } else {
            ItemStack held = player.getItemInHand(hand);
            if (getBannerItem().isEmpty() && held.is(ItemTags.BANNERS)) {                 // Phase 2
                SoundEvent place = held.getItem() instanceof BlockItem bi ? bi.getBlock().defaultBlockState().getSoundType().getPlaceSound() : SoundEvents.WOOL_PLACE;
                setBannerItem(held.copyWithCount(1));                                       // fix: upstream stores the whole stack
                if (!player.getAbilities().instabuild) held.shrink(1);
                this.playSound(place, 1.0F, 1.2F);
                return InteractionResult.sidedSuccess(level().isClientSide);
            }
        }
        if (canAddPassenger(player) && !player.isSecondaryUseActive()) return InteractionResult.PASS;
        InteractionResult r = interactWithContainerVehicle(player);
        if (r.consumesAction()) { gameEvent(GameEvent.CONTAINER_OPEN, player); PiglinAi.angerNearbyPiglins(player, true); }
        return r;
    }
    @Override public InteractionResult interactWithContainerVehicle(Player player) {
        if (player instanceof ServerPlayer sp) { openMenuFor(sp); return InteractionResult.CONSUME; }
        return InteractionResult.SUCCESS;
    }
    @Override public void openCustomInventoryScreen(Player player) {               // inventory key while riding
        if (player instanceof ServerPlayer sp) { openMenuFor(sp); gameEvent(GameEvent.CONTAINER_OPEN, player); PiglinAi.angerNearbyPiglins(player, true); }
    }
    private void openMenuFor(ServerPlayer sp) { NetworkHooks.openScreen(sp, this, buf -> buf.writeVarInt(this.getId())); }
    @Nullable @Override public AbstractContainerMenu createMenu(int id, Inventory inv, Player player) {
        if (player.isSpectator()) return null;                                    // H :276-281
        this.unpackChestVehicleLootTable(inv.player);
        return new CannonBoatMenu(id, inv, this);
    }
    @Override public void destroy(DamageSource source) {                          // protected in Boat; widened as ChestBoat does
        super.destroy(source);
        this.chestVehicleDestroyed(source, level(), this);
        ItemStack banner = getBannerItem();
        if (!banner.isEmpty()) this.spawnAtLocation(banner.copy());
    }
    @Override public void remove(Entity.RemovalReason reason) {
        if (!level().isClientSide && reason.shouldDestroy()) Containers.dropContents(level(), this, this);
        super.remove(reason);
    }

    // --- NBT (CONVENTIONS s15, ContainerEntity helpers keep vanilla Items / LootTable / LootTableSeed keys) ---

    @Override protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);                 // vanilla "Type"
        tag.putInt("ContrabandDataVersion", DATA_VERSION);
        this.addChestVehicleSaveData(tag);
        CompoundTag c = new CompoundTag();
        c.putFloat("yaw", entityData.get(AIM_YAW)); c.putFloat("pitch", entityData.get(AIM_PITCH));
        c.putByte("fire_power", getPowerLevel()); c.putInt("cooldown", cooldownTimer); c.putInt("fuse_timer", fuseTimer);
        if (ignitedBy != null) c.putUUID("ignited_by", ignitedBy);
        c.putBoolean("ignited_by_mob", ignitedByNonPlayer);
        c.putBoolean("fuel_ignoring_ignite", fuelIgnoringIgnite);   // C3, Astra consult
        tag.put("Cannon", c);
        if (!getBannerItem().isEmpty()) tag.put("Banner", getBannerItem().save(new CompoundTag()));
    }
    @Override protected void readAdditionalSaveData(CompoundTag tag) {
        migrate(tag);
        super.readAdditionalSaveData(tag);
        this.readChestVehicleSaveData(tag);
        CompoundTag c = tag.getCompound("Cannon");
        setAimLocal(c.getFloat("yaw"), c.getFloat("pitch")); setPowerLevel(c.contains("fire_power") ? c.getByte("fire_power") : 1);
        cooldownTimer = c.getInt("cooldown"); fuseTimer = c.getInt("fuse_timer");
        ignitedBy = c.hasUUID("ignited_by") ? c.getUUID("ignited_by") : null;
        ignitedByNonPlayer = c.getBoolean("ignited_by_mob");
        fuelIgnoringIgnite = c.getBoolean("fuel_ignoring_ignite");   // C3, Astra consult
        setBannerItem(tag.contains("Banner", Tag.TAG_COMPOUND) ? ItemStack.of(tag.getCompound("Banner")) : ItemStack.EMPTY);
        aimYawO = aimYawCur = entityData.get(AIM_YAW); aimPitchO = aimPitchCur = entityData.get(AIM_PITCH);
    }
    static void migrate(CompoundTag tag) { /* version 1: nothing to migrate */ }
    public ItemStack getBannerItem() { return entityData.get(BANNER); }
    public void setBannerItem(ItemStack s) { entityData.set(BANNER, s); }

    // Forward-compatibility (no code here): C1/C2's worldgen feature sets setVariant(Boat.Type.byName(...)) and
    // setLootTable(new ResourceLocation(...)) on contraband:cannon_boat (REVIEWED-PLAN C1;
    // H/common/worldgen/SpawnEntityWithPassengersFeature.java:44-53); A2d drives CannonMount (setAim, readyToFire,
    // fire(mob)); the mob path's ownership is B3's PendingShooter.
}
