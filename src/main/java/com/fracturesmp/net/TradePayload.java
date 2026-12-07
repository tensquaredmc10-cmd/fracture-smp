package com.fracturesmp.net;

import com.fracturesmp.FractureMod;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;

/** Server -> client: open the trading screen (header JSON + the three item columns of every offer). */
public record TradePayload(String header, java.util.List<net.minecraft.item.ItemStack> costA, java.util.List<net.minecraft.item.ItemStack> costB, java.util.List<net.minecraft.item.ItemStack> result) implements CustomPayload {
    public static final CustomPayload.Id<TradePayload> ID = new CustomPayload.Id<>(FractureMod.id("trade"));
    private static final PacketCodec<RegistryByteBuf, java.util.List<net.minecraft.item.ItemStack>> STACKS =
            net.minecraft.item.ItemStack.OPTIONAL_PACKET_CODEC.collect(PacketCodecs.toList());
    public static final PacketCodec<RegistryByteBuf, TradePayload> CODEC = PacketCodec.tuple(PacketCodecs.STRING, TradePayload::header, STACKS, TradePayload::costA, STACKS, TradePayload::costB, STACKS, TradePayload::result, TradePayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
