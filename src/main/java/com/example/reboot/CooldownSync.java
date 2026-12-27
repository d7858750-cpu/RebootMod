package com.example.reboot;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record CooldownSync(int id, int ticks) implements CustomPacketPayload {
    public static final Type<CooldownSync> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Reboot.ID, "cooldown"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CooldownSync> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, CooldownSync::id, ByteBufCodecs.VAR_INT, CooldownSync::ticks, CooldownSync::new);

    @Override
    public Type<CooldownSync> type() { return TYPE; }
}
