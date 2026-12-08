package com.ahmetakif.safepaths.client.gui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;

import java.util.List;
import java.util.function.Consumer;

public class CustomConversionsScreen extends AbstractConversionsScreen {
    public CustomConversionsScreen(Screen parentScreen, List<String> conversions, Consumer<List<String>> apply, double globalSpeed) {
        super(parentScreen, conversions, apply, globalSpeed);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollY) {
        return handleScroll(scrollY) || super.mouseScrolled(mouseX, mouseY, scrollY);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        renderPanel(graphics);
        super.render(graphics, mouseX, mouseY, partialTick);
        renderForeground(graphics);
    }
}
