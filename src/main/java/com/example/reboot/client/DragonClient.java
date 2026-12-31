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
    private static final class State { int ticks, breath, age, land; float fly, lastFly; }
    private static final Map<Integer, State> DRAGONS = new HashMap<>();
    private static CameraType before;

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
        float grow = Math.min(1f, age / 30f);
        float scale = 1.15f * (0.15f + 0.85f * grow);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180 - Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot)
                + (1 - grow) * 720)); // закрутка при превращении
        pose.scale(-scale, -scale, scale);
        pose.translate(0, -1.5, 0);
        float breath = Math.min(1f, s.breath / 8f);
        DragonModel.render(pose, buffers, light, new DragonModel.Pose(age, Mth.lerp(partial, s.lastFly, s.fly),
                player.walkAnimation.position(partial), player.walkAnimation.speed(partial),
                Mth.sin(player.getAttackAnim(partial) * Mth.PI), breath, s.land / 10f));
        pose.popPose();
        return true;
    }
}
