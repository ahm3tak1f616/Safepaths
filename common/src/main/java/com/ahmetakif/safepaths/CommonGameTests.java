package com.ahmetakif.safepaths;

import com.ahmetakif.safepaths.compat.TRMTCompatTestSuite;
import com.ahmetakif.safepaths.config.PathConfig;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.RedstoneWallTorchBlock;
import net.minecraft.world.level.block.SeaPickleBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TripWireHookBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

final class CommonGameTests {
    interface Adapter {
        Block shortGrass();
        void tickPlayerEvent(Player player);
        void firePistonEvent(ServerLevel level, BlockPos pos, Direction direction, boolean extend);
        CompoundTag save(PathMemorySavedData data, ServerLevel level);
        PathMemorySavedData load(CompoundTag tag, ServerLevel level);
        void checkMineColoniesPermissions(GameTestHelper helper);
    }

    private static final BlockPos FLOOR = new BlockPos(2, 0, 2);
    private static final BlockPos DECAY_ROAD = new BlockPos(2, 2, 2);

    private CommonGameTests() {}

    static Collection<TestFunction> generate(Adapter adapter) {
        if (PathCreationEvent.isTrmtLoaded()) {
            return TRMTCompatTestSuite.generate(new TRMTCompatTestSuite.TestHooks() {
                @Override
                public void tickEntity(net.minecraft.world.entity.LivingEntity entity) {
                    PathCreationEvent.tickEntity(entity);
                }

                @Override
                public void firePiston(ServerLevel level, BlockPos pos, Direction direction, boolean extend) {
                    adapter.firePistonEvent(level, pos, direction, extend);
                }

                @Override
                public net.minecraft.world.entity.ai.attributes.AttributeModifier speedModifier(
                        net.minecraft.world.entity.ai.attributes.AttributeInstance attribute) {
                    return PathPlatform.speedModifier(attribute);
                }

                @Override
                public net.minecraft.world.entity.ai.attributes.AttributeModifier trmtModifier(
                        net.minecraft.world.entity.ai.attributes.AttributeInstance attribute) {
                    return PathPlatform.trmtSpeedModifier(attribute);
                }

                @Override
                public double amount(net.minecraft.world.entity.ai.attributes.AttributeModifier modifier) {
                    return PathPlatform.amount(modifier);
                }

                @Override
                public void addTrmtModifier(net.minecraft.world.entity.ai.attributes.AttributeInstance attribute, double multiplier) {
                    PathPlatform.addTrmtSpeedModifier(attribute, multiplier);
                }
            });
        }
        List<TestFunction> tests = new ArrayList<>();
        add(tests, "grassispathable", CommonGameTests::grassIsPathable);
        add(tests, "dirtpathispathblock", CommonGameTests::dirtPathIsPathBlock);
        add(tests, "farmlandcannotbecomepath", CommonGameTests::farmlandCannotBecomePath);
        add(tests, "pathmemorystoresandclears", CommonGameTests::pathMemoryStoresAndClears);
        add(tests, "tramplememorystoresandclears", CommonGameTests::trampleMemoryStoresAndClears);
        add(tests, "determinepathstatedefaultstodirtpath", CommonGameTests::determinePathStateDefaultsToDirtPath);
        add(tests, "moddedpathnamingheuristic", CommonGameTests::tagAndRuleBasedPathRecognition);
        add(tests, "selfmappedblockispathblock", CommonGameTests::selfMappedBlockIsPathBlock);
        add(tests, "sanddecaydoesnotleavehole", h -> assertUnsupportedDecayDeferred(h, Blocks.SAND, Blocks.AIR));
        add(tests, "redsanddecaydoesnotleavehole", h -> assertUnsupportedDecayDeferred(h, Blocks.RED_SAND, Blocks.AIR));
        add(tests, "legacygraveldecaydoesnotleavehole", h -> assertUnsupportedDecayDeferred(h, Blocks.GRAVEL, Blocks.AIR));
        add(tests, "sanddecayoverwaterdoesnotleavehole", h -> assertUnsupportedDecayDeferred(h, Blocks.SAND, Blocks.WATER));
        add(tests, "redsanddecayoverwaterdoesnotleavehole", h -> assertUnsupportedDecayDeferred(h, Blocks.RED_SAND, Blocks.WATER));
        add(tests, "legacygraveldecayoverwaterdoesnotleavehole", h -> assertUnsupportedDecayDeferred(h, Blocks.GRAVEL, Blocks.WATER));
        add(tests, "dirtpathoverwaterrestoresdirt", h -> assertTerrainRestored(h, Blocks.DIRT, Blocks.WATER));
        add(tests, "grasspathoverwaterrestoresgrass", h -> assertTerrainRestored(h, Blocks.GRASS_BLOCK, Blocks.WATER));
        add(tests, "sanddecayoverlavadoesnotleavehole", h -> assertUnsupportedDecayDeferred(h, Blocks.SAND, Blocks.LAVA));
        add(tests, "sanddecayoverreplaceableblockdoesnotleavehole", h -> assertUnsupportedDecayDeferred(h, Blocks.SAND, adapter.shortGrass()));
        add(tests, "sanddecayresumeswhensupportreturns", CommonGameTests::sandDecayResumesWhenSupportReturns);
        add(tests, "supportedsandstilldecays", h -> assertTerrainRestored(h, Blocks.SAND, Blocks.STONE));
        add(tests, "grassdecaydoesnotrequiresupport", h -> assertTerrainRestored(h, Blocks.GRASS_BLOCK, Blocks.AIR));
        add(tests, "conversionrejectsairandliquidtargets", CommonGameTests::conversionRejectsAirAndLiquidTargets);
        add(tests, "firstconversionwinswithoutunusedroadtargets", CommonGameTests::firstConversionWinsWithoutUnusedRoadTargets);
        add(tests, "explicitconversionsoverrideselfmappingineitherorder", CommonGameTests::explicitConversionsOverrideSelfMappingInEitherOrder);
        add(tests, "originalblockpropertiessurvivesaveload", h -> originalBlockPropertiesSurviveSaveLoad(h, adapter));
        add(tests, "legacypathmemorystillloads", h -> legacyPathMemoryStillLoads(h, adapter));
        add(tests, "staledecaydoesnotoverwritereplacementroad", CommonGameTests::staleDecayDoesNotOverwriteReplacementRoad);
        add(tests, "fallingconversiondoesnoterasegroundoverwater", h -> fallingConversionDoesNotEraseGroundOverWater(h, adapter));
        add(tests, "blockentitiescannotbetrampled", h -> blockEntitiesCannotBeTrampled(h, adapter));
        add(tests, "pistonclearswholemovedchain", h -> pistonClearsWholeMovedChain(h, adapter));
        add(tests, "colonypermissionsprotectterrain", h -> colonyPermissionsProtectTerrain(h, adapter));
        add(tests, "pathcreatorsurvivessaveload", h -> pathCreatorSurvivesSaveLoad(h, adapter));
        add(tests, "maintenanceskipsunloadedpathpositions", CommonGameTests::maintenanceSkipsUnloadedPathPositions);
        add(tests, "selfmappingprotectspreviouslytrackedroads", CommonGameTests::selfMappingProtectsPreviouslyTrackedRoads);
        add(tests, "stickypistonclearspulledsourceanddestination", h -> stickyPistonClearsPulledSourceAndDestination(h, adapter));
        add(tests, "loadedpathindexsurvivessaveload", h -> loadedPathIndexSurvivesSaveLoad(h, adapter));
        add(tests, "conversionspeedsyntaxisbackwardcompatible", CommonGameTests::conversionSpeedSyntaxIsBackwardCompatible);
        add(tests, "conversionvalidationexplainsprotectedblocks", CommonGameTests::conversionValidationExplainsProtectedBlocks);
        add(tests, "missingoptionalrulesremainconfigured", CommonGameTests::missingOptionalRulesRemainConfigured);
        add(tests, "sameroadkeepssourcespecificspeeds", CommonGameTests::sameRoadKeepsSourceSpecificSpeeds);
        add(tests, "permanentroadspeedoverridesincomingrules", CommonGameTests::permanentRoadSpeedOverridesIncomingRules);
        add(tests, "zeroroadspeedremovespreviousbonusimmediately", h -> zeroRoadSpeedRemovesPreviousBonusImmediately(h, adapter));
        add(tests, "creationtogglepreventsnewpasses", h -> creationTogglePreventsNewPasses(h, adapter));
        add(tests, "sneakingskipsconstructionbutrefreshesexistingroads", h -> sneakingSkipsConstructionButRefreshesExistingRoads(h, adapter));
        add(tests, "mudandmossactuallyformpaths", h -> mudAndMossActuallyFormPaths(h, adapter));
        add(tests, "decaytoggleretainsrecordsandresumesexpiredpaths", CommonGameTests::decayToggleRetainsRecordsAndResumesExpiredPaths);
        add(tests, "inspectcommandrequiresoperatorandskipsunloadedchunks", CommonGameTests::inspectCommandRequiresOperatorAndSkipsUnloadedChunks);
        add(tests, "creativemodetogglecontrolspathconstruction", h -> creativeModeToggleControlsPathConstruction(h, adapter));
        add(tests, "invalidrulesareskippedwithoutbreakingvalidrules", CommonGameTests::invalidRulesAreSkippedWithoutBreakingValidRules);
        add(tests, "tagcacheinvalidationrefreshespathchecks", CommonGameTests::tagCacheInvalidationRefreshesPathChecks);
        add(tests, "groundundersupportedblocksisnottrampled", h -> groundUnderSupportedBlocksIsNotTrampled(h, adapter));
        add(tests, "groundunderfoliageandfencegatesstillformspaths", h -> groundUnderFoliageAndFenceGatesStillFormsPaths(h, adapter));
        add(tests, "sideattachedblocksprotectsupportingledge", h -> sideAttachedBlocksProtectSupportingLedge(h, adapter));
        add(tests, "decaydefersunderbuiltstructuresoncustomroads", CommonGameTests::decayDefersUnderBuiltStructuresOnCustomRoads);
        return tests;
    }

