package com.ahmetakif.safepaths.compat;

import com.ahmetakif.safepaths.PathConversionRule;
import com.ahmetakif.safepaths.PathCreationEvent;
import milkucha.trmt.TRMTBlocks;
import milkucha.trmt.TRMTConfig;
import milkucha.trmt.block.ErodedDirtBlock;
import milkucha.trmt.block.ErodedGrassBlock;
import milkucha.trmt.block.ErodedSandBlock;
import milkucha.trmt.erosion.BlockThresholds;
import milkucha.trmt.erosion.ChunkErosionMap;
import milkucha.trmt.erosion.ErosionEntry;
import milkucha.trmt.erosion.ErosionMapManager;
import milkucha.trmt.path.PathBuffHolder;
import milkucha.trmt.path.PathDetector;
import milkucha.trmt.path.PathSpeedBuff;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

public final class TRMTCompat {
    private static final float GATE_ENTER = 0.6f;
    private static final float GATE_KEEP = 0.45f;
    private static final int GRACE_BLOCKS = 4;

    private record WeightsCache(TRMTConfig.PathBlockToggles toggles, PathDetector.PathWeights weights) {}

    private static final class EntityState {
        long lastFeetPos;
        int tier;
        int misses;

        EntityState(long lastFeetPos) {
            this.lastFeetPos = lastFeetPos;
        }
    }

    private static final class ErosionState {
        BlockPos lastGroundPos;
        int airTicks;
    }

    public record InspectResult(int tier, double speed, boolean enabled) {}

    private static volatile WeightsCache cachedWeights;
    private static final Map<Entity, EntityState> ENTITY_STATES = new WeakHashMap<>();
    private static final Map<Entity, ErosionState> EROSION_STATES = new WeakHashMap<>();
    private static final ThreadLocal<BlockPos.MutableBlockPos> SCAN_POS = ThreadLocal.withInitial(BlockPos.MutableBlockPos::new);

    private TRMTCompat() {}

    private static PathDetector.PathWeights weights(TRMTConfig.PathSpeedBuffConfig cfg) {
        WeightsCache current = cachedWeights;
        if (current != null && current.toggles == cfg.pathBlocks) {
            return current.weights;
        }
        PathDetector.PathWeights built = new PathDetector.PathWeights(cfg.pathBlocks);
        cachedWeights = new WeightsCache(cfg.pathBlocks, built);
        return built;
    }

    private static double percentToValue(float percent) {
        return Math.round(percent * 100f) / 10000.0;
    }

    private static PathDetector.PathSample sampleCombined(ServerLevel level, BlockPos feet,
                                                          PathDetector.PathWeights w,
                                                          BiPredicate<BlockPos, BlockState> extraRoad) {
        BlockPos.MutableBlockPos pos = SCAN_POS.get();
        int erodedCount = 0;
        int roadCount = 0;
        float depthSum = 0f;
        for (int y = feet.getY() - 1; y <= feet.getY() + 1; y++) {
            for (int x = feet.getX() - 1; x <= feet.getX() + 1; x++) {
                for (int z = feet.getZ() - 1; z <= feet.getZ() + 1; z++) {
                    pos.set(x, y, z);
                    if (!level.isLoaded(pos)) {
                        continue;
                    }
                    BlockState state = level.getBlockState(pos);
                    float weight = w.weight(state);
                    if (weight > 0f) {
                        erodedCount++;
                        depthSum += weight;
                    } else if (extraRoad.test(pos, state)) {
                        roadCount++;
                    }
                }
            }
        }
        if (erodedCount == 0) {
            return new PathDetector.PathSample(0, 0f);
        }
        return new PathDetector.PathSample(erodedCount + roadCount, depthSum / erodedCount);
    }

    private static boolean isOnEroded(LivingEntity entity, ServerLevel level, BlockState stateBelow) {
        return isErodedBlock(stateBelow)
                || (entity.getY() - Mth.floor(entity.getY()) > 0.05
                && level.getBlockState(entity.blockPosition()).is(TRMTBlocks.ERODED_SAND.get()));
    }

