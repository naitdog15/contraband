// Ported from Supplementaries 3.9.9 common/block/fire_behaviors/SpawnMobBehavior.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits).
package com.temog.contraband.content.cannonfire;

import com.temog.contraband.Contraband;
import net.mehvahdjukaar.supplementaries.common.block.fire_behaviors.IFireItemBehavior;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

public class SpawnMobBehavior implements IFireItemBehavior {

    private final Function<ItemStack, EntityType<?>> entityTypeSupplier;

    public SpawnMobBehavior(Function<ItemStack, EntityType<?>> entityTypeSupplier) {
        this.entityTypeSupplier = entityTypeSupplier;
    }

    public SpawnMobBehavior(EntityType<?> entityType) {
        this.entityTypeSupplier = s -> entityType;
    }

    @Override
    public boolean fire(ItemStack stack, ServerLevel level, Vec3 firePos, Vec3 direction, float power,
                        int inaccuracy, @Nullable Player owner) {
        EntityType<?> type = entityTypeSupplier.apply(stack);
        try {
            Entity e = spawnMob(type, level, firePos, direction, power, stack, owner);
            if (e != null) {
                level.gameEvent(null, GameEvent.ENTITY_PLACE, BlockPos.containing(firePos));
                return true;
            }
        } catch (Exception exception) {
            Contraband.LOGGER.error("[Contraband] Error while firing {} from a cannon or present at {}",
                    stack, BlockPos.containing(firePos), exception);
        }
        return false;
    }

    @Nullable
    protected <T extends Entity> T spawnMob(EntityType<T> entityType, ServerLevel serverLevel, Vec3 firePos,
                                            Vec3 direction, float power, @Nullable ItemStack stack,
                                            @Nullable Player createdBy) {
        // no EntityType.spawn: no spawn sound, no difficulty equipment (upstream comment)
        T entity = entityType.create(serverLevel);
        if (entity != null) {
            if (stack != null) {
                EntityType.<T>createDefaultStackConfig(serverLevel, stack, createdBy).accept(entity); // EntityType.java:364
            }
            entity.setPos(firePos.x(), firePos.y(), firePos.z());
            entity.moveTo(firePos.x(), firePos.y(), firePos.z(),
                    Mth.wrapDegrees(serverLevel.random.nextFloat() * 360.0F), 0.0F);
            entity.setDeltaMovement(direction.scale(power));
            entity.hasImpulse = true;
            entity.hurtMarked = true;

            if (entity instanceof Mob mob) {
                mob.yHeadRot = mob.getYRot();
                mob.yBodyRot = mob.getYRot();
                ForgeEventFactory.onFinalizeSpawn(mob, serverLevel,
                        serverLevel.getCurrentDifficultyAt(mob.blockPosition()), MobSpawnType.DISPENSER, null,
                        stack == null ? null : stack.getTag());   // 1.20.1 5th arg; parity with A/.../SpawnEggBehavior.java:65
                mob.playAmbientSound();
            }
            serverLevel.addFreshEntity(entity);
        }
        return entity;
    }
}
