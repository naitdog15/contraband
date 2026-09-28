// Ported from Supplementaries 3.9.9 net/mehvahdjukaar/supplementaries/common/items/components/FluteTargets.java (Supplementaries Team License 1.5; redistribution permitted by the owner, see README credits).
package com.temog.contraband.content.flute;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

import org.jetbrains.annotations.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * F1.7: the only code that reads or writes flute pet NBT. Pure, side-agnostic, no config reads.
 *
 * <p>Pet 1 stays in Supplementaries' own {@code Pet} compound ({@link #LEGACY_KEY}); pets 2-6 live in a Contraband
 * {@code ListTag} ({@link #KEY}) of the same {@code {Name, UUID}} shape (H FluteItem.java:53-76,93-97;
 * TRANSLATION-GUIDE s3c: "F1.7 keeps reading Pet and adds ContrabandPets").
 */
public final class FlutePetsNbt {
    private FlutePetsNbt() {}

    public static final String LEGACY_KEY = "Pet";            // Supplementaries 3.1.43 pet 1 (FluteItem.java:85,97,116,153)
    public static final String KEY = "ContrabandPets";        // pets 2..MAX_PETS (CONVENTIONS s5)
    public static final String NAME = "Name";
    public static final String UUID_KEY = "UUID";
    public static final int MAX_PETS = 6;                     // H FluteItem.java:65 (size() > 5)

    @Nullable
    public static CompoundTag legacyPet(ItemStack stack) {
        return stack.getTagElement(LEGACY_KEY);
    }

    /** Live list when present, else a detached empty list. Callers must not mutate it (use {@link #addExtra}). */
    public static ListTag extraPets(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag != null && tag.contains(KEY, Tag.TAG_LIST) ? tag.getList(KEY, Tag.TAG_COMPOUND) : new ListTag();
    }

    public static int count(ItemStack stack) {
        return (legacyPet(stack) != null ? 1 : 0) + extraPets(stack).size();
    }

    public static boolean contains(ItemStack stack, UUID id) {
        CompoundTag first = legacyPet(stack);
        if (first != null && first.hasUUID(UUID_KEY) && id.equals(first.getUUID(UUID_KEY))) return true;
        for (Tag t : extraPets(stack)) {
            if (t instanceof CompoundTag c && c.hasUUID(UUID_KEY) && id.equals(c.getUUID(UUID_KEY))) return true;
        }
        return false;
    }

    /** Server only. Updates the stored name of an already-bound pet (pet 1 or 2-6). No-op if {@code id} is not bound. */
    public static void refreshName(ItemStack stack, UUID id, String name) {
        CompoundTag first = legacyPet(stack);
        if (first != null && first.hasUUID(UUID_KEY) && id.equals(first.getUUID(UUID_KEY))) {
            first.putString(NAME, name);
            return;
        }
        for (Tag t : extraPets(stack)) {           // live list: edits land in the stack
            if (t instanceof CompoundTag c && c.hasUUID(UUID_KEY) && id.equals(c.getUUID(UUID_KEY))) {
                c.putString(NAME, name);
                return;
            }
        }
    }

    /** Server only. Caller has already checked {@link #contains} and the {@link #MAX_PETS} cap. */
    public static void addExtra(ItemStack stack, UUID id, String name) {
        CompoundTag entry = new CompoundTag();
        entry.putString(NAME, name);
        entry.putUUID(UUID_KEY, id);
        CompoundTag root = stack.getOrCreateTag();
        ListTag list = root.contains(KEY, Tag.TAG_LIST) ? root.getList(KEY, Tag.TAG_COMPOUND) : new ListTag();
        list.add(entry);
        root.put(KEY, list);                                  // (re)attach in case it was newly created
    }

    /** Pets 2-6 only (pet 1 is read separately via {@link #legacyPet}). Malformed entries (no UUID) are skipped. */
    public static List<UUID> extraUuids(ItemStack stack) {
        List<UUID> result = new ArrayList<>();
        for (Tag t : extraPets(stack)) {
            if (t instanceof CompoundTag c && c.hasUUID(UUID_KEY)) result.add(c.getUUID(UUID_KEY));
        }
        return result;
    }

    /** Pets 2-6 only, in bind order. Malformed or empty-name entries are skipped. */
    public static List<String> extraNames(ItemStack stack) {
        List<String> result = new ArrayList<>();
        for (Tag t : extraPets(stack)) {
            if (t instanceof CompoundTag c && c.contains(NAME, Tag.TAG_STRING)) {
                String name = c.getString(NAME);
                if (!name.isEmpty()) result.add(name);
            }
        }
        return result;
    }
}
