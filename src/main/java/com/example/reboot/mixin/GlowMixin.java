package com.example.reboot.mixin;

import com.example.reboot.client.Glasses;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public class GlowMixin {
    @Inject(method = "shouldEntityAppearGlowing", at = @At("HEAD"), cancellable = true)
    private void reboot$glow(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (Glasses.highlights(entity)) cir.setReturnValue(true);
    }
}