    public static boolean isErodedBlock(BlockState state) {
        return state.is(TRMTBlocks.ERODED_GRASS_BLOCK.get())
                || state.is(TRMTBlocks.ERODED_DIRT.get())
                || state.is(TRMTBlocks.ERODED_COARSE_DIRT.get())
                || state.is(TRMTBlocks.ERODED_SAND.get());
    }

    public static boolean isSpeedBuffEnabled() {
        return TRMTConfig.get().pathSpeedBuff.enabled;
    }

    public static boolean isManagedCarrier(LivingEntity entity) {
        if (entity instanceof ServerPlayer player) {
            return player.getVehicle() == null;
        }
        return entity.getControllingPassenger() instanceof ServerPlayer;
    }

    private static ServerPlayer owningPlayer(LivingEntity entity) {
        if (entity instanceof ServerPlayer player) {
            return player.getVehicle() == null ? player : null;
        }
        return entity.getControllingPassenger() instanceof ServerPlayer player ? player : null;
    }

    public static void clearBuff(LivingEntity entity, AttributeModifier trmtModifier, Runnable removeDirect) {
        ServerPlayer owner = owningPlayer(entity);
        if (owner instanceof PathBuffHolder holder) {
            PathSpeedBuff.release(holder.trmt$getPathBuff());
        }
        if (trmtModifier != null) {
            AttributeInstance attr = entity.getAttribute(Attributes.MOVEMENT_SPEED);
            if (attr != null) {
                removeDirect.run();
            }
        }
        ENTITY_STATES.remove(entity);
    }

    public static void refreshPlayerBuff(LivingEntity entity) {
        if (!entity.onGround()) {
            return;
        }
        ServerPlayer owner = owningPlayer(entity);
        if (owner instanceof PathBuffHolder holder) {
            Entity vehicle = entity == owner ? null : entity;
            PathSpeedBuff.onNewGroundBlock(owner, vehicle, holder.trmt$getPathBuff());
        }
    }

    public static double erodedRoadSpeed(LivingEntity entity, ServerLevel level, BlockPos posBelow,
                                         BlockState stateBelow, BiPredicate<BlockPos, BlockState> extraRoad) {
        TRMTConfig.PathSpeedBuffConfig cfg = TRMTConfig.get().pathSpeedBuff;
        if (!cfg.enabled) {
            ENTITY_STATES.remove(entity);
            return 0.0;
        }

        EntityState state = ENTITY_STATES.get(entity);
        boolean onEroded = false;
        if (state == null || state.tier == 0) {
            if (!entity.onGround()) {
                return 0.0;
            }
            onEroded = isOnEroded(entity, level, stateBelow);
            if (!onEroded) {
                if (state != null) {
                    ENTITY_STATES.remove(entity);
                }
                return 0.0;
            }
        }

        if (entity.onGround()) {
            BlockPos feetPos = entity.blockPosition();
            long feetKey = feetPos.asLong();
            if (state == null || state.lastFeetPos != feetKey) {
                if (state == null) {
                    state = new EntityState(feetKey);
                    ENTITY_STATES.put(entity, state);
                } else {
                    state.lastFeetPos = feetKey;
                }
                PathDetector.PathSample sample = sampleCombined(level, feetPos, weights(cfg), extraRoad);
                float density = sample.density();
                if (state.tier == 0) {
                    if (density >= GATE_ENTER) {
                        state.tier = PathDetector.nextTier(0, sample.avgDepth(), cfg);
                        state.misses = 0;
                    }
                } else if (density >= GATE_KEEP) {
                    state.misses = 0;
                    state.tier = PathDetector.nextTier(state.tier, sample.avgDepth(), cfg);
                } else if (++state.misses >= GRACE_BLOCKS) {
                    state.tier = 0;
                    state.misses = 0;
                }
            }
        }

        if (state.tier == 0) {
            if (!onEroded && !isOnEroded(entity, level, stateBelow)) {
                ENTITY_STATES.remove(entity);
            }
            return 0.0;
        }
        return percentToValue(PathDetector.tierPercent(state.tier, cfg));
    }

