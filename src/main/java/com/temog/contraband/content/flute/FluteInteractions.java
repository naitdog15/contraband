// Ported from Supplementaries 3.9.9 net/mehvahdjukaar/supplementaries/common/items/FluteItem.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits).
package com.temog.contraband.content.flute;

import com.temog.contraband.config.ContrabandConfig;
import net.mehvahdjukaar.supplementaries.common.items.FluteItem;
import net.mehvahdjukaar.supplementaries.configs.CommonConfigs;
import net.mehvahdjukaar.supplementaries.reg.ModTags;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Fox;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

import java.util.List;
import java.util.UUID;

/**
 * Binds pets 2-6 (both sides, NBT written server-only) and teleports pets 2-6 on flute play (server only).
 * Pet 1 stays entirely Supplementaries' own code (the {@code Pet} NBT compound); see {@link FlutePetsNbt}.
 */
public final class FluteInteractions {
    private FluteInteractions() {}

    private static boolean enabled() {
        return ContrabandConfig.Flute.ENABLED.get() && CommonConfigs.Tools.FLUTE_ENABLED.get(); // read at use time (CONVENTIONS s6)
    }

    // LOWEST, receiveCanceled=false: Supplementaries (LOW) binds pet 1 and cancels; with Pet set it returns PASS.
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        Player player = event.getEntity();
        if (player.isSpectator()) return;                                   // src120 ServerEvents.java:130
        ItemStack stack = event.getItemStack();
        if (!(stack.getItem() instanceof FluteItem)) return;                // same test as src120 ServerEvents.java:133
        if (!enabled()) return;
        if (FlutePetsNbt.legacyPet(stack) == null) return;                  // pet 1 is Supplementaries' job
        Entity target = event.getTarget();
        if (!target.isAlive() || !isBindable(target, player)) return;       // isAlive: death-animation guard (as F1.4)

        boolean client = event.getLevel().isClientSide;
        UUID id = target.getUUID();
        if (FlutePetsNbt.contains(stack, id)) {                             // upstream: set dedup, still consumes + cooldown
            if (!client) FlutePetsNbt.refreshName(stack, id, target.getName().getString());
            player.getCooldowns().addCooldown(stack.getItem(), 20);
        } else if (FlutePetsNbt.count(stack) >= FlutePetsNbt.MAX_PETS) {   // H FluteItem.java:65-66: message, no cooldown
            if (!client) player.displayClientMessage(Component.translatable("message.contraband.flute"), true);
        } else {
            if (!client) FlutePetsNbt.addExtra(stack, id, target.getName().getString());
            player.getCooldowns().addCooldown(stack.getItem(), 20);         // H FluteItem.java:71 / src120 :99
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);             // same on both sides, like Supplementaries
    }

    // Mirror of src120 FluteItem.java:84-91 / H FluteItem.java:55-61. Fox.trusts needs the F1.7 AT line (s4.4).
    static boolean isBindable(Entity target, Player player) {
        if (!(target instanceof LivingEntity)) return false;
        boolean candidate = (target instanceof TamableAnimal a && a.isTame() && player.getUUID().equals(a.getOwnerUUID()))
                || target.getType().is(ModTags.FLUTE_PET);
        if (!candidate) return false;
        if (target instanceof AbstractHorse horse && !horse.isTamed()) return false;
        if (target instanceof Fox fox && !fox.trusts(player.getUUID())) return false;
        return true;
    }

    // LOWEST, receiveCanceled=false. Runs before FluteItem.use (ServerPlayerGameMode.java:287-294).
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (!(event.getLevel() instanceof ServerLevel serverLevel)) return;
        Player player = event.getEntity();
        ItemStack stack = event.getItemStack();
        if (!(stack.getItem() instanceof FluteItem)) return;
        if (!enabled()) return;
        if (FlutePetsNbt.legacyPet(stack) == null) return;                  // extras only travel with a bound flute
        List<UUID> extras = FlutePetsNbt.extraUuids(stack);
        if (extras.isEmpty()) return;
        int d = CommonConfigs.Tools.FLUTE_DISTANCE.get();
        int maxDistSqr = d * d;                                             // same maths as src120 FluteItem.java:119
        double x = player.getX(), y = player.getY(), z = player.getZ();
        for (UUID id : extras) {
            if (serverLevel.getEntity(id) instanceof LivingEntity pet
                    && pet.level() == player.level() && pet.distanceToSqr(player) < maxDistSqr) {
                if (pet.randomTeleport(x, y, z, false)) pet.stopSleeping(); // H FluteItem.java:127-130
            }
        }
    }
}
