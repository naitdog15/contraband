// Ported from Supplementaries 3.9.9 net/mehvahdjukaar/supplementaries/common/entities/PlundererEntity.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits). A1 subset only (see docs/translation/A1.md s0 scope table): boat/cannon/parrot/spyglass-look-control fields are seams for A2ab/A5.
package com.temog.contraband.content.plunderer;

import com.temog.contraband.config.ContrabandConfig;
import com.temog.contraband.content.cannonboat.CannonBoatEntity;
import com.temog.contraband.content.plunderer.control.BoatMoveController;
import com.temog.contraband.content.plunderer.control.BoatNodeEvaluator;
import com.temog.contraband.content.plunderer.control.BoatPathNavigation;
import com.temog.contraband.content.plunderer.control.LookControlWithSpyglass;
import com.temog.contraband.content.plunderer.goal.AbandonShipGoal;
import com.temog.contraband.content.plunderer.goal.PlundererZones;
import com.temog.contraband.content.plunderer.goal.PlundererZones.PlundererZone;
import com.temog.contraband.content.plunderer.goal.AlarmIntruderTargetGoal;
import com.temog.contraband.content.plunderer.goal.CaptainRingBellGoal;
import com.temog.contraband.content.plunderer.goal.RallyToDeckGoal;
import com.temog.contraband.content.plunderer.goal.BoardBoatGoal;
import com.temog.contraband.content.plunderer.goal.BoatPursuitGoal;
import com.temog.contraband.content.plunderer.goal.BoatRestockGoal;
import com.temog.contraband.content.plunderer.goal.BoatSpotterGoal;
import com.temog.contraband.content.plunderer.goal.CaptainCrew;
import com.temog.contraband.content.plunderer.goal.CaptainDecoyGoal;
import com.temog.contraband.content.plunderer.goal.CaptainFlankGoal;
import com.temog.contraband.content.plunderer.goal.CaptainFlurryGoal;
import com.temog.contraband.content.plunderer.goal.CaptainFx;
import com.temog.contraband.content.plunderer.goal.CaptainHideGoal;
import com.temog.contraband.content.plunderer.goal.CaptainLureGoal;
import com.temog.contraband.content.plunderer.goal.CaptainMind;
import com.temog.contraband.content.plunderer.goal.CaptainMirageGoal;
import com.temog.contraband.content.plunderer.goal.CaptainQuartersGoal;
import com.temog.contraband.content.plunderer.goal.CaptainShipLedger;
import com.temog.contraband.content.plunderer.goal.CaptainShadowStepGoal;
import com.temog.contraband.content.plunderer.goal.CaptainWaterEscapeGoal;
import com.temog.contraband.content.plunderer.goal.CombatRangePolicy;
import com.temog.contraband.content.plunderer.goal.GunnerRifleGoal;
import com.temog.contraband.content.plunderer.goal.HomeAwareRandomStrollGoal;
import com.temog.contraband.content.plunderer.goal.IAmTheCaptainGoal;
import com.temog.contraband.content.plunderer.goal.LaunchBoatGoal;
import com.temog.contraband.content.plunderer.goal.MeleeAttackGoalWhenInRange;
import com.temog.contraband.content.plunderer.goal.PlundererAICommon;
import com.temog.contraband.content.plunderer.goal.PlundererNearestAttackableTargetGoal;

import com.temog.contraband.content.plunderer.goal.RestockCannonGoal;
import com.temog.contraband.content.plunderer.goal.ReturnToShipGoal;
import com.temog.contraband.content.plunderer.goal.RopeBoardingGoal;
import com.temog.contraband.content.plunderer.goal.RopeDiveGoal;
import com.temog.contraband.content.plunderer.goal.SeaTargetGoal;
import com.temog.contraband.content.plunderer.goal.SeatedMeleeGoal;
import com.temog.contraband.content.plunderer.goal.ShipRouteGoal;
import com.temog.contraband.content.plunderer.goal.SummonBoatGoal;
import com.temog.contraband.content.plunderer.goal.SwimChaseGoal;
import com.temog.contraband.content.plunderer.goal.UseCannonBlockGoal;
import com.temog.contraband.content.plunderer.goal.UseCannonBoatGoal;
import com.temog.contraband.content.plunderer.nav.ShipPathNavigation;
import com.temog.contraband.content.plunderer.weapon.PlundererWeaponRegistry;
import com.temog.contraband.content.galleon.GalleonShips;

import net.mehvahdjukaar.supplementaries.reg.ModRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.nbt.Tag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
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
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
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

import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;

public class PlundererEntity extends AbstractIllager implements InventoryCarrier, ISpyglassMob {
    protected static final EntityDataAccessor<Boolean> USING_SPYGLASS =
            SynchedEntityData.defineId(PlundererEntity.class, EntityDataSerializers.BOOLEAN);
    // A5: shoulder parrots (docs/translation/A5.md s3.2).
    protected static final EntityDataAccessor<CompoundTag> DATA_SHOULDER_LEFT =
            SynchedEntityData.defineId(PlundererEntity.class, EntityDataSerializers.COMPOUND_TAG);
    protected static final EntityDataAccessor<CompoundTag> DATA_SHOULDER_RIGHT =
            SynchedEntityData.defineId(PlundererEntity.class, EntityDataSerializers.COMPOUND_TAG);
    // Variant ordinal; UNROLLED_VARIANT until finalizeSpawn (or a worldgen feature / command) picks one.
    private static final int UNROLLED_VARIANT = -1;
    protected static final EntityDataAccessor<Integer> DATA_VARIANT =
            SynchedEntityData.defineId(PlundererEntity.class, EntityDataSerializers.INT);
    // Captain mini-boss / Gunner aim: ACTION_* below. Not persisted (a load always starts at ACTION_NONE).
    protected static final EntityDataAccessor<Integer> DATA_ACTION =
            SynchedEntityData.defineId(PlundererEntity.class, EntityDataSerializers.INT);
    protected static final EntityDataAccessor<Boolean> DATA_ENRAGED =
            SynchedEntityData.defineId(PlundererEntity.class, EntityDataSerializers.BOOLEAN);
    public static final int ACTION_NONE = 0;
    public static final int ACTION_CAST_STEP = 1;
    public static final int ACTION_CAST_FLURRY = 2;
    public static final int ACTION_CAST_CREW = 3;
    public static final int ACTION_AIM_RIFLE = 4;   // Gunner (GunnerRifleGoal)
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
    // save from before this feature existed); the allocation is spent only when its placed boat is lost.
    @Nullable
    private Boat.Type reserveBoatWood;
    private boolean reserveBoatCannon;
    public enum ReserveBoatState { UNPLACED, PLACED, STOWED, SPENT }
    private ReserveBoatState reserveBoatState = ReserveBoatState.UNPLACED;
    @Nullable private UUID ownedBoat;
    @Nullable private UUID resumeBoat;

    // B2: consecutive real server ticks stranded in water (SummonBoatGoal's >=60-tick gate). Tracked here, in
    // customServerAiStep, rather than inside SummonBoatGoal#canUse - same reasoning as boatRestockQuietSince above
    // (Astra r3 C4): a higher-priority MOVE/LOOK goal (combat) can block canUse() from ever running while this mob
    // is stuck in water, so a counter advanced only inside canUse() would freeze mid-combat instead of counting.
    private int inWaterTicks;

    // Zone state is observed once per server tick; transient, not synced or saved.
    private PlundererZone zone = PlundererZone.LAND;
    private boolean zoneInitialized;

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

    // ---- Captain mini-boss (server-only unless noted; goals in content.plunderer.goal.Captain*) ----
    private int castTicksLeft;
    private long nextAbilityTick;
    private boolean flurryQueued;
    private long flurryQueueUntil;
    private boolean crewCallForced;
    private int crewSummonedTotal;      // persisted, CaptainCrewTotal
    private boolean enrageDone;         // persisted, CaptainEnraged (also synced through DATA_ENRAGED)
    @Nullable
    private ServerBossEvent bossEvent;
    private long barShowUntil;
    // Summoned crew (becomeCrew): owner Captain, remaining life and consecutive ticks the owner has been missing.
    @Nullable
    private UUID crewOwner;             // persisted, CrewOwner
    private int crewLifeTicks;          // persisted, CrewLife
    private int crewOwnerMissingTicks;

