package com.example.reboot;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import java.util.*;

public class Abilities {
    public static final int LAG = 0, ROLLBACK = 1, GLITCH = 2, HACK = 3, SHIELD = 5, CLONES = 6;
    private static final int[] COOLDOWN = {400, 600, 160, 600, 0, 800, 900};

    public record Cast(int id) implements CustomPacketPayload {
        public static final Type<Cast> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(Reboot.ID, "cast"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Cast> CODEC =
                StreamCodec.composite(ByteBufCodecs.VAR_INT, Cast::id, Cast::new);
        @Override
        public Type<Cast> type() { return TYPE; }
    }

    private record Snapshot(ResourceKey<Level> dim, Vec3 pos, float yaw, float pitch, float health) {}
    private record Hacked(ServerLevel level, long until) {}

    private static final Map<UUID, long[]> READY = new HashMap<>();
    private static final Map<UUID, ArrayDeque<Snapshot>> HISTORY = new HashMap<>();
    private static final Map<UUID, Hacked> HACKED = new HashMap<>();
    private static final Map<UUID, Long> SHIELDS = new HashMap<>();

    public static void init() {
        PayloadTypeRegistry.playC2S().register(Cast.TYPE, Cast.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Cast.TYPE,
                (payload, context) -> cast(context.player(), payload.id()));
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            server.getPlayerList().getPlayers().forEach(Abilities::record);
            tickHacked();
            server.getPlayerList().getPlayers().forEach(Abilities::tickShield);
        });
        // пока щит активен, урон не проходит
        net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
                !SHIELDS.containsKey(entity.getUUID())
                        || source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            READY.clear(); HISTORY.clear(); HACKED.clear(); SHIELDS.clear();
        });
    }

    // Запоминает последние 5 секунд для Отката
    private static void record(ServerPlayer p) {
        ArrayDeque<Snapshot> h = HISTORY.computeIfAbsent(p.getUUID(), k -> new ArrayDeque<>());
        if (!p.isAlive()) { h.clear(); return; }
        h.addLast(new Snapshot(p.level().dimension(), p.position(), p.getYRot(), p.getXRot(), p.getHealth()));
        if (h.size() > 100) h.removeFirst();
    }

    private static void cast(ServerPlayer p, int id) {
        if (id < 0 || id >= COOLDOWN.length || id == 4 || !p.isAlive() || p.isSpectator()) return;
        if (Skills.isClass(p, "dragon")) { // у дракона на этих клавишах ледяные скилы
            IceSkills.cast(p, id);
            return;
        }
        if (!Skills.allowed(p, id)) return;
        long now = p.level().getGameTime();
        long[] ready = READY.computeIfAbsent(p.getUUID(), k -> new long[COOLDOWN.length]);
        long left = ready[id] - now;
        if (left > 0) {
            p.displayClientMessage(Component.translatable("msg.reboot.wait", (left + 19) / 20), true);
            return;
        }
        Vec3 from = p.position();
        boolean used = switch (id) {
            case LAG -> lag(p);
            case ROLLBACK -> rollback(p);
            case GLITCH -> glitch(p);
            case HACK -> hack(p);
            case SHIELD -> shield(p);
            default -> clones(p);
        };
        if (used) {
            ready[id] = now + COOLDOWN[id];
            Fx.used(p, id, from, COOLDOWN[id]);
        } else p.displayClientMessage(Component.translatable("msg.reboot.fail"), true);
    }

    private static List<Mob> enemies(Entity center, double radius) {
        return center.level().getEntitiesOfClass(Mob.class, center.getBoundingBox().inflate(radius),
                m -> m instanceof Enemy && m.isAlive() && m != center);
    }

    private static boolean shield(ServerPlayer p) {
        if (!Gear.fullTitan(p)) return false;
        SHIELDS.put(p.getUUID(), p.level().getGameTime() + 120);
        return true;
    }

    private static void tickShield(ServerPlayer p) {
        Long until = SHIELDS.get(p.getUUID());
        if (until == null) return;
        long now = p.level().getGameTime();
        if (now >= until || !p.isAlive() || !Gear.fullTitan(p)) {
            SHIELDS.remove(p.getUUID());
            return;
        }
        for (Mob m : enemies(p, 2.5)) {
            Vec3 away = m.position().subtract(p.position()).multiply(1, 0, 1).normalize().scale(0.6);
            m.setDeltaMovement(away.x, 0.25, away.z);
            m.hurtMarked = true;
        }
    }

    private static boolean clones(ServerPlayer p) {
        if (!Gear.fullCyber(p)) return false;
        Vec3 look = p.getLookAngle();
        Vec3 side = new Vec3(-look.z, 0, look.x).normalize().scale(1.5);
        for (Vec3 off : new Vec3[]{side, side.scale(-1)}) {
            PhantomEntity clone = Reboot.PHANTOM.create(p.level());
            if (clone == null) return false;
            clone.copyFrom(p);
            clone.makeFighter();
            if (p.level().noCollision(clone, clone.getBoundingBox().move(off))) {
                clone.setPos(p.position().add(off));
            }
            p.level().addFreshEntity(clone);
            Fx.spawn(p.serverLevel(), clone.position());
        }
        return true;
    }

    private static boolean lag(ServerPlayer p) {
        List<Mob> list = enemies(p, 16);
        list.forEach(m -> {
            m.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 4));
            Fx.ring(p.serverLevel(), m.position(), 0.7, 1.0);
        });
        return !list.isEmpty();
    }

    private static boolean rollback(ServerPlayer p) {
        ArrayDeque<Snapshot> h = HISTORY.get(p.getUUID());
        Snapshot s = h == null ? null : h.peekFirst();
        if (s == null || s.dim() != p.level().dimension()) return false;
        p.stopRiding();
        p.teleportTo(p.serverLevel(), s.pos().x, s.pos().y, s.pos().z, s.yaw(), s.pitch());
        p.setHealth(Math.max(p.getHealth(), s.health()));
        p.resetFallDistance();
        h.clear();
        return true;
    }

    private static boolean glitch(ServerPlayer p) {
        Vec3 look = p.getLookAngle();
        Vec3 dir = new Vec3(look.x, 0, look.z).normalize();
        for (int d = 8; d >= 2; d--) {
            Vec3 off = dir.scale(d);
            if (p.level().noCollision(p, p.getBoundingBox().move(off))) {
                p.stopRiding();
                p.teleportTo(p.getX() + off.x, p.getY(), p.getZ() + off.z);
                p.resetFallDistance();
                return true;
            }
        }
        return false;
    }

    // Взламывает врага, на которого смотрит игрок (боссы защищены)
    private static boolean hack(ServerPlayer p) {
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        Mob best = null;
        double bestDot = 0.95;
        for (Mob m : enemies(p, 20)) {
            if (m instanceof WitherBoss || m instanceof EnderDragon || m instanceof Warden) continue;
            double dot = m.getBoundingBox().getCenter().subtract(eye).normalize().dot(look);
            if (dot > bestDot && p.hasLineOfSight(m)) { best = m; bestDot = dot; }
        }
        if (best == null) return false;
        Fx.line(p.serverLevel(), eye.add(0, -0.3, 0), best.getBoundingBox().getCenter());
        best.addEffect(new MobEffectInstance(MobEffects.GLOWING, 200));
        HACKED.put(best.getUUID(), new Hacked(p.serverLevel(), p.level().getGameTime() + 200));
        return true;
    }

    private static void tickHacked() {
        HACKED.entrySet().removeIf(entry -> {
            Hacked h = entry.getValue();
            if (!(h.level().getEntity(entry.getKey()) instanceof Mob mob) || !mob.isAlive()) return true;
            if (h.level().getGameTime() >= h.until()) { mob.setTarget(null); return true; }
            Mob target = enemies(mob, 16).stream()
                    .min(Comparator.comparingDouble(mob::distanceToSqr)).orElse(null);
            mob.setTarget(target);
            if (h.level().getGameTime() % 5 == 0) Fx.ring(h.level(), mob.position(), 0.6, mob.getBbHeight() + 0.2);
            return false;
        });
    }
}