    public static InspectResult inspectAt(ServerLevel level, BlockPos pos, BlockState state,
                                          BiPredicate<BlockPos, BlockState> extraRoad) {
        if (!isErodedBlock(state)) {
            return new InspectResult(0, 0.0, isSpeedBuffEnabled());
        }
        TRMTConfig.PathSpeedBuffConfig cfg = TRMTConfig.get().pathSpeedBuff;
        if (!cfg.enabled) {
            return new InspectResult(0, 0.0, false);
        }
        BlockPos feet = state.is(TRMTBlocks.ERODED_SAND.get()) && state.getValue(ErodedSandBlock.STAGE) > 0
                ? pos : pos.above();
        PathDetector.PathSample sample = sampleCombined(level, feet, weights(cfg), extraRoad);
        if (sample.density() < GATE_ENTER) {
            return new InspectResult(0, 0.0, true);
        }
        int tier = PathDetector.baselineTier(sample.avgDepth(), cfg);
        return new InspectResult(tier, percentToValue(PathDetector.tierPercent(tier, cfg)), true);
    }

    public static void stepEntity(LivingEntity entity, ServerLevel level, boolean hasLightness,
                                  Block shortGrass, Predicate<BlockPos> canModify) {
        ErosionState state = EROSION_STATES.get(entity);
        if (!entity.onGround()) {
            if (state == null) {
                state = new ErosionState();
                EROSION_STATES.put(entity, state);
            }
            if (state.airTicks < Integer.MAX_VALUE) {
                state.airTicks++;
            }
            return;
        }
        boolean landedFromJump = state != null && state.airTicks >= ErosionMapManager.LANDING_MIN_AIR_TICKS;
        if (state != null) {
            state.airTicks = 0;
        }

        if (entity.isBaby() || hasLightness || (entity instanceof Mob mob && mob.isLeashed())
                || BlockThresholds.isErodingMob(entity.getType())) {
            return;
        }
        for (Entity passenger : entity.getPassengers()) {
            if (passenger instanceof Player) {
                return;
            }
        }

        TRMTConfig.Multipliers m = TRMTConfig.get().erosionMultipliers;
        float mult = m.player * m.freeRoaming;
        if (mult <= 0f || !Float.isFinite(mult)) {
            return;
        }

        BlockPos groundPos = entity.blockPosition().below();
        if (level.getBlockState(groundPos.above()).is(TRMTBlocks.ERODED_SAND.get())) {
            groundPos = groundPos.above();
        }

        boolean sameColumn = ErosionMapManager.sameColumn(groundPos, state == null ? null : state.lastGroundPos);
        if (state == null) {
            state = new ErosionState();
            EROSION_STATES.put(entity, state);
        }
        state.lastGroundPos = groundPos.immutable();
        if (sameColumn && !landedFromJump) {
            return;
        }

        if (!canModify.test(groundPos)) {
            return;
        }

        ErosionMapManager manager = ErosionMapManager.get(level);
        long gameTime = level.getGameTime();
        TRMTConfig.ErosionToggles erosion = TRMTConfig.get().erosion;

        BlockPos abovePos = groundPos.above();
        BlockState aboveState = level.getBlockState(abovePos);
        if (!PathConversionRule.isProtectedSource(aboveState)) {
            if (erosion.vegetationEnabled && BlockThresholds.isVegetation(aboveState.getBlock())) {
                manager.onStep(abovePos, aboveState.getBlock(), mult, gameTime);
                tryBreakVegetation(level, manager, abovePos, aboveState, shortGrass);
                manager.broadcastEntryUpdate(abovePos, aboveState.getBlock());
            }
            if (erosion.snowEnabled && aboveState.is(Blocks.SNOW)) {
                manager.onStep(abovePos, aboveState.getBlock(), mult, gameTime);
                tryReduceSnow(level, manager, abovePos, aboveState, entity);
                manager.broadcastEntryUpdate(abovePos, aboveState.getBlock());
                spreadSnow(level, manager, abovePos, Blocks.SNOW, entity.getDirection(), mult, gameTime, entity, canModify);
                return;
            }
        }

        BlockState groundState = level.getBlockState(groundPos);
        if (groundState.is(PathCreationEvent.CANNOT_BECOME_PATH)) {
            return;
        }
        Block block = groundState.getBlock();
        boolean tracked = (erosion.grassEnabled && (groundState.is(Blocks.GRASS_BLOCK) || groundState.is(TRMTBlocks.ERODED_GRASS_BLOCK.get())))
                || (erosion.dirtEnabled && (groundState.is(Blocks.DIRT) || groundState.is(TRMTBlocks.ERODED_DIRT.get()) || groundState.is(TRMTBlocks.ERODED_COARSE_DIRT.get())))
                || (erosion.sandEnabled && (groundState.is(Blocks.SAND) || groundState.is(TRMTBlocks.ERODED_SAND.get())))
                || (erosion.leavesEnabled && BlockThresholds.isLeaves(block))
                || (erosion.snowEnabled && groundState.is(Blocks.SNOW_BLOCK));
        if (!tracked || BlockThresholds.isPermanentStage(groundState)) {
            return;
        }

        manager.onStep(groundPos, block, mult, gameTime);
        tryTransform(level, manager, groundPos);
        manager.broadcastEntryUpdate(groundPos, block);

        if (groundState.is(Blocks.SNOW_BLOCK)) {
            spreadSnow(level, manager, groundPos, Blocks.SNOW_BLOCK, entity.getDirection(), mult, gameTime, entity, canModify);
        }
    }

