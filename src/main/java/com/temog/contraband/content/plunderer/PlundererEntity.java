// Ported from Supplementaries 3.9.9 net/mehvahdjukaar/supplementaries/common/entities/PlundererEntity.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits). A1 subset only (see docs/translation/A1.md s0 scope table): boat/cannon/parrot/spyglass-look-control fields are seams for A2ab/A5.
package com.temog.contraband.content.plunderer;

import com.temog.contraband.config.ContrabandConfig;
import com.temog.contraband.content.cannonboat.CannonBoatEntity;
import com.temog.contraband.content.plunderer.control.BoatMoveController;
import com.temog.contraband.content.plunderer.control.BoatNodeEvaluator;
import com.temog.contraband.content.plunderer.control.BoatPathNavigation;
import com.temog.contraband.content.plunderer.control.LookControlWithSpyglass;
import com.temog.contraband.content.plunderer.goal.AbandonShipGoal;
import com.temog.contraband.content.plunderer.goal.AlarmIntruderTargetGoal;
import com.temog.contraband.content.plunderer.goal.CaptainRingBellGoal;
import com.temog.contraband.content.plunderer.goal.RallyToDeckGoal;
import com.temog.contraband.content.plunderer.goal.BoardBoatGoal;
import com.temog.contraband.content.plunderer.goal.BoatPursuitGoal;
import com.temog.contraband.content.plunderer.goal.BoatRestockGoal;
import com.temog.contraband.content.plunderer.goal.BoatSpotterGoal;
import com.temog.contraband.content.plunderer.goal.CaptainCrew;
import com.temog.contraband.content.plunderer.goal.CaptainCrewCallGoal;
import com.temog.contraband.content.plunderer.goal.CaptainFlurryGoal;
import com.temog.contraband.content.plunderer.goal.CaptainShadowStepGoal;
import com.temog.contraband.content.plunderer.goal.CombatRangePolicy;
import com.temog.contraband.content.plunderer.goal.GunnerRifleGoal;
import com.temog.contraband.content.plunderer.goal.HomeAwareRandomStrollGoal;
import com.temog.contraband.content.plunderer.goal.IAmTheCaptainGoal;
import com.temog.contraband.content.plunderer.goal.MeleeAttackGoalWhenInRange;
import com.temog.contraband.content.plunderer.goal.PlundererAICommon;
import com.temog.contraband.content.plunderer.goal.PlundererNearestAttackableTargetGoal;

