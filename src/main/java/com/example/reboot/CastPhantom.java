package com.example.reboot;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record CastPhantom() implements CustomPacketPayload {
    public static final Type<CastPhantom> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Reboot.ID, "cast_phantom"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CastPhantom> CODEC =
            StreamCodec.unit(new CastPhantom());

    @Override
    public Type<CastPhantom> type() { return TYPE; }
}
