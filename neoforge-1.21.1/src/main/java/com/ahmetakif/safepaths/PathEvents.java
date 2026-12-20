package com.ahmetakif.safepaths;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.level.PistonEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

@EventBusSubscriber(modid = "safepaths")
public final class PathEvents {
    private PathEvents() {}

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        PathCommands.register(event.getDispatcher());
    }

    @SubscribeEvent
    public static void onTagsUpdated(TagsUpdatedEvent event) {
        PathCreationEvent.invalidateCache();
    }

    @SubscribeEvent
    public static void onEntityTick(EntityTickEvent.Post event) {
        if (event.getEntity() instanceof LivingEntity living) {
            PathCreationEvent.tickEntity(living);
        }
    }

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel level) {
            PathCreationEvent.tickLevel(level);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (event.getLevel() instanceof ServerLevel serverLevel) {
            PathMemorySavedData memory = PathCreationEvent.isTrmtLoaded()
                    ? PathMemorySavedData.getIfPresent(serverLevel)
                    : PathMemorySavedData.get(serverLevel);
            if (memory != null) {
                memory.clearAt(event.getPos());
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBlockPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getLevel() instanceof ServerLevel level) {
            PathMemorySavedData memory = PathCreationEvent.isTrmtLoaded()
                    ? PathMemorySavedData.getIfPresent(level)
                    : PathMemorySavedData.get(level);
            if (memory == null) {
                return;
            }
            if (event instanceof BlockEvent.EntityMultiPlaceEvent multiple) {
                multiple.getReplacedBlockSnapshots().forEach(snapshot -> memory.clearAt(snapshot.getPos()));
            } else {
                memory.clearAt(event.getPos());
            }
        }
    }

    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Detonate event) {
        if (event.getLevel() instanceof ServerLevel serverLevel) {
            PathCreationEvent.clearPositions(serverLevel, event.getAffectedBlocks());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPiston(PistonEvent.Pre event) {
        if (!event.isCanceled() && event.getLevel() instanceof ServerLevel serverLevel) {
            PathCreationEvent.handlePiston(serverLevel, event.getPos(), event.getDirection(),
                    event.getPistonMoveType().isExtend, event.getStructureHelper());
        }
    }

    @SubscribeEvent
    public static void onWorldUnload(LevelEvent.Unload event) {
        PathCreationEvent.unloadLevel(event.getLevel());
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        PathCreationEvent.stopServer();
    }
}
