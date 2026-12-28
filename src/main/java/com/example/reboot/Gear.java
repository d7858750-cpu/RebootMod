package com.example.reboot;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.Ingredient;
import java.util.*;

public class Gear {
    public static Item GLASSES, CHEST, LEGS, BOOTS, T_HELMET, T_CHEST, T_LEGS, T_BOOTS;
    private static final Map<UUID, Long> SHOCKED = new HashMap<>();

    public static boolean fullTitan(LivingEntity e) {
        return e.getItemBySlot(EquipmentSlot.HEAD).is(T_HELMET) && e.getItemBySlot(EquipmentSlot.CHEST).is(T_CHEST)
                && e.getItemBySlot(EquipmentSlot.LEGS).is(T_LEGS) && e.getItemBySlot(EquipmentSlot.FEET).is(T_BOOTS);
    }

    public static boolean fullCyber(LivingEntity e) {
        return e.getItemBySlot(EquipmentSlot.HEAD).is(GLASSES) && e.getItemBySlot(EquipmentSlot.CHEST).is(CHEST)
                && e.getItemBySlot(EquipmentSlot.LEGS).is(LEGS) && e.getItemBySlot(EquipmentSlot.FEET).is(BOOTS);
    }

    private static ResourceLocation id(String name) {
        return ResourceLocation.fromNamespaceAndPath(Reboot.ID, name);
    }

    private static Holder<ArmorMaterial> material(String name) {
        return Registry.registerForHolder(BuiltInRegistries.ARMOR_MATERIAL, id(name), new ArmorMaterial(
                Map.of(ArmorItem.Type.HELMET, 2, ArmorItem.Type.CHESTPLATE, 6,
                        ArmorItem.Type.LEGGINGS, 5, ArmorItem.Type.BOOTS, 2),
                10, SoundEvents.ARMOR_EQUIP_IRON, () -> Ingredient.of(Items.IRON_INGOT),
                List.of(new ArmorMaterial.Layer(id(name))), 1f, 0f));
    }

    private static Item item(String name, Holder<ArmorMaterial> m, ArmorItem.Type type) {
        return Registry.register(BuiltInRegistries.ITEM, id(name),
                new ArmorItem(m, type, new Item.Properties().durability(type.getDurability(25))));
    }

    public static void init() {
        Holder<ArmorMaterial> visor = material("glasses");
        Holder<ArmorMaterial> cyber = material("cyber");
        GLASSES = item("cyber_glasses", visor, ArmorItem.Type.HELMET);
        CHEST = item("cyber_chestplate", cyber, ArmorItem.Type.CHESTPLATE);
        LEGS = item("cyber_leggings", cyber, ArmorItem.Type.LEGGINGS);
        BOOTS = item("cyber_boots", cyber, ArmorItem.Type.BOOTS);
        Holder<ArmorMaterial> titan = material("titan");
        T_HELMET = item("titan_helmet", titan, ArmorItem.Type.HELMET);
        T_CHEST = item("titan_chestplate", titan, ArmorItem.Type.CHESTPLATE);
        T_LEGS = item("titan_leggings", titan, ArmorItem.Type.LEGGINGS);
        T_BOOTS = item("titan_boots", titan, ArmorItem.Type.BOOTS);
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.COMBAT).register(tab -> {
            tab.accept(GLASSES); tab.accept(CHEST); tab.accept(LEGS); tab.accept(BOOTS);
            tab.accept(T_HELMET); tab.accept(T_CHEST); tab.accept(T_LEGS); tab.accept(T_BOOTS);
        });
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (entity instanceof ServerPlayer p && (p.getItemBySlot(EquipmentSlot.CHEST).is(CHEST)
                    || p.getItemBySlot(EquipmentSlot.CHEST).is(T_CHEST))
                    && source.getEntity() instanceof LivingEntity enemy && enemy != p) shock(p, enemy);
            return true;
        });
    }

    // Разряд: урон и оглушение на 2 секунды, не чаще раза в 4 секунды
    private static void shock(ServerPlayer p, LivingEntity enemy) {
        ServerLevel l = p.serverLevel();
        long now = l.getGameTime();
        Long last = SHOCKED.get(enemy.getUUID());
        if (last != null && now >= last && now - last < 80) return;
        SHOCKED.put(enemy.getUUID(), now);
        enemy.hurt(l.damageSources().magic(), 3);
        enemy.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 9));
        enemy.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 40, 4));
        if (enemy instanceof Mob mob) mob.getNavigation().stop();
        Fx.line(l, p.position().add(0, 1, 0), enemy.position().add(0, 1, 0));
        Fx.burst(l, enemy.position());
        l.playSound(null, enemy.getX(), enemy.getY(), enemy.getZ(),
                SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.PLAYERS, 0.6f, 1.8f);
    }
}
