package com.ahmetakif.safepaths;

import com.ahmetakif.safepaths.compat.MineColoniesProtectionGameTests;
import com.ahmetakif.safepaths.config.PathConfig;
import com.electronwill.nightconfig.core.CommentedConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.level.PistonEvent;
import net.minecraftforge.fml.config.ConfigTracker;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.Collection;

@SuppressWarnings({"unused", "removal"})
@GameTestHolder("safepaths")
@PrefixGameTestTemplate(false)
public class SafePathsGameTests {
    private static CommentedConfig previousConfig;

    private static final CommonGameTests.Adapter ADAPTER = new CommonGameTests.Adapter() {
        @Override
        public Block shortGrass() {
            return Blocks.GRASS;
        }

        @Override
        public void tickPlayerEvent(Player player) {
            PathEvents.onLivingTick(new LivingEvent.LivingTickEvent(player));
        }

        @Override
        public void firePistonEvent(ServerLevel level, BlockPos pos, Direction direction, boolean extend) {
            PathEvents.onPiston(new PistonEvent.Pre(level, pos, direction,
                    extend ? PistonEvent.PistonMoveType.EXTEND : PistonEvent.PistonMoveType.RETRACT));
        }

        @Override
        public CompoundTag save(PathMemorySavedData data, ServerLevel level) {
            return data.save(new CompoundTag());
        }

        @Override
        public PathMemorySavedData load(CompoundTag tag, ServerLevel level) {
            return PathMemorySavedData.load(tag);
        }

        @Override
        public void checkMineColoniesPermissions(GameTestHelper helper) {
            MineColoniesProtectionGameTests.checkPermissions(helper);
        }
    };

    @BeforeBatch(batch = "defaultBatch")
    public static void isolateTestConfig(ServerLevel level) {
        previousConfig = ConfigTracker.INSTANCE.configSets().get(ModConfig.Type.COMMON).stream()
                .filter(config -> config.getModId().equals("safepaths"))
                .findFirst().orElseThrow().getConfigData();
        CommentedConfig testConfig = CommentedConfig.inMemory();
        PathConfig.SPEC.correct(testConfig);
        PathConfig.SPEC.acceptConfig(testConfig);
    }

    @AfterBatch(batch = "defaultBatch")
    public static void restoreTestConfig(ServerLevel level) {
        PathConfig.SPEC.acceptConfig(previousConfig);
        previousConfig = null;
    }

    @GameTestGenerator
    public static Collection<TestFunction> tests() {
        return CommonGameTests.generate(ADAPTER);
    }
}
