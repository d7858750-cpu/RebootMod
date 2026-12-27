package com.example.reboot.client;

import com.example.reboot.CastPhantom;
import com.example.reboot.Reboot;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;

public class RebootClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        EntityRendererRegistry.register(Reboot.PHANTOM, PhantomRenderer::new);
        KeyMapping key = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.reboot.phantom", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, "category.reboot"));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (key.consumeClick()) {
                if (client.player != null) ClientPlayNetworking.send(new CastPhantom());
            }
        });
    }
}
