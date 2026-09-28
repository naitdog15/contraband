// Ported from Supplementaries 3.9.9 net/mehvahdjukaar/supplementaries/common/entities/PlundererEntity.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits). A1 subset only (see docs/translation/A1.md s0 scope table): boat/cannon/parrot/spyglass-look-control fields are seams for A2ab/A5.
package com.temog.contraband.content.plunderer;

import com.temog.contraband.config.ContrabandConfig;
import com.temog.contraband.content.cannonboat.CannonBoatEntity;
import com.temog.contraband.content.plunderer.control.BoatMoveController;
import com.temog.contraband.content.plunderer.control.BoatNodeEvaluator;
import com.temog.contraband.content.plunderer.control.BoatPathNavigation;
import com.temog.contraband.content.plunderer.control.LookControlWithSpyglass;
import com.temog.contraband.content.plunderer.goal.AbandonShipGoal;
import com.temog.contraband.content.plunderer.goal.BoardBoatGoal;
import com.temog.contraband.content.plunderer.goal.BoatRestockGoal;
import com.temog.contraband.content.plunderer.goal.BoatSpotterGoal;
import com.temog.contraband.content.plunderer.goal.CombatRangePolicy;
import com.temog.contraband.content.plunderer.goal.HomeAwareRandomStrollGoal;
import com.temog.contraband.content.plunderer.goal.IAmTheCaptainGoal;
import com.temog.contraband.content.plunderer.goal.MeleeAttackGoalWhenInRange;
import com.temog.contraband.content.plunderer.goal.PlundererAICommon;
import com.temog.contraband.content.plunderer.goal.PlundererNearestAttackableTargetGoal;

import com.temog.contraband.content.plunderer.goal.RestockCannonGoal;
import com.temog.contraband.content.plunderer.goal.ReturnToShipGoal;
import com.temog.contraband.content.plunderer.goal.SeatedMeleeGoal;
import com.temog.contraband.content.plunderer.goal.SummonBoatGoal;
import com.temog.contraband.content.plunderer.goal.UseCannonBlockGoal;
import com.temog.contraband.content.plunderer.goal.UseCannonBoatGoal;

import net.mehvahdjukaar.supplementaries.reg.ModRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.animal.Parrot;
import net.minecraft.world.entity.monster.AbstractIllager;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.npc.InventoryCarrier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.event.ForgeEventFactory;

import javax.annotation.Nullable;

import java.util.Map;
import java.util.function.BooleanSupplier;

public class PlundererEntity extends AbstractIllager implements InventoryCarrier, ISpyglassMob {
    protected static final EntityDataAccessor<Boolean> USING_SPYGLASS =
            SynchedEntityData.defineId(PlundererEntity.class, EntityDataSerializers.BOOLEAN);
    // A5: shoulder parrots (docs/translation/A5.md s3.2).
    protected static final EntityDataAccessor<CompoundTag> DATA_SHOULDER_LEFT =
            SynchedEntityData.defineId(PlundererEntity.class, EntityDataSerializers.COMPOUND_TAG);
    protected static final EntityDataAccessor<CompoundTag> DATA_SHOULDER_RIGHT =
            SynchedEntityData.defineId(PlundererEntity.class, EntityDataSerializers.COMPOUND_TAG);
    private static final int INVENTORY_SIZE = 5;
    private static final int SLOT_OFFSET = 300;
    private static final int DATA_VERSION = 1;
    private final SimpleContainer inventory = new SimpleContainer(INVENTORY_SIZE);
    private long timeEntitySatOnShoulder;   // A5-D1: long, not float (upstream overflow above 2^24 ticks)
    // Home/return-to-ship (no upstream equivalent): structure-spawned only, set by
    // SpawnEntityWithPassengersFeature#trySpawningAt via setShipHome(); null for spawn-egg/spawner/command plunderers.
    @Nullable
    private BlockPos shipHomePos;

    // A2ab
    private final BoatMoveController boatController;
    private final MoveControl defaultController;
    // NO initialisers on the next two: createNavigation() assigns them from the Mob constructor (Mob.java:130),
    // before this class's field initialisers run; "= null" here would wipe them
    private BoatPathNavigation boatNavigation;
    private PathNavigation defaultNavigation;