    private static void add(List<TestFunction> tests, String name, Consumer<GameTestHelper> fn) {
        tests.add(new TestFunction("defaultBatch", "safepathsgametests." + name, "safepaths:platform", 100, 0L, true, fn));
    }

    private static Player createMockPlayer(GameTestHelper helper, GameType gameType) {
        return new Player(helper.getLevel(), BlockPos.ZERO, 0.0F, new GameProfile(UUID.randomUUID(), "test-mock-player")) {
            @Override
            public boolean isSpectator() {
                return gameType == GameType.SPECTATOR;
            }

            @Override
            public boolean isCreative() {
                return gameType.isCreative();
            }

            @Override
            public boolean isLocalPlayer() {
                return true;
            }
        };
    }

    private static Player stepOn(GameTestHelper helper, Adapter adapter, BlockPos pos) {
        return stepOn(helper, adapter, pos, GameType.CREATIVE);
    }

    private static Player stepOn(GameTestHelper helper, Adapter adapter, BlockPos pos, GameType gameType) {
        Player player = createMockPlayer(helper, gameType);
        BlockPos absolute = helper.absolutePos(pos);
        player.setPos(absolute.getX() + 0.5, absolute.getY() + 1, absolute.getZ() + 0.5);
        player.setOnGround(true);
        player.mainSupportingBlockPos = Optional.of(absolute);
        adapter.tickPlayerEvent(player);
        return player;
    }

    private static void grassIsPathable(GameTestHelper helper) {
        helper.assertTrue(
                Blocks.GRASS_BLOCK.defaultBlockState().is(PathCreationEvent.PATHABLE_BLOCKS),
                "Grass should be in #safepaths:can_become_path"
        );
        helper.succeed();
    }

    private static void dirtPathIsPathBlock(GameTestHelper helper) {
        helper.assertTrue(
                PathCreationEvent.isPathBlock(Blocks.DIRT_PATH.defaultBlockState()),
                "Dirt path should be recognized as a path block"
        );
        helper.succeed();
    }

    private static void farmlandCannotBecomePath(GameTestHelper helper) {
        BlockState farmland = Blocks.FARMLAND.defaultBlockState();
        helper.assertTrue(
                farmland.is(PathCreationEvent.CANNOT_BECOME_PATH) && PathCreationEvent.isProtectedFromPathing(farmland),
                "Farmland should be protected and in #safepaths:cannot_become_path"
        );
        helper.succeed();
    }

    private static void pathMemoryStoresAndClears(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        PathMemorySavedData memory = PathMemorySavedData.get(level);
        BlockPos absolute = helper.absolutePos(FLOOR);

        memory.putPath(absolute, new PathMemorySavedData.PathData(
                Blocks.GRASS_BLOCK.defaultBlockState(),
                Blocks.DIRT_PATH,
                level.getGameTime()
        ));
        helper.assertTrue(memory.getPath(absolute) != null, "Path memory should store an entry");

        memory.clearAt(absolute);
        helper.assertTrue(memory.getPath(absolute) == null, "Path memory should clear an entry");
        helper.succeed();
    }

    private static void trampleMemoryStoresAndClears(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        PathMemorySavedData memory = PathMemorySavedData.get(level);
        BlockPos absolute = helper.absolutePos(FLOOR);

        memory.putTrample(absolute, new PathMemorySavedData.TrampleData(1, level.getGameTime()));
        helper.assertTrue(memory.hasTrample(absolute), "Trample memory should store an entry");

        memory.removeTrample(absolute);
        helper.assertTrue(!memory.hasTrample(absolute), "Trample memory should clear an entry");
        helper.succeed();
    }

    private static void determinePathStateDefaultsToDirtPath(GameTestHelper helper) {
        BlockState grass = Blocks.GRASS_BLOCK.defaultBlockState();
        BlockState path = PathCreationEvent.determinePathState(grass);
        helper.assertTrue(
                path != null && path.is(Blocks.DIRT_PATH),
                "Grass should determine into dirt path"
        );
        helper.succeed();
    }

    private static void tagAndRuleBasedPathRecognition(GameTestHelper helper) {
        helper.assertTrue(PathCreationEvent.isPathBlock(Blocks.DIRT_PATH.defaultBlockState()),
                "Tagged path blocks must be recognized");
        BlockState redSandTarget = PathCreationEvent.determinePathState(Blocks.RED_SAND.defaultBlockState());
        helper.assertTrue(redSandTarget != null && redSandTarget.is(Blocks.DIRT_PATH),
                "Red sand must convert to dirt path through tags and default rules");
        helper.assertTrue(PathCreationEvent.determinePathState(Blocks.SANDSTONE.defaultBlockState()) == null,
                "Non-pathable blocks with soil substrings must not match by name heuristic");
        helper.assertTrue(PathCreationEvent.determinePathState(Blocks.SOUL_SOIL.defaultBlockState()) == null,
                "Untagged soul soil must not match by name heuristic");
        helper.succeed();
    }

    private static void selfMappedBlockIsPathBlock(GameTestHelper helper) {
        List<? extends String> previous = PathConfig.CUSTOM_CONVERSIONS.get();
        try {
            PathConfig.CUSTOM_CONVERSIONS.set(List.of("minecraft:gravel -> minecraft:gravel"));
            boolean recognized = PathCreationEvent.isPathBlock(Blocks.GRAVEL.defaultBlockState());
            helper.assertTrue(recognized, "Self-mapped gravel should be recognized as a path block");
            BlockState pathState = PathCreationEvent.determinePathState(Blocks.GRAVEL.defaultBlockState());
            helper.assertTrue(pathState == null, "Self-mapped gravel must not convert into another block");
        } finally {
            PathConfig.CUSTOM_CONVERSIONS.set(previous);
        }
        helper.succeed();
    }

