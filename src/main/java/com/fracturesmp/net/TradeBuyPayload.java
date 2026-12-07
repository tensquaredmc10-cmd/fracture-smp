package com.fracturesmp.net;

import com.fracturesmp.FractureMod;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;

/** Client -> server: buy offer #index from trader entity (all = as many as you can afford). */
public record TradeBuyPayload(int entity, int index, boolean all) implements CustomPayload {
    public static final CustomPayload.Id<TradeBuyPayload> ID = new CustomPayload.Id<>(FractureMod.id("tradebuy"));
    public static final PacketCodec<RegistryByteBuf, TradeBuyPayload> CODEC = PacketCodec.tuple(PacketCodecs.INTEGER, TradeBuyPayload::entity, PacketCodecs.INTEGER, TradeBuyPayload::index, PacketCodecs.BOOL, TradeBuyPayload::all, TradeBuyPayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
