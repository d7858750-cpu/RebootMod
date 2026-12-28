package com.example.reboot.client;

import com.example.reboot.Guns;
import com.example.reboot.Reboot;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.Item;

// Отдача, ход затвора, вспышка у дула и перезарядка
public class GunRenderer {
    private static int shot, shotMax = 1, reload, reloadMax = 1;

    public static void init() {
        String[] names = {"cyber_pistol", "cyber_revolver", "cyber_shotgun"};
        ModelLoadingPlugin.register(plugin -> {
            for (String n : names) plugin.addModels(id(n, "body"), id(n, "slide"));
        });
        // высота и положение дула берутся из моделей
        register(Guns.PISTOL, names[0], 0.573f, 0.167f, 1f);
        register(Guns.REVOLVER, names[1], 0.573f, 0.115f, 1.7f);
        register(Guns.SHOTGUN, names[2], 0.583f, -0.167f, 2f);
        ClientPlayNetworking.registerGlobalReceiver(Guns.Anim.TYPE, (m, ctx) -> {
            if (m.reload()) {
                reload = reloadMax = m.ticks();
            } else {
                shot = shotMax = m.ticks();
                var p = ctx.player();
                p.setXRot(p.getXRot() - (p.getMainHandItem().is(Guns.PISTOL) ? 1.2f : 3.5f)); // подброс камеры
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (mc.isPaused()) return;
            if (shot > 0) shot--;
            if (reload > 0) reload--;
        });
    }

    private static ResourceLocation id(String name, String part) {
        return ResourceLocation.fromNamespaceAndPath(Reboot.ID, "item/" + name + "_" + part);
    }

    private static void register(Item item, String name, float muzzleY, float muzzleZ, float power) {
        BuiltinItemRendererRegistry.INSTANCE.register(item, (stack, mode, pose, buffers, light, overlay) -> {
            Minecraft mc = Minecraft.getInstance();
            float partial = mc.getTimer().getGameTimeDeltaPartialTick(false);
            boolean held = mode.firstPerson() && mc.player != null && mc.player.getMainHandItem().is(item);
            float kick = held && shot > 0 ? (shot - partial) / shotMax : 0;
            float turn = held && reload > 0 ? (float) Math.sin(Math.PI * (1 - (reload - partial) / reloadMax)) : 0;
            pose.pushPose();
            // отдача и перезарядка вокруг центра модели
            pose.translate(0.5, 0.5 - turn * 0.25, 0.5 + kick * 0.12 * power);
            pose.mulPose(Axis.XP.rotationDegrees(kick * 12 * power - turn * 35));
            pose.mulPose(Axis.ZP.rotationDegrees(turn * 45));
            pose.translate(-0.5, -0.5, -0.5);
            draw(id(name, "body"), pose, buffers, light, overlay);
            pose.pushPose();
            pose.translate(0, 0, kick * 0.14 + turn * 0.1); // затвор или цевьё
            draw(id(name, "slide"), pose, buffers, light, overlay);
            pose.popPose();
            if (held && shot > 0 && shotMax - shot < 2) flash(pose, buffers, muzzleY, muzzleZ, 0.09f * power);
            pose.popPose();
        });
    }

    private static void draw(ResourceLocation id, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Minecraft mc = Minecraft.getInstance();
        BakedModel model = mc.getModelManager().getModel(id);
        if (model == null) return;
        VertexConsumer out = buffers.getBuffer(RenderType.entityCutout(InventoryMenu.BLOCK_ATLAS));
        mc.getBlockRenderer().getModelRenderer().renderModel(pose.last(), out, null, model, 1, 1, 1, light, overlay);
    }

    private static void flash(PoseStack pose, MultiBufferSource buffers, float y, float z, float s) {
        VertexConsumer out = buffers.getBuffer(RenderType.lightning());
        var m = pose.last().pose();
        for (int i = 0; i < 4; i++) {
            double a = i * Math.PI / 4;
            float x = (float) Math.cos(a) * s, h = (float) Math.sin(a) * s;
            out.addVertex(m, 0.5f - x, y - h, z).setColor(120, 220, 255, 255);
            out.addVertex(m, 0.5f - h * 0.2f, y + x * 0.2f, z - s).setColor(255, 255, 255, 255);
            out.addVertex(m, 0.5f + x, y + h, z).setColor(120, 220, 255, 255);
            out.addVertex(m, 0.5f + h * 0.2f, y - x * 0.2f, z + s * 0.3f).setColor(255, 255, 255, 255);
        }
    }
}
