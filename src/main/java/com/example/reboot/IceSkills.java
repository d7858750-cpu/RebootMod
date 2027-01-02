package com.example.reboot;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.*;

// Ледяные скилы: 0-3 в обычной форме, 8-11 в форме дракона
public class IceSkills {
    private static final int[] COOLDOWN = {100, 180, 360, 500, 0, 0, 0, 0, 240, 200, 260, 900};
    private static final Map<UUID, long[]> READY = new HashMap<>();
    private record Task(long at, Runnable run) {}
    private static final List<Task> TASKS = new ArrayList<>();

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            long now = server.getTickCount();
            List<Task> due = TASKS.stream().filter(t -> t.at() <= now || t.at() > now + 1200).toList();
            TASKS.removeAll(due);
            due.forEach(t -> t.run().run());
        });
    }

    private static void later(ServerPlayer p, int ticks, Runnable run) {
        TASKS.add(new Task(p.server.getTickCount() + ticks, run));
    }

    public static void cast(ServerPlayer p, int key) {
        if (key < 0 || key > 3 || !p.isAlive() || p.isSpectator() || Dragon.morphing(p)) return;
        int id = Dragon.active(p) ? key + 8 : key;
        long now = p.server.getTickCount();
        long[] ready = READY.computeIfAbsent(p.getUUID(), k -> new long[12]);
        long left = ready[id] - now;
        if (left > 0 && left <= COOLDOWN[id]) {
            p.displayClientMessage(Component.translatable("msg.reboot.wait", (left + 19) / 20), true);
            return;
        }
        ready[id] = now + COOLDOWN[id];
        switch (id) {
            case 0 -> lance(p);
            case 1 -> path(p);
            case 2 -> thorns(p);
            case 3 -> armor(p);
            case 8 -> hail(p);
            case 9 -> dive(p);
            case 10 -> gust(p);
            default -> zero(p);
        }
        ServerPlayNetworking.send(p, new CooldownSync(id, COOLDOWN[id]));
    }

    static List<Mob> enemies(ServerLevel l, Vec3 p, double r) {
        return l.getEntitiesOfClass(Mob.class, new AABB(p, p).inflate(r), m -> m instanceof Enemy && m.isAlive());
    }

    // урон, заморозка и кристаллы вокруг врага
    static void freeze(ServerPlayer p, Mob m, float damage, int ticks) {
        if (!m.isAlive()) return;
        m.invulnerableTime = 0;
        m.hurt(p.damageSources().playerAttack(p), damage);
        m.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks, 6));
        m.setTicksFrozen(m.getTicksRequiredToFreeze() + ticks);
        Fx.send(p.serverLevel(), 14, m.position(), new Vec3(ticks, m.getBbWidth(), 0), m.getBbHeight());
    }

    private static void sound(ServerLevel l, Vec3 p, SoundEvent s, float pitch) {
        l.playSound(null, p.x, p.y, p.z, s, SoundSource.PLAYERS, 1f, pitch);
    }

    private static Vec3 target(ServerPlayer p, double range) {
        Vec3 eye = p.getEyePosition();
        return p.serverLevel().clip(new ClipContext(eye, eye.add(p.getLookAngle().scale(range)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p)).getLocation();
    }

    // копьё летит 2.5 блока за тик и бьёт по пути
    private static void lance(ServerPlayer p) {
        ServerLevel l = p.serverLevel();
        Vec3 from = p.getEyePosition().add(0, -0.3, 0), to = target(p, 30);
        Fx.send(l, 10, from, to, 1);
        sound(l, from, SoundEvents.SNOWBALL_THROW, 1.3f);
        int steps = (int) Math.ceil(from.distanceTo(to) / 2.5);
        Set<Mob> done = new HashSet<>();
        for (int i = 1; i <= steps; i++) {
            Vec3 point = from.lerp(to, (double) i / steps);
            later(p, i, () -> enemies(l, point, 1.4).forEach(m -> { if (done.add(m)) freeze(p, m, 9, 60); }));
        }
        later(p, steps, () -> {
            Fx.send(l, 21, to, to, 1.5f);
            sound(l, to, SoundEvents.GLASS_BREAK, 0.6f);
        });
    }

    private static void path(ServerPlayer p) {
        ServerLevel l = p.serverLevel();
        Vec3 start = p.position(), look = p.getLookAngle();
        Vec3 dir = new Vec3(look.x, 0, look.z).normalize();
        double reached = 0;
        for (int i = 1; i <= 10 && l.noCollision(p, p.getBoundingBox().move(dir.scale(i))); i++) reached = i;
        Vec3 end = start.add(dir.scale(reached));
        p.teleportTo(end.x, end.y, end.z);
        Fx.send(l, 15, start, end, 1);
        sound(l, start, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 1.5f);
        for (int i = 0; i <= reached; i++) {
            Vec3 point = start.add(dir.scale(i));
            later(p, i + 1, () -> enemies(l, point, 1.5).forEach(m -> freeze(p, m, 3, 50)));
        }
    }

    // волна шипов расходится от игрока
    private static void thorns(ServerPlayer p) {
        ServerLevel l = p.serverLevel();
        Vec3 c = p.position();
        Fx.send(l, 11, c, c, 8);
        Set<Mob> done = new HashSet<>();
        for (int i = 1; i <= 8; i++) {
            double r = i;
            later(p, i * 2, () -> {
                for (Mob m : enemies(l, c, r)) {
                    if (m.distanceToSqr(c) > r * r || !done.add(m)) continue;
                    freeze(p, m, 8, 80);
                    m.setDeltaMovement(0, 0.6, 0);
                    m.hurtMarked = true;
                }
                sound(l, c, SoundEvents.GLASS_BREAK, 0.5f + (float) r * 0.1f);
            });
        }
    }

    private static void armor(ServerPlayer p) {
        p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 200, 1));
        p.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 200, 2));
        Fx.send(p.serverLevel(), 13, p.position(), new Vec3(p.getId(), 0, 0), 200);
        sound(p.serverLevel(), p.position(), SoundEvents.AMETHYST_BLOCK_CHIME, 0.6f);
    }

    // град ледяных глыб в точку взгляда
    private static void hail(ServerPlayer p) {
        ServerLevel l = p.serverLevel();
        Vec3 c = target(p, 40);
        for (int i = 0; i < 14; i++) {
            Vec3 hit = c.add((p.getRandom().nextDouble() - 0.5) * 12, 0, (p.getRandom().nextDouble() - 0.5) * 12);
            later(p, i * 4, () -> {
                Fx.send(l, 16, hit.add(-3, 18, -3), hit, 1);
                later(p, 12, () -> {
                    enemies(l, hit, 3).forEach(m -> freeze(p, m, 10, 60));
                    sound(l, hit, SoundEvents.GLASS_BREAK, 0.5f);
                });
            });
        }
    }

    private static void dive(ServerPlayer p) {
        ServerLevel l = p.serverLevel();
        p.setDeltaMovement(p.getLookAngle().scale(2.4));
        p.hurtMarked = true;
        sound(l, p.position(), SoundEvents.ENDER_DRAGON_FLAP, 0.7f);
        for (int i = 2; i <= 12; i += 2) later(p, i, () -> Fx.send(l, 22, p.position(), p.position(), 2.5f));
        later(p, 14, () -> {
            Vec3 c = p.position();
            Fx.send(l, 11, c, c, 7);
            enemies(l, c, 7).forEach(m -> freeze(p, m, 14, 80));
            sound(l, c, SoundEvents.GENERIC_EXPLODE.value(), 1.4f);
        });
    }

    // мощный взмах крыльев: ледяные серпы отбрасывают всех впереди
    private static void gust(ServerPlayer p) {
        ServerLevel l = p.serverLevel();
        Vec3 look = p.getLookAngle(), from = p.position().add(0, 1.5, 0);
        Fx.send(l, 17, from, look, 1);
        sound(l, from, SoundEvents.ENDER_DRAGON_FLAP, 1.2f);
        for (Mob m : enemies(l, from, 14)) {
            Vec3 to = m.position().subtract(from);
            if (to.normalize().dot(look) < 0.5) continue;
            freeze(p, m, 7, 40);
            m.setDeltaMovement(look.x * 1.6, 0.6, look.z * 1.6);
            m.hurtMarked = true;
        }
    }

    // абсолютный ноль: всё вокруг покрывается льдом
    private static void zero(ServerPlayer p) {
        ServerLevel l = p.serverLevel();
        Vec3 c = p.position();
        Fx.send(l, 18, c, c, 14);
        sound(l, c, SoundEvents.ENDER_DRAGON_GROWL, 0.6f);
        later(p, 25, () -> {
            enemies(l, c, 14).forEach(m -> freeze(p, m, 20, 120));
            sound(l, c, SoundEvents.GLASS_BREAK, 0.4f);
        });
    }
}
