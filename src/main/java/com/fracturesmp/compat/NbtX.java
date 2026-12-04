package com.fracturesmp.compat;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.Uuids;

import java.util.UUID;

/** UUID helpers that NbtCompound lost in 1.21.5 (same int-array format as before, so old saves still load). */
public final class NbtX {
    private NbtX() {}

    public static void putUuid(NbtCompound c, String key, UUID id) {
        c.put(key, Uuids.INT_STREAM_CODEC, id);
    }

    public static UUID getUuid(NbtCompound c, String key) {
        return c.get(key, Uuids.INT_STREAM_CODEC).orElse(null);
    }

    public static boolean hasUuid(NbtCompound c, String key) {
        return c.get(key, Uuids.INT_STREAM_CODEC).isPresent();
    }
}
