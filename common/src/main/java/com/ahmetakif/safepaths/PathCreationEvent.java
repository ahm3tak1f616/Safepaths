package com.ahmetakif.safepaths;

import com.ahmetakif.safepaths.compat.MineColoniesProtection;
import com.ahmetakif.safepaths.compat.TRMTCompat;
import com.ahmetakif.safepaths.config.PathConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.RedstoneWallTorchBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.TripWireHookBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

public class PathCreationEvent {
    public static final TagKey<Block> PATHABLE_BLOCKS = BlockTags.create(PathPlatform.id("safepaths", "can_become_path"));
    public static final TagKey<Block> CANNOT_BECOME_PATH = BlockTags.create(PathPlatform.id("safepaths", "cannot_become_path"));
    public static final TagKey<Block> PATH_BLOCKS = BlockTags.create(PathPlatform.id("safepaths", "is_path"));
    public static final TagKey<EntityType<?>> PATH_CREATORS = TagKey.create(Registries.ENTITY_TYPE, PathPlatform.id("safepaths", "path_creators"));
    public static final TagKey<EntityType<?>> PATH_BLOCKED = TagKey.create(Registries.ENTITY_TYPE, PathPlatform.id("safepaths", "path_blocked"));
    public static final TagKey<EntityType<?>> NO_SPEED_BOOST = TagKey.create(Registries.ENTITY_TYPE, PathPlatform.id("safepaths", "no_speed_boost"));

    private static final boolean MINECOLONIES_LOADED = PathPlatform.isModLoaded("minecolonies");
    private static final boolean TRMT_LOADED = detectTrmt();
    private static final Map<Entity, BlockPos> LAST_POSITIONS = new WeakHashMap<>();
    private static final ThreadLocal<BlockPos.MutableBlockPos> CHECK_POS = ThreadLocal.withInitial(BlockPos.MutableBlockPos::new);

    private static boolean detectTrmt() {
        if (!PathPlatform.isModLoaded("trmt")) {
            return false;
        }
        ClassLoader loader = PathCreationEvent.class.getClassLoader();
        try {
            Class.forName("milkucha.trmt.path.PathSpeedBuff", false, loader);
            Class.forName("milkucha.trmt.path.PathDetector", false, loader);
            Class.forName("milkucha.trmt.erosion.ErosionMapManager", false, loader);
            return true;
        } catch (ClassNotFoundException | LinkageError ignored) {
            return false;
        }
    }

    public static boolean isTrmtLoaded() {
        return TRMT_LOADED;
    }

    static boolean isPositiveRoadBlock(ServerLevel level, BlockPos pos, BlockState state) {
        return PathRuleCache.isPathBlock(state) && PathRuleCache.knownRoadSpeedMultiplier(level, pos, state) > 0.0;
    }

    private record RevertEntry(BlockPos pos, BlockState state) {}

    static boolean canRemainAt(ServerLevel level, BlockPos pos, BlockState state) {
        return state.canSurvive(level, pos) && (!(state.getBlock() instanceof FallingBlock)
                || !FallingBlock.isFree(level.getBlockState(pos.below())));
    }

    static boolean canReplaceAt(ServerLevel level, BlockPos pos, BlockState currentState, BlockState nextState) {
        return canRemainAt(level, pos, nextState)
                && canTrampleUnder(level, pos)
                && !hasSideAttachment(level, pos, currentState, nextState);
    }

    private static boolean canTrampleUnder(ServerLevel level, BlockPos pos) {
        BlockPos.MutableBlockPos abovePos = CHECK_POS.get().setWithOffset(pos, Direction.UP);
        BlockState above = level.getBlockState(abovePos);
        if (above.isAir()) {
            return true;
        }
        if (!above.getFluidState().isEmpty() || PathConversionRule.isProtectedSource(above)) {
            return false;
        }
        Block block = above.getBlock();
        if (block instanceof SnowLayerBlock) {
            return above.getValue(SnowLayerBlock.LAYERS) == 1;
        }
        if (above.canBeReplaced() || block instanceof FenceGateBlock) {
            return true;
        }
        return block instanceof BushBlock
                && !above.is(BlockTags.SAPLINGS)
                && !above.is(BlockTags.CROPS)
                && !(block instanceof SaplingBlock)
                && !(block instanceof CropBlock)
                && !(block instanceof SweetBerryBushBlock)
                && !(block instanceof NetherWartBlock)
                && above.getCollisionShape(level, abovePos).isEmpty();
    }

