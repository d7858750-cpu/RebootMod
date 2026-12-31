package com.example.reboot;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Holder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.Vec3;
import java.util.*;

public class Dragon {
    // ticks > 0: игрок сейчас дракон; breath > 0: идёт ледяное дыхание
    public record Sync(int entity, int ticks, int breath) implements CustomPacketPayload {
        public static final Type<Sync> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Reboot.ID, "dragon"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Sync> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Sync::entity, ByteBufCodecs.VAR_INT, Sync::ticks,
                ByteBufCodecs.VAR_INT, Sync::breath, Sync::new);
        @Override public Type<Sync> type() { return TYPE; }
    }

    private static final class State { int ticks = 1200, breath; }
    private static final Map<UUID, State> ACTIVE = new HashMap<>();
    private static final Map<UUID, Long> FORM_READY = new HashMap<>(), BREATH_READY = new HashMap<>();

    private static void broadcast(ServerPlayer p, int ticks, int breath) {
        for (ServerPlayer other : p.server.getPlayerList().getPlayers()) {
            ServerPlayNetworking.send(other, new Sync(p.getId(), ticks, breath));
        }
    }

    private static void sound(ServerPlayer p, SoundEvent s, float volume, float pitch) {
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), s, SoundSource.PLAYERS, volume, pitch);
    }

    private static boolean wait(ServerPlayer p, Map<UUID, Long> map) {
        long left = map.getOrDefault(p.getUUID(), 0L) - p.server.getTickCount();
        if (left <= 0 || left > 2400) return false;
        p.displayClientMessage(Component.translatable("msg.reboot.wait", (left + 19) / 20), true);
        return true;
    }

    public static void toggle(ServerPlayer p) {
        if (ACTIVE.containsKey(p.getUUID())) { end(p); return; }
        if (!Skills.isClass(p, "dragon") || p.isSpectator() || wait(p, FORM_READY)) return;
        ACTIVE.put(p.getUUID(), new State());
        p.addTag("reboot.dragonfly");
        p.getAbilities().mayfly = true;
        p.onUpdateAbilities();
        Fx.spawn(p.serverLevel(), p.position());
        for (double r = 2; r <= 8; r += 2) Fx.ring(p.serverLevel(), p.position(), r, 0.3);
        sound(p, SoundEvents.ENDER_DRAGON_GROWL, 1f, 1.5f);
        broadcast(p, 1200, 0);
    }

    private static void land(ServerPlayer p) {
        p.removeTag("reboot.dragonfly");
        if (!p.isCreative() && !p.isSpectator()) {
            p.getAbilities().mayfly = false;
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
        }
    }

    // возврат в человека: все способности дракона отключаются
    private static void end(ServerPlayer p) {
        ACTIVE.remove(p.getUUID());
        land(p);
        p.removeEffect(MobEffects.DAMAGE_BOOST);
        p.removeEffect(MobEffects.DAMAGE_RESISTANCE);
        p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 200, 0));
        FORM_READY.put(p.getUUID(), (long) p.server.getTickCount() + 2400);
        Fx.spawn(p.serverLevel(), p.position());
        broadcast(p, 0, 0);
    }

    public static void stop(ServerPlayer p) {
        if (ACTIVE.containsKey(p.getUUID())) end(p);
    }

    public static void breathe(ServerPlayer p) {
        State s = ACTIVE.get(p.getUUID());
        if (s == null || wait(p, BREATH_READY)) return;
        s.breath = 50;
        BREATH_READY.put(p.getUUID(), (long) p.server.getTickCount() + 160);
        sound(p, SoundEvents.ENDER_DRAGON_SHOOT, 1f, 1.4f);
        broadcast(p, s.ticks, s.breath);
    }

    private static List<Mob> enemies(ServerLevel l, Vec3 p, double r) {
        return l.getEntitiesOfClass(Mob.class, new net.minecraft.world.phys.AABB(p, p).inflate(r),
                m -> m instanceof Enemy && m.isAlive());
    }

    private static void effect(LivingEntity e, Holder<MobEffect> type, int ticks, int level) {
        e.addEffect(new MobEffectInstance(type, ticks, level, false, false, true));
    }

    private static void tick(ServerPlayer p, State s) {
        if (!p.isAlive() || --s.ticks <= 0) { end(p); return; }
        ServerLevel l = p.serverLevel();
        if (s.ticks % 20 == 0) {
            effect(p, MobEffects.DAMAGE_BOOST, 40, 2);        // ледяные когти
            effect(p, MobEffects.DAMAGE_RESISTANCE, 40, 1);
            if (!p.getAbilities().mayfly) { p.getAbilities().mayfly = true; p.onUpdateAbilities(); }
            for (Mob m : enemies(l, p.position(), 7)) {       // морозная аура
                m.hurt(p.damageSources().freeze(), 2);
                effect(m, MobEffects.MOVEMENT_SLOWDOWN, 40, 2);
            }
            Fx.ring(l, p.position(), 7, 0.2);
            broadcast(p, s.ticks, s.breath);
        }
        if (s.breath > 0) {
            s.breath--;
            Vec3 look = p.getLookAngle(), mouth = p.getEyePosition().add(look.scale(3.5));
            var random = p.getRandom();
            for (int i = 0; i < 3; i++) {
                Vec3 end = mouth.add(look.scale(12)).add(random.nextGaussian(), random.nextGaussian(), random.nextGaussian());
                Fx.tracer(l, mouth, end, 1);
            }
            if (s.breath % 8 == 0) {
                Set<Mob> hit = new HashSet<>();
                for (int i = 1; i <= 6; i++) hit.addAll(enemies(l, mouth.add(look.scale(i * 2)), 2));
                for (Mob m : hit) {
                    m.invulnerableTime = 0;
                    m.hurt(p.damageSources().playerAttack(p), 4);
                    effect(m, MobEffects.MOVEMENT_SLOWDOWN, 60, 6);
                    Fx.burst(l, m.position());
                }
            }
        }
    }

    public static void init() {
        PayloadTypeRegistry.playS2C().register(Sync.TYPE, Sync.CODEC);
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayer p : List.copyOf(server.getPlayerList().getPlayers())) {
                State s = ACTIVE.get(p.getUUID());
                if (s != null) tick(p, s);
            }
        });
        AttackEntityCallback.EVENT.register((player, level, hand, target, hit) -> {
            if (player instanceof ServerPlayer p && ACTIVE.containsKey(p.getUUID()) && target instanceof LivingEntity e) {
                effect(e, MobEffects.MOVEMENT_SLOWDOWN, 40, 4);
                Fx.ring(p.serverLevel(), e.position(), 1.5, 0.8);
            }
            return InteractionResult.PASS;
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            if (ACTIVE.remove(handler.player.getUUID()) != null) land(handler.player);
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            if (handler.player.getTags().contains("reboot.dragonfly")) land(handler.player);
        });
    }
}
