package com.example.reboot;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import java.util.*;

public class Guns {
    public static Item PISTOL, REVOLVER, SHOTGUN, PISTOL_AMMO, REVOLVER_AMMO, SHELLS;

    // анимация на клиенте: reload=false выстрел, true перезарядка
    public record Anim(boolean reload, int ticks) implements CustomPacketPayload {
        public static final Type<Anim> TYPE = new Type<>(id("gun"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Anim> CODEC = StreamCodec.composite(
                ByteBufCodecs.BOOL, Anim::reload, ByteBufCodecs.VAR_INT, Anim::ticks, Anim::new);
        @Override public Type<Anim> type() { return TYPE; }
    }

    private static ResourceLocation id(String s) { return ResourceLocation.fromNamespaceAndPath(Reboot.ID, s); }

    private static Item add(String name, Item item) {
        return Registry.register(BuiltInRegistries.ITEM, id(name), item);
    }

    public static void init() {
        PayloadTypeRegistry.playS2C().register(Anim.TYPE, Anim.CODEC);
        PISTOL_AMMO = add("pistol_ammo", new Item(new Item.Properties()));
        REVOLVER_AMMO = add("revolver_ammo", new Item(new Item.Properties()));
        SHELLS = add("shotgun_shell", new Item(new Item.Properties()));
        //                  магазин, пауза, перезарядка, урон, дробинки, разброс, дальность, пробитие, цвет
        PISTOL = add("cyber_pistol", new Gun(PISTOL_AMMO, 15, 5, 30, 5f, 1, 0.01, 40, 1, 1));
        REVOLVER = add("cyber_revolver", new Gun(REVOLVER_AMMO, 6, 14, 45, 12f, 1, 0.004, 56, 3, 2));
        SHOTGUN = add("cyber_shotgun", new Gun(SHELLS, 5, 22, 50, 3.5f, 9, 0.09, 18, 1, 3));
    }

    public static class Gun extends Item {
        private final Item ammo;
        private final int size, delay, reload, pellets, pierce, color;
        private final float damage;
        private final double spread, range;

        Gun(Item ammo, int size, int delay, int reload, float damage, int pellets, double spread,
            double range, int pierce, int color) {
            super(new Item.Properties().stacksTo(1));
            this.ammo = ammo; this.size = size; this.delay = delay; this.reload = reload; this.damage = damage;
            this.pellets = pellets; this.spread = spread; this.range = range; this.pierce = pierce; this.color = color;
        }

        private static int loaded(ItemStack s) {
            return s.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getInt("ammo");
        }

        private static void setLoaded(ItemStack s, int n) {
            CustomData.update(DataComponents.CUSTOM_DATA, s, tag -> tag.putInt("ammo", n));
        }

        @Override
        public boolean allowComponentsUpdateAnimation(Player p, InteractionHand hand, ItemStack a, ItemStack b) {
            return false;
        }

        // ПКМ: выстрел. Shift + ПКМ или пустой магазин: перезарядка
        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (!(player instanceof ServerPlayer p) || p.getCooldowns().isOnCooldown(this)) {
                return InteractionResultHolder.consume(stack);
            }
            int n = loaded(stack);
            if (p.isShiftKeyDown() || n <= 0) reload(p, stack, n);
            else {
                setLoaded(stack, n - 1);
                p.getCooldowns().addCooldown(this, delay);
                shoot(p);
                ServerPlayNetworking.send(p, new Anim(false, Math.min(delay, 14)));
                p.displayClientMessage(Component.translatable("msg.reboot.ammo", n - 1, size), true);
            }
            return InteractionResultHolder.consume(stack);
        }

        private void reload(ServerPlayer p, ItemStack stack, int n) {
            if (n >= size) return;
            int got = p.isCreative() ? size - n : 0;
            for (int i = 0; got < size - n && i < p.getInventory().getContainerSize(); i++) {
                ItemStack s = p.getInventory().getItem(i);
                if (!s.is(ammo)) continue;
                int take = Math.min(s.getCount(), size - n - got);
                s.shrink(take);
                got += take;
            }
            if (got == 0) {
                p.displayClientMessage(Component.translatable("msg.reboot.noammo"), true);
                play(p, SoundEvents.DISPENSER_FAIL, 1.4f);
                return;
            }
            setLoaded(stack, n + got);
            p.getCooldowns().addCooldown(this, reload);
            ServerPlayNetworking.send(p, new Anim(true, reload));
            play(p, SoundEvents.IRON_TRAPDOOR_OPEN, 1.6f);
        }

        private static void play(ServerPlayer p, net.minecraft.sounds.SoundEvent s, float pitch) {
            p.level().playSound(null, p.getX(), p.getY(), p.getZ(), s, SoundSource.PLAYERS, 1f, pitch);
        }

        private void shoot(ServerPlayer p) {
            ServerLevel l = p.serverLevel();
            Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
            Vec3 right = new Vec3(-look.z, 0, look.x).normalize();
            Vec3 muzzle = eye.add(look.scale(0.9)).add(right.scale(0.22)).add(0, -0.18, 0);
            for (int i = 0; i < pellets; i++) {
                Vec3 dir = look.add(p.getRandom().nextGaussian() * spread, p.getRandom().nextGaussian() * spread,
                        p.getRandom().nextGaussian() * spread).normalize();
                HitResult wall = l.clip(new ClipContext(eye, eye.add(dir.scale(range)),
                        ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
                Vec3 end = wall.getLocation();
                List<LivingEntity> hits = new ArrayList<>(l.getEntitiesOfClass(LivingEntity.class,
                        new AABB(eye, end).inflate(1),
                        e -> e != p && e.isAlive() && !(e instanceof PhantomEntity)
                                && e.getBoundingBox().inflate(0.15).clip(eye, wall.getLocation()).isPresent()));
                hits.sort(Comparator.comparingDouble(e -> e.distanceToSqr(eye)));
                int left = pierce;
                for (LivingEntity e : hits) {
                    e.invulnerableTime = 0;
                    e.hurt(p.damageSources().playerAttack(p), damage);
                    if (color == 3) e.knockback(0.4, -dir.x, -dir.z);
                    if (--left == 0) { end = e.getBoundingBox().getCenter(); break; }
                }
                Fx.tracer(l, muzzle, end, color);
                if (color == 2) Fx.burst(l, end.add(0, -1, 0));
            }
            if (color == 1) play(p, SoundEvents.FIREWORK_ROCKET_BLAST, 1.8f);
            else if (color == 2) play(p, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 1.2f);
            else play(p, SoundEvents.GENERIC_EXPLODE.value(), 1.7f);
        }
    }
}
