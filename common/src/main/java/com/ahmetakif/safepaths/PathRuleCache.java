package com.ahmetakif.safepaths;

import com.ahmetakif.safepaths.config.PathConfig;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.slf4j.Logger;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

final class PathRuleCache {
    private static final Logger LOGGER = LogUtils.getLogger();

    private record Snapshot(
            List<? extends String> raw,
            Map<Block, Block> conversions,
            Set<Block> targetBlocks,
            Set<Block> speedOnlyBlocks,
            Map<Block, PathConversionRule> conversionRules,
            Map<Block, PathConversionRule> roadRules,
            ConcurrentHashMap<Block, Boolean> pathBlocks
    ) {}

    private static volatile Snapshot snapshot;

    private PathRuleCache() {}

    static void invalidate() {
        snapshot = null;
    }

    private static Snapshot current() {
        List<? extends String> currentRaw = PathConfig.CUSTOM_CONVERSIONS.get();
        Snapshot currentSnapshot = snapshot;
        if (currentSnapshot != null && currentSnapshot.raw == currentRaw) {
            return currentSnapshot;
        }
        return rebuild(currentRaw);
    }

    private static synchronized Snapshot rebuild(List<? extends String> currentRaw) {
        Snapshot existing = snapshot;
        if (existing != null && existing.raw == currentRaw) {
            return existing;
        }
        Map<Block, Block> newMap = new LinkedHashMap<>();
        Set<Block> newSpeedOnly = new HashSet<>();
        Map<Block, PathConversionRule> newRules = new LinkedHashMap<>();

        if (currentRaw != null) {
            for (String rawEntry : currentRaw) {
                PathConversionRule rule = PathConversionRule.parse(rawEntry);
                if (rule == null) {
                    LOGGER.warn("Ignoring malformed Safepaths conversion rule '{}'", rawEntry);
                    continue;
                }
                String problem = rule.problem();
                if (problem != null) {
                    if ("safepaths.gui.rule.missing".equals(problem)) {
                        LOGGER.debug("Skipping inactive Safepaths conversion rule '{}': block not registered", rawEntry);
                    } else {
                        LOGGER.warn("Ignoring invalid Safepaths conversion rule '{}': {}", rawEntry, problem);
                    }
                    continue;
                }
                Block source = BuiltInRegistries.BLOCK.get(rule.source());
                Block target = BuiltInRegistries.BLOCK.get(rule.target());
                if (source == target) {
                    if (!newMap.containsKey(source)) {
                        if (newSpeedOnly.add(source)) {
                            newRules.put(source, rule);
                        } else {
                            LOGGER.warn("Ignoring duplicate Safepaths permanent road rule '{}'", rawEntry);
                        }
                    }
                } else {
                    newSpeedOnly.remove(source);
                    if (newMap.putIfAbsent(source, target) == null) {
                        newRules.put(source, rule);
                    } else {
                        LOGGER.warn("Ignoring duplicate Safepaths conversion rule '{}'", rawEntry);
                    }
                }
            }
        }

        Map<Block, PathConversionRule> newRoadRules = new HashMap<>();
        for (PathConversionRule rule : newRules.values()) {
            newRoadRules.putIfAbsent(BuiltInRegistries.BLOCK.get(rule.target()), rule);
        }
        for (Block block : newSpeedOnly) {
            newRoadRules.put(block, newRules.get(block));
        }

        Snapshot built = new Snapshot(
                currentRaw,
                Collections.unmodifiableMap(newMap),
                Set.copyOf(newMap.values()),
                Collections.unmodifiableSet(newSpeedOnly),
                Collections.unmodifiableMap(newRules),
                Collections.unmodifiableMap(newRoadRules),
                new ConcurrentHashMap<>()
        );
        snapshot = built;
        return built;
    }

    static boolean isPathBlock(BlockState state) {
        Snapshot s = current();
        Block block = state.getBlock();
        Boolean cached = s.pathBlocks.get(block);
        if (cached != null) {
            return cached;
        }
        boolean result = state.is(Blocks.DIRT_PATH)
                || state.is(PathCreationEvent.PATH_BLOCKS)
                || s.speedOnlyBlocks.contains(block)
                || s.targetBlocks.contains(block);
        s.pathBlocks.put(block, result);
        return result;
    }

    static Set<Block> speedOnlyBlocks() {
        return current().speedOnlyBlocks;
    }

    static boolean isSpeedOnly(Block block) {
        return current().speedOnlyBlocks.contains(block);
    }

    static boolean isPathable(BlockState state) {
        return state.is(PathCreationEvent.PATHABLE_BLOCKS) || current().conversions.containsKey(state.getBlock());
    }

    static BlockState determinePathState(BlockState originalState) {
        Snapshot s = current();
        Block block = originalState.getBlock();
        if (s.speedOnlyBlocks.contains(block)) {
            return null;
        }
        Block customTarget = s.conversions.get(block);
        if (customTarget != null) {
            return customTarget.defaultBlockState();
        }
        BlockState flattened = ShovelItem.getShovelPathingState(originalState);
        if (flattened != null && !flattened.isAir()) {
            return flattened;
        }
        return originalState.is(PathCreationEvent.PATHABLE_BLOCKS) ? Blocks.DIRT_PATH.defaultBlockState() : null;
    }

    static double speedMultiplier(ServerLevel level, BlockPos pos, BlockState state) {
        if (!PathConfig.ENABLE_SPEED_BOOST.get() || !isPathBlock(state)) {
            return 0.0;
        }
        return knownRoadSpeedMultiplier(level, pos, state);
    }

    static double knownRoadSpeedMultiplier(ServerLevel level, BlockPos pos, BlockState state) {
        Snapshot s = current();
        Block block = state.getBlock();
        PathConversionRule rule = s.roadRules.get(block);
        if (!PathCreationEvent.isTrmtLoaded() && !s.speedOnlyBlocks.contains(block) && s.targetBlocks.contains(block)) {
            PathMemorySavedData.PathData path = PathMemorySavedData.get(level).getPath(pos);
            if (path != null && path.originalState != null && state.is(path.targetPathBlock)) {
                Block originalBlock = path.originalState.getBlock();
                if (s.conversions.get(originalBlock) == block) {
                    PathConversionRule sourceRule = s.conversionRules.get(originalBlock);
                    if (sourceRule != null) {
                        rule = sourceRule;
                    }
                }
            }
        }
        return rule != null && rule.speed() != null ? rule.speed() : PathConfig.SPEED_MULTIPLIER.get();
    }
}
