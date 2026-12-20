package com.ahmetakif.safepaths.compat;

import com.ahmetakif.safepaths.PathCommands;
import com.ahmetakif.safepaths.PathCreationEvent;
import com.ahmetakif.safepaths.PathMemorySavedData;
import com.ahmetakif.safepaths.config.PathConfig;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import milkucha.trmt.TRMTBlocks;
import milkucha.trmt.TRMTConfig;
import milkucha.trmt.block.ErodedDirtBlock;
import milkucha.trmt.block.ErodedGrassBlock;
import milkucha.trmt.erosion.ChunkErosionMap;
import milkucha.trmt.erosion.ErosionMapManager;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

public final class TRMTCompatTestSuite {
    private static final BlockPos PAD_ORIGIN = new BlockPos(1, 2, 1);

    public interface TestHooks {
        void tickEntity(net.minecraft.world.entity.LivingEntity entity);
        void firePiston(ServerLevel level, BlockPos pos, Direction direction, boolean extend);
        AttributeModifier speedModifier(AttributeInstance attribute);
        AttributeModifier trmtModifier(AttributeInstance attribute);
        double amount(AttributeModifier modifier);
        void addTrmtModifier(AttributeInstance attribute, double multiplier);
    }

    private TRMTCompatTestSuite() {}

    public static Collection<TestFunction> generate(TestHooks hooks) {
        List<TestFunction> tests = new ArrayList<>();
        add(tests, "trmtdisablescountingandcreation", h -> disablesCountingAndCreation(h, hooks));
        add(tests, "trmtdisablesdecay", h -> disablesDecay(h, hooks));
        add(tests, "trmtuntoucheddecaystays", TRMTCompatTestSuite::disablesDecayWithoutMutatingUntouched);
        add(tests, "trmtmobgetsgraduatedspeedonwidepath", h -> mobGetsGraduatedSpeed(h, hooks));
        add(tests, "trmtandroadspeedneverstack", h -> speedDoesNotStack(h, hooks));
        add(tests, "trmtmixedroadpreserveswidthgate", h -> mixedRoadPreservesWidthGate(h, hooks));
        add(tests, "trmtsafetyrulesstripbuff", h -> safetyRulesStripBuff(h, hooks));
        add(tests, "trmtinspectreportsstatusandspeed", TRMTCompatTestSuite::inspectReportsStatusAndSpeed);
        add(tests, "trmtpathcreatorerodesandrefreshes", h -> pathCreatorErodesAndRefreshes(h, hooks));
        add(tests, "trmtpathcreatorrespectswhitelistandlightness", TRMTCompatTestSuite::pathCreatorRespectsWhitelistAndLightness);
        return tests;
    }

    private static void add(List<TestFunction> tests, String name, Consumer<GameTestHelper> fn) {
        tests.add(new TestFunction("defaultBatch", "safepathsgametests." + name, "safepaths:platform", 100, 0L, true, fn));
    }

