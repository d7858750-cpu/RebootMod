package com.example.reboot.client;

import com.example.reboot.Abilities;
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
        CyberArmor.init();
        Dome.init();
        Effects.init();
        DragonClient.init();
        SecretClient.init();
        GunRenderer.init();
        EnergyWeapons.init();
        ClientPlayNetworking.registerGlobalReceiver(com.example.reboot.Skills.Sync.TYPE,
                (m, ctx) -> {
                    SkillScreen.mask = m.mask();
                    ClassScreen.needed = (m.mask() & 0x300) == 0;
                });
        ClassScreen.register();
        KeyMapping menu = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.reboot.menu", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, "category.reboot"));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (menu.consumeClick()) {
                if (client.player != null) client.setScreen(new SkillScreen());
            }
        });
        EntityRendererRegistry.register(Reboot.PHANTOM, PhantomRenderer::new);
        KeyMapping key = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.reboot.phantom", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, "category.reboot"));
        String[] names = {"lag", "rollback", "glitch", "hack"};
        int[] codes = {GLFW.GLFW_KEY_Z, GLFW.GLFW_KEY_X, GLFW.GLFW_KEY_G, GLFW.GLFW_KEY_V};
        KeyMapping[] keys = new KeyMapping[4];
        for (int i = 0; i < 4; i++) {
            keys[i] = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                    "key.reboot." + names[i], InputConstants.Type.KEYSYM, codes[i], "category.reboot"));
        }
        KeyMapping toggle = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.reboot.toggle", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, "category.reboot"));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (toggle.consumeClick()) CooldownHud.toggle();
        });
        KeyMapping shield = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.reboot.shield", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, "category.reboot"));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (shield.consumeClick()) {
                if (client.player != null && CooldownHud.enabled) {
                    ClientPlayNetworking.send(new Abilities.Cast(Abilities.SHIELD));
                }
            }
        });
        KeyMapping clones = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.reboot.clones", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_J, "category.reboot"));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (clones.consumeClick()) {
                if (client.player != null && CooldownHud.enabled) {
                    ClientPlayNetworking.send(new Abilities.Cast(Abilities.CLONES));
                }
            }
        });
        CooldownHud.init(new KeyMapping[]{key, keys[0], keys[1], keys[2], keys[3], shield, clones});
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            for (int i = 0; i < 4; i++) {
                while (keys[i].consumeClick()) {
                    if (client.player != null && CooldownHud.enabled) ClientPlayNetworking.send(new Abilities.Cast(i));
                }
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (key.consumeClick()) {
                if (client.player != null && CooldownHud.enabled) ClientPlayNetworking.send(new CastPhantom());
            }
        });
    }
}