    private static void createExpiredPath(GameTestHelper helper, Block original, Block below) {
        helper.setBlock(DECAY_ROAD.below(2), Blocks.DIRT);
        helper.setBlock(DECAY_ROAD.below(), below);
        helper.setBlock(DECAY_ROAD, Blocks.DIRT_PATH);
        PathMemorySavedData.get(helper.getLevel()).putPath(helper.absolutePos(DECAY_ROAD),
                new PathMemorySavedData.PathData(original.defaultBlockState(), Blocks.DIRT_PATH,
                        helper.getLevel().getGameTime() - PathConfig.DECAY_TIME.get() - 100));
    }

    private static void assertDecayDeferred(GameTestHelper helper, Block original) {
        helper.assertBlockPresent(Blocks.DIRT_PATH, DECAY_ROAD);
        PathMemorySavedData.PathData path = PathMemorySavedData.get(helper.getLevel()).getPath(helper.absolutePos(DECAY_ROAD));
        helper.assertTrue(path != null, "Deferred decay must retain its decay record");
        helper.assertTrue(path.originalState.is(original), "Deferred decay must preserve the original terrain");
    }

    private static void assertUnsupportedDecayDeferred(GameTestHelper helper, Block original, Block below) {
        createExpiredPath(helper, original, below);
        helper.runAfterDelay(60, () -> {
            assertDecayDeferred(helper, original);
            helper.assertBlockPresent(below, DECAY_ROAD.below());
            helper.succeed();
        });
    }

    private static void assertTerrainRestored(GameTestHelper helper, Block original, Block below) {
        createExpiredPath(helper, original, below);
        helper.runAfterDelay(60, () -> {
            helper.assertBlockPresent(original, DECAY_ROAD);
            helper.assertBlockPresent(below, DECAY_ROAD.below());
            helper.assertTrue(PathMemorySavedData.get(helper.getLevel()).getPath(helper.absolutePos(DECAY_ROAD)) == null,
                    "Successful restoration should clear the decay record");
            helper.succeed();
        });
    }

    private static void sandDecayResumesWhenSupportReturns(GameTestHelper helper) {
        createExpiredPath(helper, Blocks.SAND, Blocks.AIR);
        helper.runAfterDelay(40, () -> {
            assertDecayDeferred(helper, Blocks.SAND);
            helper.setBlock(DECAY_ROAD.below(), Blocks.STONE);
        });
        helper.runAfterDelay(80, () -> {
            helper.assertBlockPresent(Blocks.SAND, DECAY_ROAD);
            helper.assertTrue(PathMemorySavedData.get(helper.getLevel()).getPath(helper.absolutePos(DECAY_ROAD)) == null,
                    "Successful restoration should clear the decay record");
            helper.succeed();
        });
    }

    private static void conversionRejectsAirAndLiquidTargets(GameTestHelper helper) {
        List<? extends String> previous = PathConfig.CUSTOM_CONVERSIONS.get();
        try {
            for (String id : List.of("air", "cave_air", "void_air", "water", "lava")) {
                PathConfig.CUSTOM_CONVERSIONS.set(List.of("minecraft:dirt -> minecraft:" + id));
                BlockState result = PathCreationEvent.determinePathState(Blocks.DIRT.defaultBlockState());
                helper.assertTrue(result == null || (!result.isAir() && !result.liquid()),
                        "Unsafe conversion target must be rejected: " + id);
            }
        } finally {
            PathConfig.CUSTOM_CONVERSIONS.set(previous);
        }
        helper.succeed();
    }

    private static void firstConversionWinsWithoutUnusedRoadTargets(GameTestHelper helper) {
        List<? extends String> previous = PathConfig.CUSTOM_CONVERSIONS.get();
        try {
            PathConfig.CUSTOM_CONVERSIONS.set(List.of(
                    "minecraft:dirt -> minecraft:oak_planks", "minecraft:dirt -> minecraft:bricks"));
            helper.assertTrue(PathCreationEvent.determinePathState(Blocks.DIRT.defaultBlockState()).is(Blocks.OAK_PLANKS),
                    "The first explicit rule must take priority");
            helper.assertTrue(!PathCreationEvent.isPathBlock(Blocks.BRICKS.defaultBlockState()),
                    "Unused targets must not grant road speed or path protection");
        } finally {
            PathConfig.CUSTOM_CONVERSIONS.set(previous);
        }
        helper.succeed();
    }

    private static void explicitConversionsOverrideSelfMappingInEitherOrder(GameTestHelper helper) {
        List<? extends String> previous = PathConfig.CUSTOM_CONVERSIONS.get();
        try {
            for (List<String> rules : List.of(
                    List.of("minecraft:stone -> minecraft:stone", "minecraft:stone -> minecraft:bricks"),
                    List.of("minecraft:stone -> minecraft:bricks", "minecraft:stone -> minecraft:stone"))) {
                PathConfig.CUSTOM_CONVERSIONS.set(rules);
                helper.assertTrue(PathCreationEvent.determinePathState(Blocks.STONE.defaultBlockState()).is(Blocks.BRICKS),
                        "Explicit conversions must override self-mapping regardless of order");
            }
        } finally {
            PathConfig.CUSTOM_CONVERSIONS.set(previous);
        }
        helper.succeed();
    }

    private static void originalBlockPropertiesSurviveSaveLoad(GameTestHelper helper, Adapter adapter) {
        PathMemorySavedData original = new PathMemorySavedData();
        BlockState stairs = Blocks.OAK_STAIRS.defaultBlockState()
                .setValue(StairBlock.FACING, Direction.EAST).setValue(StairBlock.WATERLOGGED, true);
        original.putPath(FLOOR, new PathMemorySavedData.PathData(stairs, Blocks.DIRT_PATH, 12));
        CompoundTag saved = adapter.save(original, helper.getLevel());
        CompoundTag entry = saved.getList("paths", 10).getCompound(0);
        helper.assertTrue(!entry.contains("original") && !entry.contains("colony"),
                "Saved path entries must omit redundant legacy and zero-colony fields");
        PathMemorySavedData loaded = adapter.load(saved, helper.getLevel());
        helper.assertTrue(loaded.getPath(FLOOR).originalState.equals(stairs) && loaded.getPath(FLOOR).colonyId == 0,
                "Original block properties must survive a world restart");
        helper.succeed();
    }

    private static void legacyPathMemoryStillLoads(GameTestHelper helper, Adapter adapter) {
        PathMemorySavedData original = new PathMemorySavedData();
        original.putPath(FLOOR, new PathMemorySavedData.PathData(Blocks.SAND.defaultBlockState(), Blocks.DIRT_PATH, 12));
        CompoundTag saved = adapter.save(original, helper.getLevel());
        CompoundTag pathTag = saved.getList("paths", 10).getCompound(0);
        pathTag.remove("originalState");
        pathTag.putString("original", "minecraft:sand");
        PathMemorySavedData loaded = adapter.load(saved, helper.getLevel());
        helper.assertTrue(loaded.getPath(FLOOR).originalState.is(Blocks.SAND), "Existing world data must remain readable");
        helper.succeed();
    }

    private static void staleDecayDoesNotOverwriteReplacementRoad(GameTestHelper helper) {
        createExpiredPath(helper, Blocks.GRASS_BLOCK, Blocks.STONE);
        helper.setBlock(DECAY_ROAD, Blocks.GRAVEL);
        helper.runAfterDelay(60, () -> {
            helper.assertBlockPresent(Blocks.GRAVEL, DECAY_ROAD);
            helper.assertTrue(PathMemorySavedData.get(helper.getLevel()).getPath(helper.absolutePos(DECAY_ROAD)) == null,
                    "Replacement roads must invalidate old decay records");
            helper.succeed();
        });
    }

    private static void fallingConversionDoesNotEraseGroundOverWater(GameTestHelper helper, Adapter adapter) {
        List<? extends String> previous = PathConfig.CUSTOM_CONVERSIONS.get();
        int passes = PathConfig.REQUIRED_PASSES.get();
        try {
            PathConfig.CUSTOM_CONVERSIONS.set(List.of("minecraft:dirt -> minecraft:sand"));
            PathConfig.REQUIRED_PASSES.set(1);
            helper.setBlock(DECAY_ROAD.below(2), Blocks.DIRT);
            helper.setBlock(DECAY_ROAD.below(), Blocks.WATER);
            helper.setBlock(DECAY_ROAD, Blocks.DIRT);
            stepOn(helper, adapter, DECAY_ROAD);
        } finally {
            PathConfig.CUSTOM_CONVERSIONS.set(previous);
            PathConfig.REQUIRED_PASSES.set(passes);
        }
        helper.runAfterDelay(60, () -> {
            helper.assertBlockPresent(Blocks.DIRT, DECAY_ROAD);
            helper.succeed();
        });
    }

