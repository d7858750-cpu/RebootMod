package com.example.reboot.client;

import com.example.reboot.Gear;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.Vec3;

public class Glasses {
    public static boolean worn() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.player.getItemBySlot(EquipmentSlot.HEAD).is(Gear.GLASSES);
    }

    public static boolean highlights(Entity e) {
        return e instanceof Mob && worn() && e.distanceToSqr(Minecraft.getInstance().player) <= 24 * 24;
    }

    // Рамка и информация о цели под прицелом
    static void draw(GuiGraphics g) {
        if (!worn()) return;
        Minecraft mc = Minecraft.getInstance();
        int w = g.guiWidth(), h = g.guiHeight();
        for (int x : new int[]{4, w - 24}) {
            g.fill(x, 4, x + 20, 5, 0xAA46D7FF);
            g.fill(x, h - 5, x + 20, h - 4, 0xAA46D7FF);
        }
        for (int x : new int[]{4, w - 5}) {
            g.fill(x, 5, x + 1, 24, 0xAA46D7FF);
            g.fill(x, h - 24, x + 1, h - 5, 0xAA46D7FF);
        }
        Vec3 eye = mc.player.getEyePosition(), look = mc.player.getLookAngle();
        Mob target = null;
        double best = 0.985;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof Mob m) || !highlights(m) || !mc.player.hasLineOfSight(m)) continue;
            double dot = m.getBoundingBox().getCenter().subtract(eye).normalize().dot(look);
            if (dot > best) { best = dot; target = m; }
        }
        if (target == null) return;
        boolean bad = target instanceof Enemy;
        String info = target.getName().getString() + "  " + (int) Math.ceil(target.getHealth())
                + "/" + (int) target.getMaxHealth();
        g.drawCenteredString(mc.font, info, w / 2, h / 2 + 12, 0xFFCDF3FF);
        g.drawCenteredString(mc.font, bad ? "УГРОЗА" : "БЕЗОПАСНО", w / 2, h / 2 + 23,
                bad ? 0xFFFF4040 : 0xFF46A0FF);
    }
}
