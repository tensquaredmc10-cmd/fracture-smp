package com.fracturesmp.story;

import com.fracturesmp.item.ModItems;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ItemEnchantmentsComponent;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LightningEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The Forge's anvil: once the Forge is yours, it puts any enchantment on anything and pushes levels past the limit.
 * Every illegal combination does something of its own (protection on a sword, density on armour, ...).
 * It also forges the Orbital Strike Cannon into something much worse.
 */
public final class ForgeSmith {
    private ForgeSmith() {}

    public static final int OVER_LIMIT = 3;   // levels the Forge can push past the vanilla max
    public static final int MAX_ILLEGAL = 3;  // illegal enchantments one item can hold
    private static boolean guard;
    private static final Map<String, Long> COOLDOWN = new HashMap<>();
    private static final Map<UUID, List<ItemStack>> KEPT = new HashMap<>();

    // ------------------------------------------------------------------ version helpers

    static World world(Entity e) {
        return e.getEntityWorld();
    }

    static void hurt(LivingEntity e, DamageSource src, float amount) {
        if (e.getEntityWorld() instanceof ServerWorld sw) e.damage(sw, src, amount);
    }

    static void pushed(Entity e) {
        e.knockedBack = true;
    }

    static void lightning(ServerWorld w, Vec3d at) {
        LightningEntity bolt = EntityType.LIGHTNING_BOLT.create(w, net.minecraft.entity.SpawnReason.TRIGGERED);
        if (bolt == null) return;
        bolt.refreshPositionAfterTeleport(at);
        w.spawnEntity(bolt);
    }

    static void shieldCooldown(PlayerEntity p, int ticks) {
        p.getItemCooldownManager().set(new ItemStack(Items.SHIELD), ticks);
    }

    static void teleport(ServerPlayerEntity p, ServerWorld w, Vec3d at) {
        p.teleport(w, at.x, at.y, at.z, java.util.Set.of(), p.getYaw(), p.getPitch(), true);
    }

    static MinecraftServer server(Entity e) {
        return e.getEntityWorld().getServer();
    }

    // ------------------------------------------------------------------ item helpers

    public static int lvl(ItemStack st, RegistryKey<Enchantment> k) {
        if (st.isEmpty()) return 0;
        for (Object2IntMap.Entry<RegistryEntry<Enchantment>> e : st.getEnchantments().getEnchantmentEntries())
            if (e.getKey().matchesKey(k)) return e.getIntValue();
        return 0;
    }

    /** The level only counts when the enchantment isn't normally allowed on this item. */
    static int illegal(ItemStack st, RegistryKey<Enchantment> k) {
        if (st.isEmpty()) return 0;
        for (Object2IntMap.Entry<RegistryEntry<Enchantment>> e : st.getEnchantments().getEnchantmentEntries())
            if (e.getKey().matchesKey(k) && !e.getKey().value().isAcceptableItem(st)) return e.getIntValue();
        return 0;
    }

    static String path(ItemStack st) {
        return Registries.ITEM.getId(st.getItem()).getPath();
    }

    public static boolean weapon(ItemStack st) {
        String p = path(st);
        return p.endsWith("_sword") || p.endsWith("_axe") || p.endsWith("_spear") || p.equals("mace") || p.equals("trident");
    }

    static boolean armor(ItemStack st) {
        String p = path(st);
        return p.endsWith("_helmet") || p.endsWith("_chestplate") || p.endsWith("_leggings") || p.endsWith("_boots") || p.equals("elytra");
    }

