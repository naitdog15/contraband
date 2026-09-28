// Ported from Supplementaries 3.9.9 net/mehvahdjukaar/supplementaries/common/items/SlingshotItem.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits).
package com.temog.contraband.content.angrybirds;

import com.temog.contraband.Contraband;
import net.mehvahdjukaar.moonlight.api.util.Utils;
import net.mehvahdjukaar.supplementaries.common.items.SlingshotItem;
import net.mehvahdjukaar.supplementaries.configs.CommonConfigs;
import net.mehvahdjukaar.supplementaries.reg.ModRegistry;
import net.mehvahdjukaar.supplementaries.reg.ModSounds;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Parrot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Releasing a charged Supplementaries slingshot with a mob on a shoulder flings the mob instead of the ammo
 * (3.9.9 SlingshotItem tryShootingParrot, shootParrots, shootParrot, createEntityOnShoulder).
 */
public final class ParrotToss {
    private ParrotToss() {}

    private static final float MIN_POWER = 0.085F;            // 3.1.43 SlingshotItem.java:52
    private static final float TOSS_SPEED_FACTOR = 4.0F;       // 3.9.9 SlingshotItem.java:353
    private static final float MULTISHOT_SPREAD_DEG = 10.0F;   // 3.1.43 SlingshotItem.java:74 (1.20.1 crossbow value)
    private static final ResourceLocation ADVANCEMENT = Contraband.id("husbandry/angry_birds");

    /** A shoulder mob rebuilt from its saved tag (same UUID and data), not in the level yet. */
    private record Shot(boolean isLeft, CompoundTag tag, Entity mob) {}

    /**
     * LivingEntityUseItemEvent.Stop at LOWEST (AngryBirdsFeature), both logical sides. Cancelling skips
     * Supplementaries' releaseUsing, which on 1.20.1 also shrinks the ammo on the client. The client cancels as a
     * prediction from its copy of the shoulder data, using the server's rebuild test; the server decides for real and
     * resends the inventory whenever it tosses.
     */
    public static void onUseItemStop(LivingEntityUseItemEvent.Stop event) {
        if (event.isCanceled()) return;
        if (!(event.getEntity() instanceof Player player)) return;
        ItemStack weapon = event.getItem();
        // Only the stack being drawn: other code posts Stop for stacks that are not the use item.
        if (weapon != player.getUseItem()) return;
        if (!(weapon.getItem() instanceof SlingshotItem slingshot)) return;
        CompoundTag left = player.getShoulderEntityLeft();
        CompoundTag right = player.getShoulderEntityRight();
        if (!rebuildable(left, player.level()) && !rebuildable(right, player.level())) return;
        if (!AngryBirdsFeature.isActive()) return;
        float power = slingshot.getPowerForTime(weapon, event.getDuration());
        if (power < MIN_POWER) return;                         // Supplementaries does nothing below this either
        if (player instanceof ServerPlayer serverPlayer) {
            List<Shot> shots = rebuild(serverPlayer.serverLevel(), left, right);
            if (shots.isEmpty()) return;                       // no mob came back after all: the normal shot goes ahead
            event.setCanceled(true);
            toss(serverPlayer, weapon, power, shots, event.getDuration());
        } else {
            event.setCanceled(true);                           // client prediction; the server's toss is what counts
        }
    }

    /**
     * EntityType.create(tag, level) comes back empty when the id is unknown or its type is disabled (1.20.1
     * EntityType.create). Registries and feature flags are synced, so the client runs the same test to predict the
     * server's rebuild without building a mob. byString parses leniently: a malformed id is "not rebuildable" here,
     * where EntityType.by(tag) inside create would throw.
     */
    private static boolean rebuildable(CompoundTag tag, Level level) {
        return !tag.isEmpty() && EntityType.byString(tag.getString("id"))
                .filter(type -> type.isEnabled(level.enabledFeatures())).isPresent();
    }

    /** 3.9.9 createEntityOnShoulder without its early shoulder clear; nothing is added or cleared here. */
    private static List<Shot> rebuild(ServerLevel level, CompoundTag left, CompoundTag right) {
        List<Shot> shots = new ArrayList<>(2);
        // A tag that cannot be rebuilt (unknown, disabled or malformed id) is skipped and stays on its shoulder.
        if (rebuildable(left, level)) {
            EntityType.create(left, level).ifPresent(mob -> shots.add(new Shot(true, left, mob)));
        }
        if (rebuildable(right, level)) {
            EntityType.create(right, level).ifPresent(mob -> shots.add(new Shot(false, right, mob)));
        }
        return shots;
    }

