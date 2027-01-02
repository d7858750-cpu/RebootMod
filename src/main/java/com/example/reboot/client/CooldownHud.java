package com.example.reboot.client;

import com.example.reboot.CooldownSync;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import java.util.Arrays;

public class CooldownHud {
    private static final int[] left = new int[12];
    private static final int[] total = new int[12];
    private static final String[] NAMES = {"lag", "rollback", "glitch", "hack", "phantom", "shield", "clones", "portal"};
    private static final int[] ORDER = {4, 0, 1, 2, 3, 5};
    private static int flash, flashColor = 0x2090FF;
    public static boolean enabled = true;
    private static int anim = 8, notice;

    public static void toggle() {
        enabled = !enabled;
        notice = 30;
    }

    // keys идут в порядке ORDER: Фантом, Лаг, Откат, Глитч, Взлом
    public static void init(KeyMapping[] keys) {
        ClientPlayNetworking.registerGlobalReceiver(CooldownSync.TYPE, (payload, context) -> {
            left[payload.id()] = total[payload.id()] = payload.ticks();
            flash = 12;
            if (payload.id() == 5) Dome.start();
            flashColor = payload.id() == 5 ? 0x9030FF : 0x2090FF;
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.isPaused()) return;
            for (int i = 0; i < left.length; i++) if (left[i] > 0) left[i]--;
            if (flash > 0) flash--;
            if (notice > 0) notice--;
            anim = Math.max(0, Math.min(8, anim + (enabled ? 1 : -1)));
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            Arrays.fill(left, 0);
            flash = 0;
        });
        HudRenderCallback.EVENT.register((g, delta) -> draw(g, keys, delta.getGameTimeDeltaPartialTick(false)));
    }

    private static void draw(GuiGraphics g, KeyMapping[] keys, float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.player == null) return;

        // синяя вспышка по краям экрана при использовании
        int w = g.guiWidth(), h = g.guiHeight();
        for (int i = 0; flash > 0 && i < 4; i++) {
            int color = (flash * (4 - i) * 3) << 24 | flashColor;
            int a = i * 3, b = a + 3;
            g.fill(a, a, w - a, b, color);
            g.fill(a, h - b, w - a, h - a, color);
            g.fill(a, b, b, h - b, color);
            g.fill(w - b, b, w - a, h - b, color);
        }

        Glasses.draw(g);
        if (notice > 0) {
            g.drawCenteredString(mc.font, Component.translatable(enabled ? "msg.reboot.on" : "msg.reboot.off"),
                    w / 2, h / 2 - 30, 0xFF46D7FF);
        }
        // плавный выезд панели
        float t = anim;
        if (enabled && anim < 8) t += partial;
        if (!enabled && anim > 0) t -= partial;
        t = Math.max(0f, Math.min(1f, t / 8f));
        if (t <= 0f) return;
        float ease = t * t * (3 - 2 * t);
        int x = w - 98 + Math.round((1 - ease) * 100), y = h / 2 - 60;
        java.util.List<Integer> shown = new java.util.ArrayList<>();
        for (int i : ORDER) if (i < 5 && SkillScreen.learned(i)) shown.add(i);
        if (com.example.reboot.Gear.fullTitan(mc.player)) shown.add(5);
        if (com.example.reboot.Gear.fullCyber(mc.player)) shown.add(6);
        if (SkillScreen.learned(5)) shown.add(7);
        boolean ice = (SkillScreen.mask & 0x100) != 0;
        if (ice) { // класс дракона: четыре ледяных скила на тех же клавишах
            shown.clear();
            int base = DragonClient.transformed() ? 8 : 0;
            for (int i = 0; i < 4; i++) shown.add(base + i);
        }
        int[] keyOf = {1, 2, 3, 4, 0, 5, 6, 0};
        for (int row = 0; row < shown.size(); row++, y += 24) {
            int id = shown.get(row);
            boolean ready = left[id] == 0;
            boolean violet = id == 5;
            int main = violet ? 0xFFB050FF : 0xFF46D7FF, dim = violet ? 0xFF5A2890 : 0xFF246096;
            if (id == 6) {
                int[] c = Effects.shimmer(mc.player.tickCount + partial);
                main = 0xFF000000 | c[0] << 16 | c[1] << 8 | c[2];
                dim = main;
            }
            panel(g, x, y, 94, 21, 0x780A1426, ready ? main : dim);
            panel(g, x + 3, y + 3, 15, 15, 0x6E0E203A, 0xFF183A60);
            if (id == 7) {
                int[] c = SecretClient.secretColor(mc.player.tickCount + partial);
                main = 0xFF000000 | c[0] << 16 | c[1] << 8 | c[2];
                dim = main;
            }
            String key = id == 7 ? SecretClient.key.getTranslatedKeyMessage().getString() : keys[keyOf[ice ? id % 8 : id]].getTranslatedKeyMessage().getString();
            g.drawCenteredString(mc.font, key.length() > 2 ? key.substring(0, 2) : key, x + 11, y + 7, main);
            g.drawString(mc.font, Component.translatable(ice ? "skill.reboot.ice" + id : "key.reboot." + NAMES[id]), x + 22, y + 5,
                    ready ? (violet ? 0xFFE6CCFF : 0xFFCDF3FF) : (violet ? 0xFF8A64B0 : 0xFF5A86B0));
            if (!ready) {
                String sec = String.valueOf((left[id] + 19) / 20);
                g.drawString(mc.font, sec, x + 90 - mc.font.width(sec), y + 5, main);
            }
            int bar = ready ? 68 : 68 * (total[id] - left[id]) / total[id];
            g.fill(x + 22, y + 16, x + 90, y + 18, 0xFF0E203A);
            g.fill(x + 22, y + 16, x + 22 + bar, y + 18, ready ? main : (violet ? 0xFF7030C0 : 0xFF2058B0));
        }
    }

    // панель со срезанными углами, как в ресурспаке
    private static void panel(GuiGraphics g, int x, int y, int w, int h, int fill, int line) {
        g.fill(x + 2, y + 1, x + w - 2, y + h - 1, fill);
        g.fill(x + 1, y + 2, x + 2, y + h - 2, fill);
        g.fill(x + w - 2, y + 2, x + w - 1, y + h - 2, fill);
        g.fill(x + 2, y, x + w - 2, y + 1, line);
        g.fill(x + 2, y + h - 1, x + w - 2, y + h, line);
        g.fill(x, y + 2, x + 1, y + h - 2, line);
        g.fill(x + w - 1, y + 2, x + w, y + h - 2, line);
        g.fill(x + 1, y + 1, x + 2, y + 2, line);
        g.fill(x + w - 2, y + 1, x + w - 1, y + 2, line);
        g.fill(x + 1, y + h - 2, x + 2, y + h - 1, line);
        g.fill(x + w - 2, y + h - 2, x + w - 1, y + h - 1, line);
    }
}