    private static void spreadSnow(ServerLevel level, ErosionMapManager manager, BlockPos origin,
                                   Block kind, Direction facing, float mult, long gameTime,
                                   Entity walker, Predicate<BlockPos> canModify) {
        stepSnowAdjacent(level, manager, origin.relative(facing), kind, 0.2f * mult, gameTime, walker, canModify);
        stepSnowAdjacent(level, manager, origin.relative(facing.getCounterClockWise()), kind, 0.5f * mult, gameTime, walker, canModify);
        stepSnowAdjacent(level, manager, origin.relative(facing.getClockWise()), kind, 0.5f * mult, gameTime, walker, canModify);
    }

    private static void stepSnowAdjacent(ServerLevel level, ErosionMapManager manager, BlockPos pos,
                                         Block kind, float amount, long gameTime,
                                         Entity walker, Predicate<BlockPos> canModify) {
        if (!level.isLoaded(pos) || !canModify.test(pos)) {
            return;
        }
        BlockState adjState = level.getBlockState(pos);
        if (!adjState.is(kind)) {
            return;
        }
        manager.onStep(pos, kind, amount, gameTime);
        if (kind == Blocks.SNOW) {
            tryReduceSnow(level, manager, pos, adjState, walker);
        } else {
            tryTransform(level, manager, pos);
        }
        manager.broadcastEntryUpdate(pos, kind);
    }

    private static ErosionEntry entryAt(ErosionMapManager manager, BlockPos pos) {
        ChunkErosionMap chunkMap = manager.getChunkMap(new ChunkPos(pos));
        return chunkMap == null ? null : chunkMap.getEntry(pos);
    }

    private static boolean shouldDrop(float chance) {
        return chance >= 1.0f || (chance > 0.0f && ThreadLocalRandom.current().nextFloat() < chance);
    }

