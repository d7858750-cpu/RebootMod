package com.example.reboot.client;

import com.example.reboot.Skills;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;

public class SkillScreen extends Screen {
    public static int mask; // изученные скилы, приходит с сервера
    // положение узлов относительно центра экрана
    private static final int[][] POS = {{-130, -55}, {70, -55}, {-130, 15}, {70, 15}, {-30, 68}};

    private int sequence; // сколько скилов нажато по порядку

    public SkillScreen() { super(Component.translatable("screen.reboot.skills")); }

    public static boolean learned(int id) { return (mask & 1 << id) != 0; }

    private static void frame(GuiGraphics g, int x, int y, int w, int h, int fill, int line) {
        g.fill(x, y, x + w, y + h, fill);
        g.fill(x + 3, y, x + w - 3, y + 1, line);
        g.fill(x + 3, y + h - 1, x + w - 3, y + h, line);
        g.fill(x, y + 3, x + 1, y + h - 3, line);
        g.fill(x + w - 1, y + 3, x + w, y + h - 3, line);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float delta) {
        g.fillGradient(0, 0, width, height, 0xE0050A1E, 0xE0160830);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float delta) {
        super.render(g, mx, my, delta);
        int cx = width / 2, cy = height / 2;
        long time = System.currentTimeMillis();
        frame(g, cx - 45, cy - 75, 90, 130, 0x60101838, 0xFF46D7FF);
        g.drawCenteredString(font, title, cx, cy - 100, 0xFF46D7FF);
        g.drawCenteredString(font, Component.translatable("screen.reboot.level", minecraft.player.experienceLevel),
                cx, cy - 87, 0xFFCDF3FF);
        InventoryScreen.renderEntityInInventoryFollowsMouse(g, cx - 44, cy - 72, cx + 44, cy + 52,
                48, 0.0625f, mx, my, minecraft.player);

        if (learned(5)) {
            int[] c = SecretClient.secretColor(time / 50.0);
            g.drawCenteredString(font, Component.translatable("screen.reboot.secret"), cx, cy + 102,
                    0xFF000000 | c[0] << 16 | c[1] << 8 | c[2]);
        }
        for (int i = 0; i < POS.length; i++) {
            int x = cx + POS[i][0], y = cy + POS[i][1];
            boolean open = learned(i), hover = inside(i, mx, my);
            boolean can = minecraft.player.experienceLevel >= Skills.COST[i] || minecraft.player.isCreative();
            int line = open ? 0xFF46D7FF : can ? 0xFFB050FF : 0xFF4A4A66;
            // линия к персонажу с бегущей точкой
            int from = i == 4 ? y : y + 14, to = i == 4 ? cy + 55 : from;
            if (i == 4) g.fill(cx, to, cx + 1, from, line);
            else {
                int a = x < cx ? x + 60 : cx + 45, b = x < cx ? cx - 45 : x;
                g.fill(a, from, b, from + 1, line);
                if (open) {
                    int dot = a + (int) (time / 40 % Math.max(1, b - a));
                    g.fill(dot - 1, from - 1, dot + 2, from + 2, 0xFFFFFFFF);
                }
            }
            frame(g, x, y, 60, 30, hover ? 0xA0243070 : 0x90101838, line);
            g.drawCenteredString(font, Component.translatable("key.reboot." + Skills.NAMES[i]),
                    x + 30, y + 6, open ? 0xFFFFFFFF : 0xFF9A9AC0);
            Component state = open ? Component.translatable("screen.reboot.learned")
                    : Component.translatable("screen.reboot.cost", Skills.COST[i]);
            g.drawCenteredString(font, state, x + 30, y + 18, line);
        }
    }

    private boolean inside(int i, double mx, double my) {
        int x = width / 2 + POS[i][0], y = height / 2 + POS[i][1];
        return mx >= x && mx < x + 60 && my >= y && my < y + 30;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        for (int i = 0; i < POS.length; i++) {
            if (inside(i, mx, my) && !learned(i)) {
                ClientPlayNetworking.send(new Skills.Learn(i));
                return true;
            }
        }
        // секретный ритуал: все изученные скилы нажать по порядку
        for (int i = 0; i < POS.length; i++) {
            if (!inside(i, mx, my) || (mask & 31) != 31 || learned(5)) continue;
            sequence = i == sequence ? sequence + 1 : (i == 0 ? 1 : 0);
            minecraft.player.playSound(net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME, 1f, 0.8f + sequence * 0.2f);
            if (sequence == POS.length) ClientPlayNetworking.send(new Skills.Learn(5));
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
