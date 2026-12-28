package com.example.reboot.client;

import com.example.reboot.Reboot;
import com.example.reboot.Weapons;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.Item;

// Рукоять освещается как обычно, а энергетическое лезвие светится и пульсирует
public class EnergyWeapons {
    public static void init() {
        ModelLoadingPlugin.register(plugin -> {
            for (String name : new String[]{"rift_blade", "void_scythe"}) {
                plugin.addModels(id(name, "handle"), id(name, "core"), id(name, "aura"));
            }
        });
        register(Weapons.SWORD, "rift_blade");
        register(Weapons.SCYTHE, "void_scythe");
    }

    private static ResourceLocation id(String name, String part) {
        return ResourceLocation.fromNamespaceAndPath(Reboot.ID, "item/" + name + "_" + part);
    }

    private static void register(Item item, String name) {
        BuiltinItemRendererRegistry.INSTANCE.register(item, (stack, mode, pose, buffers, light, overlay) -> {
            float pulse = 0.85f + 0.15f * (float) Math.sin(System.currentTimeMillis() / 180.0);
            draw(id(name, "handle"), pose, buffers, light, overlay, 1f);
            draw(id(name, "core"), pose, buffers, 0xF000F0, overlay, pulse);
            draw(id(name, "aura"), pose, buffers, 0xF000F0, overlay, pulse);
        });
    }

    private static void draw(ResourceLocation id, PoseStack pose, MultiBufferSource buffers,
                             int light, int overlay, float bright) {
        Minecraft mc = Minecraft.getInstance();
        BakedModel model = mc.getModelManager().getModel(id);
        if (model == null) return;
        VertexConsumer out = buffers.getBuffer(RenderType.entityTranslucent(InventoryMenu.BLOCK_ATLAS));
        mc.getBlockRenderer().getModelRenderer().renderModel(pose.last(), out, null, model,
                bright, bright, bright, light, overlay);
    }
}