    // Boat restock quiet-window tracking (LEAD-PLAN-r3.md D4; Astra r3 C4). Observed once per real server tick from
    // customServerAiStep() below, independently of BoatRestockGoal's own canUse() - a higher-priority MOVE/LOOK
    // goal (e.g. combat) can block canUse() from ever running while it holds those flags, so a counter advanced only
    // inside canUse() would freeze mid-combat and resume counting from its pre-combat value the instant combat
    // ends, authorizing a trip without 40 real ticks of quiet. This timestamp can't be under-observed that way:
    // it's reset every tick a target is actually present, not only on ticks the goal happens to be asked.
    private long boatRestockQuietSince = Long.MIN_VALUE;
    @Nullable
    private CannonBoatEntity boatRestockQuietVehicle;

    // ---- B1: reserve boat (per-Plunderer, persisted; LEAD-PLAN-reserve-boat.md, owner ruling Q-BOAT) ----
    // "Rolled" is represented by reserveBoatWood != null (set once, at finalizeSpawn or lazily on first tick for a
    // save from before this feature existed); reserveBoatUsed then latches permanently once SummonBoatGoal spends it.
    @Nullable
    private Boat.Type reserveBoatWood;
    private boolean reserveBoatCannon;
    private boolean reserveBoatUsed;
    // B2: consecutive real server ticks stranded in water (SummonBoatGoal's >=60-tick gate). Tracked here, in
    // customServerAiStep, rather than inside SummonBoatGoal#canUse - same reasoning as boatRestockQuietSince above
    // (Astra r3 C4): a higher-priority MOVE/LOOK goal (combat) can block canUse() from ever running while this mob
    // is stuck in water, so a counter advanced only inside canUse() would freeze mid-combat instead of counting.
    private int inWaterTicks;

    // ---- SB1: player-boat escape valve (LEAD-PLAN-shared-boat.md, owner ruling Q-SB). Same anti-under-observation
    // reasoning as inWaterTicks/boatRestockQuietSince above: AbandonShipGoal's own canUse() never runs this
    // countdown while a Player captain is aboard (a Player is never tagged #can_steer_boats, so it never trips the
    // "my captain my captain" veto, but it also never gets stuck/paths anywhere, so the ordinary nav-based checks
    // never trip either) - tracked here instead, every real server tick regardless of goal state.
    private int playerBoatEscapeTicks;

    // Astra reserve-boat review C5: the homeless "sail to shore" continuation's target, persisted here (not only in
    // the SummonBoatGoal instance) so it survives a goal interruption (e.g. combat taking the MOVE flag, which calls
    // SummonBoatGoal#stop and would otherwise wipe the local field) and a save/reload while still afloat. Non-null
    // means "resume sailing to this water berth while still controlling a boat"; cleared on arrival, give-up, or
    // losing the boat.
    @Nullable
    private BlockPos pendingShoreBerth;
    // Astra reserve-boat review C4: set once a crew member mounts its reserve boat, so ReturnToShipGoal picks it up
    // and shepherds it all the way home regardless of the ordinary 48/24-block trigger/restrict radii (a rescue can
    // start well inside those radii and still be stranded in open water beside the galleon). Cleared once it reaches
    // a close "docked" distance of home (PlundererAICommon.SHIP_HOME_RESCUE_DOCK_RADIUS).
    private boolean rescueReturnRequested;