    private static void blockEntitiesCannotBeTrampled(GameTestHelper helper, Adapter adapter) {
        List<? extends String> previous = PathConfig.CUSTOM_CONVERSIONS.get();
        int passes = PathConfig.REQUIRED_PASSES.get();
        try {
            PathConfig.CUSTOM_CONVERSIONS.set(List.of("minecraft:chest -> minecraft:dirt_path"));
            PathConfig.REQUIRED_PASSES.set(1);
            helper.setBlock(DECAY_ROAD.below(), Blocks.STONE);
            helper.setBlock(DECAY_ROAD, Blocks.CHEST);
            stepOn(helper, adapter, DECAY_ROAD);
            helper.assertBlockPresent(Blocks.CHEST, DECAY_ROAD);
        } finally {
            PathConfig.CUSTOM_CONVERSIONS.set(previous);
            PathConfig.REQUIRED_PASSES.set(passes);
        }
        helper.succeed();
    }

    private static void pistonClearsWholeMovedChain(GameTestHelper helper, Adapter adapter) {
        BlockPos piston = new BlockPos(0, 2, 2);
        helper.setBlock(piston, Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST));
        PathMemorySavedData memory = PathMemorySavedData.get(helper.getLevel());
        for (int offset = 1; offset <= 3; offset++) {
            BlockPos road = piston.east(offset);
            helper.setBlock(road, Blocks.DIRT_PATH);
            memory.putPath(helper.absolutePos(road), new PathMemorySavedData.PathData(
                    Blocks.GRASS_BLOCK.defaultBlockState(), Blocks.DIRT_PATH, helper.getLevel().getGameTime()));
        }
        adapter.firePistonEvent(helper.getLevel(), helper.absolutePos(piston), Direction.EAST, true);
        for (int offset = 1; offset <= 3; offset++) {
            helper.assertTrue(memory.getPath(helper.absolutePos(piston.east(offset))) == null,
                    "Every moved block must lose stale decay data, including chain offset " + offset);
        }
        helper.succeed();
    }

    private static void colonyPermissionsProtectTerrain(GameTestHelper helper, Adapter adapter) {
        if (PathPlatform.isModLoaded("minecolonies")) {
            adapter.checkMineColoniesPermissions(helper);
        }
        helper.succeed();
    }

    private static void pathCreatorSurvivesSaveLoad(GameTestHelper helper, Adapter adapter) {
        PathMemorySavedData memory = new PathMemorySavedData();
        PathMemorySavedData.PathData path = new PathMemorySavedData.PathData(Blocks.DIRT.defaultBlockState(), Blocks.DIRT_PATH, 0);
        path.creatorId = UUID.randomUUID();
        path.colonyId = 42;
        memory.putPath(FLOOR, path);
        PathMemorySavedData loaded = adapter.load(adapter.save(memory, helper.getLevel()), helper.getLevel());
        helper.assertTrue(path.creatorId.equals(loaded.getPath(FLOOR).creatorId) && loaded.getPath(FLOOR).colonyId == 42,
                "Permission context must survive restarts");
        helper.succeed();
    }

    private static void maintenanceSkipsUnloadedPathPositions(GameTestHelper helper) {
        PathMemorySavedData memory = new PathMemorySavedData();
        BlockPos loaded = helper.absolutePos(FLOOR);
        BlockPos unloaded = loaded.offset(4096, 0, 4096);
        helper.assertTrue(!helper.getLevel().isLoaded(unloaded), "The distant chunk must start unloaded");
        memory.putPath(loaded, new PathMemorySavedData.PathData(Blocks.DIRT.defaultBlockState(), Blocks.DIRT_PATH, 0));
        memory.putPath(unloaded, new PathMemorySavedData.PathData(Blocks.SAND.defaultBlockState(), Blocks.DIRT_PATH, 0));
        AtomicInteger visited = new AtomicInteger();
        memory.removeLoadedPathsIf(helper.getLevel(), entry -> {
            visited.incrementAndGet();
            return true;
        });
        helper.assertTrue(visited.get() == 1, "Maintenance must only visit loaded path positions");
        helper.assertTrue(memory.getPath(loaded) == null && memory.getPath(unloaded) != null,
                "Unloaded paths must retain their data");
        helper.assertTrue(!helper.getLevel().isLoaded(unloaded), "Maintenance must not force-load chunks");
        memory.clearAt(unloaded);
        memory.removeLoadedPathsIf(helper.getLevel(), entry -> {
            helper.fail("Cleared records must not remain in the chunk index");
            return false;
        });
        helper.succeed();
    }

    private static void selfMappingProtectsPreviouslyTrackedRoads(GameTestHelper helper) {
        helper.setBlock(DECAY_ROAD.below(), Blocks.STONE);
        helper.setBlock(DECAY_ROAD, Blocks.GRAVEL);
        PathMemorySavedData memory = PathMemorySavedData.get(helper.getLevel());
        memory.putPath(helper.absolutePos(DECAY_ROAD), new PathMemorySavedData.PathData(
                Blocks.SAND.defaultBlockState(), Blocks.GRAVEL,
                helper.getLevel().getGameTime() - PathConfig.DECAY_TIME.get() - 100));
        helper.runAfterDelay(60, () -> {
            helper.assertBlockPresent(Blocks.GRAVEL, DECAY_ROAD);
            helper.assertTrue(memory.getPath(helper.absolutePos(DECAY_ROAD)) == null,
                    "Self-mapping must remove pre-existing decay tracking without changing the road");
            helper.succeed();
        });
    }

    private static void stickyPistonClearsPulledSourceAndDestination(GameTestHelper helper, Adapter adapter) {
        BlockPos piston = new BlockPos(0, 2, 2);
        helper.setBlock(piston, Blocks.STICKY_PISTON.defaultBlockState()
                .setValue(PistonBaseBlock.FACING, Direction.EAST).setValue(PistonBaseBlock.EXTENDED, true));
        helper.setBlock(piston.east(), Blocks.AIR);
        helper.setBlock(piston.east(2), Blocks.DIRT_PATH);
        PathMemorySavedData memory = PathMemorySavedData.get(helper.getLevel());
        for (int offset = 1; offset <= 2; offset++) {
            memory.putPath(helper.absolutePos(piston.east(offset)), new PathMemorySavedData.PathData(
                    Blocks.GRASS_BLOCK.defaultBlockState(), Blocks.DIRT_PATH, helper.getLevel().getGameTime()));
        }
        adapter.firePistonEvent(helper.getLevel(), helper.absolutePos(piston), Direction.EAST, false);
        helper.assertTrue(memory.getPath(helper.absolutePos(piston.east())) == null
                        && memory.getPath(helper.absolutePos(piston.east(2))) == null,
                "Sticky piston pulls must clear both the source and destination");
        helper.succeed();
    }

    private static void loadedPathIndexSurvivesSaveLoad(GameTestHelper helper, Adapter adapter) {
        PathMemorySavedData memory = new PathMemorySavedData();
        BlockPos pos = helper.absolutePos(FLOOR);
        memory.putPath(pos, new PathMemorySavedData.PathData(Blocks.DIRT.defaultBlockState(), Blocks.DIRT_PATH, 0));
        PathMemorySavedData loaded = adapter.load(adapter.save(memory, helper.getLevel()), helper.getLevel());
        AtomicInteger visited = new AtomicInteger();
        loaded.removeLoadedPathsIf(helper.getLevel(), entry -> {
            visited.incrementAndGet();
            return true;
        });
        helper.assertTrue(visited.get() == 1 && loaded.getPath(pos) == null,
                "Loaded path maintenance must still work after a world restart");
        helper.succeed();
    }

    private static void conversionSpeedSyntaxIsBackwardCompatible(GameTestHelper helper) {
        helper.assertTrue(PathConversionRule.parse("minecraft:dirt -> minecraft:dirt_path").speed() == null,
                "Existing rules must inherit the global bonus");
        PathConversionRule rule = PathConversionRule.parse("minecraft:dirt -> minecraft:dirt_path @ 0,125");
        helper.assertTrue(rule != null && rule.speed() == 0.125
                && PathConversionRule.parse(rule.serialize()).equals(rule), "Speed rules must round-trip without precision loss");
        for (String speed : List.of("NaN", "Infinity", "-0.1", "5.01", "", "0.2 @ 0.3")) {
            helper.assertTrue(PathConversionRule.parse("minecraft:dirt -> minecraft:dirt_path @ " + speed) == null,
                    "Invalid speed must be rejected: " + speed);
        }
        helper.succeed();
    }

    private static void conversionValidationExplainsProtectedBlocks(GameTestHelper helper) {
        helper.assertTrue("safepaths.gui.rule.unsafe_target".equals(PathConversionRule.parse("minecraft:dirt -> minecraft:chest").problem()),
                "Block-entity targets must have an explicit validation reason");
        helper.assertTrue("safepaths.gui.rule.protected_source".equals(PathConversionRule.parse("minecraft:chest -> minecraft:stone").problem()),
                "Inventories must never become paths");
        helper.assertTrue(PathConversionRule.parse("minecraft:farmland -> minecraft:dirt_path").problem() != null,
                "Farmland must stay protected");
        helper.succeed();
    }

    private static void missingOptionalRulesRemainConfigured(GameTestHelper helper) {
        List<? extends String> previous = PathConfig.CUSTOM_CONVERSIONS.get();
        try {
            String missing = "safepaths_absent:soil -> safepaths_absent:road @ 0.3";
            PathConfig.CUSTOM_CONVERSIONS.set(List.of(missing, "minecraft:stone -> minecraft:stone @ 0.4"));
            helper.assertTrue("safepaths.gui.rule.missing".equals(PathConversionRule.parse(missing).problem()),
                    "Missing optional blocks must be reported as inactive");
            helper.assertTrue(PathCreationEvent.isPathBlock(Blocks.STONE.defaultBlockState()), "Valid rules must still load");
            helper.assertTrue(PathConfig.CUSTOM_CONVERSIONS.get().contains(missing), "Cache refresh must not delete missing rules");
        } finally {
            PathConfig.CUSTOM_CONVERSIONS.set(previous);
        }
        helper.succeed();
    }

    private static void sameRoadKeepsSourceSpecificSpeeds(GameTestHelper helper) {
        List<? extends String> previous = PathConfig.CUSTOM_CONVERSIONS.get();
        boolean enabled = PathConfig.ENABLE_SPEED_BOOST.get();
        double global = PathConfig.SPEED_MULTIPLIER.get();
        ServerLevel level = helper.getLevel();
        PathMemorySavedData memory = PathMemorySavedData.get(level);
        BlockPos pos = helper.absolutePos(DECAY_ROAD);
        try {
            PathConfig.ENABLE_SPEED_BOOST.set(true);
            PathConfig.SPEED_MULTIPLIER.set(0.0);
            PathConfig.CUSTOM_CONVERSIONS.set(List.of("minecraft:dirt -> minecraft:stone @ 0.125", "minecraft:sand -> minecraft:stone @ 0.4"));
            helper.setBlock(DECAY_ROAD, Blocks.STONE);
            memory.putPath(pos, new PathMemorySavedData.PathData(Blocks.DIRT.defaultBlockState(), Blocks.STONE, level.getGameTime()));
            helper.assertTrue(PathCreationEvent.speedMultiplier(level, pos, level.getBlockState(pos)) == 0.125, "Dirt conversion must keep its bonus even with a zero global bonus");
            memory.putPath(pos, new PathMemorySavedData.PathData(Blocks.SAND.defaultBlockState(), Blocks.STONE, level.getGameTime()));
            helper.assertTrue(PathCreationEvent.speedMultiplier(level, pos, level.getBlockState(pos)) == 0.4, "Sand conversion must keep its distinct bonus");
            memory.clearAt(pos);
            helper.assertTrue(PathCreationEvent.speedMultiplier(level, pos, level.getBlockState(pos)) == 0.125, "Untracked roads must use the first matching target rule");
            PathConfig.CUSTOM_CONVERSIONS.set(List.of("minecraft:dirt -> minecraft:stone", "minecraft:sand -> minecraft:stone @ 0.4"));
            PathConfig.SPEED_MULTIPLIER.set(0.2);
            helper.assertTrue(PathCreationEvent.speedMultiplier(level, pos, level.getBlockState(pos)) == 0.2, "Rules without an override must inherit the global value");
        } finally {
            memory.clearAt(pos);
            PathConfig.CUSTOM_CONVERSIONS.set(previous);
            PathConfig.ENABLE_SPEED_BOOST.set(enabled);
            PathConfig.SPEED_MULTIPLIER.set(global);
        }
        helper.succeed();
    }

    private static void permanentRoadSpeedOverridesIncomingRules(GameTestHelper helper) {
        List<? extends String> previous = PathConfig.CUSTOM_CONVERSIONS.get();
        boolean enabled = PathConfig.ENABLE_SPEED_BOOST.get();
        BlockPos pos = helper.absolutePos(DECAY_ROAD);
        PathMemorySavedData memory = PathMemorySavedData.get(helper.getLevel());
        try {
            PathConfig.ENABLE_SPEED_BOOST.set(true);
            PathConfig.CUSTOM_CONVERSIONS.set(List.of("minecraft:dirt -> minecraft:stone @ 0.4", "minecraft:stone -> minecraft:stone @ 0.1"));
            helper.setBlock(DECAY_ROAD, Blocks.STONE);
            memory.putPath(pos, new PathMemorySavedData.PathData(Blocks.DIRT.defaultBlockState(), Blocks.STONE, helper.getLevel().getGameTime()));
            helper.assertTrue(PathCreationEvent.speedMultiplier(helper.getLevel(), pos, Blocks.STONE.defaultBlockState()) == 0.1,
                    "Explicit permanent-road speed must win for that material");
        } finally {
            memory.clearAt(pos);
            PathConfig.CUSTOM_CONVERSIONS.set(previous);
            PathConfig.ENABLE_SPEED_BOOST.set(enabled);
        }
        helper.succeed();
    }

    private static void zeroRoadSpeedRemovesPreviousBonusImmediately(GameTestHelper helper, Adapter adapter) {
        List<? extends String> previous = PathConfig.CUSTOM_CONVERSIONS.get();
        boolean enabled = PathConfig.ENABLE_SPEED_BOOST.get();
        try {
            PathConfig.ENABLE_SPEED_BOOST.set(true);
            PathConfig.CUSTOM_CONVERSIONS.set(List.of("minecraft:stone -> minecraft:stone @ 0.125", "minecraft:cobblestone -> minecraft:cobblestone @ 0"));
            helper.setBlock(DECAY_ROAD, Blocks.STONE);
            Player player = stepOn(helper, adapter, DECAY_ROAD);
            var attribute = player.getAttribute(Attributes.MOVEMENT_SPEED);
            helper.assertTrue(PathPlatform.speedModifier(attribute) != null && PathPlatform.amount(PathPlatform.speedModifier(attribute)) == 0.125,
                    "Walking on a configured road must apply the exact bonus");
            helper.setBlock(DECAY_ROAD, Blocks.COBBLESTONE);
            PathCreationEvent.tickEntity(player);
            helper.assertTrue(PathPlatform.speedModifier(attribute) == null, "A zero-bonus road must replace the previous road contact immediately");
            helper.setBlock(DECAY_ROAD, Blocks.STONE);
            PathCreationEvent.tickEntity(player);
            PathConfig.ENABLE_SPEED_BOOST.set(false);
            PathCreationEvent.tickEntity(player);
            helper.assertTrue(PathPlatform.speedModifier(attribute) == null, "The master toggle must also disable per-rule bonuses");
        } finally {
            PathConfig.CUSTOM_CONVERSIONS.set(previous);
            PathConfig.ENABLE_SPEED_BOOST.set(enabled);
        }
        helper.succeed();
    }

    private static void creationTogglePreventsNewPasses(GameTestHelper helper, Adapter adapter) {
        boolean creation = PathConfig.ENABLE_PATH_CREATION.get();
        PathMemorySavedData memory = PathMemorySavedData.get(helper.getLevel());
        BlockPos pos = helper.absolutePos(DECAY_ROAD);
        try {
            helper.setBlock(DECAY_ROAD.below(), Blocks.STONE);
            helper.setBlock(DECAY_ROAD, Blocks.DIRT);
            memory.clearAt(pos);
            PathConfig.ENABLE_PATH_CREATION.set(false);
            stepOn(helper, adapter, DECAY_ROAD);
            helper.assertTrue(!memory.hasTrample(pos), "Disabled creation must not add construction progress");
            helper.assertBlockPresent(Blocks.DIRT, DECAY_ROAD);
        } finally {
            PathConfig.ENABLE_PATH_CREATION.set(creation);
            memory.clearAt(pos);
        }
        helper.succeed();
    }

    private static void sneakingSkipsConstructionButRefreshesExistingRoads(GameTestHelper helper, Adapter adapter) {
        boolean sneak = PathConfig.SNEAK_PREVENTS_PATH_CREATION.get();
        boolean creation = PathConfig.ENABLE_PATH_CREATION.get();
        int required = PathConfig.REQUIRED_PASSES.get();
        PathMemorySavedData memory = PathMemorySavedData.get(helper.getLevel());
        BlockPos pos = helper.absolutePos(DECAY_ROAD);
        try {
            PathConfig.SNEAK_PREVENTS_PATH_CREATION.set(true);
            PathConfig.ENABLE_PATH_CREATION.set(true);
            PathConfig.REQUIRED_PASSES.set(20);
            helper.setBlock(DECAY_ROAD.below(), Blocks.STONE);
            helper.setBlock(DECAY_ROAD, Blocks.DIRT);
            memory.clearAt(pos);
            Player player = stepOn(helper, adapter, DECAY_ROAD);
            memory.clearAt(pos);
            player.setShiftKeyDown(true);
            BlockPos neighbor = pos.east();
            player.setPos(neighbor.getX() + 0.5, neighbor.getY() + 1, neighbor.getZ() + 0.5);
            player.mainSupportingBlockPos = Optional.of(neighbor);
            PathCreationEvent.tickEntity(player);
            player.setPos(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5);
            player.mainSupportingBlockPos = Optional.of(pos);
            PathCreationEvent.tickEntity(player);
            helper.assertTrue(!memory.hasTrample(pos), "Sneaking must not add passes after moving back to eligible terrain");
            helper.setBlock(DECAY_ROAD, Blocks.DIRT_PATH);
            PathMemorySavedData.PathData path = new PathMemorySavedData.PathData(Blocks.DIRT.defaultBlockState(), Blocks.DIRT_PATH, helper.getLevel().getGameTime() - 40);
            memory.putPath(pos, path);
            PathConfig.ENABLE_PATH_CREATION.set(false);
            PathCreationEvent.tickEntity(player);
            helper.assertTrue(path.lastTime == helper.getLevel().getGameTime(), "Sneaking with creation disabled must still refresh an existing road");
            helper.setBlock(DECAY_ROAD, Blocks.DIRT);
            memory.clearAt(pos);
            PathConfig.ENABLE_PATH_CREATION.set(true);
            PathConfig.SNEAK_PREVENTS_PATH_CREATION.set(false);
            player.mainSupportingBlockPos = Optional.of(neighbor);
            PathCreationEvent.tickEntity(player);
            player.mainSupportingBlockPos = Optional.of(pos);
            PathCreationEvent.tickEntity(player);
            helper.assertTrue(memory.hasTrample(pos), "The sneak option must be configurable independently");
        } finally {
            PathConfig.SNEAK_PREVENTS_PATH_CREATION.set(sneak);
            PathConfig.ENABLE_PATH_CREATION.set(creation);
            PathConfig.REQUIRED_PASSES.set(required);
            memory.clearAt(pos);
        }
        helper.succeed();
    }

    private static void mudAndMossActuallyFormPaths(GameTestHelper helper, Adapter adapter) {
        int required = PathConfig.REQUIRED_PASSES.get();
        boolean creation = PathConfig.ENABLE_PATH_CREATION.get();
        boolean sneak = PathConfig.SNEAK_PREVENTS_PATH_CREATION.get();
        BlockPos pos = helper.absolutePos(DECAY_ROAD);
        try {
            PathConfig.REQUIRED_PASSES.set(1);
            PathConfig.ENABLE_PATH_CREATION.set(true);
            PathConfig.SNEAK_PREVENTS_PATH_CREATION.set(false);
            helper.setBlock(DECAY_ROAD.below(), Blocks.STONE);
            for (Block block : List.of(Blocks.MUD, Blocks.MOSS_BLOCK)) {
                helper.setBlock(DECAY_ROAD, block);
                stepOn(helper, adapter, DECAY_ROAD);
                helper.assertBlockPresent(Blocks.DIRT_PATH, DECAY_ROAD);
                helper.assertTrue(PathMemorySavedData.get(helper.getLevel()).getPath(pos).originalState.is(block), "Original mud or moss must be retained for decay");
            }
        } finally {
            PathConfig.REQUIRED_PASSES.set(required);
            PathConfig.ENABLE_PATH_CREATION.set(creation);
            PathConfig.SNEAK_PREVENTS_PATH_CREATION.set(sneak);
            PathMemorySavedData.get(helper.getLevel()).clearAt(pos);
        }
        helper.succeed();
    }

    private static void decayToggleRetainsRecordsAndResumesExpiredPaths(GameTestHelper helper) {
        helper.succeedWhen(() -> {
            helper.assertTrue(helper.getLevel().getGameTime() % 20 == 0, "Wait for the maintenance tick");
            boolean decay = PathConfig.ENABLE_PATH_DECAY.get();
            try {
                createExpiredPath(helper, Blocks.DIRT, Blocks.STONE);
                PathConfig.ENABLE_PATH_DECAY.set(false);
                PathCreationEvent.tickLevel(helper.getLevel());
                assertDecayDeferred(helper, Blocks.DIRT);
                PathConfig.ENABLE_PATH_DECAY.set(true);
                PathCreationEvent.tickLevel(helper.getLevel());
                helper.assertBlockPresent(Blocks.DIRT, DECAY_ROAD);
                helper.assertTrue(PathMemorySavedData.get(helper.getLevel()).getPath(helper.absolutePos(DECAY_ROAD)) == null,
                        "Re-enabling decay must restore an expired path without losing its original terrain");
            } finally {
                PathConfig.ENABLE_PATH_DECAY.set(decay);
            }
        });
    }

    private static void inspectCommandRequiresOperatorAndSkipsUnloadedChunks(GameTestHelper helper) {
        var dispatcher = new CommandDispatcher<CommandSourceStack>();
        PathCommands.register(dispatcher);
        var source = helper.getLevel().getServer().createCommandSourceStack().withLevel(helper.getLevel());
        helper.assertTrue(!dispatcher.getRoot().getChild("safepaths").canUse(source.withPermission(0)), "Inspect must require operator permission");
        BlockPos pos = helper.absolutePos(DECAY_ROAD);
        try {
            helper.assertTrue(dispatcher.execute("safepaths inspect " + pos.getX() + " " + pos.getY() + " " + pos.getZ(), source.withPermission(2)) == 1,
                    "The registered command must inspect loaded terrain");
        } catch (CommandSyntaxException exception) {
            helper.fail(exception.getMessage());
        }
        BlockPos unloaded = pos.offset(4096, 0, 4096);
        helper.assertTrue(!helper.getLevel().isLoaded(unloaded), "The distant chunk must start unloaded");
        helper.assertTrue(PathCommands.inspect(source, unloaded) == 0 && !helper.getLevel().isLoaded(unloaded),
                "Inspect must never force-load an absent chunk");
        helper.succeed();
    }

    private static void creativeModeToggleControlsPathConstruction(GameTestHelper helper, Adapter adapter) {
        boolean creativeOption = PathConfig.CREATIVE_PLAYERS_CREATE_PATHS.get();
        boolean creation = PathConfig.ENABLE_PATH_CREATION.get();
        int required = PathConfig.REQUIRED_PASSES.get();
        PathMemorySavedData memory = PathMemorySavedData.get(helper.getLevel());
        BlockPos pos = helper.absolutePos(DECAY_ROAD);
        try {
            PathConfig.ENABLE_PATH_CREATION.set(true);
            PathConfig.REQUIRED_PASSES.set(20);
            PathConfig.CREATIVE_PLAYERS_CREATE_PATHS.set(false);
            helper.setBlock(DECAY_ROAD.below(), Blocks.STONE);
            helper.setBlock(DECAY_ROAD, Blocks.DIRT);
            memory.clearAt(pos);

            Player creativePlayer = stepOn(helper, adapter, DECAY_ROAD, GameType.CREATIVE);
            helper.assertTrue(!memory.hasTrample(pos), "Creative mode must not add construction passes when disabled");

            stepOn(helper, adapter, DECAY_ROAD, GameType.SURVIVAL);
            helper.assertTrue(memory.hasTrample(pos), "Survival mode must still add construction passes");

            helper.setBlock(DECAY_ROAD, Blocks.DIRT_PATH);
            PathMemorySavedData.PathData path = new PathMemorySavedData.PathData(Blocks.DIRT.defaultBlockState(), Blocks.DIRT_PATH, helper.getLevel().getGameTime() - 40);
            memory.putPath(pos, path);
            PathCreationEvent.tickEntity(creativePlayer);
            helper.assertTrue(path.lastTime == helper.getLevel().getGameTime(), "Creative players must still refresh existing roads");
        } finally {
            PathConfig.CREATIVE_PLAYERS_CREATE_PATHS.set(creativeOption);
            PathConfig.ENABLE_PATH_CREATION.set(creation);
            PathConfig.REQUIRED_PASSES.set(required);
            memory.clearAt(pos);
        }
        helper.succeed();
    }

    private static void invalidRulesAreSkippedWithoutBreakingValidRules(GameTestHelper helper) {
        List<? extends String> previous = PathConfig.CUSTOM_CONVERSIONS.get();
        try {
            PathConfig.CUSTOM_CONVERSIONS.set(List.of(
                    "malformed_rule_without_arrow",
                    "minecraft:dirt -> minecraft:lava",
                    "minecraft:chest -> minecraft:dirt_path",
                    "minecraft:cobblestone -> minecraft:stone_bricks @ 0.3"
            ));
            BlockState mapped = PathCreationEvent.determinePathState(Blocks.COBBLESTONE.defaultBlockState());
            helper.assertTrue(mapped != null && mapped.is(Blocks.STONE_BRICKS),
                    "Valid conversion rules must still work after malformed or unsafe rules");
            helper.assertTrue(!PathCreationEvent.isPathBlock(Blocks.LAVA.defaultBlockState()),
                    "Rejected unsafe targets must never be cached as roads");
        } finally {
            PathConfig.CUSTOM_CONVERSIONS.set(previous);
        }
        helper.succeed();
    }

    private static void tagCacheInvalidationRefreshesPathChecks(GameTestHelper helper) {
        Zombie zombie = new Zombie(EntityType.ZOMBIE, helper.getLevel());
        helper.assertTrue(!zombie.getType().is(PathCreationEvent.NO_SPEED_BOOST),
                "Default #safepaths:no_speed_boost tag must be empty");
        helper.assertTrue(PathCreationEvent.isPathBlock(Blocks.DIRT_PATH.defaultBlockState()),
                "Dirt path must be cached as a path block");
        PathCreationEvent.invalidateCache();
        helper.assertTrue(PathCreationEvent.isPathBlock(Blocks.DIRT_PATH.defaultBlockState()),
                "Path block checks must remain accurate after cache invalidation");
        helper.succeed();
    }

    private static void groundUnderSupportedBlocksIsNotTrampled(GameTestHelper helper, Adapter adapter) {
        int required = PathConfig.REQUIRED_PASSES.get();
        boolean creation = PathConfig.ENABLE_PATH_CREATION.get();
        boolean sneak = PathConfig.SNEAK_PREVENTS_PATH_CREATION.get();
        boolean creative = PathConfig.CREATIVE_PLAYERS_CREATE_PATHS.get();
        PathMemorySavedData memory = PathMemorySavedData.get(helper.getLevel());
        BlockPos pos = helper.absolutePos(DECAY_ROAD);
        try {
            PathConfig.ENABLE_PATH_CREATION.set(true);
            PathConfig.SNEAK_PREVENTS_PATH_CREATION.set(false);
            PathConfig.CREATIVE_PLAYERS_CREATE_PATHS.set(true);
            helper.setBlock(DECAY_ROAD.below(), Blocks.STONE);

            PathConfig.REQUIRED_PASSES.set(20);
            helper.setBlock(DECAY_ROAD.above(), Blocks.AIR);
            helper.setBlock(DECAY_ROAD, Blocks.GRASS_BLOCK);
            helper.setBlock(DECAY_ROAD.above(), Blocks.RAIL);
            memory.clearAt(pos);
            stepOn(helper, adapter, DECAY_ROAD);
            helper.assertBlockPresent(Blocks.GRASS_BLOCK, DECAY_ROAD);
            helper.assertBlockPresent(Blocks.RAIL, DECAY_ROAD.above());
            helper.assertTrue(!memory.hasTrample(pos), "Protected surface blocks must not accumulate trample passes");
            helper.assertTrue(!PathCreationEvent.canReplaceAt(helper.getLevel(), pos,
                    Blocks.GRASS_BLOCK.defaultBlockState(), Blocks.DIRT_PATH.defaultBlockState()),
                    "canReplaceAt must reject terrain under rails");

            PathConfig.REQUIRED_PASSES.set(1);
            List<BlockState> surfaces = List.of(
                    Blocks.RAIL.defaultBlockState(),
                    Blocks.POWERED_RAIL.defaultBlockState(),
                    Blocks.REDSTONE_WIRE.defaultBlockState(),
                    Blocks.TORCH.defaultBlockState(),
                    Blocks.REPEATER.defaultBlockState(),
                    Blocks.STONE_PRESSURE_PLATE.defaultBlockState(),
                    Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR),
                    Blocks.OAK_SIGN.defaultBlockState(),
                    Blocks.WHITE_CARPET.defaultBlockState(),
                    Blocks.OAK_SAPLING.defaultBlockState(),
                    Blocks.CHEST.defaultBlockState(),
                    Blocks.SWEET_BERRY_BUSH.defaultBlockState(),
                    Blocks.SEA_PICKLE.defaultBlockState().setValue(SeaPickleBlock.WATERLOGGED, false),
                    Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, 2),
                    Blocks.WATER.defaultBlockState(),
                    Blocks.SEAGRASS.defaultBlockState()
            );
            for (BlockState surface : surfaces) {
                helper.setBlock(DECAY_ROAD.above(), Blocks.AIR);
                helper.setBlock(DECAY_ROAD, Blocks.DIRT);
                helper.setBlock(DECAY_ROAD.above(), surface);
                memory.clearAt(pos);
                stepOn(helper, adapter, DECAY_ROAD);
                helper.assertBlockPresent(Blocks.DIRT, DECAY_ROAD);
                helper.assertBlockPresent(surface.getBlock(), DECAY_ROAD.above());
                helper.assertTrue(!memory.hasTrample(pos),
                        "Surface block must prevent trample passes: " + surface.getBlock());
            }
        } finally {
            helper.setBlock(DECAY_ROAD.above(), Blocks.AIR);
            memory.clearAt(pos);
            PathConfig.REQUIRED_PASSES.set(required);
            PathConfig.ENABLE_PATH_CREATION.set(creation);
            PathConfig.SNEAK_PREVENTS_PATH_CREATION.set(sneak);
            PathConfig.CREATIVE_PLAYERS_CREATE_PATHS.set(creative);
        }
        helper.succeed();
    }

    private static void groundUnderFoliageAndFenceGatesStillFormsPaths(GameTestHelper helper, Adapter adapter) {
        int required = PathConfig.REQUIRED_PASSES.get();
        boolean creation = PathConfig.ENABLE_PATH_CREATION.get();
        boolean sneak = PathConfig.SNEAK_PREVENTS_PATH_CREATION.get();
        boolean creative = PathConfig.CREATIVE_PLAYERS_CREATE_PATHS.get();
        PathMemorySavedData memory = PathMemorySavedData.get(helper.getLevel());
        BlockPos pos = helper.absolutePos(DECAY_ROAD);
        try {
            PathConfig.REQUIRED_PASSES.set(1);
            PathConfig.ENABLE_PATH_CREATION.set(true);
            PathConfig.SNEAK_PREVENTS_PATH_CREATION.set(false);
            PathConfig.CREATIVE_PLAYERS_CREATE_PATHS.set(true);
            helper.setBlock(DECAY_ROAD.below(), Blocks.STONE);

            List<BlockState> surfaces = List.of(
                    Blocks.AIR.defaultBlockState(),
                    adapter.shortGrass().defaultBlockState(),
                    Blocks.POPPY.defaultBlockState(),
                    Blocks.SNOW.defaultBlockState(),
                    Blocks.OAK_FENCE_GATE.defaultBlockState().setValue(FenceGateBlock.OPEN, true)
            );
            for (BlockState surface : surfaces) {
                helper.setBlock(DECAY_ROAD.above(), Blocks.AIR);
                helper.setBlock(DECAY_ROAD, Blocks.GRASS_BLOCK);
                helper.setBlock(DECAY_ROAD.above(), surface);
                memory.clearAt(pos);
                stepOn(helper, adapter, DECAY_ROAD);
                helper.assertBlockPresent(Blocks.DIRT_PATH, DECAY_ROAD);
                if (surface.getBlock() instanceof FenceGateBlock) {
                    helper.assertBlockPresent(Blocks.OAK_FENCE_GATE, DECAY_ROAD.above());
                }
            }
        } finally {
            helper.setBlock(DECAY_ROAD.above(), Blocks.AIR);
            memory.clearAt(pos);
            PathConfig.REQUIRED_PASSES.set(required);
            PathConfig.ENABLE_PATH_CREATION.set(creation);
            PathConfig.SNEAK_PREVENTS_PATH_CREATION.set(sneak);
            PathConfig.CREATIVE_PLAYERS_CREATE_PATHS.set(creative);
        }
        helper.succeed();
    }

    private static void sideAttachedBlocksProtectSupportingLedge(GameTestHelper helper, Adapter adapter) {
        int required = PathConfig.REQUIRED_PASSES.get();
        boolean creation = PathConfig.ENABLE_PATH_CREATION.get();
        boolean sneak = PathConfig.SNEAK_PREVENTS_PATH_CREATION.get();
        boolean creative = PathConfig.CREATIVE_PLAYERS_CREATE_PATHS.get();
        PathMemorySavedData memory = PathMemorySavedData.get(helper.getLevel());
        BlockPos pos = helper.absolutePos(DECAY_ROAD);
        try {
            PathConfig.REQUIRED_PASSES.set(1);
            PathConfig.ENABLE_PATH_CREATION.set(true);
            PathConfig.SNEAK_PREVENTS_PATH_CREATION.set(false);
            PathConfig.CREATIVE_PLAYERS_CREATE_PATHS.set(true);
            helper.setBlock(DECAY_ROAD.below(), Blocks.STONE);
            helper.setBlock(DECAY_ROAD.above(), Blocks.AIR);

            List<BlockState> attachments = List.of(
                    Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.EAST),
                    Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, Direction.EAST),
                    Blocks.REDSTONE_WALL_TORCH.defaultBlockState().setValue(RedstoneWallTorchBlock.FACING, Direction.EAST),
                    Blocks.TRIPWIRE_HOOK.defaultBlockState().setValue(TripWireHookBlock.FACING, Direction.EAST),
                    Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.WALL).setValue(LeverBlock.FACING, Direction.EAST),
                    Blocks.STONE_BUTTON.defaultBlockState().setValue(ButtonBlock.FACE, AttachFace.WALL).setValue(ButtonBlock.FACING, Direction.EAST)
            );
            for (BlockState attachment : attachments) {
                helper.setBlock(DECAY_ROAD.east(), Blocks.AIR);
                helper.setBlock(DECAY_ROAD, Blocks.GRASS_BLOCK);
                helper.setBlock(DECAY_ROAD.east(), attachment);
                memory.clearAt(pos);
                stepOn(helper, adapter, DECAY_ROAD);
                helper.assertBlockPresent(Blocks.GRASS_BLOCK, DECAY_ROAD);
                helper.assertBlockPresent(attachment.getBlock(), DECAY_ROAD.east());
                helper.assertTrue(!memory.hasTrample(pos),
                        "Side-attached block must protect its supporting ledge: " + attachment.getBlock());
            }

            helper.setBlock(DECAY_ROAD.east(), Blocks.AIR);
            helper.setBlock(DECAY_ROAD.east(2), Blocks.STONE);
            helper.setBlock(DECAY_ROAD, Blocks.GRASS_BLOCK);
            helper.setBlock(DECAY_ROAD.east(), Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, Direction.WEST));
            memory.clearAt(pos);
            stepOn(helper, adapter, DECAY_ROAD);
            helper.assertBlockPresent(Blocks.DIRT_PATH, DECAY_ROAD);
            helper.assertBlockPresent(Blocks.WALL_TORCH, DECAY_ROAD.east());
        } finally {
            helper.setBlock(DECAY_ROAD.east(), Blocks.AIR);
            helper.setBlock(DECAY_ROAD.east(2), Blocks.AIR);
            memory.clearAt(pos);
            PathConfig.REQUIRED_PASSES.set(required);
            PathConfig.ENABLE_PATH_CREATION.set(creation);
            PathConfig.SNEAK_PREVENTS_PATH_CREATION.set(sneak);
            PathConfig.CREATIVE_PLAYERS_CREATE_PATHS.set(creative);
        }
        helper.succeed();
    }

    private static void decayDefersUnderBuiltStructuresOnCustomRoads(GameTestHelper helper) {
        helper.setBlock(DECAY_ROAD.below(), Blocks.STONE);
        helper.setBlock(DECAY_ROAD, Blocks.STONE_BRICKS);
        helper.setBlock(DECAY_ROAD.above(), Blocks.CHEST);
        BlockPos pos = helper.absolutePos(DECAY_ROAD);
        PathMemorySavedData memory = PathMemorySavedData.get(helper.getLevel());
        memory.putPath(pos, new PathMemorySavedData.PathData(
                Blocks.GRASS_BLOCK.defaultBlockState(),
                Blocks.STONE_BRICKS,
                helper.getLevel().getGameTime() - PathConfig.DECAY_TIME.get() - 100
        ));

        helper.runAfterDelay(40, () -> {
            helper.assertBlockPresent(Blocks.STONE_BRICKS, DECAY_ROAD);
            helper.assertBlockPresent(Blocks.CHEST, DECAY_ROAD.above());
            helper.assertTrue(memory.getPath(pos) != null, "Deferred custom-road decay must retain its record");
            helper.assertTrue(!PathCreationEvent.canReplaceAt(helper.getLevel(), pos,
                    Blocks.STONE_BRICKS.defaultBlockState(), Blocks.GRASS_BLOCK.defaultBlockState()),
                    "canReplaceAt must block decay under placed structures");
            helper.setBlock(DECAY_ROAD.above(), Blocks.AIR);
        });
        helper.runAfterDelay(80, () -> {
            helper.assertBlockPresent(Blocks.GRASS_BLOCK, DECAY_ROAD);
            helper.assertTrue(memory.getPath(pos) == null,
                    "Custom road should decay once the built structure above is removed");
            helper.succeed();
        });
    }
}
