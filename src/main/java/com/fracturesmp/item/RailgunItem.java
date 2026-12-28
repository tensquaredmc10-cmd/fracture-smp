package com.fracturesmp.item;

import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.ActionResult;
import net.minecraft.item.consume.UseAction;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.List;

/** Handheld Railgun: hold to charge (1.5 s), release to fire a TNT-driven slug up to 120 blocks. 4 TNT, 20 s reload. */
public class RailgunItem extends Item {
    public static final int CHARGE = 30;

    public RailgunItem(Settings settings) {
        super(settings);
    }

    @Override
    public UseAction getUseAction(ItemStack stack) {
        return UseAction.BOW;
    }

    @Override
    public int getMaxUseTime(ItemStack stack, LivingEntity user) {
        return 72000;
    }

    @Override
    public ActionResult use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (!Abilities.has(user, Items.TNT, 4)) {
            if (!world.isClient()) Abilities.warn(user, "The railgun needs 4 TNT per shot.");
            return ActionResult.FAIL;
        }
        user.setCurrentHand(hand);
        if (!world.isClient()) world.playSound(null, user.getX(), user.getY(), user.getZ(), SoundEvents.BLOCK_BEACON_POWER_SELECT, SoundCategory.PLAYERS, 0.6f, 1.8f);
        return ActionResult.CONSUME;
    }

    @Override
    public boolean onStoppedUsing(ItemStack stack, World world, LivingEntity user, int remainingUseTicks) {
        int used = getMaxUseTime(stack, user) - remainingUseTicks;
        if (used < CHARGE || !(user instanceof PlayerEntity p) || !(world instanceof ServerWorld sw)) return false;
        if (!Abilities.has(p, Items.TNT, 4)) return false;
        Abilities.take(p, Items.TNT, 4);
        fire(sw, p);
        p.getItemCooldownManager().set(new ItemStack(this), 400);
        return true;
    }

    /** Direct-hit damage: 13 hearts, through armour and Protection. Enough to kill a full-health fighter even with gapple absorption. */
    public static final float SLUG_DAMAGE = 26.0F;

    private static void fire(ServerWorld sw, PlayerEntity p) {
        Vec3d start = p.getEyePos();
        Vec3d dir = p.getRotationVec(1f);
        Vec3d hit = null;
        java.util.Set<Entity> pierced = new java.util.HashSet<>();
        Vec3d lastBody = null;
        for (double d = 1.0; d <= 120.0; d += 0.5) {
            Vec3d pt = start.add(dir.multiply(d));
            BlockPos bp = BlockPos.ofFloored(pt);
            if (!sw.getBlockState(bp).getCollisionShape(sw, bp).isEmpty()) {
                hit = pt;
                break;
            }
            List<Entity> es = sw.getOtherEntities(p, new Box(pt.subtract(0.45, 0.45, 0.45), pt.add(0.45, 0.45, 0.45)),
                    e -> e instanceof LivingEntity && e.isAlive() && !pierced.contains(e));
            if (!es.isEmpty()) {
                // the slug goes straight through armour (and up to 3 bodies in a line)
                Entity e = es.get(0);
                pierced.add(e);
                lastBody = pt;
                e.damage(sw, sw.getDamageSources().sonicBoom(p), RailgunItem.SLUG_DAMAGE);
                sw.spawnParticles(ParticleTypes.SONIC_BOOM, pt.x, pt.y, pt.z, 1, 0, 0, 0, 0);
                if (pierced.size() >= 3) {
                    hit = pt;
                    break;
                }
            }
            if (((int) (d * 2)) % 3 == 0) sw.spawnParticles(ParticleTypes.ELECTRIC_SPARK, pt.x, pt.y, pt.z, 2, 0.02, 0.02, 0.02, 0);
        }
        if (hit == null) hit = lastBody != null ? lastBody : start.add(dir.multiply(120)); // blows up on the last body it went through
        sw.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, SoundCategory.PLAYERS, 3f, 0.5f);
        sw.createExplosion(p, hit.x, hit.y, hit.z, 4.0F, World.ExplosionSourceType.TNT);
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, net.minecraft.component.type.TooltipDisplayComponent display, java.util.function.Consumer<Text> tooltip, TooltipType type) {
        tooltip.accept(Text.literal("Hold to aim through the scope; release once charged (1.5 s) to fire").formatted(Formatting.GRAY));
        tooltip.accept(Text.literal("Range 120 blocks").formatted(Formatting.GRAY));
        tooltip.accept(Text.literal("Costs 4 TNT. 20 s reload.").formatted(Formatting.DARK_GRAY));
    }
}
