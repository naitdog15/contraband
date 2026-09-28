// Ported from Supplementaries 3.9.9 net/mehvahdjukaar/supplementaries/common/entities/data/LivingEntityTamable.java
// + reg/ModData.java:37-42 (Supplementaries Team License 1.5; redistribution permitted by the owner, see README
// credits). A5 translation spec (docs/translation/A5.md) s3.1: the Moonlight IAttachmentType has no 1.20.1
// equivalent (TRANSLATION-GUIDE s18), so this is a stateless static helper over Forge persistent data instead of
// an attachment. A5-D5: forget the owner only when it is found dead or the mob already has a player owner; a
// missing (not-yet-loaded) owner just returns null instead of clearing the link.
package com.temog.contraband.content.plunderer;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;

import javax.annotation.Nullable;

/** Owner link on a foreign entity (a vanilla parrot), stored in Forge persistent data ("ForgeData"). */
public final class LivingEntityTamable {
    public static final String OWNER_KEY = "ContrabandLivingOwner";
    private static final double MAX_FOLLOW_DIST_SQR = 144.0; // upstream LivingEntityTamable.java:36

    private LivingEntityTamable() {}

    public static void setOwner(Entity self, LivingEntity owner) {
        self.getPersistentData().putUUID(OWNER_KEY, owner.getUUID());
    }

    public static void clearOwner(Entity self) {
        self.getPersistentData().remove(OWNER_KEY);
    }

    /** Server only. Null when there is no link, the owner is not (yet) loaded, dead, or the mob has a player owner. */
    @Nullable
    public static LivingEntity getOwner(Mob self) {
        CompoundTag data = self.getPersistentData();
        if (!data.hasUUID(OWNER_KEY) || !(self.level() instanceof ServerLevel level)) return null;
        if (self instanceof TamableAnimal t && t.getOwnerUUID() != null) {   // upstream :42 (player owner wins)
            clearOwner(self);
            return null;
        }
        Entity e = level.getEntity(data.getUUID(OWNER_KEY));
        if (e instanceof LivingEntity le && le.isAlive()) return le;
        if (e != null) clearOwner(self);   // found but dead: forget. A5-D5: not-found (chunk unloaded) keeps the link.
        return null;
    }

    /** upstream LivingEntityTamable.java:33-37 */
    public static boolean unableToMoveToOwner(Mob self) {
        LivingEntity owner = getOwner(self);
        return owner != null && self.distanceToSqr(owner) >= MAX_FOLLOW_DIST_SQR;
    }
}