    private static void tryBreakVegetation(ServerLevel level, ErosionMapManager manager,
                                           BlockPos pos, BlockState state, Block shortGrass) {
        ErosionEntry entry = entryAt(manager, pos);
        if (entry == null || entry.getWalkedOnCount() < entry.getThreshold()) {
            return;
        }
        if (state.getBlock() instanceof DoublePlantBlock
                && state.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.LOWER) {
            BlockPos upper = pos.above();
            if (level.getBlockState(upper).is(state.getBlock())) {
                level.removeBlock(upper, false);
            }
            if (state.is(Blocks.TALL_GRASS)) {
                level.setBlock(pos, shortGrass.defaultBlockState(), Block.UPDATE_ALL);
                manager.removeEntry(pos);
                return;
            }
        }
        level.destroyBlock(pos, shouldDrop(TRMTConfig.get().erosionThresholds.vegetation.dropChance));
        manager.removeEntry(pos);
    }

    private static void tryReduceSnow(ServerLevel level, ErosionMapManager manager,
                                      BlockPos pos, BlockState state, Entity breaker) {
        ErosionEntry entry = entryAt(manager, pos);
        if (entry == null || entry.getWalkedOnCount() < entry.getThreshold()) {
            return;
        }
        int layers = state.getValue(SnowLayerBlock.LAYERS);
        if (layers > 1) {
            level.setBlock(pos, state.setValue(SnowLayerBlock.LAYERS, layers - 1), Block.UPDATE_ALL);
        } else {
            level.destroyBlock(pos, shouldDrop(TRMTConfig.get().erosionThresholds.snow.dropChance), breaker);
        }
        manager.removeEntry(pos);
    }