    // ---- Plunderlord v2: coward phase, Mirage, decoys (transient, server only; a decoy is never saved) ----
    private boolean hiding;
    private int noTargetTicks;
    private long mirageReadyAt;
    @Nullable
    private UUID decoyOwner;
    private int decoyLife;
    private int decoyOwnerMissingTicks;
    private boolean discardOnLoad;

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
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this, Raider.class) {
            // a retaliation target at sea survives broken sight and the land follow range (sea chase), like the sight goal
            @Override
            public boolean canContinueToUse() {
                this.unseenMemoryTicks = PlundererNearestAttackableTargetGoal.isSeaChase(PlundererEntity.this)
                        ? PlundererNearestAttackableTargetGoal.SEA_CHASE_UNSEEN_MEMORY : 60;
                return super.canContinueToUse();
            }

            @Override
            protected double getFollowDistance() {
                return PlundererNearestAttackableTargetGoal.isSeaChase(PlundererEntity.this)
                        ? Math.max(super.getFollowDistance(), PlundererAICommon.SEA_HUNT_LEASH_KEEP) : super.getFollowDistance();
            }
        }.setAlertOthers());
        this.goalSelector.addGoal(2, new Raider.HoldGroundAttackGoal(this, 10.0F));
        // v3 boats: boated or swimming crew climb the galleon's boarding rope (target aboard, alarm, or idle). Before Board/Summon boat.
        this.goalSelector.addGoal(1, new RopeBoardingGoal(this, true));    // urgent: SEAS + alarm struck / own sight of target aboard
        this.goalSelector.addGoal(2, new RopeBoardingGoal(this, false));   // ordinary, original pre-Stage-4 priority and timing
        this.goalSelector.addGoal(2, new BoardBoatGoal(this, 1, 200, false, useBoats));
        // B2 (LEAD-PLAN-reserve-boat.md): same priority band as BoardBoatGoal - its own canUse() already requires
        // no boardable boat within BoardBoatGoal's own finder radius, so which of the two the GoalSelector happens
        // to evaluate first at a shared priority doesn't matter (the lead plan calls this out explicitly).
        this.goalSelector.addGoal(2, new SummonBoatGoal(this, useBoats));
        // W5: the Captain raises the ship alarm before he fights (preempts his abilities and melee at 3/4). Priority 1, not 2:
        // equal priorities never interrupt, so at 2 it could not take MOVE from Board/Summon boat or HoldGround (Sol review).
        this.goalSelector.addGoal(1, new CaptainRingBellGoal(this));
        // Plunderlord coward phase after the alarm. Priority 1 preempts HoldGround/boat goals (2), abilities (3) and melee (4).
        // It is registered after the bell, which runs first.
        this.goalSelector.addGoal(1, new CaptainHideGoal(this));
        // W5: alarmed crew know where intruders are even through walls; before the sight-based goal (same priority).
        this.targetSelector.addGoal(2, new AlarmIntruderTargetGoal(this));
        this.targetSelector.addGoal(2, new PlundererNearestAttackableTargetGoal<>(this, Player.class, true));
        // W3: sea hunting first (boats/swimmers up to 70 blocks, from any deck); the land villager goal below is unchanged.
        this.targetSelector.addGoal(3, new SeaTargetGoal<>(this, AbstractVillager.class));
        this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, AbstractVillager.class, false));
        this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, IronGolem.class, true));
        this.goalSelector.addGoal(3, new AbandonShipGoal(this));
        // W2: below-deck routing (ladders/hatches up to a target or rally spot on a higher deck). Registered before
        // the cannon so it wins a simultaneous start; equal priority, so it never preempts the cannon/Captain goals.
        this.goalSelector.addGoal(3, new ShipRouteGoal(this));
        this.goalSelector.addGoal(3, new UseCannonBlockGoal(this, 1.0, 20));   // A2c (H/.../PlundererEntity.java:121)
        // v3 boats: deck crew hop over a rail gap to chase a target that lingers at sea (chance based, capped per ship).
        RopeDiveGoal ropeDive = new RopeDiveGoal(this);
        this.goalSelector.addGoal(3, ropeDive);
        this.goalSelector.addGoal(3, new LaunchBoatGoal(this) {
            @Override
            protected boolean prefersRope() { return ropeDive.prefersRope(); }
        });
        // SB3 (LEAD-PLAN-shared-boat.md): priority just above MeleeAttackGoalWhenInRange, so it takes over whenever
        // the live target is a co-passenger of the same boat (that goal's own new isCoPassenger check keeps it from
        // ever starting against one in the first place, but this also lets SeatedMeleeGoal interrupt it if needed).
        // Sol review C1: two fixed-role instances (driver/passenger), not one goal that mutates its own flags in
        // canUse() - see SeatedMeleeGoal's class doc for why that was unsafe with GoalSelector's flag-conflict check.
        this.goalSelector.addGoal(3, SeatedMeleeGoal.driver(this));
        this.goalSelector.addGoal(3, SeatedMeleeGoal.passenger(this));
        // Captain mini-boss abilities (registration order decides among equal priorities: mirage, step, flurry). Every
        // one gates on getVariant() == CAPTAIN inside canUse, so other variants never run them. The crew summon was
        // removed in plunderer v2 (owner ruling); its goal and spawn helpers are deleted.
        this.goalSelector.addGoal(3, new CaptainMirageGoal(this));
        this.goalSelector.addGoal(3, new CaptainShadowStepGoal(this));
        this.goalSelector.addGoal(3, new CaptainFlurryGoal(this));
        // Gunner rifle (fixed-role pair like SeatedMeleeGoal); gates on GUNNER + rifle in hand inside canUse.
        this.goalSelector.addGoal(3, GunnerRifleGoal.onFoot(this));
        this.goalSelector.addGoal(3, GunnerRifleGoal.seated(this));
        // W3: boat driver chases a target at sea; registered before melee (same priority), which yields to it.
        this.goalSelector.addGoal(4, new BoatPursuitGoal(this));
        // Plunderlord only, the Chocolate Quest backstab approach. Registered before the generic melee so it wins a simultaneous start.
        this.goalSelector.addGoal(4, new CaptainFlankGoal(this));
        // Equal priorities never interrupt, so a melee that started first (after Hide or an ability) would lock the flank out
        // for the whole fight: the generic melee yields while the Plunderlord's flank is eligible (it stays his off-leash fallback).
        this.goalSelector.addGoal(4, new MeleeAttackGoalWhenInRange(this, 1.0, false) {
            @Override
            public boolean canUse() {
                return !CaptainFlankGoal.eligibleFor(PlundererEntity.this) && !PlundererEntity.this.isCaptainHoldingBack() && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return !CaptainFlankGoal.eligibleFor(PlundererEntity.this) && !PlundererEntity.this.isCaptainHoldingBack() && super.canContinueToUse();
            }
        });
        // SB2: no MOVE/LOOK flags, so its priority band doesn't matter for flag contention - grouped with melee.
        this.goalSelector.addGoal(4, new SwimChaseGoal(this));   // swimmer, no boat: close on a sea target beyond melee reach
        this.goalSelector.addGoal(4, new BoatSpotterGoal(this));
        // W2: no flags. Wooden doors only (ShipPathNavigation enables door opening while ship_pathing is on); its
        // canUse already returns false while the BoatPathNavigation is active.
        this.goalSelector.addGoal(4, new OpenDoorGoal(this, true));
        // W5: alarmed crew below deck come up; before the restock goal (same priority, so neither interrupts the other).
        this.goalSelector.addGoal(5, new RallyToDeckGoal(this));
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
        // Perf: re-classify every 5 ticks, staggered by entity id (classify may hit the structure lookup). First tick always computes.
        if (!this.zoneInitialized || (this.tickCount + this.getId()) % 5 == 0) {
            this.zone = PlundererZones.classify(this, this.zone);
            this.zoneInitialized = true;
        }
        // a decoy runs none of the crew, boat, captain or ledger logic
        if (this.isDecoy()) { this.tickDecoy(); super.customServerAiStep(); return; }
        updateOwnedBoatTracking();
        updateBoatControls();
        updateBoatRestockQuietTracking();
        rollReserveBoat(this.random);   // B1: lazy roll for a save from before this feature existed (a no-op once rolled)
        updateInWaterTracking();        // B2: SummonBoatGoal's in-water tick counter
        updatePlayerBoatEscapeTracking();   // SB1: AbandonShipGoal's player-boat escape-valve counter
        updateBoatIdleTracking();       // v3 boats: RopeBoardingGoal's idle trigger
        updateSeaChaseTracking();       // v3 boats: LaunchBoatGoal's "how long has the target been at sea" timer
        updateTargetSightTracking();    // sea chase: how long since the target was last seen
        // owner 2026-10-18: cannon-first reload hold. Tracked here: the dive/launch goals skip shouldManCannonFirst while he mans a gun.
        if (this.usesCrewBoatAi() && this.isManningCannon()) this.lastMannedCannonAt = this.level().getGameTime();
        super.customServerAiStep();
        // Stuck-cast failsafe: a cast pose can never outlive castTicksLeft even if its goal is interrupted oddly.
        int action = this.getAction();
        if (action >= ACTION_CAST_STEP && action <= ACTION_CAST_CREW && --this.castTicksLeft <= 0) this.setAction(ACTION_NONE);
        if (this.getVariant() == PlundererVariant.CAPTAIN) this.tickCaptain();
        if (this.crewOwner != null) this.tickCrew();
        // one Plunderlord per galleon, also retrofits old ships
        if ((this.tickCount + this.getId()) % 100 == 0 && this.level() instanceof ServerLevel sl) CaptainShipLedger.check(sl, this);
    }

    // ---- Captain mini-boss: phase change, boss bar, smoke trail ----

    private void tickCaptain() {
        boolean miniboss = ContrabandConfig.Plunderer.CAPTAIN_MINIBOSS.get();
        if (miniboss && this.isAlive() && !this.enrageDone && this.getHealth() <= this.getMaxHealth() * 0.5F) this.enrage();
        this.noTargetTicks = this.getTarget() == null ? this.noTargetTicks + 1 : 0;
        if (this.level() instanceof ServerLevel sl) CaptainMind.tick(sl, this);
        // Target goals flicker (mustSee drops an unseen target, the alarm goal re-acquires it), so only a long, alarm-free gap counts.
        boolean quiet = this.noTargetTicks > 0 && !this.isAlarmed() && !this.isHiding();
        if (quiet && this.noTargetTicks >= 200 && this.captainEngaged) this.disengageCaptain();   // encounter over: back to the quarters
        // CQ EntityPirateBoss:103-109: losing the target ends the Mirage invisibility.
        if (quiet && this.noTargetTicks >= 40 && this.isMirageInvisible()) this.removeEffect(MobEffects.INVISIBILITY);
        // The old smoke trail gave the hidden or mirage-invisible Plunderlord away; a sparse, once-per-episode tell replaces it (Astra lord-vfx E4).
        if (this.isMirageInvisible() && this.level() instanceof ServerLevel sl) CaptainFx.invisibleTell(sl, this);
        this.updateBossBar(miniboss);
    }

    private void enrage() {
        this.enrageDone = true;
        this.entityData.set(DATA_ENRAGED, true);
        AttributeInstance speed = this.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.setBaseValue(speed.getBaseValue() + 0.04);   // one-shot: enrageDone is persisted
        if (this.bossEvent != null) this.bossEvent.setColor(BossEvent.BossBarColor.RED);
        if (this.level() instanceof ServerLevel sl) {
            sl.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.RAVAGER_ROAR, this.getSoundSource(), 0.8F, 1.2F);
            sl.sendParticles(ParticleTypes.LARGE_SMOKE, this.getX(), this.getY() + 1.0, this.getZ(), 20, 0.5, 0.8, 0.5, 0.05);
        }
    }

    /** Boss bar is engagement + proximity based and managed server-side only (not tied to entity tracking). */
    @Nullable
    private ServerBossEvent ensureBossEvent() {
        if (this.getVariant() != PlundererVariant.CAPTAIN || !ContrabandConfig.Plunderer.CAPTAIN_MINIBOSS.get()) return null;
        if (this.bossEvent == null) {
            ServerBossEvent bar = new ServerBossEvent(this.getDisplayName(), BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.NOTCHED_10);
            bar.setDarkenScreen(false);
            bar.setPlayBossMusic(false);
            bar.setCreateWorldFog(false);
            if (this.enrageDone) bar.setColor(BossEvent.BossBarColor.RED);
            this.bossEvent = bar;
        }
        return this.bossEvent;
    }

    private void updateBossBar(boolean miniboss) {
        if (!miniboss || !this.isAlive()) {
            if (this.bossEvent != null) this.bossEvent.removeAllPlayers();
            return;
        }
        long now = this.level().getGameTime();
        if (this.getTarget() != null && this.captainEngaged) this.barShowUntil = now + 100;   // the bar shows only once he engages
        boolean shown = now <= this.barShowUntil;
        ServerBossEvent bar = shown ? this.ensureBossEvent() : this.bossEvent;
        if (bar == null) return;
        bar.setProgress(Mth.clamp(this.getHealth() / this.getMaxHealth(), 0.0F, 1.0F));
        if (this.tickCount % 10 != 0) return;
        for (ServerPlayer p : new ArrayList<>(bar.getPlayers())) {
            if (!shown || p.level() != this.level() || p.distanceToSqr(this) > 48.0 * 48.0) bar.removePlayer(p);
        }
        if (shown) {
            for (ServerPlayer p : ((ServerLevel) this.level()).players()) {
                if (p.distanceToSqr(this) <= 40.0 * 40.0) bar.addPlayer(p);
            }
        }
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        if (this.bossEvent != null) this.bossEvent.removePlayer(player);
    }

    @Override
    public void setCustomName(@Nullable Component name) {
        super.setCustomName(name);
        if (this.bossEvent != null) this.bossEvent.setName(this.getDisplayName());
    }

    @Override
    public void onRemovedFromWorld() {
        // Forge hook fired for every removal path, including chunk unload (which skips remove()).
        super.onRemovedFromWorld();
        if (this.bossEvent != null) this.bossEvent.removeAllPlayers();
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        // Forge's LivingDeathEvent can cancel the death: only tear down when it really happened.
        if (this.isDeadOrDying() && !this.level().isClientSide) {
            this.releaseOwnedBoat();
            if (this.bossEvent != null) this.bossEvent.removeAllPlayers();
            if (this.getVariant() == PlundererVariant.CAPTAIN && !this.isDecoy()) {
                CaptainCrew.dismiss(this);   // old-save summoned crew
                if (this.level() instanceof ServerLevel sl) CaptainMirageGoal.popDecoys(sl, this);
            }
        }
    }

    // ---- Plunderlord v2 API ----

    public boolean isHiding() { return this.hiding; }
    public void startHiding() { this.hiding = true; }
    public void endHiding() { this.hiding = false; }
    public long getMirageReadyAt() { return this.mirageReadyAt; }
    public void setMirageReadyAt(long tick) { this.mirageReadyAt = tick; }

    // ---- Plunderlord v3: engagement (transient, server only; a reload starts passive, which is safe) ----
    private boolean captainEngaged;
    private boolean standOffDone;
    private int engageReason;
    private long engagedAt;
    private boolean captainGoalsApplied;

    public boolean isCaptainEngaged() { return this.captainEngaged; }
    public boolean isStandOffDone() { return this.standOffDone; }
    public void markStandOffDone() { this.standOffDone = true; }
    public int getEngageReason() { return this.engageReason; }
    public long getEngagedAt() { return this.engagedAt; }

    /** He decides to fight (provoked, trespass, cornered or last stand): the lure to the open deck comes first, then the v2 fight. */
    public void engageCaptain(@Nullable LivingEntity target, int reason) {
        if (!this.captainEngaged) {
            this.captainEngaged = true;
            this.standOffDone = false;
            this.engageReason = reason;
            this.engagedAt = this.level().getGameTime();
        }
        this.endHiding();
        if (target != null && target != this.getTarget()) this.setTarget(target);
    }

    public void disengageCaptain() {
        this.captainEngaged = false;
        this.standOffDone = false;
        this.setAggressive(false);
    }

    // Transient (not saved): a Gunner's rifle aim/load/fire is one exclusive task; every other goal checks this and stays off.
    private boolean rifleTaskActive;

    public boolean isRifleTaskActive() { return this.rifleTaskActive; }

    public void setRifleTaskActive(boolean active) { this.rifleTaskActive = active; }

    /** Coward gate: true while the Plunderlord must not start melee, flank or abilities (not engaged yet, or the stand-off is still running). */
    public boolean isCaptainHoldingBack() {
        return this.getVariant() == PlundererVariant.CAPTAIN && !this.isDecoy()
                && ContrabandConfig.Plunderer.CAPTAIN_MINIBOSS.get() && !(this.captainEngaged && this.standOffDone);
    }

    /** Invisibility with the Shadow Step / Mirage signature (no particles, no icon, not ambient), the same test CutlassEvents uses. */
    public boolean isMirageInvisible() {
        MobEffectInstance e = this.getEffect(MobEffects.INVISIBILITY);
        return e != null && !e.isVisible() && !e.showIcon() && !e.isAmbient();
    }

    public boolean isDecoy() { return this.decoyOwner != null; }
    @Nullable
    public UUID getDecoyOwner() { return this.decoyOwner; }

    /**
     * Server only. Call after create() and before addFreshEntity; never call finalizeSpawn on a decoy (it would roll a
     * parrot, a reserve boat and the loadout).
     */
    public void becomeDecoy(PlundererEntity owner, int lifeTicks) {
        this.decoyOwner = owner.getUUID();
        this.decoyLife = lifeTicks;
        this.setVariant(PlundererVariant.CAPTAIN);
        // registerGoals ran in the constructor (cannons, restock, bell, boats...): a decoy keeps none of it.
        this.goalSelector.removeAllGoals(g -> true);
        this.targetSelector.removeAllGoals(g -> true);
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new CaptainDecoyGoal(this));
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            this.setItemSlot(slot, owner.getItemBySlot(slot).copy());
            this.setDropChance(slot, 0.0F);
        }
        this.inventory.clearContent();
        this.setCanPickUpLoot(false);
        this.markReserveBoatSpent();   // the lazy roll would otherwise let a stranded decoy summon a real boat
        this.setShoulderEntityLeft(owner.getShoulderEntityLeft().copy());   // looks only: respawn is suppressed below
        this.setShoulderEntityRight(owner.getShoulderEntityRight().copy());
        this.timeEntitySatOnShoulder = this.level().getGameTime();
        this.entityData.set(DATA_ENRAGED, owner.isEnraged());
        this.setBase(Attributes.MAX_HEALTH, owner.getMaxHealth());
        this.setBase(Attributes.MOVEMENT_SPEED, owner.getAttributeBaseValue(Attributes.MOVEMENT_SPEED));
        this.setBase(Attributes.KNOCKBACK_RESISTANCE, 1.0);
        this.setHealth(owner.getHealth());
        this.setCustomName(owner.getCustomName());
        this.setCustomNameVisible(owner.isCustomNameVisible());
    }

    public void popDecoy() {
        if (!(this.level() instanceof ServerLevel sl) || this.isRemoved()) return;
        CaptainFx.decoyPop(sl, this.position());
        this.discard();
    }

    private void tickDecoy() {
        if (!(this.level() instanceof ServerLevel sl)) return;
        if (--this.decoyLife <= 0 || this.isInWaterOrBubble() || this.isInLava() || this.isOnFire()) { this.popDecoy(); return; }
        Entity owner = sl.getEntity(this.decoyOwner);
        if (owner instanceof PlundererEntity o && o.isAlive()) {
            this.decoyOwnerMissingTicks = 0;
            if (this.distanceToSqr(o) > 48.0 * 48.0) this.popDecoy();
        } else if (++this.decoyOwnerMissingTicks >= 20) {
            this.popDecoy();
        }
    }

    @Override
    public boolean shouldBeSaved() { return !this.isDecoy() && super.shouldBeSaved(); }   // decoys never reach a chunk save

    @Override
    public void tick() {
        if (this.discardOnLoad && !this.level().isClientSide) { this.discard(); return; }
        super.tick();
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        if (this.isDecoy()) return false;
        return super.doHurtTarget(target);
    }

    @Override
    public boolean startRiding(Entity vehicle, boolean force) {
        if (this.isDecoy()) return false;
        return super.startRiding(vehicle, force);
    }

    // ---- Summoned crew lifecycle (Crew Call) ----

    /** Server only. Turns a freshly created (already finalizeSpawn'd) plunderer into a temporary crew member. */
    public void becomeCrew(UUID owner) {
        this.crewOwner = owner;
        this.crewLifeTicks = 1200;
        for (EquipmentSlot slot : EquipmentSlot.values()) this.setDropChance(slot, 0.0F);
        this.inventory.clearContent();
        this.markReserveBoatSpent();   // a reserve boat would outlive the crew member
    }

    @Nullable
    public UUID getCrewOwner() { return this.crewOwner; }

    private void tickCrew() {
        if (this.tickCount % 40 != 0 || !(this.level() instanceof ServerLevel sl)) return;
        this.crewLifeTicks -= 40;
        Entity owner = sl.getEntity(this.crewOwner);
        this.crewOwnerMissingTicks = owner != null && owner.isAlive() ? 0 : this.crewOwnerMissingTicks + 40;
        if (this.crewLifeTicks <= 0 || this.crewOwnerMissingTicks >= 200) {
            sl.sendParticles(ParticleTypes.POOF, this.getX(), this.getY() + 1.0, this.getZ(), 8, 0.3, 0.5, 0.3, 0.02);
            this.discard();
        }
    }

    @Override
    protected boolean shouldDropLoot() {
        return this.crewOwner == null && !this.isDecoy() && super.shouldDropLoot();
    }

    @Override
    public int getExperienceReward() {
        return this.crewOwner != null || this.isDecoy() ? 0 : super.getExperienceReward();
    }

    /** The custom weapons are never swapped out for a "better" sword on the ground (or enchanted at spawn). */
    private boolean holdsSignatureWeapon() {
        ItemStack held = this.getMainHandItem();
        return held.is(PlundererWeaponRegistry.CUTLASS.get()) || held.is(PlundererWeaponRegistry.FLINTLOCK_RIFLE.get());
    }

    @Override
    public boolean wantsToPickUp(ItemStack stack) {
        if (this.isDecoy()) return false;
        if (this.crewOwner != null) return false;   // crew must never walk off with the Captain's dropped cutlass
        if (this.holdsSignatureWeapon() && Mob.getEquipmentSlotForItem(stack) == EquipmentSlot.MAINHAND) return false;
        return super.wantsToPickUp(stack);
    }

    // ---- Captain / Gunner action state ----

    public int getAction() { return this.entityData.get(DATA_ACTION); }
    public void setAction(int action) { this.entityData.set(DATA_ACTION, action); }
    public boolean isEnraged() { return this.entityData.get(DATA_ENRAGED); }
    public void setCastTicksLeft(int ticks) { this.castTicksLeft = ticks; }

    /** Global gap between Captain abilities (game time). */
    public long getNextAbilityTick() { return this.nextAbilityTick; }
    public void setNextAbilityTick(long tick) { this.nextAbilityTick = tick; }

    /** Shadow Step queues a chained Flurry; while pending, Crew Call and Shadow Step must not steal the slot. */
    public boolean isFlurryPending() {
        if (this.flurryQueued && this.level().getGameTime() > this.flurryQueueUntil) this.flurryQueued = false;
        return this.flurryQueued;
    }
    public void queueFlurry(long untilTick) { this.flurryQueued = true; this.flurryQueueUntil = untilTick; }
    public void clearFlurryQueue() { this.flurryQueued = false; }

    /** Set at the phase change; consumed (cleared) by the Crew Call goal. */
    public boolean isCrewCallForced() { return this.crewCallForced; }
    public void setCrewCallForced(boolean forced) { this.crewCallForced = forced; }

    public int getCrewSummonedTotal() { return this.crewSummonedTotal; }
    public void addCrewSummoned(int n) { this.crewSummonedTotal += n; }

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
        if (this.reserveBoatState == ReserveBoatState.SPENT || this.reserveBoatWood != null) return;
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
        return this.reserveBoatWood != null && (this.reserveBoatState == ReserveBoatState.UNPLACED
                || this.reserveBoatState == ReserveBoatState.STOWED);
    }

    /** A destroyed reserve boat is never replaced. */
    public void markReserveBoatSpent() {
        this.reserveBoatState = ReserveBoatState.SPENT;
    }

    public boolean ownsBoat(Boat boat) {
        return boat.getUUID().equals(this.ownedBoat);
    }

    public void rejectReserveBoatPlacement() {
        this.ownedBoat = null;
        this.reserveBoatState = ReserveBoatState.UNPLACED;
    }

    public void markReserveBoatPlaced(Boat boat) {
        this.ownedBoat = boat.getUUID();
        this.reserveBoatState = ReserveBoatState.PLACED;
        boat.getPersistentData().putUUID(OwnedBoatEvents.OWNER_TAG, this.getUUID());
        boat.captureDrops(new ArrayList<>());
    }

    public void rememberResumeBoat(Boat boat) {
        if (boat.getControllingPassenger() == this && !this.ownsBoat(boat)) this.resumeBoat = boat.getUUID();
    }

    public boolean isResumeBoat(Boat boat) { return boat.getUUID().equals(this.resumeBoat); }

    public void stowOwnedBoat(Entity vehicle) {
        if (vehicle instanceof Boat boat) OwnedBoatEvents.stow(boat);
    }

    public void acceptOwnedBoatState(UUID boat, ReserveBoatState state) {
        if (!boat.equals(this.ownedBoat)) return;
        this.reserveBoatState = state;
        this.clearPendingShoreTrip();
    }

    @Override
    public void stopRiding() {
        Entity vehicle = this.getVehicle();
        super.stopRiding();
        if (!this.level().isClientSide && vehicle instanceof Boat boat
                && !this.level().getFluidState(this.blockPosition()).is(FluidTags.WATER)) OwnedBoatEvents.stow(boat);
    }

    private void releaseOwnedBoat() {
        if (this.ownedBoat == null || !(this.level() instanceof ServerLevel level)) return;
        if (level.getEntity(this.ownedBoat) instanceof Boat boat) {
            boat.getPersistentData().remove(OwnedBoatEvents.OWNER_TAG);
            boat.captureDrops(null);
            if (boat.getPassengers().isEmpty()) boat.discard();
        }
        this.markReserveBoatSpent();
    }

    @Override
    public void remove(RemovalReason reason) {
        if (reason == RemovalReason.KILLED || reason == RemovalReason.DISCARDED) this.releaseOwnedBoat();
        super.remove(reason);
    }

    private void updateOwnedBoatTracking() {
        if (this.tickCount % 20 != 0 || this.reserveBoatState != ReserveBoatState.PLACED
                || !(this.level() instanceof ServerLevel sl)) return;
        if (this.ownedBoat == null) return;
        String state = OwnedBoatEvents.takeState(sl, this.ownedBoat);
        if (!state.isEmpty()) this.acceptOwnedBoatState(this.ownedBoat, ReserveBoatState.valueOf(state));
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

    // ---- W2: ship routing request (RallyToDeckGoal -> ShipRouteGoal). Transient: not saved, not synced. ----
    @Nullable private BlockPos routeRequest;
    private long routeRequestUntil;
    public void requestRoute(BlockPos dest, int ticks) { this.routeRequest = dest.immutable(); this.routeRequestUntil = this.level().getGameTime() + ticks; }
    @Nullable public BlockPos getRouteRequest() { return this.routeRequest != null && this.level().getGameTime() <= this.routeRequestUntil ? this.routeRequest : null; }
    public void clearRouteRequest() { this.routeRequest = null; }

    // ---- W2: which galleon am I on (cached structure lookup; see DESIGN2 s0). Transient, server only. ----
    @Nullable private StructureStart currentShip;
    private long currentShipCheckedAt = Long.MIN_VALUE / 2;
    /** The galleon whose overall box contains this mob, re-looked-up at most every 40 ticks; null client-side. */
    @Nullable public StructureStart getCurrentShip() {
        if (!(this.level() instanceof ServerLevel sl)) return null;
        long now = sl.getGameTime();
        if (now - this.currentShipCheckedAt >= 40) {
            this.currentShipCheckedAt = now;
            this.currentShip = GalleonShips.shipAt(sl, this.blockPosition());
        }
        return this.currentShip;
    }
    @Nullable public BoundingBox getShipBox() { StructureStart s = this.getCurrentShip(); return s == null ? null : s.getBoundingBox(); }

    public PlundererZone getZone() { return this.zone; }
    @Nullable private LivingEntity zoneTarget;
    private PlundererZone targetZone = PlundererZone.LAND;
    private long targetZoneAt;

    public PlundererZone getTargetZone(LivingEntity target) {
        long now = this.level().getGameTime();
        if (target != this.zoneTarget || now >= this.targetZoneAt) {
            PlundererZone previous = target == this.zoneTarget ? this.targetZone : PlundererZone.LAND;
            this.zoneTarget = target;
            this.targetZone = PlundererZones.classify(target, previous);
            this.targetZoneAt = now + 5;
        }
        return this.targetZone;
    }

    // ---- W5: ship alarm (ShipAlarm). Transient on purpose: a reload simply ends the alarm. ----
    @Nullable private BlockPos alarmRally;   // the rung bell, or the Captain's feet for a pipe-only alarm
    private int alarmDeckY;                  // feet Y of "the deck" for this alarm (RallyToDeckGoal)
    @Nullable private BoundingBox alarmBox;
    private long alarmUntil;
    private long bellAlarmUntil;
    private long bellGlowImmuneUntil;

    public void raiseAlarm(BlockPos rally, int deckY, BoundingBox box, long untilTick, boolean bellStrike) {
        if (this.alarmBox != null && !this.alarmBox.equals(box)) this.bellAlarmUntil = 0L;
        this.alarmRally = rally.immutable();
        this.alarmDeckY = deckY;
        this.alarmBox = box;
        this.alarmUntil = untilTick;
        if (bellStrike) this.bellAlarmUntil = untilTick;
    }
    public boolean isBellAlarmed() { return this.isAlarmed() && this.level().getGameTime() < this.bellAlarmUntil; }
    public boolean isAlarmed() { return this.alarmBox != null && this.level().getGameTime() < this.alarmUntil; }
    @Nullable public BlockPos getAlarmRally() { return this.alarmRally; }
    public int getAlarmDeckY() { return this.alarmDeckY; }
    public long getAlarmUntil() { return this.alarmUntil; }

    // ---- W3: BoatPursuitGoal gave up (no progress); MeleeAttackGoalWhenInRange stops yielding to it until then. Transient. ----
    private long seaPursuitGiveUpUntil;
    public long getSeaPursuitGiveUpUntil() { return this.seaPursuitGiveUpUntil; }
    public void setSeaPursuitGiveUpUntil(long tick) { this.seaPursuitGiveUpUntil = tick; }
    @Nullable public BoundingBox getAlarmBox() { return this.alarmBox; }
    public void setBellGlowImmuneUntil(long tick) { this.bellGlowImmuneUntil = tick; }

    // ---- v3 boats lane: rope boarding, boat launch, boat lockout (transient, server only) ----
    private int boatIdleTicks;                 // consecutive real ticks riding a Boat with no live target
    private long boatLockoutUntil;             // BoardBoat/SummonBoat/LaunchBoat refuse until this game time
    private long boatChaseRequestUntil;        // LaunchBoatGoal landed us in the sea: board or summon at once until then
    private boolean launchingBoat;             // LaunchBoatGoal running (counts toward the per-ship chaser cap)
    private boolean boardingRope;              // RopeBoardingGoal running (a passenger waits for its driver)
    private long seaChaseSince = -1L;          // game time the current target was first seen at sea, -1 = not at sea
    private int seaChaseTargetId = -1;
    @Nullable private StructureStart homeShip;
    @Nullable private BlockPos homeShipFor;    // the home the cached lookup was made for
    private long homeShipCheckedAt = Long.MIN_VALUE / 2;

    // Same anti-under-observation pattern as inWaterTicks: a higher-priority goal can block a goal's canUse, so the counters live here.
    private void updateBoatIdleTracking() {
        LivingEntity t = this.getTarget();
        this.boatIdleTicks = this.getVehicle() instanceof Boat && (t == null || !t.isAlive()) ? this.boatIdleTicks + 1 : 0;
    }

    // Sea chase retreat rule (PlundererAICommon#seaChaseHolds): transient, ticks since the current target was last in line of sight.
    private int sightTargetId = -1;
    private long targetSeenAt;

    private void updateTargetSightTracking() {
        LivingEntity t = this.getTarget();
        if (t == null) { this.sightTargetId = -1; return; }
        long now = this.level().getGameTime();
        if (t.getId() != this.sightTargetId) {
            this.sightTargetId = t.getId();
            this.targetSeenAt = now;
        } else if (this.tickCount % 4 == 0 && this.hasLineOfSight(t)) {
            this.targetSeenAt = now;
        }
    }

    public int getTicksSinceTargetSeen() {
        return this.getTarget() == null || this.sightTargetId < 0 ? 0 : (int) (this.level().getGameTime() - this.targetSeenAt);
    }

    // Cannon-first (owner): a deck crewman whose target is on the water mans a free cannon before any dive/launch. The
    // deferral is time-boxed per target so a cannon that keeps refusing (aim limits, rejected) cannot pin the crew on deck.
    private static final int CANNON_FIRST_PATIENCE = 300;
    private static final int CANNON_FIRST_BOAT_PATIENCE = 600;   // owner 2026-10-18: a target in a boat gets twice the patience
    private static final int CANNON_RELOAD_HOLD = 100;           // owner 2026-10-18: ticks after leaving a gun that still count as "at the guns"
    private int cannonFirstTargetId = -1;
    private long cannonFirstAt;
    private long cannonFirstSince = -1L;
    private boolean cannonFirst;
    private long lastMannedCannonAt = Long.MIN_VALUE / 2;

    public boolean shouldManCannonFirst(LivingEntity target) {
        long now = this.level().getGameTime();
        if (this.isManningCannon()) { this.cannonFirstSince = now; return true; }   // using or claiming one: never dives
        // owner 2026-10-18: the gun he just left (emptied, or between goal runs) is about to be restocked or re-manned:
        // no dive in that gap. lastMannedCannonAt is set in customServerAiStep (callers skip this method while he mans).
        if (now - this.lastMannedCannonAt <= CANNON_RELOAD_HOLD && UseCannonBlockGoal.wantsCannonFor(this, target)) return true;
        if (target.getId() != this.cannonFirstTargetId) {
            this.cannonFirstTargetId = target.getId();
            this.cannonFirstSince = -1L;
            this.cannonFirstAt = 0L;
        }
        if (now >= this.cannonFirstAt) {
            this.cannonFirstAt = now + 20;
            if (!this.hasOwnUsableCannonFor(target)) {
                this.cannonFirstSince = -1L;
                this.cannonFirst = false;
            } else {
                if (this.cannonFirstSince < 0L) this.cannonFirstSince = now;
                // owner 2026-10-18: patience counts from the later of "first saw a usable gun" and "last manned one";
                // a target in a boat gets the longer patience
                long since = Math.max(this.cannonFirstSince, this.lastMannedCannonAt);
                int patience = target.getVehicle() instanceof Boat ? CANNON_FIRST_BOAT_PATIENCE : CANNON_FIRST_PATIENCE;
                this.cannonFirst = now - since <= patience;
            }
        }
        return this.cannonFirst;
    }

    // owner 2026-10-18: ask this crewman's own cannon goal, which also skips the guns it rejected after refused shots
    private boolean hasOwnUsableCannonFor(LivingEntity target) {
        for (var w : this.goalSelector.getAvailableGoals()) {
            if (w.getGoal() instanceof UseCannonBlockGoal own) return own.hasUsableCannonNow(target);
        }
        return UseCannonBlockGoal.hasUsableCannonFor(this, target);
    }

    /**
     * owner 2026-10-18: the single gate for leaving the deck after {@code target} (RopeDiveGoal, LaunchBoatGoal). Never
     * while a usable cannon comes first; and for a target riding a boat, only for a fixed share of the crew
     * (plunderer.boat_target_leave_chance). The roll is per crewman and target, so it cannot flicker between checks.
     */
    public boolean mayLeaveShipFor(LivingEntity target) {
        if (target.getVehicle() instanceof Boat
                && this.boatTargetRoll(target) >= ContrabandConfig.Plunderer.BOAT_TARGET_LEAVE_CHANCE.get()) return false;
        return !this.shouldManCannonFirst(target);
    }

    // Deterministic value in [0, 1) from both UUIDs (a 64-bit finalizer mix): same crewman + same target = same roll.
    private float boatTargetRoll(LivingEntity target) {
        long h = this.getUUID().getLeastSignificantBits() * 0x9E3779B97F4A7C15L ^ target.getUUID().getMostSignificantBits();
        h ^= h >>> 33;
        h *= 0xFF51AFD7ED558CCDL;
        h ^= h >>> 33;
        h *= 0xC4CEB9FE1A85EC53L;
        h ^= h >>> 33;
        return (h >>> 40) / (float) (1L << 24);
    }

    private void updateSeaChaseTracking() {
        LivingEntity t = this.getTarget();
        boolean atSea = t != null && t.isAlive() && PlundererAICommon.isAtSea(t)
                && PlundererAICommon.withinSeaLeash(this, t, PlundererAICommon.SEA_HUNT_LEASH);
        if (!atSea) { this.seaChaseSince = -1L; this.seaChaseTargetId = -1; return; }
        if (this.seaChaseSince < 0L || t.getId() != this.seaChaseTargetId) {
            this.seaChaseSince = this.level().getGameTime();
            this.seaChaseTargetId = t.getId();
        }
    }

    /** Consecutive real ticks spent riding a boat with no live target (RopeBoardingGoal's idle trigger). */
    public int getBoatIdleTicks() { return this.boatIdleTicks; }
    /** True while a boat lockout is running: Board/Summon/LaunchBoat goals refuse. */
    public boolean isBoatLockedOut() { return this.level().getGameTime() < this.boatLockoutUntil; }
    /** Blocks boarding, summoning and launching boats for {@code ticks} (never shortens a longer lockout). */
    public void lockOutBoats(int ticks) { this.boatLockoutUntil = Math.max(this.boatLockoutUntil, this.level().getGameTime() + ticks); }
    /** LaunchBoatGoal landed us in the sea: for {@code ticks}, board a nearby boat or deploy the reserve at once. */
    public void requestBoatChase(int ticks) {
        this.boatChaseRequestUntil = this.level().getGameTime() + ticks;
        this.boatLockoutUntil = 0L;   // a deliberate dive overrides the post-climb lockout, or the reserve could never deploy
    }
    public boolean hasBoatChaseRequest() { return this.level().getGameTime() < this.boatChaseRequestUntil; }
    public void clearBoatChaseRequest() { this.boatChaseRequestUntil = 0L; }
    public boolean isLaunchingBoat() { return this.launchingBoat; }
    public void setLaunchingBoat(boolean launching) { this.launchingBoat = launching; }
    public boolean isBoardingRope() { return this.boardingRope; }
    public void setBoardingRope(boolean boarding) { this.boardingRope = boarding; }
    /** Ticks the current target has been at sea (within the leash), -1 when it is not. */
    public int getSeaChaseTicks() {
        return this.seaChaseSince < 0L ? -1 : (int) Math.min(this.level().getGameTime() - this.seaChaseSince, Integer.MAX_VALUE);
    }

    /** Crew boat AI applies: never the Plunderlord, never a decoy (runtime check: the variant is rolled after registerGoals). */
    public boolean usesCrewBoatAi() { return this.getVariant() != PlundererVariant.CAPTAIN && !this.isDecoy(); }

    /** Manning or restocking a deck cannon (owner: cannon crews never leave the ship for a boat). */
    public boolean isManningCannon() {
        return this.goalSelector.getRunningGoals().anyMatch(w -> w.getGoal() instanceof UseCannonBlockGoal
                || w.getGoal() instanceof RestockCannonGoal);
    }

    /** BoatRestockGoal is running (RopeBoardingGoal leaves a restocking boat alone). */
    public boolean isRestockingBoat() {
        return this.goalSelector.getRunningGoals().anyMatch(w -> w.getGoal() instanceof BoatRestockGoal);
    }

    /**
     * The galleon containing this mob's ship home, cached; null when homeless, off-structure or client side. Worldgen
     * boat crews are homed on the water up to 3 blocks outside the ship box (the boat spawn spread), so the home is
     * also probed 8 blocks along each axis.
     */
    @Nullable
    public StructureStart getHomeShip() {
        if (!(this.level() instanceof ServerLevel sl)) return null;
        BlockPos home = this.shipHomePos;
        if (home == null) return null;
        long now = sl.getGameTime();
        if (!home.equals(this.homeShipFor) || now - this.homeShipCheckedAt >= 200) {
            this.homeShipFor = home;
            this.homeShipCheckedAt = now;
            StructureStart found = null;
            BlockPos[] probes = {home, home.offset(8, 0, 0), home.offset(-8, 0, 0), home.offset(0, 0, 8), home.offset(0, 0, -8)};
            for (BlockPos probe : probes) {
                if (!sl.isLoaded(probe)) continue;   // never load a chunk for this lookup
                found = GalleonShips.shipAt(sl, probe);
                if (found != null) break;
            }
            this.homeShip = found;
        }
        return this.homeShip;
    }

    /** Home ship, else the galleon this mob is standing in (getCurrentShip). */
    @Nullable
    public StructureStart getBoardingShip() {
        StructureStart home = this.getHomeShip();
        return home != null ? home : this.getCurrentShip();
    }

    /** Boat-crew home: worldgen stores the boat's blockPosition(), the AIR cell just above the water, so test the cell and the one below. */
    public boolean isHomeAtSea() {
        BlockPos h = this.shipHomePos;
        if (h == null) return false;
        return this.level().getFluidState(h).is(FluidTags.WATER) || this.level().getFluidState(h.below()).is(FluidTags.WATER);
    }

    /** Re-runs the boat navigation/move-control swap now instead of next customServerAiStep (mount/dismount mid-goal). */
    public void refreshBoatControls() { this.updateBoatControls(); }

    /**
     * Leaving a boat by any means other than AbandonShipGoal (rope boarding, a Plunderlord teleport): drops every pending
     * boat trip, swaps the land navigation back in at once and blocks re-boarding briefly. Call AFTER stopRiding().
     */
    public void clearBoatTripState(int lockoutTicks) {
        this.pendingShoreBerth = null;
        this.rescueReturnRequested = false;
        this.boatChaseRequestUntil = 0L;
        this.launchingBoat = false;
        this.lockOutBoats(lockoutTicks);
        this.updateBoatControls();
    }

    @Override
    public boolean canBeAffected(MobEffectInstance effect) {
        // Vanilla BellBlockEntity.makeRaidersGlow gives #raiders (we are one) GLOWING for exactly 60 ticks ~45 ticks
        // after any ring; the Captain's own ring must not light up his crew. Spectral arrows (200) etc. unaffected.
        if (effect.getEffect() == MobEffects.GLOWING && effect.getDuration() == 60
                && this.level().getGameTime() < this.bellGlowImmuneUntil) return false;
        return super.canBeAffected(effect);
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        this.boatNavigation = new BoatPathNavigation(this, level);
        this.defaultNavigation = new ShipPathNavigation(this, level);   // W2: plain GroundPathNavigation while ship_pathing is off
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
        this.entityData.define(DATA_VARIANT, UNROLLED_VARIANT);
        this.entityData.define(DATA_ACTION, ACTION_NONE);
        this.entityData.define(DATA_ENRAGED, false);
        this.entityData.define(DATA_SHOULDER_LEFT, new CompoundTag());
        this.entityData.define(DATA_SHOULDER_RIGHT, new CompoundTag());
    }

    /** Unrolled reads as the classic plunderer (rendering / names before finalizeSpawn). */
    public PlundererVariant getVariant() {
        int i = this.entityData.get(DATA_VARIANT);
        PlundererVariant[] all = PlundererVariant.values();
        return i >= 0 && i < all.length ? all[i] : PlundererVariant.PLUNDERER;
    }

    public void setVariant(PlundererVariant variant) {
        this.entityData.set(DATA_VARIANT, variant.ordinal());
        if (variant == PlundererVariant.CAPTAIN) this.applyCaptainGoalSet();
    }

    /**
     * registerGoals runs in the Mob constructor, before the variant is known, so the Plunderlord's goal set is adjusted here
     * (ledger spawn before addFreshEntity, or readAdditionalSaveData; a decoy has set its owner first and clears all goals itself).
     * removeAllGoals does not stop running goals, which is fine: nothing is running at any of these points.
     */
    private void applyCaptainGoalSet() {
        if (this.captainGoalsApplied || this.level().isClientSide || this.isDecoy()) return;
        this.captainGoalsApplied = true;
        // Crew duties that would walk him out of his quarters or grind him on the gold door. The boats lane also gates its
        // own goals through usesCrewBoatAi(); AbandonShipGoal stays as the safety valve out of a boat.
        this.goalSelector.removeAllGoals(g -> g instanceof RallyToDeckGoal || g instanceof ShipRouteGoal
                || g instanceof UseCannonBlockGoal || g instanceof RestockCannonGoal || g instanceof UseCannonBoatGoal
                || g instanceof BoatRestockGoal || g instanceof BoardBoatGoal || g instanceof SummonBoatGoal
                || g instanceof BoatPursuitGoal || g instanceof IAmTheCaptainGoal || g instanceof BoatSpotterGoal
                || g instanceof RopeBoardingGoal || g instanceof RopeDiveGoal || g instanceof LaunchBoatGoal);
        this.goalSelector.addGoal(0, new CaptainWaterEscapeGoal(this));
        this.goalSelector.addGoal(1, new CaptainLureGoal(this));
        this.goalSelector.addGoal(6, new CaptainQuartersGoal(this));
    }

    private boolean isVariantRolled() { return this.entityData.get(DATA_VARIANT) != UNROLLED_VARIANT; }

    @Override
    protected Component getTypeName() {
        PlundererVariant v = this.getVariant();
        return v == PlundererVariant.PLUNDERER ? super.getTypeName()
                : Component.translatable("entity.contraband.plunderer." + v.id());
    }

    @Override public boolean isUsingSpyglass() { return this.entityData.get(USING_SPYGLASS); }
    @Override public void setUsingSpyglass(boolean using) { this.entityData.set(USING_SPYGLASS, using); }

    @Override
    public AbstractIllager.IllagerArmPose getArmPose() {
        if (this.isUsingSpyglass()) return AbstractIllager.IllagerArmPose.NEUTRAL;
        int action = this.getAction();
        if (action >= ACTION_CAST_STEP && action <= ACTION_CAST_CREW) return AbstractIllager.IllagerArmPose.SPELLCASTING;
        if (action == ACTION_AIM_RIFLE) return AbstractIllager.IllagerArmPose.CROSSBOW_HOLD;
        return this.isAggressive() ? AbstractIllager.IllagerArmPose.ATTACKING : AbstractIllager.IllagerArmPose.CROSSED;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        this.writeInventoryToTag(tag);
        tag.putInt("ContrabandDataVersion", DATA_VERSION);
        if (this.isVariantRolled()) tag.putString("ContrabandVariant", this.getVariant().id());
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
        tag.putBoolean("ContrabandReserveBoatUsed", this.reserveBoatState == ReserveBoatState.SPENT);
        tag.putString("ContrabandReserveBoatState", this.reserveBoatState.name());
        if (this.ownedBoat != null) tag.putUUID("ContrabandOwnedBoat", this.ownedBoat);
        // Astra reserve-boat review C5/C4: persist the resumable states across a save/reload.
        if (this.pendingShoreBerth != null) tag.put("ContrabandPendingShoreBerth", NbtUtils.writeBlockPos(this.pendingShoreBerth));
        if (this.rescueReturnRequested) tag.putBoolean("ContrabandRescueReturnRequested", true);
        // Captain mini-boss / crew.
        if (this.enrageDone) tag.putBoolean("CaptainEnraged", true);
        if (this.crewSummonedTotal > 0) tag.putInt("CaptainCrewTotal", this.crewSummonedTotal);
        if (this.crewOwner != null) {
            tag.putUUID("CrewOwner", this.crewOwner);
            tag.putInt("CrewLife", this.crewLifeTicks);
        }
        if (this.isDecoy()) tag.putBoolean("ContrabandDecoy", true);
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
        // No key (fresh /summon or spawner tag, or a pre-variant save) stays unrolled: finalizeSpawn rolls it, and an
        // unrolled legacy entity renders as the classic plunderer. The loadout is never re-run on load.
        if (tag.contains("ContrabandVariant", Tag.TAG_STRING))
            this.setVariant(PlundererVariant.byId(tag.getString("ContrabandVariant")));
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
        this.reserveBoatState = tag.getBoolean("ContrabandReserveBoatUsed")
                ? ReserveBoatState.SPENT : ReserveBoatState.UNPLACED;
        if (tag.contains("ContrabandReserveBoatState", Tag.TAG_STRING)) {
            try { this.reserveBoatState = ReserveBoatState.valueOf(tag.getString("ContrabandReserveBoatState")); }
            catch (IllegalArgumentException ignored) { }
        }
        this.ownedBoat = tag.hasUUID("ContrabandOwnedBoat") ? tag.getUUID("ContrabandOwnedBoat") : null;
        this.resumeBoat = null;
        // Astra reserve-boat review C5/C4.
        this.pendingShoreBerth = tag.contains("ContrabandPendingShoreBerth", Tag.TAG_COMPOUND)
                ? NbtUtils.readBlockPos(tag.getCompound("ContrabandPendingShoreBerth")) : null;
        this.rescueReturnRequested = tag.getBoolean("ContrabandRescueReturnRequested");
        this.enrageDone = tag.getBoolean("CaptainEnraged");
        this.entityData.set(DATA_ENRAGED, this.enrageDone);   // the synced value is not persisted on its own
        this.crewSummonedTotal = tag.getInt("CaptainCrewTotal");
        this.crewOwner = tag.hasUUID("CrewOwner") ? tag.getUUID("CrewOwner") : null;
        this.crewLifeTicks = tag.contains("CrewLife", Tag.TAG_INT) ? tag.getInt("CrewLife") : 1200;
        if (tag.getBoolean("ContrabandDecoy")) this.discardOnLoad = true;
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
        if (this.holdsSignatureWeapon()) return;   // cutlass/rifle are never randomly enchanted (before super)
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
        // Variant: a worldgen feature or command may have pre-set one; otherwise roll (never CAPTAIN). The loadout
        // runs after the default weapon but before the enchant pass, so difficulty enchants land on the variant weapon.
        if (!this.isVariantRolled()) this.setVariant(PlundererVariant.roll(random));
        this.populateDefaultEquipmentSlots(random, difficulty);
        this.applyVariantLoadout();
        this.populateDefaultEquipmentEnchantments(random, difficulty);
        this.rollReserveBoat(random);   // B1: every spawn type (owner ruling Q-BOAT), never re-rolled
        SpawnGroupData result = super.finalizeSpawn(level, difficulty, reason, groupData, tag);
        this.setHealth(this.getMaxHealth());   // super.finalizeSpawn may add attribute modifiers
        // A5: shoulder-parrot spawn roll (docs/translation/A5.md s3.2); the captain always gets one.
        if (PlundererParrotsFeature.isActive()
                && (this.getVariant() == PlundererVariant.CAPTAIN
                    || level.getRandom().nextFloat() < ContrabandConfig.PlundererParrots.SPAWN_CHANCE.get())) {
            Parrot parrot = EntityType.PARROT.create(this.level());
            if (parrot != null) {
                parrot.moveTo(this.getX(), this.getY(), this.getZ(), this.getYRot(), 0.0F);
                ForgeEventFactory.onFinalizeSpawn(parrot, level, difficulty, reason, null, null);
                if (!parrot.isSpawnCancelled()) this.setEntityOnShoulder(parrot);
            }
        }
        return result;
    }

    /** Attributes/equipment for the current variant. Called once per spawn from finalizeSpawn, never on load.
     *  Offhand stays empty: it is the cannonball carry slot (RestockCannonGoal); the renderer draws the spyglass. */
    private void applyVariantLoadout() {
        PlundererVariant v = this.getVariant();
        switch (v) {
            case CUTTHROAT -> {
                this.setBase(Attributes.MAX_HEALTH, 20.0);
                this.setBase(Attributes.MOVEMENT_SPEED, 0.40);
                this.setBase(Attributes.ATTACK_DAMAGE, 5.0);
                this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
            }
            case GUNNER -> {
                // ATTACK_DAMAGE includes the rifle's +2 mainhand modifier: 3 base + 2 = 5 for the butt-stroke fallback.
                this.setBase(Attributes.MAX_HEALTH, 22.0);
                this.setBase(Attributes.ATTACK_DAMAGE, 3.0);
                this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(PlundererWeaponRegistry.FLINTLOCK_RIFLE.get()));
                this.setDropChance(EquipmentSlot.MAINHAND, 0.12F);
            }
            case BRUTE -> {
                this.setBase(Attributes.MAX_HEALTH, 40.0);
                this.setBase(Attributes.MOVEMENT_SPEED, 0.30);
                this.setBase(Attributes.ATTACK_DAMAGE, 9.0);
                this.setBase(Attributes.ARMOR, 4.0);
                this.setBase(Attributes.KNOCKBACK_RESISTANCE, 0.4);
                this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_AXE));
            }
            case LOOKOUT -> {
                this.setBase(Attributes.MAX_HEALTH, 18.0);
                this.setBase(Attributes.MOVEMENT_SPEED, 0.38);
                this.setBase(Attributes.FOLLOW_RANGE, CombatRangePolicy.FOLLOW_RANGE + 6.0);
                this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.GOLDEN_SWORD));
            }
            case CAPTAIN -> {
                // Mini-boss. ATTACK_DAMAGE includes the mainhand modifier: 3 base + 5 cutlass = 8.
                this.setBase(Attributes.MAX_HEALTH, 90.0);
                this.setBase(Attributes.MOVEMENT_SPEED, 0.34);
                this.setBase(Attributes.ATTACK_DAMAGE, 3.0);
                this.setBase(Attributes.ARMOR, 5.0);
                this.setBase(Attributes.KNOCKBACK_RESISTANCE, 0.6);
                this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(PlundererWeaponRegistry.CUTLASS.get()));
                this.setDropChance(EquipmentSlot.MAINHAND, 1.0F);
                this.setPersistenceRequired();
            }
            default -> { return; }
        }
        this.setHealth(this.getMaxHealth());
    }

    private void setBase(Attribute attribute, double value) {
        AttributeInstance instance = this.getAttribute(attribute);
        if (instance != null) instance.setBaseValue(value);
    }

    // ---- A5: shoulder parrots (docs/translation/A5.md s3.2) ----

    public CompoundTag getShoulderEntityLeft()  { return this.entityData.get(DATA_SHOULDER_LEFT); }
    public CompoundTag getShoulderEntityRight() { return this.entityData.get(DATA_SHOULDER_RIGHT); }
    protected void setShoulderEntityLeft(CompoundTag t)  { this.entityData.set(DATA_SHOULDER_LEFT, t); }
    protected void setShoulderEntityRight(CompoundTag t) { this.entityData.set(DATA_SHOULDER_RIGHT, t); }

    /** Called by ParrotLandOnPlundererGoal and the spawn roll. Discards the entity on success. */
    public boolean setEntityOnShoulder(LivingEntity parrot) {
        if (this.isDecoy()) return false;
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
        if (this.level().isClientSide) this.clientCastParticles();
        if (!this.level().isClientSide) {                               // A5-D4, A5-D6: server-only
            this.playShoulderEntityAmbientSound(this.getShoulderEntityLeft());
            this.playShoulderEntityAmbientSound(this.getShoulderEntityRight());
            if (this.fallDistance > 1.5F || this.isUnderWater() || this.isSleeping() || this.isInPowderSnow) {
                this.removeEntitiesOnShoulder();
            }
        }
    }

    /** Evoker-style hand sparks while casting (mirrors SpellcasterIllager#aiStep), client only. */
    private void clientCastParticles() {
        int action = this.getAction();
        if (action >= ACTION_CAST_STEP && action <= ACTION_CAST_CREW) {
            float r, g, b;
            if (action == ACTION_CAST_STEP) { r = 0.55F; g = 0.20F; b = 0.90F; }
            else if (action == ACTION_CAST_FLURRY) { r = 0.90F; g = 0.15F; b = 0.15F; }
            else { r = 1.00F; g = 0.75F; b = 0.25F; }
            float f = this.yBodyRot * ((float) Math.PI / 180.0F) + Mth.cos(this.tickCount * 0.6662F) * 0.25F;
            float cos = Mth.cos(f), sin = Mth.sin(f);
            // 1.20.1: ENTITY_EFFECT takes r/g/b as the velocity arguments.
            this.level().addParticle(ParticleTypes.ENTITY_EFFECT, this.getX() + cos * 0.6, this.getY() + 1.8, this.getZ() + sin * 0.6, r, g, b);
            this.level().addParticle(ParticleTypes.ENTITY_EFFECT, this.getX() - cos * 0.6, this.getY() + 1.8, this.getZ() - sin * 0.6, r, g, b);
        }
        if (this.isEnraged() && this.getVariant() == PlundererVariant.CAPTAIN && this.tickCount % 6 == 0)
            this.level().addParticle(ParticleTypes.LARGE_SMOKE, this.getRandomX(0.5), this.getY() + 1.2, this.getRandomZ(0.5), 0.0, 0.02, 0.0);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (this.isDecoy()) { if (!this.level().isClientSide && !this.isRemoved()) this.popDecoy(); return false; }   // any hit pops it: no death, loot, XP or events
        boolean didHurt = super.hurt(source, amount);
        if (didHurt && !this.level().isClientSide) {
            this.removeEntitiesOnShoulder();
            if (this.getVariant() == PlundererVariant.CAPTAIN) {
                CaptainMind.onHurt(this, source);   // hit by an enemy: he fights (ends the hide, starts the lure)
                if (this.isMirageInvisible() && this.level() instanceof ServerLevel sl) {
                    // CQ EntityPirateBoss:131-134: damage reveals him. CQ re-casts after 30-60 t; Contraband floors it at 100 t.
                    this.removeEffect(MobEffects.INVISIBILITY);
                    CaptainFx.decloak(sl, this);
                    this.mirageReadyAt = Math.max(this.mirageReadyAt, this.level().getGameTime() + 100L);
                }
            }
        }
        return didHurt;
    }

    protected void removeEntitiesOnShoulder() {
        if (this.isDecoy()) { this.setShoulderEntityLeft(new CompoundTag()); this.setShoulderEntityRight(new CompoundTag()); return; }
        if (this.timeEntitySatOnShoulder + 20L < this.level().getGameTime()) {
            this.respawnEntityOnShoulder(this.getShoulderEntityLeft());
            this.setShoulderEntityLeft(new CompoundTag());
            this.respawnEntityOnShoulder(this.getShoulderEntityRight());
            this.setShoulderEntityRight(new CompoundTag());
        }
    }

    private void respawnEntityOnShoulder(CompoundTag tag) {
        if (this.isDecoy()) return;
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