    public PlundererEntity(EntityType<? extends PlundererEntity> type, Level level) {
        super(type, level);
        this.boatController = new BoatMoveController(this);
        this.defaultController = this.moveControl;
        this.lookControl = new LookControlWithSpyglass<>(this);
        // Restock (LEAD-PLAN.md decision 2): cannonballs carried in OFFHAND are real items taken from a world pile,
        // so a killed carrier always drops them, undamaged (owner ruling; not the analyst proposal's 0F).
        this.setDropChance(EquipmentSlot.OFFHAND, 2.0F);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MOVEMENT_SPEED, 0.35F)
                .add(Attributes.MAX_HEALTH, 24.0)
                .add(Attributes.ATTACK_DAMAGE, 6.0)
                // Combat switch (LEAD-PLAN-combat-switch.md S1): 12 -> 18, also enlarges the path-search budget.
                .add(Attributes.FOLLOW_RANGE, CombatRangePolicy.FOLLOW_RANGE);
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        if (this.getTarget() instanceof Player) return false;
        return super.removeWhenFarAway(distanceToClosestPlayer);
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        BooleanSupplier useBoats = () -> ContrabandConfig.Plunderer.USE_BOATS.get();
        this.goalSelector.addGoal(0, new FloatGoal(this));
        // S3-4: all three toggles read lazily at canUse()/canContinueToUse() time, matching the cannon boat's own
        // fire gate (CannonBoatEntity.isFeatureEnabled()) so a disabled boat never holds this goal's MOVE/LOOK.
        this.goalSelector.addGoal(1, new UseCannonBoatGoal(this, () -> ContrabandConfig.Plunderer.USE_CANNON_BOATS.get()
                && ContrabandConfig.CannonBoat.ENABLED.get()
                && net.mehvahdjukaar.supplementaries.configs.CommonConfigs.Functional.CANNON_ENABLED.get())); // A2d, max 15 s
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this, Raider.class).setAlertOthers());
        this.goalSelector.addGoal(2, new Raider.HoldGroundAttackGoal(this, 10.0F));
        this.goalSelector.addGoal(2, new BoardBoatGoal(this, 1, 200, false, useBoats));
        // B2 (LEAD-PLAN-reserve-boat.md): same priority band as BoardBoatGoal - its own canUse() already requires
        // no boardable boat within BoardBoatGoal's own finder radius, so which of the two the GoalSelector happens
        // to evaluate first at a shared priority doesn't matter (the lead plan calls this out explicitly).
        this.goalSelector.addGoal(2, new SummonBoatGoal(this, useBoats));
        this.targetSelector.addGoal(2, new PlundererNearestAttackableTargetGoal<>(this, Player.class, true));
        this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, AbstractVillager.class, false));
        this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, IronGolem.class, true));
        this.goalSelector.addGoal(3, new AbandonShipGoal(this));
        this.goalSelector.addGoal(3, new UseCannonBlockGoal(this, 1.0, 20));   // A2c (H/.../PlundererEntity.java:121)
        // SB3 (LEAD-PLAN-shared-boat.md): priority just above MeleeAttackGoalWhenInRange, so it takes over whenever
        // the live target is a co-passenger of the same boat (that goal's own new isCoPassenger check keeps it from
        // ever starting against one in the first place, but this also lets SeatedMeleeGoal interrupt it if needed).
        // Sol review C1: two fixed-role instances (driver/passenger), not one goal that mutates its own flags in
        // canUse() - see SeatedMeleeGoal's class doc for why that was unsafe with GoalSelector's flag-conflict check.
        this.goalSelector.addGoal(3, SeatedMeleeGoal.driver(this));
        this.goalSelector.addGoal(3, SeatedMeleeGoal.passenger(this));
        this.goalSelector.addGoal(4, new MeleeAttackGoalWhenInRange(this, 1.0, false));
        // SB2: no MOVE/LOOK flags, so its priority band doesn't matter for flag contention - grouped with melee.
        this.goalSelector.addGoal(4, new BoatSpotterGoal(this));
        this.goalSelector.addGoal(5, new RestockCannonGoal(this, 1.0));   // restock (LEAD-PLAN.md decision 2)
        // Boat restock (LEAD-PLAN-r3.md D4): mutually exclusive with RestockCannonGoal by precondition (this one
        // requires controlling a CannonBoatEntity; RestockCannonGoal requires !isPassenger()), same priority band.
        // Astra r3 C7: also requires USE_BOATS - updateBoatControls() only swaps in the boat navigation/move
        // controller (and hence real steering) when USE_BOATS is true, but a structure-spawned crew member can
        // already be seated as the boat's controlling passenger (boats.json's "passengers" list) regardless of
        // USE_BOATS. Without this, USE_BOATS=false could still let this goal try to sail an already-seated captain
        // using land controls that don't drive the boat.
        this.goalSelector.addGoal(5, new BoatRestockGoal(this, 1.0, () -> ContrabandConfig.Plunderer.USE_BOATS.get()
                && ContrabandConfig.Plunderer.USE_CANNON_BOATS.get()
                && ContrabandConfig.CannonBoat.ENABLED.get()
                && net.mehvahdjukaar.supplementaries.configs.CommonConfigs.Functional.CANNON_ENABLED.get()));
        this.goalSelector.addGoal(6, new IAmTheCaptainGoal(this, useBoats));
        this.goalSelector.addGoal(7, new ReturnToShipGoal(this));
        // C1: home-aware replacement for RandomStrollGoal(this, 0.6) — see HomeAwareRandomStrollGoal for why the
        // homeward bias moved here instead of staying on Mob#restrictTo (shared AI state UseCannonBlockGoal reads).
        this.goalSelector.addGoal(8, new HomeAwareRandomStrollGoal(this));
        this.goalSelector.addGoal(9, new LookAtPlayerGoal(this, Player.class, this.getSpyglassMaxSeeDistance(), 1.0F));
        this.goalSelector.addGoal(10, new LookAtPlayerGoal(this, Mob.class, this.getSpyglassMaxSeeDistance()));
    }

    // A2ab: replaces upstream navigation/moveControl swap done in customServerAiStep
    @Override
    protected void customServerAiStep() {
        updateBoatControls();
        updateBoatRestockQuietTracking();
        rollReserveBoat(this.random);   // B1: lazy roll for a save from before this feature existed (a no-op once rolled)
        updateInWaterTracking();        // B2: SummonBoatGoal's in-water tick counter
        updatePlayerBoatEscapeTracking();   // SB1: AbandonShipGoal's player-boat escape-valve counter
        super.customServerAiStep();
    }

    private void updateBoatControls() {
        boolean driving = ContrabandConfig.Plunderer.USE_BOATS.get() && this.getControlledVehicle() instanceof Boat;
        PathNavigation wanted = driving ? this.boatNavigation : this.defaultNavigation;
        if (this.navigation != wanted) {
            this.navigation.stop();
            this.navigation = wanted;
            this.moveControl = driving ? this.boatController : this.defaultController;
        }
    }

    /** Astra r3 C4: see the field doc above. Runs every real server tick regardless of goal state. */
    private void updateBoatRestockQuietTracking() {
        if (!(this.getControlledVehicle() instanceof CannonBoatEntity boat) || !boat.isAlive()) {
            this.boatRestockQuietVehicle = null;
            return;
        }
        if (this.boatRestockQuietVehicle != boat || PlundererAICommon.hasAnyPassengerTarget(boat)) {
            this.boatRestockQuietVehicle = boat;
            this.boatRestockQuietSince = this.level().getGameTime();
        }
    }

    /** True once {@code boat} has been this mob's controlled vehicle with no live passenger target for {@code ticks}. */
    public boolean isBoatRestockQuiet(CannonBoatEntity boat, int ticks) {
        return this.boatRestockQuietVehicle == boat
                && this.level().getGameTime() - this.boatRestockQuietSince >= ticks;
    }

    // ---- B1/B2: reserve boat (LEAD-PLAN-reserve-boat.md) ----

    /** Rolled at every {@link #finalizeSpawn} call and lazily here on the first tick of a save from before this
     * feature existed (neither NBT key present). A no-op once rolled or spent; never re-rolled either way. */
    private void rollReserveBoat(RandomSource random) {
        if (this.reserveBoatUsed || this.reserveBoatWood != null) return;
        this.reserveBoatWood = PlundererAICommon.rollReserveWood(random);
        this.reserveBoatCannon = random.nextFloat() < PlundererAICommon.RESERVE_CANNON_BOAT_CHANCE;
    }

    /** Astra r3 C4-style tracking (see the field doc above): runs every real server tick regardless of goal state. */
    private void updateInWaterTracking() {
        this.inWaterTicks = (this.isInWater() && !this.isPassenger()) ? this.inWaterTicks + 1 : 0;
    }

    /** Consecutive real server ticks this Plunderer has been in water and not a passenger. */
    public int getInWaterTicks() {
        return this.inWaterTicks;
    }

    // ---- SB1: player-boat escape valve ----

    /** Runs every real server tick regardless of goal state (see the field doc above). "Waiting" means: a
     * non-controlling passenger of a {@link Boat} whose controlling passenger is a {@link Player}, with no live
     * target riding that same boat (a target aboard means this Plunderer boarded specifically to fight that
     * player/co-passenger, per {@code BoardBoatGoal} and {@code SeatedMeleeGoal} - not a case to escape). */
    private void updatePlayerBoatEscapeTracking() {
        boolean waiting = false;
        if (this.getVehicle() instanceof Boat boat) {
            LivingEntity captain = boat.getControllingPassenger();
            if (captain instanceof Player && captain != this) {
                LivingEntity target = this.getTarget();
                waiting = target == null || !target.isAlive() || target.getVehicle() != boat;
            }
        }
        this.playerBoatEscapeTicks = waiting ? this.playerBoatEscapeTicks + 1 : 0;
    }

    /** Consecutive real server ticks this Plunderer has been waiting under a Player captain (see the tracker
     * above). Read by {@code AbandonShipGoal}'s escape valve. */
    public int getPlayerBoatEscapeTicks() {
        return this.playerBoatEscapeTicks;
    }

    /** Null only for an entity that has never ticked server-side yet (rolled at finalizeSpawn/first tick). */
    @Nullable
    public Boat.Type getReserveBoatWood() {
        return this.reserveBoatWood;
    }

    public boolean isReserveBoatCannon() {
        return this.reserveBoatCannon;
    }

    public boolean hasUnspentReserveBoat() {
        return this.reserveBoatWood != null && !this.reserveBoatUsed;
    }

    /** SummonBoatGoal: latches permanently once a reserve boat has been spawned (never re-rolled or refilled). */
    public void markReserveBoatSpent() {
        this.reserveBoatUsed = true;
    }

    // ---- Astra reserve-boat review C5: resumable "sail to shore" continuation ----

    public boolean hasPendingShoreTrip() {
        return this.pendingShoreBerth != null;
    }

    @Nullable
    public BlockPos getPendingShoreBerth() {
        return this.pendingShoreBerth;
    }

    public void setPendingShoreTrip(BlockPos berth) {
        this.pendingShoreBerth = berth.immutable();
    }

    public void clearPendingShoreTrip() {
        this.pendingShoreBerth = null;
    }

    // ---- Astra reserve-boat review C4: rescue-return request (ReturnToShipGoal) ----

    public void requestRescueReturn() {
        this.rescueReturnRequested = true;
    }

    public boolean isRescueReturnRequested() {
        return this.rescueReturnRequested;
    }

    public void clearRescueReturn() {
        this.rescueReturnRequested = false;
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        this.boatNavigation = new BoatPathNavigation(this, level);
        this.defaultNavigation = super.createNavigation(level);
        return this.defaultNavigation;
    }

    // Replaces upstream GoalUtilsMixin (H/J/mixins/GoalUtilsMixin.java:22-41): while the boat navigation is active,
    // GoalUtils.hasMalus (MC GoalUtils.java:36-38) accepts only water, so random strolls and raid walks pick water spots
    @Override
    public float getPathfindingMalus(BlockPathTypes type) {
        if (this.navigation instanceof BoatPathNavigation) return BoatNodeEvaluator.malus(type);
        return super.getPathfindingMalus(type);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(USING_SPYGLASS, false);
        this.entityData.define(DATA_SHOULDER_LEFT, new CompoundTag());
        this.entityData.define(DATA_SHOULDER_RIGHT, new CompoundTag());
    }

    @Override public boolean isUsingSpyglass() { return this.entityData.get(USING_SPYGLASS); }
    @Override public void setUsingSpyglass(boolean using) { this.entityData.set(USING_SPYGLASS, using); }

    @Override
    public AbstractIllager.IllagerArmPose getArmPose() {
        if (this.isUsingSpyglass()) return AbstractIllager.IllagerArmPose.NEUTRAL;
        return this.isAggressive() ? AbstractIllager.IllagerArmPose.ATTACKING : AbstractIllager.IllagerArmPose.CROSSED;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        this.writeInventoryToTag(tag);
        tag.putInt("ContrabandDataVersion", DATA_VERSION);
        // A5: shoulder parrots (upstream keys, docs/translation/A5.md s3.2).
        if (!this.getShoulderEntityLeft().isEmpty()) tag.put("ShoulderEntityLeft", this.getShoulderEntityLeft());
        if (!this.getShoulderEntityRight().isEmpty()) tag.put("ShoulderEntityRight", this.getShoulderEntityRight());
        // Home/return-to-ship: shipHomePos is plain entity state, not persisted by anything else.
        if (this.shipHomePos != null) tag.put("ShipHomePos", NbtUtils.writeBlockPos(this.shipHomePos));
        // B1: reserve boat (LEAD-PLAN-reserve-boat.md). Absent ContrabandReserveBoat = not yet rolled (pre-feature
        // save; readAdditionalSaveData leaves reserveBoatWood null and customServerAiStep's lazy roll picks it up).
        if (this.reserveBoatWood != null) {
            CompoundTag reserve = new CompoundTag();
            reserve.putString("wood", this.reserveBoatWood.getSerializedName());
            reserve.putBoolean("cannon", this.reserveBoatCannon);
            tag.put("ContrabandReserveBoat", reserve);
        }
        if (this.reserveBoatUsed) tag.putBoolean("ContrabandReserveBoatUsed", true);
        // Astra reserve-boat review C5/C4: persist the resumable states across a save/reload.
        if (this.pendingShoreBerth != null) tag.put("ContrabandPendingShoreBerth", NbtUtils.writeBlockPos(this.pendingShoreBerth));
        if (this.rescueReturnRequested) tag.putBoolean("ContrabandRescueReturnRequested", true);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        migrate(tag);
        super.readAdditionalSaveData(tag);
        // C2 (Astra consult): super.readAdditionalSaveData just overwrote handDropChances from the saved
        // "HandDropChances" tag, which for a plunderer saved before this feature existed (or before it was
        // carrying anything) reverts the constructor's 2.0F back to the vanilla default. Re-apply persistence +
        // drop chance whenever OFFHAND already holds real, world-collected cannonballs, covering existing saves.
        ItemStack offhand = this.getItemBySlot(EquipmentSlot.OFFHAND);
        if (!offhand.isEmpty() && offhand.is(ModRegistry.CANNONBALL_ITEM.get())) {
            this.setPersistenceRequired();
            this.setDropChance(EquipmentSlot.OFFHAND, 2.0F);
        }
        this.readInventoryFromTag(tag);
        this.setCanPickUpLoot(true);
        if (tag.contains("ShoulderEntityLeft", Tag.TAG_COMPOUND)) this.setShoulderEntityLeft(tag.getCompound("ShoulderEntityLeft"));
        if (tag.contains("ShoulderEntityRight", Tag.TAG_COMPOUND)) this.setShoulderEntityRight(tag.getCompound("ShoulderEntityRight"));
        // Home/return-to-ship: restore the recorded home position (Mob's own NBT round-trip doesn't cover it).
        if (tag.contains("ShipHomePos", Tag.TAG_COMPOUND)) this.setShipHome(NbtUtils.readBlockPos(tag.getCompound("ShipHomePos")));
        // B1: reserve boat. Boat.Type.byName falls back to OAK on an unknown/corrupt name (vanilla Boat's own
        // "Type" NBT read does the same, Boat.java:731). Neither key present = old save; the lazy roll in
        // customServerAiStep picks it up on this entity's first server tick.
        if (tag.contains("ContrabandReserveBoat", Tag.TAG_COMPOUND)) {
            CompoundTag reserve = tag.getCompound("ContrabandReserveBoat");
            this.reserveBoatWood = Boat.Type.byName(reserve.getString("wood"));
            this.reserveBoatCannon = reserve.getBoolean("cannon");
        }
        this.reserveBoatUsed = tag.getBoolean("ContrabandReserveBoatUsed");
        // Astra reserve-boat review C5/C4.
        this.pendingShoreBerth = tag.contains("ContrabandPendingShoreBerth", Tag.TAG_COMPOUND)
                ? NbtUtils.readBlockPos(tag.getCompound("ContrabandPendingShoreBerth")) : null;
        this.rescueReturnRequested = tag.getBoolean("ContrabandRescueReturnRequested");
    }

    /** CONVENTIONS s15. Version 1 is the first layout: nothing to migrate yet. */
    static void migrate(CompoundTag tag) {}

    @Override public float getWalkTargetValue(BlockPos pos, LevelReader level) { return 0.0F; }
    @Override public int getMaxSpawnClusterSize() { return 1; }

    // ---- Home/return-to-ship (no upstream equivalent; see ReturnToShipGoal) ----

    @Nullable
    public BlockPos getShipHomePos() { return this.shipHomePos; }

    /**
     * Structure-spawn only (see SpawnEntityWithPassengersFeature#trySpawningAt). Also re-applied on load.
     * C1: deliberately does NOT call {@code Mob#restrictTo} — that is shared AI state (e.g.
     * {@code UseCannonBlockGoal#findNearestBlock} consults {@code isWithinRestriction} when picking a cannon), so
     * restricting it here could exclude an otherwise-usable deck cannon far from home. The idle-wandering homeward
     * bias lives entirely in {@link com.temog.contraband.content.plunderer.goal.HomeAwareRandomStrollGoal} and
     * {@link com.temog.contraband.content.plunderer.goal.ReturnToShipGoal} instead, which read this field directly.
     */
    public void setShipHome(BlockPos pos) {
        this.shipHomePos = pos.immutable();
    }

    @Override
    protected void populateDefaultEquipmentSlots(RandomSource random, DifficultyInstance difficulty) {
        this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.GOLDEN_SWORD));
    }

    @Override
    protected void enchantSpawnedWeapon(RandomSource random, float chanceMultiplier) {
        super.enchantSpawnedWeapon(random, chanceMultiplier);
        if (random.nextInt(300) == 0) {
            ItemStack stack = this.getMainHandItem();
            if (stack.is(Items.GOLDEN_SWORD)) {
                Map<Enchantment, Integer> map = EnchantmentHelper.getEnchantments(stack);
                map.merge(Enchantments.SHARPNESS, 2, Math::max);
                EnchantmentHelper.setEnchantments(map, stack);
                this.setItemSlot(EquipmentSlot.MAINHAND, stack);
            }
        }
    }

    @Override protected SoundEvent getAmbientSound() { return PlundererRegistry.PLUNDERER_AMBIENT.get(); }
    @Override protected SoundEvent getDeathSound() { return PlundererRegistry.PLUNDERER_DEATH.get(); }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return PlundererRegistry.PLUNDERER_HURT.get(); }
    @Override public SoundEvent getCelebrateSound() { return PlundererRegistry.PLUNDERER_CELEBRATE.get(); }

    @Override public SimpleContainer getInventory() { return this.inventory; }

    @Override
    public SlotAccess getSlot(int slot) {
        int i = slot - SLOT_OFFSET;
        return i >= 0 && i < this.inventory.getContainerSize() ? SlotAccess.forContainer(this.inventory, i) : super.getSlot(slot);
    }

    @Override
    public void applyRaidBuffs(int wave, boolean unused) {}

    @Nullable
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason,
                                        @Nullable SpawnGroupData groupData, @Nullable CompoundTag tag) {
        RandomSource random = level.getRandom();
        this.populateDefaultEquipmentSlots(random, difficulty);
        this.populateDefaultEquipmentEnchantments(random, difficulty);
        this.rollReserveBoat(random);   // B1: every spawn type (owner ruling Q-BOAT), never re-rolled
        SpawnGroupData result = super.finalizeSpawn(level, difficulty, reason, groupData, tag);
        // A5: shoulder-parrot spawn roll (docs/translation/A5.md s3.2).
        if (PlundererParrotsFeature.isActive()
                && level.getRandom().nextFloat() < ContrabandConfig.PlundererParrots.SPAWN_CHANCE.get()) {
            Parrot parrot = EntityType.PARROT.create(this.level());
            if (parrot != null) {
                parrot.moveTo(this.getX(), this.getY(), this.getZ(), this.getYRot(), 0.0F);
                ForgeEventFactory.onFinalizeSpawn(parrot, level, difficulty, reason, null, null);
                if (!parrot.isSpawnCancelled()) this.setEntityOnShoulder(parrot);
            }
        }
        return result;
    }

    // ---- A5: shoulder parrots (docs/translation/A5.md s3.2) ----

    public CompoundTag getShoulderEntityLeft()  { return this.entityData.get(DATA_SHOULDER_LEFT); }
    public CompoundTag getShoulderEntityRight() { return this.entityData.get(DATA_SHOULDER_RIGHT); }
    protected void setShoulderEntityLeft(CompoundTag t)  { this.entityData.set(DATA_SHOULDER_LEFT, t); }
    protected void setShoulderEntityRight(CompoundTag t) { this.entityData.set(DATA_SHOULDER_RIGHT, t); }

    /** Called by ParrotLandOnPlundererGoal and the spawn roll. Discards the entity on success. */
    public boolean setEntityOnShoulder(LivingEntity parrot) {
        CompoundTag tag = new CompoundTag();
        if (!parrot.saveAsPassenger(tag)) return false;               // port: honour the boolean (upstream ignores it)
        float leftChance = this.getMainArm() == HumanoidArm.RIGHT ? 0.8f : 0.2f;
        if (this.setEntityOnShoulder(tag, this.random.nextFloat() < leftChance)) {
            parrot.discard();
            return true;
        }
        return false;
    }

    public boolean setEntityOnShoulder(CompoundTag tag, boolean leftFirst) {
        boolean success = false;
        if (leftFirst) {
            if (this.getShoulderEntityLeft().isEmpty()) {
                this.setShoulderEntityLeft(tag);
                success = true;
            } else if (this.getShoulderEntityRight().isEmpty()) {
                this.setShoulderEntityRight(tag);
                success = true;
            }
        } else {
            if (this.getShoulderEntityRight().isEmpty()) {
                this.setShoulderEntityRight(tag);
                success = true;
            } else if (this.getShoulderEntityLeft().isEmpty()) {
                this.setShoulderEntityLeft(tag);
                success = true;
            }
        }
        if (success) this.timeEntitySatOnShoulder = this.level().getGameTime();
        return success;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (!this.level().isClientSide) {                               // A5-D4, A5-D6: server-only
            this.playShoulderEntityAmbientSound(this.getShoulderEntityLeft());
            this.playShoulderEntityAmbientSound(this.getShoulderEntityRight());
            if (this.fallDistance > 1.5F || this.isUnderWater() || this.isSleeping() || this.isInPowderSnow) {
                this.removeEntitiesOnShoulder();
            }
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean didHurt = super.hurt(source, amount);
        if (didHurt && !this.level().isClientSide) this.removeEntitiesOnShoulder();
        return didHurt;
    }

    protected void removeEntitiesOnShoulder() {
        if (this.timeEntitySatOnShoulder + 20L < this.level().getGameTime()) {
            this.respawnEntityOnShoulder(this.getShoulderEntityLeft());
            this.setShoulderEntityLeft(new CompoundTag());
            this.respawnEntityOnShoulder(this.getShoulderEntityRight());
            this.setShoulderEntityRight(new CompoundTag());
        }
    }

    private void respawnEntityOnShoulder(CompoundTag tag) {
        if (!this.level().isClientSide && !tag.isEmpty()) {
            EntityType.create(tag, this.level()).ifPresent(entity -> {
                if (entity instanceof LivingEntity) LivingEntityTamable.setOwner(entity, this);  // upstream casts blindly
                entity.setPos(this.getX(), this.getY() + 0.7F, this.getZ());
                ((ServerLevel) this.level()).addWithUUID(entity);
            });
        }
    }

    private void playShoulderEntityAmbientSound(CompoundTag tag) {
        if (!tag.isEmpty() && !tag.getBoolean("Silent") && this.level().random.nextInt(200) == 0) {
            EntityType.byString(tag.getString("id")).filter(t -> t == EntityType.PARROT).ifPresent(t -> {
                if (!Parrot.imitateNearbyMobs(this.level(), this)) {
                    this.level().playSound(null, this.getX(), this.getY(), this.getZ(),
                            Parrot.getAmbient(this.level(), this.level().random), this.getSoundSource(),
                            1.0F, Parrot.getPitch(this.level().random));
                }
            });
        }
    }
}
