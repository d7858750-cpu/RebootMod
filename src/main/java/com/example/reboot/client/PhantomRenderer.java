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

    private static PlayerSkin fileSkin;
    private static boolean fileChecked;

    // свой скин из config/reboot_skin.png (нужно, если лаунчер прячет скин от модов)
    private static PlayerSkin fileSkin() {
        if (fileChecked) return fileSkin;
        fileChecked = true;
        java.nio.file.Path path = net.fabricmc.loader.api.FabricLoader.getInstance()
                .getConfigDir().resolve("reboot_skin.png");
        if (!java.nio.file.Files.exists(path)) return null;
        try (java.io.InputStream in = java.nio.file.Files.newInputStream(path)) {
            com.mojang.blaze3d.platform.NativeImage image = com.mojang.blaze3d.platform.NativeImage.read(in);
            boolean thin = image.getHeight() == 64 && image.getWidth() == 64 && (image.getPixelRGBA(54, 20) >>> 24) == 0;
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath("reboot", "own_skin");
            Minecraft.getInstance().getTextureManager().register(id,
                    new net.minecraft.client.renderer.texture.DynamicTexture(image));
            fileSkin = new PlayerSkin(id, null, null, null,
                    thin ? PlayerSkin.Model.SLIM : PlayerSkin.Model.WIDE, false);
        } catch (java.io.IOException e) {
            fileSkin = null;
        }
        return fileSkin;
    }

    private PlayerSkin skin(PhantomEntity entity) {
        UUID id = entity.getOwnerId() != null ? entity.getOwnerId() : entity.getUUID();
        net.minecraft.client.player.LocalPlayer me = Minecraft.getInstance().player;
        if (me != null && id.equals(me.getUUID()) && fileSkin() != null) return fileSkin();
        if (entity.level().getPlayerByUUID(id) instanceof net.minecraft.client.player.AbstractClientPlayer owner) {
            return owner.getSkin();
        }
        PlayerInfo info = Minecraft.getInstance().getConnection().getPlayerInfo(id);
        return info != null ? info.getSkin() : DefaultPlayerSkin.get(id);
    }

    @Override
    public void render(PhantomEntity entity, float yaw, float partial, PoseStack pose,
                       MultiBufferSource buffers, int light) {
        model = skin(entity).model() == PlayerSkin.Model.SLIM ? slim : wide;
        int alpha = 200 + (int) (30 * Math.sin((entity.tickCount + partial) * 0.6));
        int[] color = entity.isFighter() ? Effects.shimmer(entity.tickCount + partial) : new int[]{170, 230, 255};
        MultiBufferSource hologram = type -> new Tinted(buffers.getBuffer(type), alpha, color);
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
    private record Tinted(VertexConsumer base, int alpha, int[] c) implements VertexConsumer {
        public VertexConsumer addVertex(float x, float y, float z) { base.addVertex(x, y, z); return this; }
        public VertexConsumer setColor(int r, int g, int b, int a) { base.setColor(c[0], c[1], c[2], alpha); return this; }
        public VertexConsumer setUv(float u, float v) { base.setUv(u, v); return this; }
        public VertexConsumer setUv1(int u, int v) { base.setUv1(u, v); return this; }
        public VertexConsumer setUv2(int u, int v) { base.setUv2(u, v); return this; }
        public VertexConsumer setNormal(float x, float y, float z) { base.setNormal(x, y, z); return this; }
    }
}
