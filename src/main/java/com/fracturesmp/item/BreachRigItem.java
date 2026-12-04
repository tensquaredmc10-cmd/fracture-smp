package com.fracturesmp.item;

import com.fracturesmp.compat.NbtX;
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
import net.minecraft.world.World;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Breach Mace Rig: burns a wind charge to launch you ~20 blocks up for a mace dive. Safe landing. 8 s cooldown. */
public class BreachRigItem extends Item {
    public static final Set<UUID> SAFE_LANDING = new HashSet<>();

    public BreachRigItem(Settings settings) {
        super(settings);
    }

    @Override
    public ActionResult use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        if (!Abilities.has(user, Items.WIND_CHARGE, 1)) {
            if (!world.isClient()) Abilities.warn(user, "The rig burns one wind charge.");
            return ActionResult.FAIL;
        }
        user.setVelocity(user.getVelocity().x * 1.2, 2.1, user.getVelocity().z * 1.2);
        user.fallDistance = 0;
        if (world instanceof ServerWorld sw) {
            user.knockedBack = true;
            Abilities.take(user, Items.WIND_CHARGE, 1);
            SAFE_LANDING.add(NbtX.getUuid(user, ));
            sw.spawnParticles(ParticleTypes.GUST_EMITTER_SMALL, user.getX(), user.getY(), user.getZ(), 1, 0, 0, 0, 0);
            sw.playSound(null, user.getX(), user.getY(), user.getZ(), SoundEvents.ENTITY_WIND_CHARGE_WIND_BURST, SoundCategory.PLAYERS, 1f, 0.8f);
            user.getItemCooldownManager().set(new ItemStack(this), 160);
        }
        return ActionResult.SUCCESS;
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, net.minecraft.component.type.TooltipDisplayComponent display, java.util.function.Consumer<Text> tooltip, TooltipType type) {
        tooltip.accept(Text.literal("Launch ~20 blocks up for a mace dive").formatted(Formatting.GRAY));
        tooltip.accept(Text.literal("Costs 1 wind charge. 8 s cooldown.").formatted(Formatting.DARK_GRAY));
    }
}
