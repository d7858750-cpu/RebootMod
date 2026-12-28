package com.example.reboot;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.*;

public class Weapons {
    public static Item SWORD, SCYTHE;

    public static void init() {
        SWORD = register("rift_blade", new Weapon(false, -2.6f, 4));
        SCYTHE = register("void_scythe", new Weapon(true, -2.8f, 3));
    }

    private static Item register(String name, Item item) {
        return Registry.register(BuiltInRegistries.ITEM, ResourceLocation.fromNamespaceAndPath(Reboot.ID, name), item);
    }

    private static List<Mob> enemies(Entityish at) {
        return at.level().getEntitiesOfClass(Mob.class, at.box(), m -> m instanceof Enemy && m.isAlive());
    }

    private record Entityish(Level level, AABB box) {}

    private static List<Mob> around(Level l, Vec3 p, double r) {
        return enemies(new Entityish(l, new AABB(p, p).inflate(r, 3, r)));
    }

    private static void hit(Player p, LivingEntity target, float damage) {
        target.invulnerableTime = 0;
        target.hurt(p.damageSources().playerAttack(p), damage);
    }

    private static void sound(Player p, SoundEvent s, float pitch) {
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), s, SoundSource.PLAYERS, 1f, pitch);
    }

    public static class Weapon extends SwordItem {
        private final boolean scythe;
        private final Map<UUID, long[]> data = new HashMap<>(); // кд1, кд2, комбо, время удара

        Weapon(boolean scythe, float speed, int damage) {
            super(Tiers.NETHERITE, new Item.Properties().fireResistant()
                    .attributes(SwordItem.createAttributes(Tiers.NETHERITE, damage, speed)));
            this.scythe = scythe;
        }

        private long[] data(Player p) { return data.computeIfAbsent(p.getUUID(), k -> new long[4]); }

        // левый клик: третий удар подряд усиленный
        @Override
        public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
            if (attacker instanceof ServerPlayer p) {
                long[] d = data(p);
                long now = p.level().getGameTime();
                d[2] = now - d[3] >= 0 && now - d[3] < 30 ? d[2] + 1 : 1;
                d[3] = now;
                ServerLevel l = p.serverLevel();
                if (d[2] < 3) {
                    p.displayClientMessage(Component.translatable("msg.reboot.combo", d[2]), true);
                } else {
                    d[2] = 0;
                    p.displayClientMessage(Component.translatable("msg.reboot.finisher"), true);
                    if (scythe) {
                        hit(p, target, 6);
                        p.heal(4);
                        Fx.line(l, target.position().add(0, 1, 0), p.position().add(0, 1, 0));
                    } else {
                        for (Mob m : around(l, target.position(), 3)) hit(p, m, 6);
                        Fx.ring(l, target.position(), 3, 0.5);
                    }
                    Fx.burst(l, target.position());
                    sound(p, SoundEvents.ANVIL_LAND, 1.8f);
                }
            }
            return super.hurtEnemy(stack, target, attacker);
        }

        // правый клик: скил 1, Shift + правый клик: скил 2
        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (!(player instanceof ServerPlayer p)) return InteractionResultHolder.success(stack);
            int slot = p.isShiftKeyDown() ? 1 : 0;
            long[] d = data(p);
            long now = level.getGameTime();
            long left = d[slot] - now;
            int cooldown = slot == 0 ? 120 : 300;
            if (left > 0 && left <= cooldown) {
                p.displayClientMessage(Component.translatable("msg.reboot.wait", (left + 19) / 20), true);
                return InteractionResultHolder.fail(stack);
            }
            d[slot] = now + cooldown;
            p.swing(hand, true);
            p.displayClientMessage(Component.translatable(
                    "skill.reboot." + (scythe ? "scythe" : "sword") + (slot + 1)), true);
            if (!scythe && slot == 0) slash(p);
            else if (!scythe) core(p);
            else if (slot == 0) reap(p);
            else dash(p);
            return InteractionResultHolder.success(stack);
        }

        private void slash(ServerPlayer p) {
            ServerLevel l = p.serverLevel();
            Vec3 dir = p.getLookAngle(), from = p.getEyePosition().add(0, -0.4, 0);
            Set<Mob> done = new HashSet<>();
            for (int i = 1; i <= 8; i++) {
                Vec3 point = from.add(dir.scale(i));
                for (Mob m : around(l, point, 1.3)) if (done.add(m)) hit(p, m, 10);
                if (i % 2 == 0) Fx.ring(l, point, 1.2, 0);
            }
            Fx.line(l, from, from.add(dir.scale(8)));
            sound(p, SoundEvents.TRIDENT_RIPTIDE_1.value(), 1.5f);
        }

        private void core(ServerPlayer p) {
            ServerLevel l = p.serverLevel();
            for (Mob m : around(l, p.position(), 5)) {
                hit(p, m, 8);
                m.setDeltaMovement(0, 0.8, 0);
                m.hurtMarked = true;
            }
            for (double r = 2; r <= 5; r += 1.5) Fx.ring(l, p.position(), r, 0.2);
            Fx.spawn(l, p.position());
        }

        private void reap(ServerPlayer p) {
            ServerLevel l = p.serverLevel();
            for (Mob m : around(l, p.position(), 8)) {
                Vec3 pull = p.position().subtract(m.position()).scale(0.22);
                m.setDeltaMovement(pull.x, 0.3, pull.z);
                m.hurtMarked = true;
                hit(p, m, 5);
                Fx.line(l, p.position().add(0, 1, 0), m.position().add(0, 1, 0));
            }
            Fx.ring(l, p.position(), 8, 0.3);
            sound(p, SoundEvents.ILLUSIONER_CAST_SPELL, 0.8f);
        }

        private void dash(ServerPlayer p) {
            ServerLevel l = p.serverLevel();
            Vec3 start = p.position();
            Vec3 dir = p.getLookAngle().multiply(1, 0, 1).normalize();
            Set<Mob> done = new HashSet<>();
            double reached = 0;
            for (double i = 1; i <= 7; i++) {
                if (!l.noCollision(p, p.getBoundingBox().move(dir.scale(i)))) break;
                reached = i;
                for (Mob m : around(l, start.add(dir.scale(i)), 1.5)) {
                    if (done.add(m)) { hit(p, m, 9); p.heal(2); }
                }
            }
            Vec3 end = start.add(dir.scale(reached));
            p.teleportTo(end.x, end.y, end.z);
            Fx.burst(l, start);
            Fx.burst(l, end);
            Fx.line(l, start.add(0, 1, 0), end.add(0, 1, 0));
            sound(p, SoundEvents.ENDERMAN_TELEPORT, 0.7f);
        }
    }
}