    static int armorTotal(LivingEntity e, RegistryKey<Enchantment> k) {
        int n = 0;
        for (EquipmentSlot s : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET})
            n += illegal(e.getEquippedStack(s), k);
        return n;
    }

    static boolean ready(Entity e, String kind, int ticks) {
        long now = world(e).getTime();
        String key = e.getUuid() + ":" + kind;
        Long until = COOLDOWN.get(key);
        if (until != null && until > now) return false;
        COOLDOWN.put(key, now + ticks);
        return true;
    }

    public static boolean forgedOsc(ItemStack st) {
        NbtComponent c = st.get(DataComponentTypes.CUSTOM_DATA);
        return c != null && c.copyNbt().contains("forged");
    }

    public static ItemStack makeForgedOsc(ItemStack st) {
        NbtCompound n = new NbtCompound();
        n.putBoolean("forged", true);
        st.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(n));
        st.set(DataComponentTypes.CUSTOM_NAME, Text.literal("Forged Orbital Strike Cannon").formatted(Formatting.DARK_RED, Formatting.BOLD));
        st.set(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
        return st;
    }

    // ------------------------------------------------------------------ forging

    public record Plan(List<RegistryEntry<Enchantment>> what, List<Integer> levels, int cost, String problem) {}

    /** Works out what the book would do to the item, without changing anything. */
    public static Plan plan(ItemStack target, ItemStack book) {
        ItemEnchantmentsComponent stored = book.get(DataComponentTypes.STORED_ENCHANTMENTS);
        List<RegistryEntry<Enchantment>> what = new ArrayList<>();
        List<Integer> levels = new ArrayList<>();
        if (stored == null || stored.isEmpty()) return new Plan(what, levels, 0, "That book has nothing in it.");
        if (target.isEmpty() || target.isOf(Items.BOOK) || target.isOf(Items.ENCHANTED_BOOK)) return new Plan(what, levels, 0, "Hold the item you want to forge in your main hand.");
        int illegalNow = 0;
        for (Object2IntMap.Entry<RegistryEntry<Enchantment>> e : target.getEnchantments().getEnchantmentEntries())
            if (!e.getKey().value().isAcceptableItem(target)) illegalNow++;
        int cost = 0;
        String problem = null;
        for (Object2IntMap.Entry<RegistryEntry<Enchantment>> e : stored.getEnchantmentEntries()) {
            RegistryEntry<Enchantment> ench = e.getKey();
            int cur = 0;
            for (Object2IntMap.Entry<RegistryEntry<Enchantment>> t : target.getEnchantments().getEnchantmentEntries())
                if (t.getKey().equals(ench)) cur = t.getIntValue();
            int next = cur >= e.getIntValue() ? cur + 1 : e.getIntValue();
            int cap = ench.value().getMaxLevel() + OVER_LIMIT;
            boolean legal = ench.value().isAcceptableItem(target);
            if (next > cap) {
                problem = "The Forge can't push that any further.";
                continue;
            }
            if (!legal && cur == 0) {
                if (illegalNow >= MAX_ILLEGAL) {
                    problem = "That item can't hold more than " + MAX_ILLEGAL + " forbidden enchantments.";
                    continue;
                }
                illegalNow++;
            }
            what.add(ench);
            levels.add(next);
            cost += (legal ? 5 : 10) + 3 * next + (next > ench.value().getMaxLevel() ? 5 : 0);
        }
        return new Plan(what, levels, Math.min(cost, 50), what.isEmpty() ? (problem == null ? "Nothing to forge." : problem) : null);
    }

    public static void apply(ItemStack target, Plan p) {
        EnchantmentHelper.apply(target, b -> {
            for (int i = 0; i < p.what().size(); i++) b.set(p.what().get(i), p.levels().get(i));
        });
        relore(target);
    }

    /** Writes what each forbidden enchantment does onto the item. */
    static void relore(ItemStack st) {
        List<Text> lines = new ArrayList<>();
        for (Object2IntMap.Entry<RegistryEntry<Enchantment>> e : st.getEnchantments().getEnchantmentEntries()) {
            RegistryEntry<Enchantment> ench = e.getKey();
            if (ench.value().isAcceptableItem(st)) continue;
            String d = describe(ench, e.getIntValue(), armor(st));
            if (d != null) lines.add(Text.literal("Forged: " + d).formatted(Formatting.DARK_RED, Formatting.ITALIC));
        }
        if (!lines.isEmpty()) st.set(DataComponentTypes.LORE, new LoreComponent(lines));
    }

    static String describe(RegistryEntry<Enchantment> e, int l, boolean isArmor) {
        if (isArmor) {
            if (e.matchesKey(Enchantments.DENSITY)) return "land on enemies to crush them; half fall damage";
            if (e.matchesKey(Enchantments.WIND_BURST)) return "hard landings bounce you back up";
            if (e.matchesKey(Enchantments.SHARPNESS)) return "attackers take " + fmt(0.5 * l) + " damage back";
            if (e.matchesKey(Enchantments.KNOCKBACK)) return "attackers are thrown away from you";
            if (e.matchesKey(Enchantments.FIRE_ASPECT) || e.matchesKey(Enchantments.FLAME)) return "attackers catch fire";
            if (e.matchesKey(Enchantments.BREACH) || e.matchesKey(Enchantments.POWER)) return "your hits deal " + (5 * l) + "% more";
            if (e.matchesKey(Enchantments.CHANNELING)) return "in a storm, lightning strikes whoever hits you";
            if (e.matchesKey(Enchantments.LOYALTY)) return "stays with you when you die";
            return "it hums, but does nothing";
        }
        if (e.matchesKey(Enchantments.PROTECTION)) return "take " + (4 * l) + "% less damage while held";
        if (e.matchesKey(Enchantments.FIRE_PROTECTION)) return "fire hurts " + Math.min(100, 25 * l) + "% less while held";
        if (e.matchesKey(Enchantments.BLAST_PROTECTION)) return "explosions hurt " + Math.min(100, 15 * l) + "% less while held";
        if (e.matchesKey(Enchantments.PROJECTILE_PROTECTION)) return "projectiles hurt " + Math.min(100, 15 * l) + "% less while held";
        if (e.matchesKey(Enchantments.FEATHER_FALLING)) return "falls hurt " + Math.min(100, 20 * l) + "% less while held";
        if (e.matchesKey(Enchantments.THORNS)) return "+" + fmt(1.5 * l) + " damage per hit";
        if (e.matchesKey(Enchantments.BREACH)) return "hits pierce armour (+" + (8 * l) + "%)";
        if (e.matchesKey(Enchantments.POWER)) return "+" + (6 * l) + "% damage";
        if (e.matchesKey(Enchantments.IMPALING)) return "+" + fmt(1.5 * l) + " damage to wet targets";
        if (e.matchesKey(Enchantments.DENSITY)) return "hits slam the target down and slow it";
        if (e.matchesKey(Enchantments.WIND_BURST)) return "falling hits blast everyone back";
        if (e.matchesKey(Enchantments.CHANNELING)) return "falling hits call lightning";
        if (e.matchesKey(Enchantments.FROST_WALKER)) return "hits freeze (slowness)";
        if (e.matchesKey(Enchantments.SILK_TOUCH)) return "hits steal a potion effect";
        if (e.matchesKey(Enchantments.LURE)) return "hits pull the target to you";
        if (e.matchesKey(Enchantments.MULTISHOT)) return "hits cleave nearby enemies";
        if (e.matchesKey(Enchantments.PIERCING)) return "hits break raised shields";
        if (e.matchesKey(Enchantments.RIPTIDE)) return "right-click to dash";
        if (e.matchesKey(Enchantments.LOYALTY)) return "stays with you when you die";
        if (e.matchesKey(Enchantments.EFFICIENCY)) return "swing faster (haste)";
        if (e.matchesKey(Enchantments.RESPIRATION)) return "breathe underwater while held";
        if (e.matchesKey(Enchantments.SWIFT_SNEAK) || e.matchesKey(Enchantments.SOUL_SPEED)) return "move faster while held";
        if (e.matchesKey(Enchantments.DEPTH_STRIDER)) return "swim like a dolphin while held";
        return "it hums, but does nothing";
    }

    private static String fmt(double d) {
        return d == Math.floor(d) ? String.valueOf((int) d) : String.valueOf(d);
    }

    /** Sneak... no: just use any anvil in the Forge with the right things in your hands. */
    static ActionResult useAnvil(ServerPlayerEntity p, ServerWorld w, BlockPos pos) {
        ItemStack main = p.getMainHandStack(), off = p.getOffHandStack();
        boolean book = off.isOf(Items.ENCHANTED_BOOK);
        boolean oscUpgrade = main.isOf(ModItems.ORBITAL_MARKER) && off.isOf(Items.NETHER_STAR) && !forgedOsc(main);
        boolean oscNew = main.isOf(Items.NETHER_STAR) && off.isOf(Items.TNT) && off.getCount() >= 64;
        if (!book && !oscUpgrade && !oscNew) return ActionResult.PASS;
        StoryState s = StoryState.get(w.getServer());
        if (!s.flags.contains("_godfight_done") && !p.isCreative()) {
            p.sendMessage(Text.literal("The anvil is cold. It doesn't answer to you.").formatted(Formatting.DARK_GRAY), true);
            return ActionResult.SUCCESS;
        }
        int cost;
        if (book) {
            Plan plan = plan(main, off);
            if (plan.problem() != null) {
                p.sendMessage(Text.literal(plan.problem()).formatted(Formatting.RED), true);
                return ActionResult.SUCCESS;
            }
            cost = plan.cost();
            if (!pay(p, cost)) return ActionResult.SUCCESS;
            apply(main, plan);
            off.decrement(1);
        } else {
            cost = 30;
            if (!pay(p, cost)) return ActionResult.SUCCESS;
            if (oscUpgrade) {
                makeForgedOsc(main);
                off.decrement(1);
            } else {
                main.decrement(1);
                off.decrement(64);
                ItemStack osc = makeForgedOsc(new ItemStack(ModItems.ORBITAL_MARKER));
                if (!p.giveItemStack(osc)) p.dropItem(osc, false);
            }
            p.sendMessage(Text.literal("The cannon comes off the anvil glowing. It is not the same weapon.").formatted(Formatting.DARK_RED), false);
        }
        w.playSound(null, pos, SoundEvents.BLOCK_ANVIL_USE, SoundCategory.BLOCKS, 1.5f, 0.5f);
        w.playSound(null, pos, SoundEvents.BLOCK_BEACON_POWER_SELECT, SoundCategory.BLOCKS, 1f, 0.6f);
        w.spawnParticles(ParticleTypes.LAVA, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, 30, 0.4, 0.3, 0.4, 0.1);
        w.spawnParticles(ParticleTypes.ENCHANT, pos.getX() + 0.5, pos.getY() + 1.5, pos.getZ() + 0.5, 120, 0.6, 0.8, 0.6, 1.2);
        return ActionResult.SUCCESS;
    }

    private static boolean pay(PlayerEntity p, int levels) {
        if (p.isCreative()) return true;
        if (p.experienceLevel < levels) {
            p.sendMessage(Text.literal("The Forge wants " + levels + " levels. You have " + p.experienceLevel + ".").formatted(Formatting.RED), true);
            return false;
        }
        p.addExperienceLevels(-levels);
        return true;
    }

    // ------------------------------------------------------------------ effects

    private static boolean onDamage(LivingEntity victim, DamageSource src, float amount) {
        if (guard || world(victim).isClient()) return true;
        float amt = amount;
        boolean cancel = false;
        if (victim instanceof PlayerEntity vp) {
            ItemStack held = vp.getMainHandStack();
            if (weapon(held)) {
                amt *= 1F - 0.04F * Math.min(illegal(held, Enchantments.PROTECTION), 15);
                if (src.isIn(DamageTypeTags.IS_FIRE)) amt *= Math.max(0F, 1F - 0.25F * illegal(held, Enchantments.FIRE_PROTECTION));
                if (src.isIn(DamageTypeTags.IS_EXPLOSION)) amt *= Math.max(0F, 1F - 0.15F * illegal(held, Enchantments.BLAST_PROTECTION));
                if (src.isIn(DamageTypeTags.IS_PROJECTILE)) amt *= Math.max(0F, 1F - 0.15F * illegal(held, Enchantments.PROJECTILE_PROTECTION));
                if (src.isOf(DamageTypes.FALL)) amt *= Math.max(0F, 1F - 0.2F * illegal(held, Enchantments.FEATHER_FALLING));
            }
            if (src.isOf(DamageTypes.FALL)) {
                int burst = armorTotal(vp, Enchantments.WIND_BURST);
                if (burst > 0 && amount >= 2F && ready(vp, "burst", Math.max(40, 200 - 40 * burst))) {
                    vp.setVelocity(vp.getVelocity().x, 0.9 + 0.2 * burst, vp.getVelocity().z);
                    pushed(vp);
                    vp.fallDistance = 0;
                    ServerWorld sw = (ServerWorld) world(vp);
                    sw.spawnParticles(ParticleTypes.GUST_EMITTER_SMALL, vp.getX(), vp.getY(), vp.getZ(), 1, 0, 0, 0, 0);
                    sw.playSound(null, vp.getX(), vp.getY(), vp.getZ(), SoundEvents.ENTITY_WIND_CHARGE_WIND_BURST.value(), SoundCategory.PLAYERS, 1f, 1f);
                    return false;
                }
                int density = armorTotal(vp, Enchantments.DENSITY);
                if (density > 0) {
                    stomp(vp, amount, density);
                    amt *= 0.5F;
                }
            }
        }
        Entity direct = src.getSource();
        if (src.getAttacker() instanceof PlayerEntity ap && direct == ap) {
            ItemStack w = ap.getMainHandStack();
            if (weapon(w)) {
                amt += 1.5F * illegal(w, Enchantments.THORNS);
                amt *= 1F + 0.08F * illegal(w, Enchantments.BREACH);
                amt *= 1F + 0.06F * illegal(w, Enchantments.POWER);
                if (victim.isTouchingWaterOrRain()) amt += 1.5F * illegal(w, Enchantments.IMPALING);
                int pierce = illegal(w, Enchantments.PIERCING);
                if (pierce > 0 && victim instanceof PlayerEntity vp && vp.isBlocking()) {
                    shieldCooldown(vp, 40 + 20 * pierce);
                    vp.clearActiveItem();
                    world(vp).playSound(null, vp.getX(), vp.getY(), vp.getZ(), SoundEvents.ITEM_SHIELD_BREAK, SoundCategory.PLAYERS, 1f, 1f);
                }
            }
            amt *= 1F + 0.05F * (armorTotal(ap, Enchantments.BREACH) + armorTotal(ap, Enchantments.POWER));
        }
        if (amt != amount) {
            cancel = true;
            if (amt > 0.01F) {
                guard = true;
                try {
                    hurt(victim, src, amt);
                } finally {
                    guard = false;
                }
            }
        }
        afterHit(victim, src, amt);
        return !cancel;
    }

    private static void afterHit(LivingEntity victim, DamageSource src, float amt) {
        if (!(world(victim) instanceof ServerWorld sw)) return;
        Entity direct = src.getSource();
        if (src.getAttacker() instanceof PlayerEntity ap && direct == ap && amt > 0) {
            ItemStack w = ap.getMainHandStack();
            if (weapon(w)) {
                boolean falling = ap.fallDistance > 0 && !ap.isOnGround();
                int l;
                if ((l = illegal(w, Enchantments.DENSITY)) > 0) {
                    victim.setVelocity(victim.getVelocity().x * 0.3, -0.4 - 0.3 * l, victim.getVelocity().z * 0.3);
                    pushed(victim);
                    victim.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 30 + 10 * l, Math.min(l, 3)));
                }
                if ((l = illegal(w, Enchantments.WIND_BURST)) > 0 && falling && ready(ap, "windhit", 60)) {
                    for (LivingEntity e : sw.getEntitiesByClass(LivingEntity.class, new Box(victim.getBlockPos()).expand(3.5), e -> e != ap && e.isAlive())) {
                        e.takeKnockback(0.8 + 0.4 * l, ap.getX() - e.getX(), ap.getZ() - e.getZ());
                        pushed(e);
                    }
                    ap.setVelocity(ap.getVelocity().x, 0.6 + 0.15 * l, ap.getVelocity().z);
                    pushed(ap);
                    ap.fallDistance = 0;
                    sw.spawnParticles(ParticleTypes.GUST_EMITTER_LARGE, victim.getX(), victim.getY(), victim.getZ(), 1, 0, 0, 0, 0);
                }
                if (illegal(w, Enchantments.CHANNELING) > 0 && falling && ready(ap, "bolt", 100)) lightning(sw, victim.getEntityPos());
                if ((l = illegal(w, Enchantments.FROST_WALKER)) > 0) {
                    victim.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 40, Math.min(l, 4)));
                    sw.spawnParticles(ParticleTypes.SNOWFLAKE, victim.getX(), victim.getY() + 1, victim.getZ(), 20, 0.3, 0.5, 0.3, 0.02);
                }
                if (illegal(w, Enchantments.SILK_TOUCH) > 0 && ready(ap, "steal", 60)) {
                    for (StatusEffectInstance e : new ArrayList<>(victim.getStatusEffects())) {
                        RegistryEntry<StatusEffect> type = e.getEffectType();
                        if (!type.value().isBeneficial()) continue;
                        victim.removeStatusEffect(type);
                        ap.addStatusEffect(new StatusEffectInstance(type, Math.min(e.getDuration(), 200), e.getAmplifier()));
                        break;
                    }
                }
                if ((l = illegal(w, Enchantments.LURE)) > 0) {
                    Vec3d pull = ap.getEntityPos().subtract(victim.getEntityPos()).normalize().multiply(0.35 * l);
                    victim.setVelocity(victim.getVelocity().add(pull.x, 0.15, pull.z));
                    pushed(victim);
                }
                if ((l = illegal(w, Enchantments.MULTISHOT)) > 0) {
                    float cleave = amt * Math.min(0.9F, 0.3F + 0.15F * l);
                    guard = true;
                    try {
                        for (LivingEntity e : sw.getEntitiesByClass(LivingEntity.class, victim.getBoundingBox().expand(3), e -> e != ap && e != victim && e.isAlive() && !(e instanceof net.minecraft.entity.decoration.ArmorStandEntity)))
                            hurt(e, ap.getDamageSources().playerAttack(ap), cleave);
                    } finally {
                        guard = false;
                    }
                    sw.spawnParticles(ParticleTypes.SWEEP_ATTACK, victim.getX(), victim.getY() + 1, victim.getZ(), 3, 1, 0.2, 1, 0);
                }
            }
        }
        // armour that hits back
        if (victim instanceof PlayerEntity vp && src.getAttacker() instanceof LivingEntity a && direct == a && a != vp) {
            int sharp = armorTotal(vp, Enchantments.SHARPNESS);
            if (sharp > 0) {
                guard = true;
                try {
                    hurt(a, vp.getDamageSources().thorns(vp), 0.5F * sharp);
                } finally {
                    guard = false;
                }
            }
            int kb = armorTotal(vp, Enchantments.KNOCKBACK);
            if (kb > 0) {
                a.takeKnockback(0.4 * kb, vp.getX() - a.getX(), vp.getZ() - a.getZ());
                pushed(a);
            }
            int fire = armorTotal(vp, Enchantments.FIRE_ASPECT) + armorTotal(vp, Enchantments.FLAME);
            if (fire > 0) a.setOnFireFor(2F * fire);
            if (armorTotal(vp, Enchantments.CHANNELING) > 0 && sw.isThundering() && ready(vp, "stormarmor", 100)) lightning(sw, a.getEntityPos());
        }
    }

    private static void stomp(PlayerEntity p, float fall, int density) {
        ServerWorld sw = (ServerWorld) world(p);
        float dmg = fall * (0.6F + 0.3F * density);
        guard = true;
        try {
            for (LivingEntity e : sw.getEntitiesByClass(LivingEntity.class, p.getBoundingBox().expand(2.5 + 0.5 * density, 1.5, 2.5 + 0.5 * density), e -> e != p && e.isAlive()))
                hurt(e, p.getDamageSources().playerAttack(p), dmg);
        } finally {
            guard = false;
        }
        sw.spawnParticles(new net.minecraft.particle.BlockStateParticleEffect(ParticleTypes.BLOCK, Blocks.DEEPSLATE.getDefaultState()), p.getX(), p.getY(), p.getZ(), 60, 1.5, 0.1, 1.5, 0.2);
        sw.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ITEM_MACE_SMASH_GROUND_HEAVY, SoundCategory.PLAYERS, 1.2f, 0.8f);
    }

    private static void tick(MinecraftServer server) {
        if (server.getTicks() % 10 != 0) return;
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            ItemStack held = p.getMainHandStack();
            if (!weapon(held)) continue;
            int l;
            if ((l = illegal(held, Enchantments.EFFICIENCY)) > 0) give(p, StatusEffects.HASTE, Math.min((l - 1) / 2, 2));
            if (illegal(held, Enchantments.RESPIRATION) > 0) give(p, StatusEffects.WATER_BREATHING, 0);
            if ((l = Math.max(illegal(held, Enchantments.SWIFT_SNEAK), illegal(held, Enchantments.SOUL_SPEED))) > 0) give(p, StatusEffects.SPEED, l >= 3 ? 1 : 0);
            if (illegal(held, Enchantments.DEPTH_STRIDER) > 0 && p.isTouchingWater()) give(p, StatusEffects.DOLPHINS_GRACE, 0);
        }
    }

    private static void give(PlayerEntity p, RegistryEntry<StatusEffect> e, int amp) {
        p.addStatusEffect(new StatusEffectInstance(e, 40, amp, true, false, true));
    }

    private static boolean dash(PlayerEntity p, ItemStack st) {
        String path = path(st);
        if (!weapon(st) || path.equals("trident") || path.endsWith("_spear")) return false;
        int l = illegal(st, Enchantments.RIPTIDE);
        if (l <= 0 || !ready(p, "dash", Math.max(30, 100 - 15 * l))) return false;
        Vec3d v = p.getRotationVector().multiply(1.1 + 0.35 * l);
        p.setVelocity(v.x, Math.max(v.y, 0.25), v.z);
        pushed(p);
        p.fallDistance = 0;
        world(p).playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ITEM_TRIDENT_RIPTIDE_2.value(), SoundCategory.PLAYERS, 1f, 1f);
        return true;
    }

    /** Loyal gear doesn't stay on the ground when you die: it waits for you. */
    private static void keepLoyal(ServerPlayerEntity p) {
        ServerWorld sw = (ServerWorld) world(p);
        List<ItemStack> kept = new ArrayList<>();
        for (ItemEntity it : sw.getEntitiesByClass(ItemEntity.class, p.getBoundingBox().expand(6), it -> it.isAlive())) {
            ItemStack st = it.getStack();
            if (illegal(st, Enchantments.LOYALTY) > 0) {
                kept.add(st.copy());
                it.discard();
            }
        }
        if (!kept.isEmpty()) KEPT.computeIfAbsent(p.getUuid(), k -> new ArrayList<>()).addAll(kept);
    }

    // ------------------------------------------------------------------ the way back

    /** Solid ground with room to stand at (x, z), loading the chunk first so it's never the void. */
    static BlockPos safeGround(ServerWorld w, BlockPos near) {
        w.getChunk(near.getX() >> 4, near.getZ() >> 4); // an unloaded chunk has no heightmap: that's how you ended up in the void
        BlockPos top = w.getTopPosition(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, near);
        if (top.getY() <= w.getBottomY() + 1) {
            BlockPos floor = near.withY(Math.max(near.getY(), 64));
            w.setBlockState(floor.down(), Blocks.STONE.getDefaultState()); // nothing there at all: give them something to stand on
            return floor;
        }
        return top;
    }

    public static void travel(ServerPlayerEntity p) {
        MinecraftServer server = server(p);
        StoryState s = StoryState.get(server);
        if (!s.flags.contains("_godfight_done")) {
            p.sendMessage(Text.literal("There's no road to a place you haven't earned.").formatted(Formatting.DARK_GRAY), false);
            return;
        }
        ServerWorld forge = Dims.world(server, "forge");
        if (world(p) == forge) {
            // back to where you came from: your last /forge spot, else the rift you walked through at the Seam
            ServerWorld ow = server.getOverworld();
            BlockPos back = s.places.get("forge_return");
            if (back == null) back = s.places.get("forge_rift");
            if (back == null) back = s.places.get("seam_spire");
            if (back == null) back = s.anchor;
            teleport(p, ow, Vec3d.ofBottomCenter(safeGround(ow, back)));
        } else {
            BlockPos top = s.places.get("true_forge.top");
            BlockPos center = s.places.get("true_forge");
            if (top == null || center == null) {
                p.sendMessage(Text.literal("The Forge hasn't been found yet.").formatted(Formatting.DARK_GRAY), false);
                return;
            }
            if (world(p) == server.getOverworld()) s.places.put("forge_return", p.getBlockPos());
            s.markDirty();
            BlockPos anvil = center.add(0, 0, 12);
            if (!forge.getBlockState(anvil).isIn(BlockTags.ANVIL)) forge.setBlockState(anvil, Blocks.ANVIL.getDefaultState());
            teleport(p, forge, Vec3d.ofBottomCenter(top).add(0, 0.1, 0));
        }
        p.fallDistance = 0;
        world(p).playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BLOCK_PORTAL_TRAVEL, SoundCategory.PLAYERS, 0.3f, 1.6f);
    }

    public static void register() {
        ServerLivingEntityEvents.ALLOW_DAMAGE.register(ForgeSmith::onDamage);
        ServerTickEvents.END_SERVER_TICK.register(ForgeSmith::tick);
        UseBlockCallback.EVENT.register((player, w, hand, hit) -> {
            if (w.isClient() || hand != Hand.MAIN_HAND || !(player instanceof ServerPlayerEntity sp) || !(w instanceof ServerWorld sw)) return ActionResult.PASS;
            if (!w.getRegistryKey().equals(Dims.FORGE)) return ActionResult.PASS;
            BlockState st = w.getBlockState(hit.getBlockPos());
            if (!st.isIn(BlockTags.ANVIL)) return ActionResult.PASS;
            return useAnvil(sp, sw, hit.getBlockPos());
        });
        UseItemCallback.EVENT.register((player, w, hand) -> {
            ItemStack st = player.getStackInHand(hand);
            if (!w.isClient() && hand == Hand.MAIN_HAND && dash(player, st)) return ActionResult.SUCCESS;
            return ActionResult.PASS;
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, src) -> {
            if (entity instanceof ServerPlayerEntity p) keepLoyal(p);
        });
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
            List<ItemStack> kept = KEPT.remove(newPlayer.getUuid());
            if (kept == null) return;
            for (ItemStack st : kept) if (!newPlayer.giveItemStack(st)) newPlayer.dropItem(st, false);
            newPlayer.sendMessage(Text.literal("Your loyal gear found its way back to you.").formatted(Formatting.GOLD), false);
        });
    }
}
