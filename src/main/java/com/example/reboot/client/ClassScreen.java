package com.example.reboot.client;

import com.example.reboot.Skills;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

// Выбор класса при первом входе в мир
public class ClassScreen extends Screen {
    public static boolean needed, later;

    public static void register() {
        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> { needed = false; later = false; });
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (needed && !later && mc.player != null && mc.screen == null) mc.setScreen(new ClassScreen());
        });
    }

    private ClassScreen() { super(Component.translatable("screen.reboot.class")); }

    private void choose(int code) {
        ClientPlayNetworking.send(new Skills.Learn(code));
        needed = false;
        onClose();
    }

    @Override
    protected void init() {
        int cx = width / 2, cy = height / 2;
        addRenderableWidget(Button.builder(Component.translatable("class.reboot.dragon"), b -> choose(200))
                .bounds(cx - 155, cy + 20, 150, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("class.reboot.cyborg"), b -> choose(201))
                .bounds(cx + 5, cy + 20, 150, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("class.reboot.later"), b -> { later = true; onClose(); })
                .bounds(cx - 50, cy + 55, 100, 20).build());
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float delta) {
        g.fillGradient(0, 0, width, height, 0xF0050A1E, 0xF0101838);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float delta) {
        super.render(g, mx, my, delta);
        int cx = width / 2, cy = height / 2;
        g.drawCenteredString(font, title, cx, cy - 55, 0xFF8FEFFF);
        g.drawCenteredString(font, Component.translatable("class.reboot.dragon.d"), cx - 80, cy - 5, 0xFF9AD8FF);
        g.drawCenteredString(font, Component.translatable("class.reboot.cyborg.d"), cx + 80, cy - 5, 0xFFD0A8FF);
    }

    @Override
    public boolean shouldCloseOnEsc() { return false; }

    @Override
    public boolean isPauseScreen() { return false; }
}
