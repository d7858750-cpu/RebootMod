package com.example.reboot;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public class PhantomEntity extends PathfinderMob {
    private static final EntityDataAccessor<Optional<UUID>> OWNER =
            SynchedEntityData.defineId(PhantomEntity.class, EntityDataSerializers.OPTIONAL_UUID);

    private static final EntityDataAccessor<Boolean> FIGHTER =
            SynchedEntityData.defineId(PhantomEntity.class, EntityDataSerializers.BOOLEAN);
    private int attackDelay;

    public PhantomEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(OWNER, Optional.empty());
        builder.define(FIGHTER, false);
    }

    public void copyFrom(Player player) {
        entityData.set(OWNER, Optional.of(player.getUUID()));
        moveTo(player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
        setYHeadRot(player.getYHeadRot());
        setYBodyRot(player.yBodyRot);
    }

    public void makeFighter() { entityData.set(FIGHTER, true); }

    public boolean isFighter() { return entityData.get(FIGHTER); }

    // боевой клон: бежит к ближайшему монстру, бьёт и замораживает на 2 секунды
    private void fight() {
        net.minecraft.server.level.ServerLevel l = (net.minecraft.server.level.ServerLevel) level();
        updateSwingTime();
        if (tickCount >= 200) {
            Fx.spawn(l, position());
            discard();
            return;
        }
        Player owner = getOwnerId() == null ? null : l.getPlayerByUUID(getOwnerId());
        Mob target = l.getEntitiesOfClass(Mob.class, getBoundingBox().inflate(16),
                        m -> m instanceof Enemy && m.isAlive()).stream()
                .min(java.util.Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
        if (attackDelay > 0) attackDelay--;
        if (target == null) {
            if (owner != null && distanceToSqr(owner) > 9) getNavigation().moveTo(owner, 0.45);
            return;
        }
        getLookControl().setLookAt(target, 30, 30);
        if (tickCount % 5 == 0) getNavigation().moveTo(target, 0.45);
        if (attackDelay == 0 && distanceTo(target) < 2.2 + target.getBbWidth() / 2 && hasLineOfSight(target)) {
            swing(net.minecraft.world.InteractionHand.MAIN_HAND);
            target.hurt(owner != null ? damageSources().playerAttack(owner) : damageSources().mobAttack(this), 5);
            target.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 40, 9));
            Fx.ring(l, target.position(), 0.9, 1.0);
            attackDelay = 20;
        }
    }

    public UUID getOwnerId() { return entityData.get(OWNER).orElse(null); }

    public boolean isOwnedBy(UUID id) { return id.equals(getOwnerId()); }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) return;
        if (isFighter()) { fight(); return; }
        List<Mob> enemies = level().getEntitiesOfClass(Mob.class, getBoundingBox().inflate(16),
                m -> m instanceof Enemy);
        if (tickCount >= Reboot.DURATION) {
            enemies.forEach(m -> { if (m.getTarget() == this) m.setTarget(null); });
            Fx.burst((net.minecraft.server.level.ServerLevel) level(), position());
            discard();
        } else {
            enemies.forEach(m -> m.setTarget(this));
        }
    }

    // Голограмму нельзя убить ударами, но /kill работает
    @Override
    public boolean hurt(DamageSource source, float amount) {
        return source.is(net.minecraft.world.damagesource.DamageTypes.GENERIC_KILL)
                && super.hurt(source, amount);
    }

    @Override
    public boolean isPushable() { return false; }
}