    private static Player mockPlayer(GameTestHelper helper, GameType gameType) {
        return new Player(helper.getLevel(), BlockPos.ZERO, 0.0F, new GameProfile(UUID.randomUUID(), "trmt-test")) {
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

    private static void fillPad(GameTestHelper helper, BlockState state) {
        for (int dx = 0; dx < 3; dx++) {
            for (int dz = 0; dz < 3; dz++) {
                helper.setBlock(PAD_ORIGIN.offset(dx, 0, dz), state);
            }
        }
    }

    private static void disablesCountingAndCreation(GameTestHelper helper, TestHooks hooks) {
        int previousPasses = PathConfig.REQUIRED_PASSES.get();
        BlockPos pos = PAD_ORIGIN;
        BlockPos abs = helper.absolutePos(pos);
        PathMemorySavedData memory = PathMemorySavedData.get(helper.getLevel());
        try {
            PathConfig.REQUIRED_PASSES.set(1);
            helper.setBlock(pos.below(), Blocks.STONE);
            helper.setBlock(pos, Blocks.GRASS_BLOCK);
            memory.clearAt(abs);

            Player player = mockPlayer(helper, GameType.SURVIVAL);
            player.setPos(abs.getX() + 0.5, abs.getY() + 1, abs.getZ() + 0.5);
            player.setOnGround(true);
            player.mainSupportingBlockPos = Optional.of(abs);
            hooks.tickEntity(player);

            helper.assertBlockPresent(Blocks.GRASS_BLOCK, pos);
            helper.assertTrue(!memory.hasTrample(abs) && memory.getPath(abs) == null,
                    "Safepaths must not count footsteps or record paths when TRMT is loaded");
        } finally {
            PathConfig.REQUIRED_PASSES.set(previousPasses);
            memory.clearAt(abs);
        }
        helper.succeed();
    }

    private static void disablesDecay(GameTestHelper helper, TestHooks hooks) {
        BlockPos pos = PAD_ORIGIN;
        BlockPos abs = helper.absolutePos(pos);
        PathMemorySavedData memory = PathMemorySavedData.get(helper.getLevel());
        helper.setBlock(pos.below(), Blocks.STONE);
        helper.setBlock(pos, Blocks.DIRT_PATH);
        memory.putPath(abs, new PathMemorySavedData.PathData(
                Blocks.GRASS_BLOCK.defaultBlockState(), Blocks.DIRT_PATH,
                helper.getLevel().getGameTime() - PathConfig.DECAY_TIME.get() - 200));

        hooks.firePiston(helper.getLevel(), abs.west(), Direction.EAST, true);

        helper.runAfterDelay(40, () -> {
            helper.assertBlockPresent(Blocks.DIRT_PATH, pos);
            helper.assertTrue(memory.getPath(abs) == null,
                    "Piston events must clear stale Safepaths records from existing memory when TRMT is loaded");
            helper.succeed();
        });
    }

    private static void disablesDecayWithoutMutatingUntouched(GameTestHelper helper) {
        BlockPos pos = PAD_ORIGIN;
        BlockPos abs = helper.absolutePos(pos);
        PathMemorySavedData memory = PathMemorySavedData.get(helper.getLevel());
        helper.setBlock(pos.below(), Blocks.STONE);
        helper.setBlock(pos, Blocks.DIRT_PATH);
        memory.putPath(abs, new PathMemorySavedData.PathData(
                Blocks.GRASS_BLOCK.defaultBlockState(), Blocks.DIRT_PATH,
                helper.getLevel().getGameTime() - PathConfig.DECAY_TIME.get() - 200));

        helper.runAfterDelay(40, () -> {
            helper.assertBlockPresent(Blocks.DIRT_PATH, pos);
            helper.assertTrue(memory.getPath(abs) != null,
                    "TRMT mode must not decay untouched expired Safepaths records");
            memory.clearAt(abs);
            helper.succeed();
        });
    }

    private static void mixedRoadPreservesWidthGate(GameTestHelper helper, TestHooks hooks) {
        boolean prevEnabled = PathConfig.ENABLE_SPEED_BOOST.get();
        List<? extends String> prevRules = PathConfig.CUSTOM_CONVERSIONS.get();
        TRMTConfig.PathSpeedBuffConfig trmtCfg = TRMTConfig.get().pathSpeedBuff;
        boolean prevTrmtEnabled = trmtCfg.enabled;
        BlockPos center = PAD_ORIGIN.offset(1, 0, 1);
        BlockPos abs = helper.absolutePos(center);
        try {
            PathConfig.ENABLE_SPEED_BOOST.set(true);
            PathConfig.CUSTOM_CONVERSIONS.set(List.of("minecraft:gravel -> minecraft:gravel"));
            trmtCfg.enabled = true;

            fillPad(helper, Blocks.AIR.defaultBlockState());
            BlockState erodedDirt = TRMTBlocks.ERODED_DIRT.get().defaultBlockState().setValue(ErodedDirtBlock.STAGE, 0);
            for (int dz = 0; dz < 3; dz++) {
                helper.setBlock(PAD_ORIGIN.offset(1, 0, dz), erodedDirt);
            }

            double isolatedSpeed = PathCreationEvent.speedMultiplier(helper.getLevel(), abs, erodedDirt);
            helper.assertTrue(isolatedSpeed == 0.0, "Isolated 1-wide eroded dirt must stay unboosted");

            for (int dz = 0; dz < 3; dz++) {
                helper.setBlock(PAD_ORIGIN.offset(0, 0, dz), Blocks.GRAVEL);
            }

            double mixedSpeed = PathCreationEvent.speedMultiplier(helper.getLevel(), abs, erodedDirt);
            helper.assertTrue(Math.abs(mixedSpeed - 0.25) < 0.0001,
                    "Mixed 2-wide gravel + eroded dirt road must grant TRMT tier 3 (+25%)");

            Zombie zombie = EntityType.ZOMBIE.create(helper.getLevel());
            helper.assertTrue(zombie != null, "Zombie must be created");
            zombie.setPos(abs.getX() + 0.5, abs.getY() + 1, abs.getZ() + 0.5);
            zombie.setOnGround(true);
            zombie.mainSupportingBlockPos = Optional.of(abs);
            hooks.tickEntity(zombie);
            AttributeModifier mod = hooks.speedModifier(zombie.getAttribute(Attributes.MOVEMENT_SPEED));
            helper.assertTrue(mod != null && Math.abs(hooks.amount(mod) - 0.25) < 0.0001,
                    "Mob on mixed gravel + eroded dirt road must receive TRMT tier 3 (+25%)");
        } finally {
            PathConfig.ENABLE_SPEED_BOOST.set(prevEnabled);
            PathConfig.CUSTOM_CONVERSIONS.set(prevRules);
            trmtCfg.enabled = prevTrmtEnabled;
        }
        helper.succeed();
    }

    private static void mobGetsGraduatedSpeed(GameTestHelper helper, TestHooks hooks) {
        boolean prevEnabled = PathConfig.ENABLE_SPEED_BOOST.get();
        TRMTConfig.PathSpeedBuffConfig trmtCfg = TRMTConfig.get().pathSpeedBuff;
        boolean prevTrmtEnabled = trmtCfg.enabled;
        BlockPos center = PAD_ORIGIN.offset(1, 0, 1);
        BlockPos abs = helper.absolutePos(center);
        try {
            PathConfig.ENABLE_SPEED_BOOST.set(true);
            trmtCfg.enabled = true;

            Zombie zombie = EntityType.ZOMBIE.create(helper.getLevel());
            helper.assertTrue(zombie != null, "Zombie must be created");
            zombie.setPos(abs.getX() + 0.5, abs.getY() + 1, abs.getZ() + 0.5);
            zombie.setOnGround(true);
            zombie.mainSupportingBlockPos = Optional.of(abs);
            AttributeInstance attr = zombie.getAttribute(Attributes.MOVEMENT_SPEED);

            // Single isolated eroded block is below TRMT width threshold (density < 0.6).
            fillPad(helper, Blocks.AIR.defaultBlockState());
            helper.setBlock(center, TRMTBlocks.ERODED_GRASS_BLOCK.get().defaultBlockState().setValue(ErodedGrassBlock.STAGE, 0));
            hooks.tickEntity(zombie);
            helper.assertTrue(hooks.speedModifier(attr) == null,
                    "Isolated eroded block must not grant speed to mobs");

            // 3x3 eroded grass stage 0 -> tier 1 (+8%).
            fillPad(helper, TRMTBlocks.ERODED_GRASS_BLOCK.get().defaultBlockState().setValue(ErodedGrassBlock.STAGE, 0));
            zombie.setPos(abs.getX() + 0.5, abs.getY() + 1, abs.getZ() + 1.5);
            hooks.tickEntity(zombie);
            zombie.setPos(abs.getX() + 0.5, abs.getY() + 1, abs.getZ() + 0.5);
            hooks.tickEntity(zombie);
            AttributeModifier mod = hooks.speedModifier(attr);
            helper.assertTrue(mod != null && Math.abs(hooks.amount(mod) - 0.08) < 0.0001,
                    "Mob on wide eroded grass must get TRMT tier 1 speed (+8%)");

            // 3x3 eroded dirt -> tier 3 (+25%).
            fillPad(helper, TRMTBlocks.ERODED_DIRT.get().defaultBlockState().setValue(ErodedDirtBlock.STAGE, 0));
            zombie.setPos(abs.getX() + 1.5, abs.getY() + 1, abs.getZ() + 0.5);
            hooks.tickEntity(zombie);
            mod = hooks.speedModifier(attr);
            helper.assertTrue(mod != null && Math.abs(hooks.amount(mod) - 0.25) < 0.0001,
                    "Mob on wide eroded dirt must get TRMT tier 3 speed (+25%)");
        } finally {
            PathConfig.ENABLE_SPEED_BOOST.set(prevEnabled);
            trmtCfg.enabled = prevTrmtEnabled;
        }
        helper.succeed();
    }

    private static void speedDoesNotStack(GameTestHelper helper, TestHooks hooks) {
        List<? extends String> prevRules = PathConfig.CUSTOM_CONVERSIONS.get();
        boolean prevEnabled = PathConfig.ENABLE_SPEED_BOOST.get();
        BlockPos pos = PAD_ORIGIN.offset(1, 0, 1);
        BlockPos abs = helper.absolutePos(pos);
        try {
            PathConfig.ENABLE_SPEED_BOOST.set(true);
            PathConfig.CUSTOM_CONVERSIONS.set(List.of(
                    "minecraft:stone -> minecraft:stone @ 0.3",
                    "minecraft:cobblestone -> minecraft:cobblestone @ 0.1"
            ));

            Player player = mockPlayer(helper, GameType.SURVIVAL);
            AttributeInstance attr = player.getAttribute(Attributes.MOVEMENT_SPEED);
            player.setPos(abs.getX() + 0.5, abs.getY() + 1, abs.getZ() + 0.5);
            player.setOnGround(true);
            player.mainSupportingBlockPos = Optional.of(abs);

            // Road (+30%) beats TRMT (+8%).
            helper.setBlock(pos, Blocks.STONE);
            hooks.addTrmtModifier(attr, 0.08);
            hooks.tickEntity(player);
            helper.assertTrue(hooks.trmtModifier(attr) == null && hooks.speedModifier(attr) != null
                            && Math.abs(hooks.amount(hooks.speedModifier(attr)) - 0.30) < 0.0001,
                    "Higher Safepaths road bonus must replace lower TRMT modifier without stacking");

            // TRMT (+25%) beats road (+10%).
            helper.setBlock(pos, Blocks.COBBLESTONE);
            hooks.addTrmtModifier(attr, 0.25);
            hooks.tickEntity(player);
            helper.assertTrue(hooks.speedModifier(attr) == null && hooks.trmtModifier(attr) != null
                            && Math.abs(hooks.amount(hooks.trmtModifier(attr)) - 0.25) < 0.0001,
                    "Higher TRMT modifier must prevent Safepaths road modifier from stacking");
        } finally {
            PathConfig.CUSTOM_CONVERSIONS.set(prevRules);
            PathConfig.ENABLE_SPEED_BOOST.set(prevEnabled);
        }
        helper.succeed();
    }

    private static void safetyRulesStripBuff(GameTestHelper helper, TestHooks hooks) {
        List<? extends String> prevRules = PathConfig.CUSTOM_CONVERSIONS.get();
        boolean prevEnabled = PathConfig.ENABLE_SPEED_BOOST.get();
        BlockPos pos = PAD_ORIGIN.offset(1, 0, 1);
        BlockPos abs = helper.absolutePos(pos);
        try {
            PathConfig.ENABLE_SPEED_BOOST.set(true);
            PathConfig.CUSTOM_CONVERSIONS.set(List.of("trmt:eroded_grass_block -> trmt:eroded_grass_block @ 0"));
            helper.setBlock(pos, TRMTBlocks.ERODED_GRASS_BLOCK.get().defaultBlockState());

            Player player = mockPlayer(helper, GameType.SURVIVAL);
            AttributeInstance attr = player.getAttribute(Attributes.MOVEMENT_SPEED);
            player.setPos(abs.getX() + 0.5, abs.getY() + 1, abs.getZ() + 0.5);
            player.setOnGround(true);
            player.mainSupportingBlockPos = Optional.of(abs);

            // Explicit @ 0 rule removes TRMT buff.
            hooks.addTrmtModifier(attr, 0.16);
            hooks.tickEntity(player);
            helper.assertTrue(hooks.trmtModifier(attr) == null && hooks.speedModifier(attr) == null,
                    "Explicit @ 0 rule must clear TRMT buff on that eroded block");

            // Falling >= 3.5 strips TRMT buff.
            PathConfig.CUSTOM_CONVERSIONS.set(List.of());
            hooks.addTrmtModifier(attr, 0.16);
            player.fallDistance = 4.0F;
            hooks.tickEntity(player);
            helper.assertTrue(hooks.trmtModifier(attr) == null, "Falling must strip TRMT buff");
            player.fallDistance = 0.0F;

            // Master toggle off strips TRMT buff.
            hooks.addTrmtModifier(attr, 0.16);
            PathConfig.ENABLE_SPEED_BOOST.set(false);
            hooks.tickEntity(player);
            helper.assertTrue(hooks.trmtModifier(attr) == null, "enableSpeedBoost=false must strip TRMT buff");

            // Spectator mode strips TRMT buff.
            PathConfig.ENABLE_SPEED_BOOST.set(true);
            Player spectator = mockPlayer(helper, GameType.SPECTATOR);
            AttributeInstance specAttr = spectator.getAttribute(Attributes.MOVEMENT_SPEED);
            spectator.setPos(abs.getX() + 0.5, abs.getY() + 1, abs.getZ() + 0.5);
            spectator.setOnGround(true);
            spectator.mainSupportingBlockPos = Optional.of(abs);
            hooks.addTrmtModifier(specAttr, 0.16);
            hooks.tickEntity(spectator);
            helper.assertTrue(hooks.trmtModifier(specAttr) == null, "Spectator mode must strip TRMT buff");

            // Passenger strips stale TRMT buff on the rider itself.
            Player rider = mockPlayer(helper, GameType.SURVIVAL);
            Zombie mount = EntityType.ZOMBIE.create(helper.getLevel());
            helper.assertTrue(mount != null, "Mount must be created");
            rider.startRiding(mount, true);
            AttributeInstance riderAttr = rider.getAttribute(Attributes.MOVEMENT_SPEED);
            hooks.addTrmtModifier(riderAttr, 0.25);
            hooks.tickEntity(rider);
            helper.assertTrue(hooks.trmtModifier(riderAttr) == null, "Passenger must not keep stale TRMT buff");
        } finally {
            PathConfig.CUSTOM_CONVERSIONS.set(prevRules);
            PathConfig.ENABLE_SPEED_BOOST.set(prevEnabled);
        }
        helper.succeed();
    }

    private static void inspectReportsStatusAndSpeed(GameTestHelper helper) {
        BlockPos center = PAD_ORIGIN.offset(1, 0, 1);
        BlockPos abs = helper.absolutePos(center);
        fillPad(helper, TRMTBlocks.ERODED_DIRT.get().defaultBlockState().setValue(ErodedDirtBlock.STAGE, 0));

        CommandDispatcher<CommandSourceStack> dispatcher = new CommandDispatcher<>();
        PathCommands.register(dispatcher);
        CommandSourceStack op = helper.getLevel().getServer().createCommandSourceStack().withPermission(2);
        try {
            int result = dispatcher.execute("safepaths inspect " + abs.getX() + " " + abs.getY() + " " + abs.getZ(), op);
            helper.assertTrue(result == 1, "Inspect should succeed on a loaded TRMT road");
        } catch (CommandSyntaxException e) {
            helper.fail("Inspect command failed: " + e.getMessage());
        }

        double speed = PathCreationEvent.speedMultiplier(helper.getLevel(), abs, helper.getLevel().getBlockState(abs));
        helper.assertTrue(Math.abs(speed - 0.25) < 0.0001, "Unified speedMultiplier should report TRMT tier 3 (+25%)");
        helper.succeed();
    }

    private static boolean hasErosionEntry(ServerLevel level, BlockPos pos) {
        ChunkErosionMap map = ErosionMapManager.get(level).getChunkMap(new ChunkPos(pos));
        return map != null && map.getEntry(pos) != null;
    }

    private static void pathCreatorErodesAndRefreshes(GameTestHelper helper, TestHooks hooks) {
        TRMTConfig.Multipliers mult = TRMTConfig.get().erosionMultipliers;
        float prevFree = mult.freeRoaming;
        ServerLevel level = helper.getLevel();
        ErosionMapManager manager = ErosionMapManager.get(level);
        BlockPos p1 = PAD_ORIGIN;
        BlockPos p2 = PAD_ORIGIN.offset(1, 0, 0);
        BlockPos p3 = PAD_ORIGIN.offset(2, 0, 0);
        BlockPos abs1 = helper.absolutePos(p1);
        BlockPos abs2 = helper.absolutePos(p2);
        BlockPos abs3 = helper.absolutePos(p3);
        try {
            mult.freeRoaming = 100f;
            helper.setBlock(p1, Blocks.GRASS_BLOCK);
            helper.setBlock(p2, TRMTBlocks.ERODED_COARSE_DIRT.get().defaultBlockState());
            helper.setBlock(p3, Blocks.GRASS_BLOCK);
            manager.removeEntry(abs1);
            manager.removeEntry(abs2);
            manager.removeEntry(abs3);

            Zombie zombie = EntityType.ZOMBIE.create(level);
            helper.assertTrue(zombie != null, "Zombie must be created");
            zombie.setOnGround(true);

            // Denied permission must not erode.
            zombie.setPos(abs1.getX() + 0.5, abs1.getY() + 1, abs1.getZ() + 0.5);
            TRMTCompat.stepEntity(zombie, level, false, Blocks.GRASS_BLOCK, pos -> false);
            helper.assertBlockPresent(Blocks.GRASS_BLOCK, p1);
            helper.assertTrue(!hasErosionEntry(level, abs1), "Denied permission must not record TRMT erosion");

            // Stepping onto a fresh grass block erodes it.
            zombie.setPos(abs1.getX() + 0.5, abs1.getY() + 1, abs1.getZ() + 0.5);
            TRMTCompat.clearEntity(zombie);
            TRMTCompat.stepEntity(zombie, level, false, Blocks.GRASS_BLOCK, pos -> true);
            helper.assertBlockPresent(TRMTBlocks.ERODED_GRASS_BLOCK.get(), p1);

            // Stepping onto eroded coarse dirt refreshes its de-erosion timer entry.
            zombie.setPos(abs2.getX() + 0.5, abs2.getY() + 1, abs2.getZ() + 0.5);
            TRMTCompat.stepEntity(zombie, level, false, Blocks.GRASS_BLOCK, pos -> true);
            helper.assertTrue(hasErosionEntry(level, abs2), "Path creator must refresh TRMT de-erosion entry");

            // Plain zombie (not in #safepaths:path_creators) must not trigger Safepaths bridge via tickEntity.
            zombie.setPos(abs3.getX() + 0.5, abs3.getY() + 1, abs3.getZ() + 0.5);
            zombie.mainSupportingBlockPos = Optional.of(abs3);
            hooks.tickEntity(zombie);
            helper.assertBlockPresent(Blocks.GRASS_BLOCK, p3);
            helper.assertTrue(!hasErosionEntry(level, abs3), "Non-path-creator entity must not erode via Safepaths bridge");
        } finally {
            mult.freeRoaming = prevFree;
            manager.removeEntry(abs1);
            manager.removeEntry(abs2);
            manager.removeEntry(abs3);
        }
        helper.succeed();
    }

    private static void pathCreatorRespectsWhitelistAndLightness(GameTestHelper helper) {
        TRMTConfig cfg = TRMTConfig.get();
        float prevFree = cfg.erosionMultipliers.freeRoaming;
        List<String> prevWhitelist = cfg.erosionMobWhitelist;
        ServerLevel level = helper.getLevel();
        ErosionMapManager manager = ErosionMapManager.get(level);
        BlockPos pos = PAD_ORIGIN.offset(1, 0, 1);
        BlockPos abs = helper.absolutePos(pos);
        try {
            cfg.erosionMultipliers.freeRoaming = 100f;
            helper.setBlock(pos, Blocks.GRASS_BLOCK);
            manager.removeEntry(abs);

            Zombie zombie = EntityType.ZOMBIE.create(level);
            helper.assertTrue(zombie != null, "Zombie must be created");
            zombie.setPos(abs.getX() + 0.5, abs.getY() + 1, abs.getZ() + 0.5);
            zombie.setOnGround(true);

            // Lightness skips erosion.
            TRMTCompat.stepEntity(zombie, level, true, Blocks.GRASS_BLOCK, p -> true);
            helper.assertTrue(!hasErosionEntry(level, abs), "Lightness must skip TRMT erosion");

            // Whitelisted entity skips bridge to avoid double counting.
            cfg.erosionMobWhitelist = List.of("minecraft:zombie");
            TRMTCompat.clearEntity(zombie);
            TRMTCompat.stepEntity(zombie, level, false, Blocks.GRASS_BLOCK, p -> true);
            helper.assertTrue(!hasErosionEntry(level, abs), "TRMT-whitelisted mob must skip Safepaths bridge");

            // Baby skips erosion.
            cfg.erosionMobWhitelist = List.of();
            zombie.setBaby(true);
            TRMTCompat.clearEntity(zombie);
            TRMTCompat.stepEntity(zombie, level, false, Blocks.GRASS_BLOCK, p -> true);
            helper.assertTrue(!hasErosionEntry(level, abs), "Baby mob must skip TRMT erosion");

            // freeRoaming = 0 skips erosion.
            zombie.setBaby(false);
            cfg.erosionMultipliers.freeRoaming = 0f;
            TRMTCompat.clearEntity(zombie);
            TRMTCompat.stepEntity(zombie, level, false, Blocks.GRASS_BLOCK, p -> true);
            helper.assertTrue(!hasErosionEntry(level, abs), "freeRoaming=0 must skip TRMT erosion");
        } finally {
            cfg.erosionMultipliers.freeRoaming = prevFree;
            cfg.erosionMobWhitelist = prevWhitelist;
            manager.removeEntry(abs);
        }
        helper.succeed();
    }
}
