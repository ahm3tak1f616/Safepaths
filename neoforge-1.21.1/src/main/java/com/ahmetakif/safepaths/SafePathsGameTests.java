package com.ahmetakif.safepaths;

import com.ahmetakif.safepaths.compat.MineColoniesProtectionGameTests;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.event.level.PistonEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Collection;

@SuppressWarnings("unused")
@GameTestHolder("safepaths")
@PrefixGameTestTemplate(false)
public class SafePathsGameTests {
    private static final CommonGameTests.Adapter ADAPTER = new CommonGameTests.Adapter() {
        @Override
        public Block shortGrass() {
            return Blocks.SHORT_GRASS;
        }

        @Override
        public void tickPlayerEvent(Player player) {
            PathEvents.onEntityTick(new EntityTickEvent.Post(player));
        }

        @Override
        public void firePistonEvent(ServerLevel level, BlockPos pos, Direction direction, boolean extend) {
            PathEvents.onPiston(new PistonEvent.Pre(level, pos, direction,
                    extend ? PistonEvent.PistonMoveType.EXTEND : PistonEvent.PistonMoveType.RETRACT));
        }

        @Override
        public CompoundTag save(PathMemorySavedData data, ServerLevel level) {
            return data.save(new CompoundTag(), level.registryAccess());
        }

        @Override
        public PathMemorySavedData load(CompoundTag tag, ServerLevel level) {
            return PathMemorySavedData.load(tag, level.registryAccess());
        }

        @Override
        public void checkMineColoniesPermissions(GameTestHelper helper) {
            MineColoniesProtectionGameTests.checkPermissions(helper);
        }
    };

    @GameTestGenerator
    public static Collection<TestFunction> tests() {
        return CommonGameTests.generate(ADAPTER);
    }
}