    private static void toss(ServerPlayer player, ItemStack weapon, float power, List<Shot> shots, int timeLeft) {
        ServerLevel level = player.serverLevel();
        InteractionHand hand = player.getUsedItemHand();       // still set: stopUsingItem runs after the event
        ItemStack before = weapon.copy();

        // 3.9.9 applyPowerModifiers with the 1.20.1 Stasis check, then 4x (shootParrot).
        boolean stasis = weapon.getEnchantmentLevel(ModRegistry.STASIS_ENCHANTMENT.get()) != 0;
        float velocity = power * (float) ((CommonConfigs.Tools.SLINGSHOT_RANGE.get() + (stasis ? 0.5 : 0)) * 1.1)
                * TOSS_SPEED_FACTOR;

        // Upstream spreads over both slots even when one is empty; here a lone rebuilt mob flies straight.
        float spread = shots.size() > 1 && weapon.getEnchantmentLevel(Enchantments.MULTISHOT) > 0
                ? MULTISHOT_SPREAD_DEG : 0.0F;

        int thrown = 0;
        boolean threwParrot = false;
        for (Shot shot : shots) {
            if (weapon.isEmpty()) break;                        // upstream stops once the slingshot breaks
            Entity mob = shot.mob();
            if (mob instanceof TamableAnimal tamable) {
                tamable.setOwnerUUID(player.getUUID());
                tamable.setOrderedToSit(true);
            }
            mob.setPos(player.getX(), player.getEyeY() - 0.1F, player.getZ());
            launch(player, mob, velocity, 1.0F, shot.isLeft() ? spread : -spread);
            if (!level.addFreshEntity(mob)) continue;           // one add, same UUID; refused: stays on the shoulder
            // Clear only a shoulder that still holds the tag we rebuilt from (setters public through the F1.2 AT).
            if (shot.isLeft()) {
                if (player.getShoulderEntityLeft() == shot.tag()) player.setShoulderEntityLeft(new CompoundTag());
            } else if (player.getShoulderEntityRight() == shot.tag()) {
                player.setShoulderEntityRight(new CompoundTag());
            }
            level.playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.SLINGSHOT_SHOOT.get(),
                    player.getSoundSource(), 1.0F, shotPitch(player.getRandom(), thrown));
            thrown++;
            if (mob instanceof Parrot) threwParrot = true;
            weapon.hurtAndBreak(1, player, p -> p.broadcastBreakEvent(hand));
        }

        if (thrown == 0) {
            // Every add was refused: shoot the ammo instead. A direct call, so later Stop listeners still see a cancel.
            weapon.releaseUsing(level, player, timeLeft);
        } else {
            player.awardStat(Stats.ITEM_USED.get(before.getItem()));
            if (threwParrot) Utils.awardAdvancement(player, ADVANCEMENT);
        }
        if (weapon.isEmpty()) ForgeEventFactory.onPlayerDestroyItem(player, before, hand);
        // The client cancelled on its own copy of the shoulder data; resend the inventory in case it guessed wrong.
        player.containerMenu.sendAllDataToRemote();
    }

    /** 3.9.9 shootParrot with getShootVector; the mob is not in the level yet. */
    private static void launch(Player shooter, Entity mob, float velocity, float inaccuracy, float angleDeg) {
        Vec3 up = shooter.getUpVector(1.0F);
        Quaternionf rotation = new Quaternionf().setAngleAxis(angleDeg * Mth.DEG_TO_RAD, up.x, up.y, up.z);
        Vector3f dir = shooter.getViewVector(1.0F).toVector3f().rotate(rotation);
        RandomSource random = shooter.level().getRandom();      // 1.20.1 Entity has no public getRandom()
        double sd = 0.0172275 * inaccuracy;
        Vec3 motion = new Vec3(dir.x(), dir.y(), dir.z()).normalize()
                .add(random.triangle(0.0, sd), random.triangle(0.0, sd), random.triangle(0.0, sd))
                .scale(velocity);
        mob.setDeltaMovement(motion);
        mob.hasImpulse = true;
        mob.setYRot((float) (Mth.atan2(motion.x, motion.z) * Mth.RAD_TO_DEG));
        mob.setXRot((float) (Mth.atan2(motion.y, motion.horizontalDistance()) * Mth.RAD_TO_DEG));
        mob.yRotO = mob.getYRot();
        mob.xRotO = mob.getXRot();
    }

    /** 3.9.9 getShotPitch / getRandomShotPitch. */
    private static float shotPitch(RandomSource random, int index) {
        if (index == 0) return 1.0F;
        float base = (index & 1) == 1 ? 0.63F : 0.43F;
        return 1.0F / (random.nextFloat() * 0.5F + 1.8F) + base;
    }
}
