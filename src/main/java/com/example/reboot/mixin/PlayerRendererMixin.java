package com.example.reboot.mixin;

import com.example.reboot.PhantomEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Пока активен Фантом, скрывает игрока целиком: вместе с бронёй и предметом в руке
@Mixin(PlayerRenderer.class)
public class PlayerRendererMixin {
    @Inject(method = "render(Lnet/minecraft/client/player/AbstractClientPlayer;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"), cancellable = true)
    private void reboot$hide(AbstractClientPlayer player, float yaw, float partial, PoseStack pose,
                             MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (com.example.reboot.client.DragonClient.render(player, partial, pose, buffers, light)) {
            ci.cancel();
            return;
        }
        if (player.isInvisible() && !player.level().getEntitiesOfClass(PhantomEntity.class,
                player.getBoundingBox().inflate(64), p -> !p.isFighter() && p.isOwnedBy(player.getUUID())).isEmpty()) {
            ci.cancel();
        }
    }
}
