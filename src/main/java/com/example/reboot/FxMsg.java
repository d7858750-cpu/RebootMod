package com.example.reboot;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

// kind: 0 кольцо, 1 луч, 2 вспышка, 3 появление клона
public record FxMsg(int kind, Vec3 a, Vec3 b, float size) implements CustomPacketPayload {
    public static final Type<FxMsg> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Reboot.ID, "fx"));
    public static final StreamCodec<RegistryFriendlyByteBuf, FxMsg> CODEC = StreamCodec.of(
            (buf, m) -> { buf.writeVarInt(m.kind); buf.writeVec3(m.a); buf.writeVec3(m.b); buf.writeFloat(m.size); },
            buf -> new FxMsg(buf.readVarInt(), buf.readVec3(), buf.readVec3(), buf.readFloat()));

    @Override
    public Type<FxMsg> type() { return TYPE; }
}