import com.temog.contraband.content.plunderer.goal.RestockCannonGoal;
import com.temog.contraband.content.plunderer.goal.ReturnToShipGoal;
import com.temog.contraband.content.plunderer.goal.SeaTargetGoal;
import com.temog.contraband.content.plunderer.goal.SeatedMeleeGoal;
import com.temog.contraband.content.plunderer.goal.ShipRouteGoal;
import com.temog.contraband.content.plunderer.goal.SummonBoatGoal;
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
        // W5: the Captain raises the ship alarm before he fights (preempts his abilities and melee at 3/4). Priority 1, not 2:
        // equal priorities never interrupt, so at 2 it could not take MOVE from Board/Summon boat or HoldGround (Sol review).
        this.goalSelector.addGoal(1, new CaptainRingBellGoal(this));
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
        // SB3 (LEAD-PLAN-shared-boat.md): priority just above MeleeAttackGoalWhenInRange, so it takes over whenever
        // the live target is a co-passenger of the same boat (that goal's own new isCoPassenger check keeps it from
        // ever starting against one in the first place, but this also lets SeatedMeleeGoal interrupt it if needed).
        // Sol review C1: two fixed-role instances (driver/passenger), not one goal that mutates its own flags in
        // canUse() - see SeatedMeleeGoal's class doc for why that was unsafe with GoalSelector's flag-conflict check.
        this.goalSelector.addGoal(3, SeatedMeleeGoal.driver(this));
        this.goalSelector.addGoal(3, SeatedMeleeGoal.passenger(this));
        // Captain mini-boss abilities (registration order decides among equal priorities: crew, step, flurry). Every
        // one gates on getVariant() == CAPTAIN inside canUse, so other variants never run them.
        this.goalSelector.addGoal(3, new CaptainCrewCallGoal(this));
        this.goalSelector.addGoal(3, new CaptainShadowStepGoal(this));
        this.goalSelector.addGoal(3, new CaptainFlurryGoal(this));
        // Gunner rifle (fixed-role pair like SeatedMeleeGoal); gates on GUNNER + rifle in hand inside canUse.
        this.goalSelector.addGoal(3, GunnerRifleGoal.onFoot(this));
        this.goalSelector.addGoal(3, GunnerRifleGoal.seated(this));
        // W3: boat driver chases a target at sea; registered before melee (same priority), which yields to it.
        this.goalSelector.addGoal(4, new BoatPursuitGoal(this));
        this.goalSelector.addGoal(4, new MeleeAttackGoalWhenInRange(this, 1.0, false));
        // SB2: no MOVE/LOOK flags, so its priority band doesn't matter for flag contention - grouped with melee.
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
        updateBoatControls();
        updateBoatRestockQuietTracking();
        rollReserveBoat(this.random);   // B1: lazy roll for a save from before this feature existed (a no-op once rolled)
        updateInWaterTracking();        // B2: SummonBoatGoal's in-water tick counter
        updatePlayerBoatEscapeTracking();   // SB1: AbandonShipGoal's player-boat escape-valve counter
        super.customServerAiStep();
        // Stuck-cast failsafe: a cast pose can never outlive castTicksLeft even if its goal is interrupted oddly.
        int action = this.getAction();
        if (action >= ACTION_CAST_STEP && action <= ACTION_CAST_CREW && --this.castTicksLeft <= 0) this.setAction(ACTION_NONE);
        if (this.getVariant() == PlundererVariant.CAPTAIN) this.tickCaptain();
        if (this.crewOwner != null) this.tickCrew();
    }

    // ---- Captain mini-boss: phase change, boss bar, smoke trail ----

    private void tickCaptain() {
        boolean miniboss = ContrabandConfig.Plunderer.CAPTAIN_MINIBOSS.get();
        if (miniboss && this.isAlive() && !this.enrageDone && this.getHealth() <= this.getMaxHealth() * 0.5F) this.enrage();
        // Phase 2 blink leaves a 40 tick invisibility: keep him readable with a smoke trail while it lasts.
        if (this.tickCount % 2 == 0 && this.hasEffect(MobEffects.INVISIBILITY) && this.level() instanceof ServerLevel sl)
            sl.sendParticles(ParticleTypes.SMOKE, this.getX(), this.getY() + 1.0, this.getZ(), 3, 0.3, 0.5, 0.3, 0.01);
        this.updateBossBar(miniboss);
    }

    private void enrage() {
        this.enrageDone = true;
        this.entityData.set(DATA_ENRAGED, true);
        AttributeInstance speed = this.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.setBaseValue(speed.getBaseValue() + 0.04);   // one-shot: enrageDone is persisted
        this.crewCallForced = true;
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
        if (this.getTarget() != null) this.barShowUntil = now + 100;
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
            if (this.bossEvent != null) this.bossEvent.removeAllPlayers();
            if (this.getVariant() == PlundererVariant.CAPTAIN) CaptainCrew.dismiss(this);
        }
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
        return this.crewOwner == null && super.shouldDropLoot();
    }

    @Override
    public int getExperienceReward() {
        return this.crewOwner != null ? 0 : super.getExperienceReward();
    }

    /** The custom weapons are never swapped out for a "better" sword on the ground (or enchanted at spawn). */
    private boolean holdsSignatureWeapon() {
        ItemStack held = this.getMainHandItem();
        return held.is(PlundererWeaponRegistry.CUTLASS.get()) || held.is(PlundererWeaponRegistry.FLINTLOCK_RIFLE.get());
    }

    @Override
    public boolean wantsToPickUp(ItemStack stack) {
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

    // ---- W5: ship alarm (ShipAlarm). Transient on purpose: a reload simply ends the alarm. ----
    @Nullable private BlockPos alarmRally;   // the rung bell, or the Captain's feet for a pipe-only alarm
    private int alarmDeckY;                  // feet Y of "the deck" for this alarm (RallyToDeckGoal)
    @Nullable private BoundingBox alarmBox;
    private long alarmUntil;
    private long bellGlowImmuneUntil;

    public void raiseAlarm(BlockPos rally, int deckY, BoundingBox box, long untilTick) {
        this.alarmRally = rally.immutable();
        this.alarmDeckY = deckY;
        this.alarmBox = box;
        this.alarmUntil = untilTick;
    }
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

    public void setVariant(PlundererVariant variant) { this.entityData.set(DATA_VARIANT, variant.ordinal()); }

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
        if (this.reserveBoatUsed) tag.putBoolean("ContrabandReserveBoatUsed", true);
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
        this.reserveBoatUsed = tag.getBoolean("ContrabandReserveBoatUsed");
        // Astra reserve-boat review C5/C4.
        this.pendingShoreBerth = tag.contains("ContrabandPendingShoreBerth", Tag.TAG_COMPOUND)
                ? NbtUtils.readBlockPos(tag.getCompound("ContrabandPendingShoreBerth")) : null;
        this.rescueReturnRequested = tag.getBoolean("ContrabandRescueReturnRequested");
        this.enrageDone = tag.getBoolean("CaptainEnraged");
        this.entityData.set(DATA_ENRAGED, this.enrageDone);   // the synced value is not persisted on its own
        this.crewSummonedTotal = tag.getInt("CaptainCrewTotal");
        this.crewOwner = tag.hasUUID("CrewOwner") ? tag.getUUID("CrewOwner") : null;
        this.crewLifeTicks = tag.contains("CrewLife", Tag.TAG_INT) ? tag.getInt("CrewLife") : 1200;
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
