package com.temog.contraband.hooks;

import com.temog.contraband.Contraband;
import net.minecraft.core.RegistryAccess;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TagsUpdatedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.minecraftforge.fml.loading.FMLEnvironment;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Re-runs feature hooks after every tag load. The listener is LOW priority so it runs after Supplementaries' own
 * NORMAL-priority wipe and rebuild of its behaviour maps. API frozen after M0b.
 * <p>Hooks must be idempotent and give the same result on every run: in singleplayer both causes rebuild the same
 * static maps in one JVM. A hook that re-adds entries to a map Supplementaries clears on every tag update must run on
 * both causes (the one-argument form), or the client-packet pass leaves the map without them. On a remote client the
 * tag packet arrives before Moonlight's COMMON config sync, so config read in a hook on that cause is the local value.
 */
public final class TagReloadHooks {
    private TagReloadHooks() {}

    /**
     * clientPacket = the update came from the client tag packet (TagsUpdatedEvent.UpdateCause.CLIENT_PACKET_RECEIVED).
     * It names the cause only, not the thread or the logical side: in singleplayer SERVER_DATA_LOAD can run on the
     * client thread.
     */
    @FunctionalInterface
    public interface Hook {
        void run(RegistryAccess access, boolean clientPacket);
    }

    private record Entry(String owner, Hook hook) {}

    private static final List<Entry> HOOKS = new CopyOnWriteArrayList<>();
    private static volatile boolean frozen;

    /** Called from the Contraband constructor. */
    public static void init(IEventBus modBus) {
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOW, TagReloadHooks::onTagsUpdated);
        modBus.addListener(TagReloadHooks::onLoadComplete);
    }

    /** Runs on every cause (server data load AND client tag packet), like Supp's own rebuild. owner = plan ID. */
    public static void register(String owner, Consumer<RegistryAccess> hook) {
        Objects.requireNonNull(hook, "hook");
        register(owner, (access, clientPacket) -> hook.accept(access));
    }

    /**
     * For hooks that must skip one cause: decide by {@code clientPacket}, never by the calling thread. Never skip a
     * cause when re-adding to a map Supplementaries clears on both. One hook per owner (plan ID).
     */
    public static void register(String owner, Hook hook) {
        Objects.requireNonNull(owner, "owner");
        Objects.requireNonNull(hook, "hook");
        if (frozen) throw new IllegalStateException("TagReloadHooks.register after load complete (" + owner + ")");
        for (Entry e : HOOKS) {
            if (e.owner().equals(owner)) throw new IllegalStateException("Duplicate TagReloadHooks owner " + owner);
        }
        HOOKS.add(new Entry(owner, hook));
    }

    private static void onLoadComplete(FMLLoadCompleteEvent event) {
        frozen = true;
    }

    private static void onTagsUpdated(TagsUpdatedEvent event) {
        boolean clientPacket = event.getUpdateCause() == TagsUpdatedEvent.UpdateCause.CLIENT_PACKET_RECEIVED;
        RegistryAccess access = event.getRegistryAccess();
        for (Entry e : HOOKS) {
            try {
                e.hook().run(access, clientPacket);
            } catch (RuntimeException ex) {
                Contraband.LOGGER.error("[Contraband] Tag reload hook '{}' failed", e.owner(), ex);
                // Loud in dev, isolated in the pack: a rethrow rolls nothing back (the server has already swapped in
                // the new data packs) and would skip every later TagsUpdatedEvent listener and the rest of the reload.
                if (!FMLEnvironment.production) throw ex;
            }
        }
        Contraband.LOGGER.debug("[Contraband] TagReloadHooks ran {} hook(s), cause={}", HOOKS.size(), event.getUpdateCause());
    }
}
