package com.example.reboot;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

public class Fx {
    private static void send(ServerLevel l, int kind, Vec3 a, Vec3 b, double size) {
        for (ServerPlayer p : l.players()) {
            if (p.position().distanceToSqr(a) < 64 * 64) {
                ServerPlayNetworking.send(p, new FxMsg(kind, a, b, (float) size));
            }
        }
    }

    public static void burst(ServerLevel l, Vec3 p) { send(l, 2, p, p, 1); }

    public static void ring(ServerLevel l, Vec3 p, double radius, double height) {
        Vec3 c = p.add(0, height, 0);
        send(l, 0, c, c, radius);
    }

    public static void line(ServerLevel l, Vec3 a, Vec3 b) { send(l, 1, a, b, 1); }

    // трассер пули: цвет 1 голубой, 2 фиолетовый, 3 оранжевый
    public static void tracer(ServerLevel l, Vec3 a, Vec3 b, int color) { send(l, 4, a, b, color); }

    public static void spawn(ServerLevel l, Vec3 p) {
        send(l, 3, p, p, 1);
        sound(l, p, SoundEvents.BEACON_ACTIVATE, 1.6f);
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
            case 5, 6 -> {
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