    private static void tryTransform(ServerLevel level, ErosionMapManager manager, BlockPos pos) {
        ErosionEntry entry = entryAt(manager, pos);
        if (entry == null || entry.getWalkedOnCount() < entry.getThreshold()) {
            return;
        }
        BlockState state = level.getBlockState(pos);
        if (state.is(Blocks.SNOW_BLOCK)) {
            level.setBlock(pos, Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, 7), Block.UPDATE_ALL);
            manager.removeEntry(pos);
            return;
        }
        if (state.is(Blocks.SAND)) {
            if (!BlockThresholds.canSandErodeFurther(level, pos)) {
                return;
            }
            Direction facing = Direction.from2DDataValue(BlockThresholds.posRotation(pos));
            level.setBlock(pos, TRMTBlocks.ERODED_SAND.get().defaultBlockState()
                    .setValue(ErodedSandBlock.FACING, facing)
                    .setValue(ErodedSandBlock.STAGE, 0), Block.UPDATE_ALL);
            manager.removeEntry(pos);
            manager.writeCooldownEntry(pos, TRMTBlocks.ERODED_SAND.get(), level.getGameTime());
            return;
        }
        if (state.is(TRMTBlocks.ERODED_SAND.get())) {
            if (!BlockThresholds.canSandErodeFurther(level, pos)) {
                return;
            }
            int stage = state.getValue(ErodedSandBlock.STAGE);
            if (stage < 4) {
                level.setBlock(pos, state.setValue(ErodedSandBlock.STAGE, stage + 1), Block.UPDATE_ALL);
            }
            manager.removeEntry(pos);
            manager.writeCooldownEntry(pos, TRMTBlocks.ERODED_SAND.get(), level.getGameTime());
            return;
        }
        if (BlockThresholds.isLeaves(state.getBlock())) {
            level.destroyBlock(pos, shouldDrop(TRMTConfig.get().erosionThresholds.leaves.dropChance));
            manager.removeEntry(pos);
            return;
        }
        if (state.is(Blocks.GRASS_BLOCK)) {
            if (level.getBlockState(pos.above()).is(Blocks.WATER)) {
                return;
            }
            Direction facing = Direction.from2DDataValue(BlockThresholds.posRotation(pos));
            level.setBlock(pos, TRMTBlocks.ERODED_GRASS_BLOCK.get().defaultBlockState()
                    .setValue(ErodedGrassBlock.FACING, facing)
                    .setValue(ErodedGrassBlock.STAGE, 0)
                    .setValue(ErodedGrassBlock.SNOWY, ErodedGrassBlock.snowyAt(level, pos)), Block.UPDATE_ALL);
            manager.removeEntry(pos);
            manager.writeCooldownEntry(pos, TRMTBlocks.ERODED_GRASS_BLOCK.get(), level.getGameTime());
            return;
        }
        if (state.is(TRMTBlocks.ERODED_GRASS_BLOCK.get())) {
            if (level.getBlockState(pos.above()).is(Blocks.WATER)) {
                return;
            }
            Direction facing = state.getValue(ErodedGrassBlock.FACING);
            int stage = state.getValue(ErodedGrassBlock.STAGE);
            if (stage < 4) {
                level.setBlock(pos, state.setValue(ErodedGrassBlock.STAGE, stage + 1), Block.UPDATE_ALL);
                manager.removeEntry(pos);
                manager.writeCooldownEntry(pos, TRMTBlocks.ERODED_GRASS_BLOCK.get(), level.getGameTime());
                return;
            }
            level.setBlock(pos, TRMTBlocks.ERODED_DIRT.get().defaultBlockState()
                    .setValue(ErodedDirtBlock.FACING, facing), Block.UPDATE_ALL);
            manager.removeEntry(pos);
            manager.writeCooldownEntry(pos, TRMTBlocks.ERODED_DIRT.get(), level.getGameTime());
            return;
        }
        if (state.is(TRMTBlocks.ERODED_DIRT.get())) {
            if (level.getBlockState(pos.above()).is(Blocks.WATER)) {
                return;
            }
            Direction facing = state.getValue(ErodedDirtBlock.FACING);
            int stage = state.getValue(ErodedDirtBlock.STAGE);
            if (stage < 3) {
                level.setBlock(pos, state.setValue(ErodedDirtBlock.STAGE, stage + 1), Block.UPDATE_ALL);
                manager.removeEntry(pos);
                manager.writeCooldownEntry(pos, TRMTBlocks.ERODED_DIRT.get(), level.getGameTime());
                return;
            }
            level.setBlock(pos, TRMTBlocks.ERODED_COARSE_DIRT.get().defaultBlockState()
                    .setValue(ErodedDirtBlock.FACING, facing)
                    .setValue(ErodedDirtBlock.FROM_DIRT, state.getValue(ErodedDirtBlock.FROM_DIRT)), Block.UPDATE_ALL);
            manager.removeEntry(pos);
            manager.writeCooldownEntry(pos, TRMTBlocks.ERODED_COARSE_DIRT.get(), level.getGameTime());
            return;
        }
        if (!state.is(Blocks.DIRT) || level.getBlockState(pos.above()).is(Blocks.WATER)) {
            return;
        }
        Direction facing = Direction.from2DDataValue(BlockThresholds.posRotation(pos));
        level.setBlock(pos, TRMTBlocks.ERODED_DIRT.get().defaultBlockState()
                .setValue(ErodedDirtBlock.FACING, facing)
                .setValue(ErodedDirtBlock.STAGE, 1)
                .setValue(ErodedDirtBlock.FROM_DIRT, true), Block.UPDATE_ALL);
        manager.removeEntry(pos);
        manager.writeCooldownEntry(pos, TRMTBlocks.ERODED_DIRT.get(), level.getGameTime());
    }

    public static void clearEntity(LivingEntity entity) {
        ENTITY_STATES.remove(entity);
        EROSION_STATES.remove(entity);
    }

    public static void unloadLevel(LevelAccessor accessor) {
        ENTITY_STATES.entrySet().removeIf(entry -> entry.getKey().level() == accessor || entry.getKey().isRemoved());
        EROSION_STATES.entrySet().removeIf(entry -> entry.getKey().level() == accessor || entry.getKey().isRemoved());
    }

    public static void clearAll() {
        ENTITY_STATES.clear();
        EROSION_STATES.clear();
    }
}
