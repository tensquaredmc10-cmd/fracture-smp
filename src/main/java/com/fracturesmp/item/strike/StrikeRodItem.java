package com.fracturesmp.item.strike;

import net.minecraft.block.BlockState;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/** A one-use orbital strike rod: cast it at a spot (up to 200 blocks) and the strike lands there. */
public class StrikeRodItem extends Item {
    public static final double RANGE = 200.0;

    public final ShotType type;

    public StrikeRodItem(Settings settings, ShotType type) {
        super(settings);
        this.type = type;
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (world instanceof ServerWorld sw && user instanceof ServerPlayerEntity player) fire(sw, player, stack, hand, type);
        return TypedActionResult.success(stack, world.isClient());
    }

    private static void fire(ServerWorld sw, ServerPlayerEntity player, ItemStack stack, Hand hand, ShotType type) {
        Vec3d target = aim(sw, player);
        Strikes.ACTIVE.add(new OrbitalStrike(sw, target, player.getUuid(), type));
        Vec3d me = new Vec3d(player.getX(), player.getY(), player.getZ());
        StrikeFx.sound(sw, me, SoundEvents.ENTITY_FISHING_BOBBER_THROW, 0.5f, 0.4f / (sw.random.nextFloat() * 0.4f + 0.8f));
        // one use: the rod breaks after firing (creative mode keeps it)
        stack.damage(1, player, hand == Hand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
    }

    /** Walks along the look direction until it hits a block or a living thing. */
    static Vec3d aim(ServerWorld world, ServerPlayerEntity player) {
        Vec3d dir = player.getRotationVector().normalize();
        Vec3d start = new Vec3d(player.getX(), player.getEyeY(), player.getZ());
        double step = 0.75;
        int steps = (int) (RANGE / step);
        Vec3d last = start;
        for (int i = 1; i <= steps; i++) {
            Vec3d p = start.add(dir.multiply(i * step));
            BlockPos bp = BlockPos.ofFloored(p);
            BlockState state = world.getBlockState(bp);
            if (!state.getCollisionShape(world, bp).isEmpty()) return last;
            if (i >= 4) {
                Box box = new Box(p.x - 1, p.y - 1, p.z - 1, p.x + 1, p.y + 1, p.z + 1);
                if (!world.getEntitiesByClass(LivingEntity.class, box, e -> e != player && e.isAlive()).isEmpty()) return p;
            }
            last = p;
        }
        return last;
    }
}
