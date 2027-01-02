package com.example.reboot.client;

import com.example.reboot.Dragon;
import com.example.reboot.Skills;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;
import java.util.HashMap;
import java.util.Map;

public class DragonClient {
    private static final class State {
        int ticks, breath, age, land;
        float fly, lastFly, phase, lastPhase, glide, pitch, lastPitch, roll, lastRoll, yaw;
    }
    private static final Map<Integer, State> DRAGONS = new HashMap<>();
    private static CameraType before;

    public static boolean transformed() {
        var p = Minecraft.getInstance().player;
        return p != null && DRAGONS.containsKey(p.getId());
    }

    public static void init() {
        KeyMapping form = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.reboot.dragon", GLFW.GLFW_KEY_N, "category.reboot"));
        KeyMapping breath = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.reboot.breath", GLFW.GLFW_KEY_M, "category.reboot"));

        ClientPlayNetworking.registerGlobalReceiver(Dragon.Sync.TYPE, (m, context) -> {
            boolean me = context.player().getId() == m.entity();
            var options = Minecraft.getInstance().options;
            if (m.ticks() <= 0) {
                if (DRAGONS.remove(m.entity()) != null && me && before != null) options.setCameraType(before);
                return;
            }
            State s = DRAGONS.get(m.entity());
            if (s == null) {
                DRAGONS.put(m.entity(), s = new State());
                if (me) { before = options.getCameraType(); options.setCameraType(CameraType.THIRD_PERSON_BACK); }
            }
            s.ticks = m.ticks();
            s.breath = m.breath();
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> DRAGONS.clear());
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (form.consumeClick()) if (mc.player != null) ClientPlayNetworking.send(new Skills.Learn(101));
            while (breath.consumeClick()) if (mc.player != null) ClientPlayNetworking.send(new Skills.Learn(102));
            if (mc.level == null || mc.isPaused()) return;
            DRAGONS.forEach((id, s) -> {
                var e = mc.level.getEntity(id);
                if (e == null) return;
                s.age++;
                if (s.breath > 0) s.breath--;
                if (s.land > 0) s.land--;
                boolean air = mc.level.noCollision(e, e.getBoundingBox().move(0, -0.6, 0));
                s.lastFly = s.fly;
                if (!air && s.fly > 0.8f) s.land = 10; // анимация приземления
                s.fly = Mth.clamp(s.fly + (air ? 0.15f : -0.3f), 0, 1);
                // подъём — частые взмахи, спуск — планирование, поворот — крен
                float vy = (float) (e.getY() - e.yOld);
                float speed = (float) Math.hypot(e.getX() - e.xOld, e.getZ() - e.zOld);
                s.glide += ((air && (vy < -0.1f || speed > 0.7f) ? 1 : 0) - s.glide) * 0.1f;
                s.lastPhase = s.phase;
                s.phase += (0.24f + Math.max(0, vy) * 0.5f) * (1 - 0.8f * s.glide);
                s.lastPitch = s.pitch;
                s.pitch += ((air ? Mth.clamp(vy * 55 - speed * 8, -35, 35) : 0) - s.pitch) * 0.15f;
                float turn = Mth.wrapDegrees(e.getYRot() - s.yaw);
                s.yaw = e.getYRot();
                s.lastRoll = s.roll;
                s.roll += ((air ? Mth.clamp(turn * 4, -40, 40) : 0) - s.roll) * 0.12f;
            });
        });
        HudRenderCallback.EVENT.register((g, delta) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.options.hideGui) return;
            State s = DRAGONS.get(mc.player.getId());
            if (s != null) {
                g.drawCenteredString(mc.font, Component.translatable("hud.reboot.dragon", s.ticks / 20),
                        g.guiWidth() / 2, 12, 0xFF8FEFFF);
            }
        });
    }

    // вызывается из миксина: рисует дракона вместо игрока
    public static boolean render(AbstractClientPlayer player, float partial, PoseStack pose,
                                 MultiBufferSource buffers, int light) {
        State s = DRAGONS.get(player.getId());
        if (s == null) return false;
        float age = s.age + partial;
        float intro = Math.min(1f, age / 40f);
        float pop = 1 - (float) Math.pow(1 - Math.min(1f, age / 16f), 3);
        float scale = 1.15f * (0.35f + 0.65f * pop);
        float fly = Mth.lerp(partial, s.lastFly, s.fly);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180 - Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot)));
        pose.translate(0, 1.4 + (1 - intro) * 1.2, 0); // опускается сверху и раскрывается
        pose.mulPose(Axis.XP.rotationDegrees(Mth.lerp(partial, s.lastPitch, s.pitch)));
        pose.mulPose(Axis.ZP.rotationDegrees(Mth.lerp(partial, s.lastRoll, s.roll)));
        pose.translate(0, -1.4, 0);
        pose.scale(-scale, -scale, scale);
        pose.translate(0, -1.5, 0);
        DragonModel.render(pose, buffers, light, new DragonModel.Pose(age, fly,
                Mth.lerp(partial, s.lastPhase, s.phase), s.glide, intro,
                Mth.sin(player.getAttackAnim(partial) * Mth.PI), Math.min(1f, s.breath / 8f), s.land / 10f));
        pose.popPose();
        return true;
    }
}
