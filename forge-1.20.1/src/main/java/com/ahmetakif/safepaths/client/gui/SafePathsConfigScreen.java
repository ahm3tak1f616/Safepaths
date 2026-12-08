package com.ahmetakif.safepaths.client.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;

public class SafePathsConfigScreen extends AbstractConfigScreen {
    public SafePathsConfigScreen(Screen parentScreen) {
        super(parentScreen);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        renderPanel(graphics);
        super.render(graphics, mouseX, mouseY, partialTick);
        renderForeground(graphics);
    }
}
