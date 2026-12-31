package com.example.reboot;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.*;

// Скилы класса дракона в обычной форме: 0 копьё, 1 рывок, 2 взрыв холода, 3 ледяная кожа
public class IceSkills {
    private static final int[] COOLDOWN = {120, 200, 400, 600};
    private static final Map<UUID, long[]> READY = new HashMap<>();

    public static void cast(ServerPlayer p, int id) {
        if (id < 0 || id > 3 || !p.isAlive() || p.isSpectator()) return;
        long now = p.server.getTickCount();
        long[] ready = READY.computeIfAbsent(p.getUUID(), k -> new long[4]);
        long left = ready[id] - now;
        if (left > 0 && left <= COOLDOWN[id]) {
            p.displayClientMessage(Component.translatable("msg.reboot.wait", (left + 19) / 20), true);
            return;
        }
        ready[id] = now + COOLDOWN[id];
        ServerLevel l = p.serverLevel();
        Vec3 start = p.position(), look = p.getLookAngle(), eye = p.getEyePosition();
        switch (id) {
            case 0 -> { // ледяное копьё: пробивает всех на 20 блоков
                Set<Mob> done = new HashSet<>();
                for (int i = 1; i <= 20; i++) {
                    for (Mob m : enemies(l, eye.add(look.scale(i)), 1.2)) if (done.add(m)) freeze(p, m, 9, 60);
                }
                Fx.tracer(l, eye.add(0, -0.3, 0), eye.add(look.scale(20)), 1);
                Fx.line(l, eye.add(0, -0.3, 0), eye.add(look.scale(20)));
            }
            case 1 -> { // морозный рывок
                Vec3 dir = new Vec3(look.x, 0, look.z).normalize();
                double reached = 0;
                for (int i = 1; i <= 8 && l.noCollision(p, p.getBoundingBox().move(dir.scale(i))); i++) {
                    reached = i;
                    for (Mob m : enemies(l, start.add(dir.scale(i)), 1.5)) freeze(p, m, 4, 60);
                    Fx.ring(l, start.add(dir.scale(i)), 0.8, 0.2);
                }
                Vec3 end = start.add(dir.scale(reached));
                p.teleportTo(end.x, end.y, end.z);
            }
            case 2 -> { // взрыв холода вокруг
                for (Mob m : enemies(l, start, 7)) freeze(p, m, 6, 100);
                for (double r = 2; r <= 7; r += 1.7) Fx.ring(l, start, r, 0.2);
                Fx.spawn(l, start);
            }
            default -> { // ледяная кожа
                p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 160, 1));
                p.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 160, 2));
                Fx.burst(l, start);
            }
        }
        l.playSound(null, start.x, start.y, start.z, SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1f, 0.7f);
        ServerPlayNetworking.send(p, new CooldownSync(id, COOLDOWN[id]));
    }

    private static List<Mob> enemies(ServerLevel l, Vec3 p, double r) {
        return l.getEntitiesOfClass(Mob.class, new AABB(p, p).inflate(r), m -> m instanceof Enemy && m.isAlive());
    }

    private static void freeze(ServerPlayer p, Mob m, float damage, int ticks) {
        m.invulnerableTime = 0;
        m.hurt(p.damageSources().playerAttack(p), damage);
        m.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks, 5));
        Fx.ring(p.serverLevel(), m.position(), 0.8, 1.0);
    }
}
