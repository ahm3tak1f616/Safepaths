package com.ahmetakif.safepaths.compat;

import net.minecraft.gametest.framework.GameTestHelper;

public final class MineColoniesProtectionGameTests {
    private MineColoniesProtectionGameTests() {}

    public static void checkPermissions(GameTestHelper helper) {
        MineColoniesProtectionTestSuite.checkPermissions(helper, helper.makeMockPlayer());
    }
}
