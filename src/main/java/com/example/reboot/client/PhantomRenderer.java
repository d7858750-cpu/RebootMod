package com.example.reboot.client;

import com.example.reboot.PhantomEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import java.util.UUID;

public class PhantomRenderer extends LivingEntityRenderer<PhantomEntity, PlayerModel<PhantomEntity>> {
    private final PlayerModel<PhantomEntity> wide;
    private final PlayerModel<PhantomEntity> slim;

    public PhantomRenderer(EntityRendererProvider.Context context) {
        super(context, new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER), false), 0f);
        wide = model;
        slim = new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER_SLIM), true);
    }

    private PlayerSkin skin(PhantomEntity entity) {
        UUID id = entity.getOwnerId() != null ? entity.getOwnerId() : entity.getUUID();
        PlayerInfo info = Minecraft.getInstance().getConnection().getPlayerInfo(id);
        return info != null ? info.getSkin() : DefaultPlayerSkin.get(id);
    }

    @Override
    public void render(PhantomEntity entity, float yaw, float partial, PoseStack pose,
                       MultiBufferSource buffers, int light) {
        model = skin(entity).model() == PlayerSkin.Model.SLIM ? slim : wide;
        int alpha = 140 + (int) (40 * Math.sin((entity.tickCount + partial) * 0.6));
        MultiBufferSource hologram = type -> new Tinted(buffers.getBuffer(type), alpha);
        super.render(entity, yaw, partial, pose, hologram, 0xF000F0);
    }

    @Override
    public ResourceLocation getTextureLocation(PhantomEntity entity) { return skin(entity).texture(); }

    @Override
    protected RenderType getRenderType(PhantomEntity e, boolean visible, boolean translucent, boolean glowing) {
        return RenderType.entityTranslucent(getTextureLocation(e));
    }

    @Override
    protected void scale(PhantomEntity e, PoseStack pose, float partial) { pose.scale(0.9375f, 0.9375f, 0.9375f); }

    @Override
    protected boolean shouldShowName(PhantomEntity e) { return false; }

    // Красит модель в голубой цвет и делает полупрозрачной
    private record Tinted(VertexConsumer base, int alpha) implements VertexConsumer {
        public VertexConsumer addVertex(float x, float y, float z) { base.addVertex(x, y, z); return this; }
        public VertexConsumer setColor(int r, int g, int b, int a) { base.setColor(80, 220, 255, alpha); return this; }
        public VertexConsumer setUv(float u, float v) { base.setUv(u, v); return this; }
        public VertexConsumer setUv1(int u, int v) { base.setUv1(u, v); return this; }
        public VertexConsumer setUv2(int u, int v) { base.setUv2(u, v); return this; }
        public VertexConsumer setNormal(float x, float y, float z) { base.setNormal(x, y, z); return this; }
    }
}
