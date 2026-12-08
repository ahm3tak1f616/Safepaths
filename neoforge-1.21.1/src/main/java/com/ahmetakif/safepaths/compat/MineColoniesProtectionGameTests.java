package com.ahmetakif.safepaths.compat;

import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.GameType;

public final class MineColoniesProtectionGameTests {
    private MineColoniesProtectionGameTests() {}

    public static void checkPermissions(GameTestHelper helper) {
        MineColoniesProtectionTestSuite.checkPermissions(helper, helper.makeMockPlayer(GameType.SURVIVAL));
    }
}
