package com.example.reboot.client;

import com.example.reboot.Secret;
import com.example.reboot.Skills;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import com.mojang.math.Axis;
import org.lwjgl.glfw.GLFW;

public class SecretClient {
    public static KeyMapping key;

    public static void init() {
        BlockRenderLayerMap.INSTANCE.putBlocks(RenderType.translucent(), Secret.GHOSTS);
        EntityRendererRegistry.register(Secret.PORTAL, PortalRenderer::new);
        key = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.reboot.portal", GLFW.GLFW_KEY_U, "category.reboot"));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (key.consumeClick()) {
                if (mc.player != null && CooldownHud.enabled) ClientPlayNetworking.send(new Skills.Learn(100));
            }
        });
    }

    // белый → голубой → тёмно-синий → фиолетовый
    public static int[] secretColor(double time) {
        int[][] c = {{255, 255, 255}, {90, 200, 255}, {30, 50, 170}, {160, 70, 255}};
        double t = (time * 0.04) % 4;
        int i = (int) t;
        double k = t - i;
        int[] a = c[i], b = c[(i + 1) % 4];
        return new int[]{(int) (a[0] + (b[0] - a[0]) * k), (int) (a[1] + (b[1] - a[1]) * k), (int) (a[2] + (b[2] - a[2]) * k)};
    }

    // портал-ромб из светящихся кубиков-пикселей
    private static class PortalRenderer extends EntityRenderer<Secret.Portal> {
        PortalRenderer(EntityRendererProvider.Context ctx) { super(ctx); }

        @Override
        public ResourceLocation getTextureLocation(Secret.Portal e) { return InventoryMenu.BLOCK_ATLAS; }

        @Override
        public void render(Secret.Portal e, float yaw, float partial, PoseStack pose,
                           MultiBufferSource buffers, int light) {
            float age = e.tickCount + partial, grow = Math.min(1f, age / 12f);
            pose.pushPose();
            pose.translate(0, 1.45 + Math.sin(age * 0.08) * 0.08, 0);
            pose.mulPose(Axis.YP.rotationDegrees(-entityRenderDispatcher.camera.getYRot()));
            pose.scale(grow, grow, grow);
            VertexConsumer out = buffers.getBuffer(RenderType.debugQuads());
            var m = pose.last().pose();
            float px = 0.14f;
            for (int x = -5; x <= 5; x++) {
                for (int y = -10; y <= 10; y++) {
                    double d = Math.abs(x) / 5.0 + Math.abs(y) / 10.0;
                    if (d > 1.02) continue;
                    boolean rim = d > 0.76;
                    int[] c = secretColor(age + (rim ? 0 : d * 40 + Math.sin(x * 1.7 + y + age * 0.2) * 8));
                    int alpha = rim ? 255 : (int) (90 + 130 * d);
                    float x0 = x * px - px / 2, y0 = y * px - px / 2, x1 = x0 + px, y1 = y0 + px;
                    int r = rim ? (c[0] + 255) / 2 : c[0] / 2, g = rim ? (c[1] + 255) / 2 : c[1] / 2, b = rim ? 255 : c[2];
                    out.addVertex(m, x0, y0, 0).setColor(r, g, b, alpha);
                    out.addVertex(m, x1, y0, 0).setColor(r, g, b, alpha);
                    out.addVertex(m, x1, y1, 0).setColor(r, g, b, alpha);
                    out.addVertex(m, x0, y1, 0).setColor(r, g, b, alpha);
                }
            }
            pose.popPose();
        }
    }
}
