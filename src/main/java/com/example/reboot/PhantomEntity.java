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

    public PhantomEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(OWNER, Optional.empty());
    }

    public void copyFrom(Player player) {
        entityData.set(OWNER, Optional.of(player.getUUID()));
        moveTo(player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
        setYHeadRot(player.getYHeadRot());
        setYBodyRot(player.yBodyRot);
    }

    public UUID getOwnerId() { return entityData.get(OWNER).orElse(null); }

    public boolean isOwnedBy(UUID id) { return id.equals(getOwnerId()); }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) return;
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
