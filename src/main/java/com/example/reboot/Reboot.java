package com.example.reboot;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class Reboot implements ModInitializer {
    public static final String ID = "reboot";
    public static final int DURATION = 120;   // 6 секунд
    public static final int COOLDOWN = 600;   // 30 секунд
    private static final Map<UUID, Long> READY_AT = new HashMap<>();

    public static final EntityType<PhantomEntity> PHANTOM = Registry.register(
            BuiltInRegistries.ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath(ID, "phantom"),
            EntityType.Builder.of(PhantomEntity::new, MobCategory.MISC)
                    .sized(0.6f, 1.8f).clientTrackingRange(10).noSave().build("phantom"));

    @Override
    public void onInitialize() {
        Abilities.init();
        Gear.init();
        Weapons.init();
        Guns.init();
        Secret.init();
        Dragon.init();
        IceSkills.init();
        Skills.init();
        FabricDefaultAttributeRegistry.register(PHANTOM, PhantomEntity.createMobAttributes());
        PayloadTypeRegistry.playS2C().register(FxMsg.TYPE, FxMsg.CODEC);
        PayloadTypeRegistry.playS2C().register(CooldownSync.TYPE, CooldownSync.CODEC);
        PayloadTypeRegistry.playC2S().register(CastPhantom.TYPE, CastPhantom.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(CastPhantom.TYPE,
                (payload, context) -> cast(context.player()));
        AttackEntityCallback.EVENT.register((player, level, hand, target, hit) -> {
            if (!level.isClientSide && !level.getEntitiesOfClass(PhantomEntity.class,
                    player.getBoundingBox().inflate(64), p -> !p.isFighter() && p.isOwnedBy(player.getUUID())).isEmpty()) {
                player.removeEffect(MobEffects.INVISIBILITY);
            }
            return InteractionResult.PASS;
        });
    }

    private static void cast(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator() || !Skills.allowed(player, 4)) return;
        long now = player.level().getGameTime();
        long left = READY_AT.getOrDefault(player.getUUID(), 0L) - now;
        if (left > 0 && left <= COOLDOWN) {
            player.displayClientMessage(Component.translatable("msg.reboot.cooldown", (left + 19) / 20), true);
            return;
        }
        PhantomEntity phantom = PHANTOM.create(player.level());
        if (phantom == null) return;
        phantom.copyFrom(player);
        player.level().addFreshEntity(phantom);
        player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, DURATION, 0, false, false, true));
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, DURATION, 1, false, false, true));
        READY_AT.put(player.getUUID(), now + COOLDOWN);
        Fx.used(player, 4, player.position(), COOLDOWN);
    }
}
