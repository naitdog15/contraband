// Ported from Supplementaries 3.9.9 common/items/CannonBoatItem.java (Supplementaries Team License 1.5;
// redistribution permitted by the owner, see README credits); use() body is vanilla
// net.minecraft.world.item.BoatItem (1.20.1) verbatim, building a CannonBoatEntity instead of a vanilla Boat.
// B1 translation spec s3.4.
package com.temog.contraband.content.cannonboat;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.function.Predicate;

/** No dispenser behaviour (upstream has none either). */
public class CannonBoatItem extends Item {
    private static final Predicate<Entity> ENTITY_PREDICATE = EntitySelector.NO_SPECTATORS.and(Entity::isPickable);

    private final Boat.Type type;

    public CannonBoatItem(Boat.Type type, Item.Properties properties) {
        super(properties);
        this.type = type;
    }

    public Boat.Type getBoatType() {
        return type;
    }

    /** Body = vanilla BoatItem.use (MC/net/minecraft/world/item/BoatItem.java:31-72) verbatim. */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack itemstack = player.getItemInHand(hand);
        HitResult hitresult = getPlayerPOVHitResult(level, player, ClipContext.Fluid.ANY);
        if (hitresult.getType() == HitResult.Type.MISS) {
            return InteractionResultHolder.pass(itemstack);
        }

        Vec3 viewVec = player.getViewVector(1.0F);
        List<Entity> nearby = level.getEntities(player,
                player.getBoundingBox().expandTowards(viewVec.scale(5.0D)).inflate(1.0D), ENTITY_PREDICATE);
        if (!nearby.isEmpty()) {
            Vec3 eyePos = player.getEyePosition();
            for (Entity entity : nearby) {
                AABB aabb = entity.getBoundingBox().inflate(entity.getPickRadius());
                if (aabb.contains(eyePos)) {
                    return InteractionResultHolder.pass(itemstack);
                }
            }
        }

        if (hitresult.getType() != HitResult.Type.BLOCK) {
            return InteractionResultHolder.pass(itemstack);
        }

        CannonBoatEntity boat = getBoat(level, hitresult, itemstack, player);
        boat.setYRot(player.getYRot());
        if (!level.noCollision(boat, boat.getBoundingBox())) {
            return InteractionResultHolder.fail(itemstack);
        }

        if (!level.isClientSide) {
            level.addFreshEntity(boat);
            level.gameEvent(player, GameEvent.ENTITY_PLACE, hitresult.getLocation());
            if (!player.getAbilities().instabuild) {
                itemstack.shrink(1);
            }
        }

        player.awardStat(Stats.ITEM_USED.get(this));
        return InteractionResultHolder.sidedSuccess(itemstack, level.isClientSide());
    }

    /** H CannonBoatItem.java:75-83. */
    private CannonBoatEntity getBoat(Level level, HitResult hit, ItemStack stack, Player player) {
        Vec3 v = hit.getLocation();
        CannonBoatEntity boat = new CannonBoatEntity(level, v.x, v.y, v.z);
        boat.setVariant(this.type);
        if (level instanceof ServerLevel serverLevel) {
            EntityType.<CannonBoatEntity>createDefaultStackConfig(serverLevel, stack, player).accept(boat);
        }
        return boat;
    }
}
