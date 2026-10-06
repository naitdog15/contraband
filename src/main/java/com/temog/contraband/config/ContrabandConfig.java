package com.temog.contraband.config;

import com.temog.contraband.Contraband;
import com.temog.contraband.core.cannon.CannonFireService;
import net.mehvahdjukaar.moonlight.api.platform.configs.ConfigBuilder;
import net.mehvahdjukaar.moonlight.api.platform.configs.ConfigSpec;
import net.mehvahdjukaar.moonlight.api.platform.configs.ConfigType;
import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * COMMON config ({@code config/supplementaries-contraband-common.toml}, see {@link Contraband#CONFIG_FILE_NAMESPACE}
 * for why it's not {@code contraband-common.toml}), synced to clients on login and loaded during mod construction,
 * plus the feature-flag registry behind {@code contraband:flag}.
 *
 * <p>Tree mirrors Supplementaries 3.9.9's {@code CommonConfigs.java} section layout (config-diff LEAD-DECISIONS
 * #1, 2026-09-27): every builder path below is 3.9.9's own path for the feature it belongs to, including its
 * {@code functional.cannon} push/pop nesting anomaly (plunderer, its parrots, its galleon and its cannon toggle
 * all end up nested under {@code functional.cannon} because 3.9.9 never pops {@code cannon} before pushing
 * {@code plunderer}); Contraband-only keys sit under the nearest matching 3.9.9 parent, or get their own top-level
 * section when 3.9.9 has no matching feature at all (pignata, blast_trim, small_fixes). Java field names and each
 * feature's own leaf category name are unchanged from before the restructure, so every {@code contraband:flag} id
 * used by recipes/loot/advancements (which is always the innermost pushed category name, {@link
 * ConfigBuilder#currentCategory()} returns the top of the push stack, not the full path) keeps resolving the same
 * as before. Verified 2026-09-27 against every {@code data/contraband/**} JSON that names a {@code contraband:flag}
 * flag: confetti, cannon_boat, blast_trim, antique_ink_cleaning, plunderer, grouper, angry_birds — all leaf names
 * are unchanged by this restructure.</p>
 */
public final class ContrabandConfig {
    private ContrabandConfig() {}

    public static final ConfigSpec SPEC;
    // Declared before the static block: static initialisers run in source order and feature() needs both maps.
    private static final Map<String, Supplier<Boolean>> FLAGS = new LinkedHashMap<>();
    private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();

    static {
        ConfigBuilder b = ConfigBuilder.create(
                new ResourceLocation(Contraband.CONFIG_FILE_NAMESPACE, "common"), ConfigType.COMMON);
        // -> supplementaries-contraband-common.toml (registry/registration modId stays Contraband.MODID; see
        // Contraband.CONFIG_FILE_NAMESPACE)

        // functional (3.9.9 CommonConfigs.java Functional.init order: rope, ..., cannon, ...)
        b.push("functional");
            b.push("rope");
                RopeTweaks.init(b);
            b.pop();
            Soap.init(b);   // Contraband's own category name IS the matching 3.9.9 parent (functional.soap)
            b.push("cannon");
                CannonFire.init(b);
                BlockCannon.init(b);   // B2s
                CannonBoat.init(b);   // B1
                // Not popping "cannon" before this: mirrors 3.9.9 CommonConfigs.java:857-892's own anomaly, where
                // plunderer (and its nested parrots/galleon/plunderer_cannons) end up under functional.cannon.
                Plunderer.init(b);   // A1 (+ A5 parrots, C1 galleon, A2c plunderer_cannons nested inside)
            b.pop();   // closes cannon
        b.pop();   // closes functional

        // tools
        b.push("tools");
            b.push("bubble_blower");
                BubbleBlowerDispenser.init(b);   // F1.5
            b.pop();
            b.push("antique_ink");
                AntiqueInkCleaning.init(b);   // F2.8
            b.pop();
            b.push("slingshot");
                AngryBirds.init(b);   // F1.2
            b.pop();
            LunchBasket.init(b);   // F1.1 -- matches tools.lunch_basket exactly, no extra wrap
            Flute.init(b);   // F1.7 -- matches tools.flute exactly, no extra wrap
            Confetti.init(b);   // E3 -- tools.confetti_popper is a flat leaf directly under tools
        b.pop();

        // redstone
        b.push("redstone");
            Grouper.init(b);   // E5 -- matches redstone.grouper exactly
            b.push("pulley_block");
                ContinuousPulleys.init(b);   // D2, D5
            b.pop();
        b.pop();

        // building
        b.push("building");
            SpiderHead.init(b);   // E2 -- matches building.spider_head exactly
            Barnacles.init(b);   // C3 -- matches building.barnacles exactly
            NetheriteDoors.init(b);   // F1.8a -- matches building.netherite_doors exactly
            FlowerBox.init(b);   // F2.2 -- matches building.flower_box exactly
            Blackboard.init(b);   // F2.4 -- matches building.blackboard exactly
            Bunting.init(b);   // E9 -- building.bunting is a flat leaf directly under building
            b.push("flag");
                Flags.init(b);   // E10
            b.pop();
            b.push("way_sign");
                RoadSigns.init(b);   // C4 -- matches building.way_sign.road_signs exactly
            b.pop();
        b.pop();

        // tweaks
        b.push("tweaks");
            AiTweaks.init(b);   // A3a, A3b -- matches tweaks.ai_tweaks exactly
            b.push("map_tweaks");
                Maps.init(b);   // F2.3
            b.pop();
            b.push("extra_crafting");
                b.push("sus_recipes");
                    SuspiciousBlockGuard.init(b);   // part of F2.8's soap/antique-ink work
                b.pop();
            b.pop();
            b.push("placeable_sticks");
                BreezeRod.init(b);   // E6a
            b.pop();
        b.pop();

        // No 3.9.9 section matches these: own top-level categories (config-diff DIFF.md s5 CONTRABAND-ONLY).
        Pignata.init(b);   // E4
        BlastTrim.init(b);   // E7
        SmallFixes.init(b);   // F1.6

        b.setSynced();                  // must precede build: ConfigSpecWrapper reads it in its constructor
        SPEC = b.buildAndRegister();    // build() + ModContainer.addConfig
        SPEC.loadFromFile();            // early load: values readable during registration
    }

    /** Forces class-loading. Called first thing in the Contraband constructor. */
    public static void init() {}

    /**
     * Defines {@code enabled} (default true) in the CURRENT category and registers it as flag {@code <category>}.
     * Call between b.push("<category>") and b.pop(). The flag id is the innermost pushed category name
     * ({@link ConfigBuilder#currentCategory()} returns the top of the push stack), not the full nested path, so
     * nesting a feature deeper under a 3.9.9 parent never changes its {@code contraband:flag} id.
     */
    static Supplier<Boolean> feature(ConfigBuilder b) {
        return feature(b, true);
    }

    static Supplier<Boolean> feature(ConfigBuilder b, boolean def) {
        String category = b.currentCategory();
        if (category == null) throw new IllegalStateException("feature() outside a config category");
        Supplier<Boolean> v = b.define("enabled", def);
        if (FLAGS.put(category, v) != null) throw new IllegalStateException("Duplicate Contraband flag " + category);
        return v;
    }

    /** Backs contraband:flag. Unknown flags, and null, are OFF (fail closed) and logged once. */
    public static boolean isEnabled(String flag) {
        Supplier<Boolean> v = FLAGS.get(flag);
        if (v == null) {
            // String.valueOf: the concurrent key set rejects null, which would throw instead of failing closed.
            if (WARNED.add(String.valueOf(flag))) Contraband.LOGGER.error("[Contraband] Unknown config flag '{}' (known: {})", flag, FLAGS.keySet());
            return false;
        }
        return v.get();
    }

    // Nested per-feature classes follow, in plan order. Each pushes only its OWN leaf category name; shared parent
    // nesting (functional/tools/redstone/building/tweaks and any intermediate 3.9.9 section) is pushed/popped by
    // the static initialiser above.

    public static final class RopeTweaks {
        public static Supplier<Boolean> ENABLED;

        static void init(ConfigBuilder b) {
            b.push("rope_tweaks");
            ENABLED = feature(b.comment("Using a rope on a rope (sneak-click, or a side click on the bottom rope) adds it at the "
                    + "bottom of that rope column, as in Supplementaries 1.21 (#1915). It only goes beside the clicked "
                    + "rope when the block below the column cannot be replaced; if that block can be replaced but the "
                    + "rope still cannot go there (for example at the world floor), nothing is placed. "
                    + "Off: Supplementaries 1.20.1 placement. This does not disable ropes or the rope blacklist fix."));
            b.pop();
        }
    }

    public static final class Soap {
        public static Supplier<Boolean> ENABLED;

        static void init(ConfigBuilder b) {
            b.push("soap");
            ENABLED = feature(b.comment("Soap turns a wither skeleton into a skeleton (keeping its name, equipment and "
                    + "mount) and deals 2 damage to slimes and magma cubes, as in Supplementaries 1.21. Each use outside "
                    + "creative consumes one soap; a mob covered in slime is only cleaned on that click. Also needs "
                    + "Supplementaries' functional.soap.enabled. Off: Supplementaries 1.20.1 behaviour."));
            b.pop();
        }
    }

    public static final class NetheriteDoors {
        public static Supplier<Boolean> UNBREAKABLE;

        static void init(ConfigBuilder b) {
            b.push("netherite_doors");
            // Upstream key and default (3.9.9 building.netherite_doors.unbreakable). Opt-in, so this one boolean is the
            // feature switch: a plain define, no contraband:flag for this category.
            UNBREAKABLE = b.comment("Locked netherite doors and trapdoors can only be broken by a player who carries "
                    + "the matching key, or in creative mode, as in Supplementaries 1.21; this also covers the upper "
                    + "half of a door. Unlocked ones stay breakable. Only direct breaking by a player is blocked: a "
                    + "door still drops if the block under it is removed. Off: Supplementaries 1.20.1 behaviour.")
                    .define("unbreakable", false);
            b.pop();
        }
    }

    public static final class FlowerBox {
        public static Supplier<Boolean> ENABLED;

        static void init(ConfigBuilder b) {
            b.push("flower_box");
            ENABLED = feature(b.comment("Flower boxes can be placed against any block, such as the side of a lantern, "
                    + "torch or chain, and stay when the block they hang on is removed. A ceiling flower box becomes a "
                    + "floor box when the block above it is removed or replaced by a non-solid one, as in "
                    + "Supplementaries 1.21. Also needs Supplementaries' building.flower_box.enabled. Off: "
                    + "Supplementaries 1.20.1 behaviour (a solid block behind the box); a box left without one then "
                    + "drops on its next block update."));
            b.pop();
        }
    }

    public static final class BubbleBlowerDispenser {
        public static Supplier<Boolean> ENABLED;

        static void init(ConfigBuilder b) {
            b.push("bubble_blower_dispenser");
            ENABLED = feature(b.comment("Dispensers use bubble blowers, as in Supplementaries 1.21: each pulse blows a "
                    + "short stream of suds out of the front and uses 1 charge. A blower enchanted with Stasis places a "
                    + "bubble block in front instead and uses Supplementaries' tools.bubble_blower.stasis_cost charges. "
                    + "An empty blower, or a Stasis blower facing a block that cannot be replaced, is thrown out like "
                    + "any other item. Blowers never break. Also needs Supplementaries' general.dispensers and "
                    + "tools.bubble_blower.enabled. Off: dispensers throw bubble blowers out (Supplementaries 1.20.1 "
                    + "behaviour)."));
            b.pop();
        }
    }

    public static final class AntiqueInkCleaning {
        public static Supplier<Boolean> ENABLED;

        static void init(ConfigBuilder b) {
            b.push("antique_ink_cleaning");
            ENABLED = feature(b.comment("Soap in the crafting grid removes antique ink, as in Supplementaries 1.21. A "
                    + "written book gets the normal font back, keeps its other formatting and becomes an Original again, "
                    + "so it can be copied. An antique map becomes a normal map with a new map id; areas it already "
                    + "shows keep their sepia colours until the map is carried through them again. An item with lore "
                    + "loses the lore first (Supplementaries' lore recipe). Also needs Supplementaries' "
                    + "tools.antique_ink.enabled and functional.soap.enabled. Read when recipes load: run /reload after "
                    + "changing it. Off: soap does not remove antique ink (Supplementaries 1.20.1 behaviour)."));
            b.pop();
        }
    }

    public static final class SuspiciousBlockGuard {
        public static Supplier<Boolean> ENABLED;

        static void init(ConfigBuilder b) {
            b.push("suspicious_block_guard");
            ENABLED = feature(b.comment("Supplementaries' suspicious-block crafting (sand, gravel or gravel bricks plus "
                    + "one item) refuses shulker boxes and anything a shulker box refuses (such as sacks), every other "
                    + "suspicious block, and items in the item tag contraband:not_suspicious, as in Supplementaries 1.21. "
                    + "Read at use time, no /reload needed. Off: any single item can be sealed in (Supplementaries "
                    + "1.20.1 behaviour)."));
            b.pop();
        }
    }

    public static final class Maps {
        public static Supplier<Boolean> ENABLED;
        public static Supplier<Boolean> ADVENTURER_MAP_PRICE_FIX;

        static void init(ConfigBuilder b) {
            b.push("maps");
            ENABLED = feature(b.comment("Filled maps can mark vanilla signs, hanging signs and monster spawners, as in "
                    + "Supplementaries 1.21: use a map on one to add or remove its marker. A sign marker is labelled with "
                    + "the first sign line that is not empty (line 1 front, line 1 back, line 2 front, and so on); spawner "
                    + "markers have no label. With the ntrials mod, its trial spawners get a marker too. Adding and "
                    + "removing markers also needs Supplementaries' tweaks.map_tweaks.block_map_markers. While you hold a "
                    + "map, using it on a sign toggles the marker instead of opening the sign editor. Off: these markers "
                    + "cannot be added, existing ones disappear when the map next redraws their spot, and "
                    + "adventurer_map_price_fix is off too."));
            ADVENTURER_MAP_PRICE_FIX = b.comment("Supplementaries' random adventurer map (a level 2 cartographer trade) "
                    + "costs price_min to price_max emeralds, 6 to 11 by default, instead of 11 to 16, as in "
                    + "Supplementaries 1.21. Only new offers change: villagers keep the offers they already have. Off: "
                    + "Supplementaries 1.20.1 prices.")
                    .define("adventurer_map_price_fix", true);
            b.pop();
        }
    }

    public static final class Blackboard {
        public static Supplier<Boolean> ENABLED;

        static void init(ConfigBuilder b) {
            b.push("blackboard");
            ENABLED = feature(b.comment("Blackboards make chalk sounds, as in Supplementaries 1.21. Drawing a pixel "
                    + "directly on the front of a blackboard (with a dye or another chalk item) plays a chalk scratch "
                    + "that players nearby hear, and saving a changed drawing from the blackboard screen plays a longer "
                    + "finishing sound instead of the cartography table sound. Clicking a pixel that already has that "
                    + "colour, or saving without changes, stays silent. Also needs Supplementaries' "
                    + "building.blackboard.enabled. Off: Supplementaries 1.20.1 behaviour (drawing directly is silent)."));
            b.pop();
        }
    }

    public static final class Grouper {
        public static Supplier<Boolean> ENABLED;
        public static Supplier<Boolean> COMPARE_ENTITIES;

        static void init(ConfigBuilder b) {
            b.push("grouper");
            ENABLED = feature(b.comment("Adds the Grouper, as in Supplementaries 1.21: a redstone block crafted from "
                    + "prismarine, sea lanterns and redstone. It compares the two blocks on its left and right and powers "
                    + "the block behind it: signal 15 when both are the same block in the same state, signal 7 when only "
                    + "the block is the same. Off: its recipe and creative tab entry are hidden; groupers already placed "
                    + "keep working."));
            // Upstream key and default (3.9.9 redstone.grouper.compare_entities); comments reworded (HEAD-PLAN HD2, FD1).
            COMPARE_ENTITIES = b.comment("Lets groupers compare entities on their sides when neither side block has a "
                    + "full face towards the grouper (for example air, water, fences or torches); the side blocks are "
                    + "then not compared. Checked every 8 ticks. Two entities of the same type give signal 7. Signal 15 "
                    + "needs an exact match: the same dropped item, item frame item or falling block, or two mobs of the "
                    + "same age (both babies or both adults) with the same name or, when neither is named, the same "
                    + "variant, sheep colour or villager profession (two unnamed cows give 7). Off: groupers only "
                    + "compare blocks.")
                    .define("compare_entities", true);
            b.pop();
        }
    }

    public static final class AngryBirds {
        public static Supplier<Boolean> ENABLED;

        static void init(ConfigBuilder b) {
            b.push("angry_birds");
            ENABLED = feature(b.comment("Releasing a charged Supplementaries slingshot while a parrot sits on your "
                    + "shoulder flings the parrot instead of the ammo, as in Supplementaries 1.21. Each shoulder mob flies "
                    + "off where you look, fast, stays tamed to you and sits where it lands; with Multishot two mobs split "
                    + "apart. No ammo is used and the slingshot loses 1 durability per mob. Tossing a parrot grants the "
                    + "hidden advancement Angry Birds. Also needs Supplementaries' tools.slingshot.enabled. The toss reads "
                    + "this at use time; the advancement is read when data packs load (run /reload after changing it). "
                    + "Off: the slingshot shoots its ammo as in Supplementaries 1.20.1."));
            b.pop();
        }
    }

    public static final class Barnacles {
        public static Supplier<Boolean> ENABLED;

        static void init(ConfigBuilder b) {
            b.push("barnacles");
            ENABLED = feature(b.comment("Barnacles generate on solid blocks on the ocean floor and around the waterline "
                    + "of oceans, beaches and stony shores, as in Supplementaries 1.21. Off: no new barnacles generate "
                    + "and the item leaves the creative tab; the block stays registered, so barnacles already placed or "
                    + "generated keep working and still drop with Silk Touch."));
            b.pop();
        }
    }

    public static final class BlastTrim {
        public static Supplier<Boolean> ENABLED;

        static void init(ConfigBuilder b) {
            b.push("blast_trim");
            ENABLED = feature(b.comment("Blast armor trim: creative-tab entry, template duplication and smithing recipes, "
                            + "and the Galleon safe loot entry. The item and trim pattern always stay registered, "
                            + "so armor already trimmed keeps its trim when this is off."));
            b.pop();
        }
    }

    public static final class Flags {
        public static Supplier<Boolean> ENABLED;

        static void init(ConfigBuilder b) {
            b.push("flags");
            ENABLED = feature(b.comment("Adds the Ominous Flag (the Galleon's flag) to the Functional Blocks creative tab. "
                    + "Also needs Supplementaries' [flag] enabled. The ntrials Flow/Guster flag textures are resources "
                    + "and are not affected by this setting."));
            b.pop();
        }
    }

    public static final class CannonFire {
        public static Supplier<Boolean> ENABLED;
        public static Supplier<List<String>> MOB_AMMO;

        static void init(ConfigBuilder b) {
            b.push("cannon_fire");
            b.comment("Cannons launch armor stands and hat stands as entities, and trapped presents pop out armor stands "
                    + "(Supplementaries 1.21 behaviour). Off keeps Supplementaries 1.20.1 behaviour. Applies on the next "
                    + "world load or /reload.");
            ENABLED = feature(b);
            MOB_AMMO = b.comment("Items that mobs (Plunderers, pillagers in cannon boats) may fire from cannons, as item ids "
                            + "or #item_tags. Mobs refuse any other ammunition. Players are not affected.")
                    .define("mob_ammo", List.of("supplementaries:cannonball"), CannonFireService::isValidAmmoEntry);
            b.pop();
        }
    }

    public static final class BlockCannon {
        public static Supplier<Boolean> ENABLED;

        static void init(ConfigBuilder b) {
            b.push("block_cannon");
            b.comment("Fixes for Supplementaries' block cannon: restores the depth test after the cannon HUD, and adds "
                    + "the missing gravity to the aim preview of projectiles that have no drag");
            ENABLED = feature(b);
            b.pop();
        }
    }

    public static final class CannonBoat {
        public static Supplier<Boolean> ENABLED;
        public static Supplier<Double> RECOIL_MULTIPLIER;

        static void init(ConfigBuilder b) {
            b.push("cannon_boat");
            ENABLED = feature(b);
            RECOIL_MULTIPLIER = b.comment("Cannon boat recoil multiplier. Higher values push the boat back harder when it fires")
                    .define("recoil_multiplier", 0.5d, 0d, 5d);
            b.pop();
        }
    }

    public static final class Plunderer {
        public static Supplier<Boolean> ENABLED;
        public static Supplier<Boolean> USE_BOATS;   // A2ab
        public static Supplier<Boolean> USE_CANNON_BOATS;   // A2d
        public static Supplier<Double> SOLO_BOAT_SPEED;
        public static Supplier<Double> CREW_BOAT_SPEED;
        public static Supplier<Boolean> CAPTAIN_MINIBOSS;
        public static Supplier<Boolean> CAPTAIN_CREW_CALL;
        public static Supplier<Boolean> GUNNER_RIFLE;
        public static Supplier<Boolean> WEAPONS_ENABLED;
        public static Supplier<Boolean> SHIP_PATHING;   // W2
        public static Supplier<Boolean> HUNT_AT_SEA;   // W3
        public static Supplier<Boolean> SHIP_ALARM;   // W5
        public static Supplier<Boolean> SHIP_BELL_REVEAL;   // W5

        static void init(ConfigBuilder b) {
            b.push("plunderer");
            ENABLED = feature(b.comment("Adds the Plunderer, a hostile illager raider armed with a golden sword, as in "
                    + "Supplementaries 1.21. It counts as a raider and an illager, targets players, villagers and iron "
                    + "golems, and drops a spyglass on a small chance when killed by a player. It only appears from "
                    + "spawn eggs, spawners and commands (no natural spawns yet). Off: the spawn egg leaves the "
                    + "creative tab, it stops spawning from spawners, and the spyglass drop stops; plunderers already "
                    + "in the world are unaffected."));
            PlundererParrots.init(b);   // A5
            USE_BOATS = b.comment("Plunderers board a nearby boat when idle or when they or their target are in water, "
                            + "the one in the front seat steers by pathfinding, and a plunderer takes the helm from a "
                            + "passenger that cannot steer. Off: plunderers never board or steer on their own; one "
                            + "already in a boat still leaves it when it is stuck or on land. Spyglass use and 70-block "
                            + "spotting are not affected.")
                    .define("use_boats", true);   // A2ab
            USE_CANNON_BOATS = b.comment("Plunderers driving a cannon boat or raft aim and fire its cannon at targets more "
                            + "than 16 blocks away. They only fire ammunition listed in cannon_fire.mob_ammo.")
                    .define("use_cannon_boats", true);   // A2d
            SOLO_BOAT_SPEED = b.comment("Multiplier of vanilla player rowing speed for a boat driven by a lone "
                            + "Plunderer. 1.0 = player speed.")
                    .define("solo_boat_speed", 0.25, 0.0, 4.0);
            CREW_BOAT_SPEED = b.comment("Multiplier of vanilla player rowing speed for a boat carrying two Plunderers "
                            + "(driver + lookout).")
                    .define("crew_boat_speed", 1.0, 0.0, 4.0);
            CAPTAIN_MINIBOSS = b.comment("The Plunderer Captain fights as a mini-boss: boss bar, telegraphed Shadow Step and "
                            + "Cutlass Flurry, and a phase change at half health. Off: the Captain is a plain melee "
                            + "plunderer with a cutlass.")
                    .define("captain_miniboss", true);
            CAPTAIN_CREW_CALL = b.comment("The Captain may call temporary crew plunderers mid-fight (at most 8 per Captain). "
                            + "Off: no crew calls.")
                    .define("captain_crew_call", true);
            GUNNER_RIFLE = b.comment("Gunners aim and fire a Flintlock Rifle at targets within 18 blocks, with a "
                            + "telegraphed aim. Off: Gunners with rifles only use the butt-stroke.")
                    .define("gunner_rifle", true);
            WEAPONS_ENABLED = b.comment("The Plunderer's Cutlass abilities (backstab, lunge, shadow step) and the Flintlock "
                            + "Rifle work for players and appear in the creative tab. Off: both items still exist "
                            + "but their special abilities do nothing.")
                    .define("weapons_enabled", true);
            SHIP_PATHING = b.comment("Plunderers open wooden doors, plan longer paths, and climb ladders and hatches to "
                            + "reach targets on another deck of their galleon. Off: vanilla walking only.")
                    .define("ship_pathing", true);   // W2
            HUNT_AT_SEA = b.comment("Plunderers spot villagers in boats or swimming at sea up to 70 blocks away (within 64 "
                            + "blocks of their ship), chase boats with their own boats and fight boat to boat. Off: villagers "
                            + "are only targeted within 18 blocks, as before.")
                    .define("hunt_at_sea", true);   // W3
            SHIP_ALARM = b.comment("When a Plunderer Captain sees a threat on his galleon he pipes all hands and rings the "
                            + "ship's bell (or just pipes if he can't reach one). Every Plunderer aboard then knows where "
                            + "intruders are for 30 seconds, even through walls, and comes up on deck. Off: no alarm.")
                    .define("ship_alarm", true);   // W5
            SHIP_BELL_REVEAL = b.comment("A player ringing a bell on a galleon also raises the alarm, but makes every "
                            + "Plunderer aboard glow for 10 seconds. At most once every 10 seconds per ship. Off: galleon "
                            + "bells behave like normal bells.")
                    .define("ship_bell_reveal", true);   // W5
            Galleon.init(b);   // C1 -- matches 3.9.9's functional.cannon.plunderer.galleon exactly
            PlundererCannons.init(b);   // A2c
            b.pop();
        }
    }

    /** A5: shoulder parrots for the Plunderer. Nested under plunderer so the toml groups it with the mob. */
    public static final class PlundererParrots {
        public static Supplier<Boolean> ENABLED;
        public static Supplier<Double> SPAWN_CHANCE;

        static void init(ConfigBuilder b) {
            b.push("parrots");
            ENABLED = b.comment("Plunderers can carry parrots on their shoulders. Released parrots follow and re-land "
                            + "on their Plunderer, and parrots imitate Plunderers (the imitation part needs a restart). "
                            + "Off: no new shoulder parrots or parrot goals; parrots already on a shoulder still drop "
                            + "off normally")
                    .define("enabled", true);
            SPAWN_CHANCE = b.comment("Chance for a newly spawned Plunderer to carry a parrot")
                    .define("spawn_chance", 0.2, 0.0, 1.0);
            b.pop();
        }
    }

    /** A3a: tweak category, no contraband:flag (CONVENTIONS s6 exception for ai_tweaks). */
    public static final class AiTweaks {
        public static Supplier<Boolean> PILLAGERS_USE_CANNON_BOATS;   // A3b
        public static Supplier<Boolean> SMART_BOAT_DISMOUNT;

        static void init(ConfigBuilder b) {
            b.push("ai_tweaks");
            PILLAGERS_USE_CANNON_BOATS = b.comment("Pillagers and other illagers riding a cannon boat aim and fire its cannon "
                            + "at targets more than 16 blocks away. Add entities to the 'contraband:can_use_cannon_boats' "
                            + "entity tag to let them use cannon boats as well. Also needs cannon boats enabled.")
                    .define("pillagers_use_cannon_boats", true);
            SMART_BOAT_DISMOUNT = b.comment("Allows mobs (like raiders and endermen) to step off boats that are on land or "
                            + "stuck. Add more entities to the 'contraband:can_dismount_boats' tag to allow them to dismount "
                            + "as well; 'contraband:can_entity_dismount_from' lists the vehicles")
                    .define("smart_boat_dismount", true);
            b.pop();
        }
    }

    /** C1: the Galleon structure. Nested under Plunderer (3.9.9's functional.cannon.plunderer.galleon). */
    public static final class Galleon {
        public static Supplier<Boolean> ENABLED;

        static void init(ConfigBuilder b) {
            b.push("galleon");
            ENABLED = feature(b.comment("Galleons (Plunderer ships) generate over deep ocean. Also off when [plunderer] is off. "
                    + "Only chunks generated after a change are affected; existing ships stay."));
            b.pop();
        }
    }

    /** A2c: Plunderers walk to and fire nearby placed Supplementaries cannons. Default off until the four gates
     *  (docs/translation/A2c.md s7) pass in-game; a HEAD flips it once the owner signs off. Nested under Plunderer. */
    public static final class PlundererCannons {
        public static Supplier<Boolean> ENABLED;

        static void init(ConfigBuilder b) {
            b.push("plunderer_cannons");
            b.comment("Plunderers walk to nearby loaded Supplementaries cannons and fire them at players more than 16 blocks "
                    + "away. They only fire ammunition listed in cannon_fire.mob_ammo. Experimental, off by default. "
                    + "Also needs plunderer.enabled and Supplementaries' cannon feature.");
            ENABLED = feature(b, false);   // card: default off until the four gates pass
            b.pop();
        }
    }

    /** E4: the Pignata (static pig-shaped piñata decoration). No 3.9.9 analogue: own top-level section. */
    public static final class Pignata {
        public static Supplier<Boolean> ENABLED;

        static void init(ConfigBuilder b) {
            b.push("pignata");
            ENABLED = feature(b.comment("Adds the Pignata to the Functional Blocks creative tab. It has no recipe or "
                    + "loot source. Off only hides the creative tab entry; placed pignatas stay and still drop."));
            b.pop();
        }
    }

    /** E6a: placeable ntrials Breeze Rod block + wind swirl particle. */
    public static final class BreezeRod {
        public static Supplier<Boolean> ENABLED;

        static void init(ConfigBuilder b) {
            b.push("breeze_rod");
            ENABLED = feature(b.comment("Lets ntrials breeze rods be placed like sticks and blaze rods, up to 3 crossed per "
                    + "block, with a small wind swirl. Also needs Supplementaries' tweaks.placeable_sticks.blaze_rods. Read "
                    + "at startup: restart after changing. Rods already placed stay and still drop. Does nothing without ntrials."));
            b.pop();
        }
    }

    /** E2: the Spider Head (floor + wall skull) and its charged-creeper drop. */
    public static final class SpiderHead {
        public static Supplier<Boolean> ENABLED;

        static void init(ConfigBuilder b) {
            b.push("spider_head");
            ENABLED = feature(b.comment("Spiders killed by a charged creeper drop a Spider Head. Off stops the drop, the creative tab entry "
                    + "and dispenser equipping; existing heads keep working"));
            b.pop();
        }
    }

    /** E9: wall and ceiling Bunting blocks for the existing Supplementaries bunting item. No 3.9.9 bunting
     *  subsection exists (it's a flat leaf directly under building), so this nests directly under building. */
    public static final class Bunting {
        public static Supplier<Boolean> ENABLED;

        static void init(ConfigBuilder b) {
            b.push("bunting");
            ENABLED = feature(b.comment("Lets Supplementaries buntings be placed flat on walls and hung under ceilings. "
                    + "Also needs Supplementaries' [bunting] feature enabled. Buntings already placed stay, and still "
                    + "drop, when this is off."));
            b.pop();
        }
    }

    /** E3: confetti litter, popper dyeing and coloured bursts. No 3.9.9 confetti_popper subsection exists (it's a
     *  flat leaf directly under tools), so this nests directly under tools. */
    public static final class Confetti {
        public static Supplier<Boolean> ENABLED;

        static void init(ConfigBuilder b) {
            b.push("confetti");
            b.comment("Confetti litter (sneak-use a Confetti Popper on the ground), popper dyeing in the crafting grid "
                    + "(up to 4 dyes) and coloured bursts from hand, cannons, trapped presents and dispensers. "
                    + "Also needs Supplementaries' confetti_popper toggle.");
            ENABLED = feature(b);
            b.pop();
        }
    }

    /** F1.7: multi-pet flute (up to 6 pets) and the unbound-flute toggle. */
    public static final class Flute {
        public static Supplier<Boolean> ENABLED;
        public static Supplier<Boolean> UNBOUND;

        static void init(ConfigBuilder b) {
            b.push("flute");
            b.comment("Flutes can bind up to 6 pets and teleport all of them when played (Supplementaries 1.21 "
                    + "behaviour). Also requires Supplementaries' tools.flute.enabled.");
            ENABLED = feature(b);
            // Default now matches Supplementaries 3.9.9's tools.flute.unbound (false, config-diff LEAD-DECISIONS #2):
            // an unbound flute only plays music. Set true for Supplementaries 1.20.1's always-on teleport behaviour.
            UNBOUND = b.comment("Unbound flutes teleport every tamed, non-sitting pet you own within "
                            + "Supplementaries' tools.flute.unbound_radius, instead of only playing music. Default "
                            + "matches Supplementaries 1.21's tools.flute.unbound (false); set true for "
                            + "Supplementaries 1.20.1's always-on unbound-flute teleport.")
                    .define("unbound", false);
            b.pop();
        }
    }

    public static final class SmallFixes {
        public static Supplier<Boolean> ENABLED;

        static void init(ConfigBuilder b) {
            b.push("small_fixes");
            ENABLED = feature(b.comment("Fixes for Supplementaries 1.20.1: bellows push every entity equally, "
                    + "dispensers empty a lunch basket and place it when empty, and dispensers throw slimeballs "
                    + "according to Supplementaries' throwable_slimeballs setting"));
            b.pop();
        }
    }

    public static final class LunchBasket {
        public static Supplier<Boolean> ENABLED;

        static void init(ConfigBuilder b) {
            b.push("lunch_basket");
            ENABLED = feature(b.comment("Lunch basket eating cooldown (Supplementaries 1.21 behaviour): an open "
                    + "basket refuses a food that is on cooldown, and eating a food with a cooldown (chorus fruit) "
                    + "puts the whole basket on that cooldown. Dyeing, washing and the cauldron entry are "
                    + "structural and not affected by this setting."));
            b.pop();
        }
    }

    /** D2: Supplementaries pulleys move their rope column one block per step with a sliding animation. */
    public static final class ContinuousPulleys {
        public static Supplier<Boolean> ENABLED;
        public static Supplier<Boolean> COOPERATIVE;
        public static Supplier<Integer> PULL_LIMIT;
        public static Supplier<Integer> ANIMATION_TICKS;
        public static Supplier<Integer> MAX_COLUMN;

        static void init(ConfigBuilder b) {
            b.push("continuous_pulleys");
            b.comment("Supplementaries pulleys move their whole rope column one block per step with a sliding animation, "
                    + "as in Supplementaries 1.21 (continuous_retraction). Blocks hanging on the rope travel as moving "
                    + "blocks: they carry their contents, push entities and pull slime/honey-attached blocks. Also "
                    + "animates existing pulleys and mineshaft elevators. Off: Supplementaries 1.20.1 instant winding. "
                    + "Needs Supplementaries' pulley_block feature.");
            ENABLED = feature(b, true);                                   // owner Q6 default
            COOPERATIVE = b.comment("Pulleys wound in the same tick within 12 blocks of each other, in the same direction "
                            + "and with the same rope, add up their pull limits and move one structure together, so a "
                            + "platform can hang from several ropes.")
                    .define("cooperative_pulleys", true);
            PULL_LIMIT = b.comment("Maximum number of non-rope blocks one pulley can drag: the block on the rope end plus "
                            + "everything it pushes or that sticks to it. Rope segments do not count.")
                    .define("pull_limit", 8, 1, 128);
            ANIMATION_TICKS = b.comment("Ticks one winding step takes to slide. 2 is vanilla piston speed.")
                    .define("animation_ticks", 2, 2, 40);
            MAX_COLUMN = b.comment("Longest rope column, in rope blocks, that winds with the animation. Longer columns wind "
                            + "instantly as in Supplementaries 1.20.1, because every moving rope segment costs a block "
                            + "entity per step.")
                    .define("max_column", 64, 1, 256);
            b.pop();
        }
    }

    /** C4-lite: single background thread for way-sign structure searches, plus the radius/cap/early-exit knobs.
     *  Nested under building.way_sign (3.9.9's building.way_sign.road_signs). */
    public static final class RoadSigns {
        public static Supplier<Boolean> SHARED_SEARCH_THREAD;
        public static Supplier<Integer> MAX_SEARCH_RADIUS;
        public static Supplier<Integer> MAX_STRUCTURES_SEARCHES;
        public static Supplier<Boolean> EXIT_SEARCH_EARLY;

        static void init(ConfigBuilder b) {
            b.push("road_signs");
            // Renamed from this category's old "enabled" (config-diff LEAD-DECISIONS #5): Supplementaries 1.21's own
            // road_signs.enabled disables road signs from spawning entirely, a different axis Contraband doesn't
            // touch, so keeping "enabled" here would have meant two different things under the same key name.
            SHARED_SEARCH_THREAD = b.comment("Supplementaries way signs search for destinations on one shared "
                            + "background thread instead of Supplementaries' own one-thread-per-sign, and use the "
                            + "three limits below. Off = Supplementaries' own behaviour (one thread per sign, radius "
                            + "250, 8 types, always checks every candidate).")
                    .define("shared_search_thread", true);
            MAX_SEARCH_RADIUS = b.comment("Maximum distance in chunks that way signs search for structures, as in "
                            + "Supplementaries 1.21's default (200). Supplementaries 1.20.1 hardcodes 250.")
                    .define("max_search_radius", 200, 0, 1000);
            MAX_STRUCTURES_SEARCHES = b.comment("Maximum number of structure types from the way_sign_destinations tag "
                            + "that one sign looks for. Lower is faster but may skip the nearest destination, as in "
                            + "Supplementaries 1.21's default (12). Supplementaries 1.20.1 hardcodes 8.")
                    .define("max_structures_searches", 12, 1, 100);
            EXIT_SEARCH_EARLY = b.comment("Stop searching for a destination at the first matching structure found, "
                            + "instead of checking every candidate in range. Off = check every candidate (may find a "
                            + "nearer one, slower). Matches Supplementaries 1.21's road_signs.exit_search_early; "
                            + "Supplementaries 1.20.1 always checks every candidate.")
                    .define("exit_search_early", true);
            b.pop();
        }
    }
}