    private static boolean hasSideAttachment(ServerLevel level, BlockPos pos, BlockState currentState, BlockState nextState) {
        BlockPos.MutableBlockPos neighborPos = CHECK_POS.get();
        for (Direction side : Direction.Plane.HORIZONTAL) {
            if (!currentState.isFaceSturdy(level, pos, side) || nextState.isFaceSturdy(level, pos, side)) {
                continue;
            }
            neighborPos.setWithOffset(pos, side);
            if (!level.isLoaded(neighborPos)) {
                continue;
            }
            BlockState neighbor = level.getBlockState(neighborPos);
            if (neighbor.isAir() || neighbor.isCollisionShapeFullBlock(level, neighborPos)) {
                continue;
            }
            if (isAttachedToSide(neighbor, side)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isAttachedToSide(BlockState state, Direction side) {
        Block block = state.getBlock();
        if (block instanceof LadderBlock) {
            return state.getValue(LadderBlock.FACING) == side;
        }
        if (block instanceof WallTorchBlock) {
            return state.getValue(WallTorchBlock.FACING) == side;
        }
        if (block instanceof RedstoneWallTorchBlock) {
            return state.getValue(RedstoneWallTorchBlock.FACING) == side;
        }
        if (block instanceof TripWireHookBlock) {
            return state.getValue(TripWireHookBlock.FACING) == side;
        }
        if (block instanceof FaceAttachedHorizontalDirectionalBlock) {
            return state.getValue(FaceAttachedHorizontalDirectionalBlock.FACE) == AttachFace.WALL
                    && state.getValue(FaceAttachedHorizontalDirectionalBlock.FACING) == side;
        }
        return false;
    }

    public static boolean isPathBlock(BlockState state) {
        return PathRuleCache.isPathBlock(state);
    }

    public static boolean isPathable(BlockState state) {
        return PathRuleCache.isPathable(state);
    }

    public static BlockState determinePathState(BlockState originalState) {
        return PathRuleCache.determinePathState(originalState);
    }

    public static boolean isProtectedFromPathing(BlockState state) {
        return PathConversionRule.isProtectedSource(state) || isPathBlock(state);
    }

    public static double speedMultiplier(ServerLevel level, BlockPos pos, BlockState state) {
        if (!TRMT_LOADED) {
            return PathRuleCache.speedMultiplier(level, pos, state);
        }
        if (!PathConfig.ENABLE_SPEED_BOOST.get()) {
            return 0.0;
        }
        boolean spRoad = PathRuleCache.isPathBlock(state);
        double spSpeed = spRoad ? PathRuleCache.knownRoadSpeedMultiplier(level, pos, state) : 0.0;
        if (spRoad && spSpeed == 0.0 && PathRuleCache.isSpeedOnly(state.getBlock()) && TRMTCompat.isErodedBlock(state)) {
            return 0.0;
        }
        return Math.max(spSpeed, TRMTCompat.inspectAt(level, pos, state, (p, s) -> isPositiveRoadBlock(level, p, s)).speed());
    }

    private static boolean canCreatePath(LivingEntity livingEntity) {
        if (livingEntity instanceof Player player) {
            return !player.isSpectator();
        }
        EntityType<?> type = livingEntity.getType();
        return !type.is(PATH_BLOCKED) && type.is(PATH_CREATORS);
    }

    static boolean canPlayerConstructPath(Player player) {
        if (PathConfig.SNEAK_PREVENTS_PATH_CREATION.get() && player.isShiftKeyDown()) {
            return false;
        }
        return PathConfig.CREATIVE_PLAYERS_CREATE_PATHS.get() || !player.isCreative();
    }

    public static void tickEntity(LivingEntity livingEntity) {
        if (livingEntity.level().isClientSide) {
            return;
        }

        if (!livingEntity.isAlive() || livingEntity.isRemoved()) {
            LAST_POSITIONS.remove(livingEntity);
            PathSpeedTracker.clearEntity(livingEntity);
            return;
        }

        Level level = livingEntity.level();
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }

        BlockPos posBelow = livingEntity.getOnPos();
        BlockState stateBelow = level.getBlockState(posBelow);
        long currentTick = level.getGameTime();

        PathSpeedTracker.sync(livingEntity, serverLevel, posBelow, stateBelow, currentTick);
        if (TRMT_LOADED) {
            if (!(livingEntity instanceof Player) && canCreatePath(livingEntity)) {
                TRMTCompat.stepEntity(livingEntity, serverLevel,
                        PathPlatform.hasMobEffect(livingEntity, PathPlatform.TRMT_LIGHTNESS_ID),
                        PathPlatform.shortGrassBlock(),
                        pos -> canTrample(serverLevel, pos, livingEntity));
            }
            return;
        }

        if (!canCreatePath(livingEntity) || !livingEntity.onGround()
                || (livingEntity instanceof Player player && player.getAbilities().flying)) {
            return;
        }

        PathMemorySavedData memory = PathMemorySavedData.get(serverLevel);

        if (isPathBlock(stateBelow)) {
            PathMemorySavedData.PathData existingDecay = memory.getPath(posBelow);
            if (existingDecay != null && !stateBelow.is(existingDecay.targetPathBlock)) {
                memory.clearAt(posBelow);
            } else if (existingDecay != null && currentTick - existingDecay.lastTime >= 20
                    && canTrample(serverLevel, posBelow, livingEntity)) {
                existingDecay.lastTime = currentTick;
                recordCreator(serverLevel, posBelow, livingEntity, existingDecay);
                memory.setDirty();
            }
        }

        BlockPos lastPos = LAST_POSITIONS.get(livingEntity);
        if (lastPos == null || !lastPos.equals(posBelow)) {
            LAST_POSITIONS.put(livingEntity, posBelow);

            if (isProtectedFromPathing(stateBelow) || !PathConfig.ENABLE_PATH_CREATION.get()
                    || (livingEntity instanceof Player player && !canPlayerConstructPath(player))) {
                return;
            }

            if (isPathable(stateBelow) && canTrample(serverLevel, posBelow, livingEntity)) {
                handleTrample(serverLevel, memory, posBelow, stateBelow, currentTick, livingEntity);
            }
        }
    }

    static boolean canTrample(ServerLevel level, BlockPos pos, LivingEntity actor) {
        return !MINECOLONIES_LOADED || MineColoniesProtection.canTrample(level, pos, actor);
    }

    private static void recordCreator(ServerLevel level, BlockPos pos, LivingEntity actor, PathMemorySavedData.PathData data) {
        data.creatorId = actor instanceof Player ? actor.getUUID() : null;
        data.colonyId = MINECOLONIES_LOADED ? MineColoniesProtection.colonyId(level, pos) : 0;
    }

    private static void handleTrample(ServerLevel level, PathMemorySavedData memory, BlockPos posBelow, BlockState stateBelow, long currentTick, LivingEntity actor) {
        BlockState pathState = determinePathState(stateBelow);
        if (pathState == null || !PathConversionRule.isSafeRoad(pathState)
                || !canReplaceAt(level, posBelow, stateBelow, pathState)) {
            return;
        }

        PathMemorySavedData.TrampleData progress = memory.getTrample(posBelow);
        int steps = 1;
        long firstTime = currentTick;

        if (progress != null && currentTick - progress.firstTime <= PathConfig.CONSTRUCTION_TIME.get()) {
            steps = progress.count + 1;
            firstTime = progress.firstTime;
        }

        if (steps >= PathConfig.REQUIRED_PASSES.get()) {
            if (level.setBlockAndUpdate(posBelow, pathState)) {
                PathMemorySavedData.PathData path = new PathMemorySavedData.PathData(stateBelow, pathState.getBlock(), currentTick);
                recordCreator(level, posBelow, actor, path);
                memory.putPath(posBelow, path);
                memory.removeTrample(posBelow);
            }
        } else {
            memory.putTrample(posBelow, new PathMemorySavedData.TrampleData(steps, firstTime));
        }
    }

    public static void tickLevel(ServerLevel serverLevel) {
        if (TRMT_LOADED) {
            PathSpeedTracker.reconcilePlayers(serverLevel);
            return;
        }
        long currentTick = serverLevel.getGameTime();
        if (currentTick % 20 != 0) {
            return;
        }

        PathMemorySavedData memory = PathMemorySavedData.get(serverLevel);
        int constructionTime = PathConfig.CONSTRUCTION_TIME.get();
        int decayTime = PathConfig.DECAY_TIME.get();
        boolean decayEnabled = PathConfig.ENABLE_PATH_DECAY.get();
        Set<Block> speedOnly = PathRuleCache.speedOnlyBlocks();

        memory.removeTrampleIf(entry -> currentTick - entry.getValue().firstTime > constructionTime);

        List<RevertEntry> toRevert = new ArrayList<>();
        memory.removeLoadedPathsIf(serverLevel, (pos, data, chunk) -> {
            if (serverLevel.isOutsideBuildHeight(pos)) {
                return false;
            }

            BlockState currentState = chunk.getBlockState(pos);
            if (!currentState.is(data.targetPathBlock) || currentState.hasBlockEntity()
                    || currentState.is(CANNOT_BECOME_PATH) || speedOnly.contains(currentState.getBlock())) {
                return true;
            }

            if (decayEnabled && currentTick - data.lastTime > decayTime) {
                if (MINECOLONIES_LOADED && !MineColoniesProtection.canDecay(serverLevel, pos, data)) {
                    return false;
                }
                BlockState restoreState = data.originalState;
                if (restoreState == null || restoreState.isAir()) {
                    restoreState = Blocks.DIRT.defaultBlockState();
                }
                if (!canReplaceAt(serverLevel, pos, currentState, restoreState)) {
                    return false;
                }
                toRevert.add(new RevertEntry(pos, restoreState));
                return true;
            }

            return false;
        });

        for (RevertEntry entry : toRevert) {
            serverLevel.setBlockAndUpdate(entry.pos(), entry.state());
        }
    }

    public static void clearPositions(ServerLevel level, Iterable<BlockPos> positions) {
        PathMemorySavedData memory = TRMT_LOADED ? PathMemorySavedData.getIfPresent(level) : PathMemorySavedData.get(level);
        if (memory == null) {
            return;
        }
        for (BlockPos pos : positions) {
            memory.clearAt(pos);
        }
    }

    public static void handlePiston(ServerLevel level, BlockPos pistonPos, Direction direction, boolean extending, PistonStructureResolver resolver) {
        if (resolver == null || !resolver.resolve()) {
            return;
        }
        PathMemorySavedData memory = TRMT_LOADED ? PathMemorySavedData.getIfPresent(level) : PathMemorySavedData.get(level);
        if (memory == null) {
            return;
        }
        memory.clearAt(pistonPos);
        memory.clearAt(pistonPos.relative(direction));
        Direction movement = extending ? direction : direction.getOpposite();
        for (BlockPos moved : resolver.getToPush()) {
            memory.clearAt(moved);
            memory.clearAt(moved.relative(movement));
        }
        for (BlockPos destroyed : resolver.getToDestroy()) {
            memory.clearAt(destroyed);
        }
    }

    public static void invalidateCache() {
        PathRuleCache.invalidate();
    }

    public static void unloadLevel(LevelAccessor accessor) {
        if (!accessor.isClientSide()) {
            LAST_POSITIONS.entrySet().removeIf(entry -> entry.getKey().level() == accessor || entry.getKey().isRemoved());
            PathSpeedTracker.unloadLevel(accessor);
        }
    }

    public static void stopServer() {
        LAST_POSITIONS.clear();
        PathSpeedTracker.clearAll();
        PathRuleCache.invalidate();
    }
}
