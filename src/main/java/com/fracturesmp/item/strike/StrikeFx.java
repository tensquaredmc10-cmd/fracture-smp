package com.fracturesmp.item.strike;

import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.math.Vec3d;

final class StrikeFx {
    private StrikeFx() {}

    static void sound(ServerWorld w, Vec3d c, SoundEvent s, float volume, float pitch) {
        w.playSound(null, c.x, c.y, c.z, s, SoundCategory.PLAYERS, volume, pitch);
    }
}
