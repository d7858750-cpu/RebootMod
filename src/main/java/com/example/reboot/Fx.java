package com.example.reboot;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.particles.DustColorTransitionOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public class Fx {
    // от голубого к тёмно-синему
    private static final DustColorTransitionOptions DUST = new DustColorTransitionOptions(
            new Vector3f(0.35f, 0.9f, 1.0f), new Vector3f(0.04f, 0.1f, 0.5f), 1.2f);

    private static final net.minecraft.core.particles.DustParticleOptions PURPLE =
            new net.minecraft.core.particles.DustParticleOptions(new Vector3f(0.65f, 0.2f, 1.0f), 1.3f);

    // фиолетовый купол вокруг игрока
    public static void shield(ServerLevel l, Vec3 p) {
        for (int ring = 0; ring <= 5; ring++) {
            double up = Math.PI / 2 * ring / 5, r = 1.6 * Math.cos(up);
            for (int i = 0; i < 24; i++) {
                double a = Math.PI * 2 * i / 24 + l.getGameTime() * 0.05;
                l.sendParticles(PURPLE, p.x + Math.cos(a) * r, p.y + 0.2 + Math.sin(up) * 2.2,
                        p.z + Math.sin(a) * r, 1, 0, 0, 0, 0);
            }
        }
    }

    public static void burst(ServerLevel l, Vec3 p) {
        l.sendParticles(DUST, p.x, p.y + 1, p.z, 60, 0.4, 0.7, 0.4, 0);
    }

    public static void ring(ServerLevel l, Vec3 p, double radius, double height) {
        for (int i = 0; i < 48; i++) {
            double a = Math.PI * 2 * i / 48;
            l.sendParticles(DUST, p.x + Math.cos(a) * radius, p.y + height, p.z + Math.sin(a) * radius,
                    1, 0, 0, 0, 0);
        }
    }

    public static void line(ServerLevel l, Vec3 a, Vec3 b) {
        int steps = (int) (a.distanceTo(b) * 4) + 1;
        for (int i = 0; i <= steps; i++) {
            Vec3 p = a.lerp(b, (double) i / steps);
            l.sendParticles(DUST, p.x, p.y, p.z, 1, 0, 0, 0, 0);
        }
    }

    private static void sound(ServerLevel l, Vec3 p, SoundEvent s, float pitch) {
        l.playSound(null, p.x, p.y, p.z, s, SoundSource.PLAYERS, 0.8f, pitch);
    }

    // id: 0 Лаг, 1 Откат, 2 Глитч, 3 Взлом, 4 Фантом. from — где игрок был до способности
    public static void used(ServerPlayer p, int id, Vec3 from, int cooldown) {
        ServerLevel l = p.serverLevel();
        Vec3 to = p.position();
        switch (id) {
            case 0 -> {
                for (double r = 2; r <= 8; r += 3) ring(l, to, r, 0.2);
                sound(l, to, SoundEvents.BEACON_DEACTIVATE, 0.7f);
            }
            case 1 -> {
                line(l, from.add(0, 1, 0), to.add(0, 1, 0));
                for (double h = 0; h <= 2; h += 0.5) ring(l, to, 0.8, h);
                sound(l, to, SoundEvents.RESPAWN_ANCHOR_CHARGE, 1.6f);
            }
            case 2 -> {
                burst(l, from);
                burst(l, to);
                line(l, from.add(0, 1, 0), to.add(0, 1, 0));
                sound(l, to, SoundEvents.ENDERMAN_TELEPORT, 1.7f);
            }
            case 3 -> sound(l, to, SoundEvents.BEACON_ACTIVATE, 1.8f);
            case 5 -> {
                shield(l, to);
                sound(l, to, SoundEvents.BEACON_ACTIVATE, 0.6f);
            }
            default -> {
                burst(l, to);
                ring(l, to, 1, 0.1);
                sound(l, to, SoundEvents.ILLUSIONER_MIRROR_MOVE, 1.2f);
            }
        }
        ServerPlayNetworking.send(p, new CooldownSync(id, cooldown));
    }
}
