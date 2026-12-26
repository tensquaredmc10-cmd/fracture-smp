package com.fracturesmp.entity;

import com.fracturesmp.story.Characters;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.CampfireBlock;
import net.minecraft.block.CropBlock;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.potion.Potion;
import net.minecraft.potion.Potions;
import net.minecraft.registry.Registries;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Everything that makes a fighter behave like a real player outside the raw sword fight:
 * picking up and re-gearing, potting up, block tricks (cobwebs, lava, water clutches, pillaring, breaking your pillar),
 * running away to heal, and daily life in town when there is nothing to fight.
 * Every block a fighter places is temporary and is removed again (also when the fighter dies).
 */
public final class BotLife {
    private BotLife() {}

    /** Per-fighter runtime state (not saved: it rebuilds itself). */
    public static final class State {
        final List<Temp> placed = new ArrayList<>();
        int potCd = 40, webCd = 60, lavaCd = 200, blockCd = 0, retreat = 0, retreatCd = 0, foodEat = 0, eatCd = 0;
        int lootScan = 0, idleTicks = 0, activity = 0, chatCd = 1200 + (int) (Math.random() * 2400), stuck = 0, breakTicks = 0;
        boolean clutched = false;
        BlockPos breaking = null, activityPos = null;
        ItemEntity lootTarget = null;
        Vec3d lastPos = null;
    }

    static final class Temp {
        final BlockPos pos;
        final Block block;
        int ttl;

        Temp(BlockPos pos, Block block, int ttl) {
            this.pos = pos;
            this.block = block;
            this.ttl = ttl;
        }
    }

    /** Blocks a fighter may break: what players pillar and wall with, never the towns' building materials. */
    private static final Set<Block> BREAKABLE = Set.of(Blocks.COBBLESTONE, Blocks.COBBLED_DEEPSLATE, Blocks.DIRT, Blocks.NETHERRACK,
            Blocks.COBWEB, Blocks.SAND, Blocks.GRAVEL, Blocks.END_STONE, Blocks.OBSIDIAN, Blocks.SCAFFOLDING, Blocks.SOUL_SAND,
            Blocks.BLACKSTONE, Blocks.TUFF, Blocks.ANDESITE, Blocks.DIORITE, Blocks.GRANITE);

    private static final Set<Item> BUILDING = Set.of(Items.COBBLESTONE, Items.COBBLED_DEEPSLATE, Items.DIRT, Items.NETHERRACK,
            Items.BLACKSTONE, Items.END_STONE, Items.OAK_PLANKS, Items.SPRUCE_PLANKS, Items.STONE, Items.DEEPSLATE, Items.ANDESITE,
            Items.DIORITE, Items.GRANITE, Items.TUFF, Items.SANDSTONE);

    private static final String[] CHATTER = {
            "Another tax day. Sixteen iron, every single week.",
            "Keep your sword close after dark.",
            "Heard someone pearled right off the wall last night.",
            "These roads weren't here last reset... were they?",
            "Don't trust a quiet market.",
            "My pick's about to break again.",
            "Crops are coming in nicely this week.",
            "I'd trade my house for a stack of golden apples.",
            "The border feels closer every day.",
            "Rank up or get ranked down. That's how it works here.",
            "If you're new, don't pick fights with champions.",
            "Anyone got spare arrows?",
            "Smells like rain.",
            "Who keeps leaving cobwebs on the road?",
    };

    // ------------------------------------------------------------------ starting supplies

    /** Supplies a fighter starts with, by rank and story stage (early game stays modest). */
    public static void stock(FighterEntity f, int arc) {
        int g = arc <= 2 ? 0 : arc <= 5 ? 1 : 2;
        boolean champ = "champion".equals(f.tier);
        f.food = 12 + f.getRandom().nextInt(20);
        f.waterBucket = f.rank >= 3;
        f.webs = f.rank >= 4 ? 2 + g * 2 : 0;
        f.blocks = f.rank >= 4 ? 32 : f.rank >= 3 ? 16 : 0;
        f.lavaBucket = f.rank >= 5 && g >= 1;
        f.speedPots = f.rank >= 3 ? g + (champ ? 1 : 0) : 0;
        f.strengthPots = g == 0 ? 0 : f.rank >= 4 ? (champ ? 2 : 1) : 0;
        f.strengthLevel = g >= 2 && champ ? 1 : 0;
        f.firePots = f.lavaBucket || (g >= 1 && f.rank >= 4) ? 1 : 0;
    }

    // ------------------------------------------------------------------ every tick

    public static void everyTick(FighterEntity f, ServerWorld sw) {
        State st = f.life;
        st.potCd--;
        st.webCd--;
        st.lavaCd--;
        st.blockCd--;
        st.retreatCd--;
        st.eatCd--;
        st.chatCd--;
        tickPlaced(f, sw);
        if (f.passive || f.ambientIdle >= 0 || f.surrendered) return;
        pickupNearby(f, sw);
        clutch(f, sw);
        if (st.foodEat > 0 && --st.foodEat == 0) {
            f.heal(4F);
            f.addStatusEffect(new StatusEffectInstance(StatusEffects.REGENERATION, 100, 0));
            sw.playSound(null, f.getX(), f.getY(), f.getZ(), SoundEvents.ENTITY_PLAYER_BURP, SoundCategory.HOSTILE, 0.5f, 1f);
            f.equipStack(EquipmentSlot.MAINHAND, f.primary.copy());
        } else if (st.foodEat > 0 && st.foodEat % 4 == 0) {
            sw.playSound(null, f.getX(), f.getY(), f.getZ(), SoundEvents.ENTITY_GENERIC_EAT, SoundCategory.HOSTILE, 0.6f, 1f);
        }
    }

    // ------------------------------------------------------------------ picking things up

    private static void pickupNearby(FighterEntity f, ServerWorld sw) {
        if (!f.isAlive()) return;
        for (ItemEntity it : sw.getEntitiesByClass(ItemEntity.class, f.getBoundingBox().expand(1.0, 0.5, 1.0), e -> e.isAlive() && !e.cannotPickup())) {
            ItemStack s = it.getStack();
            int took = take(f, s, true);
            if (took <= 0) continue;
            f.sendPickup(it, took);
            sw.playSound(null, f.getX(), f.getY(), f.getZ(), SoundEvents.ENTITY_ITEM_PICKUP, SoundCategory.NEUTRAL, 0.2f, 1.4f + f.getRandom().nextFloat() * 0.4f);
            s.decrement(took);
            if (s.isEmpty()) it.discard();
            else it.setStack(s);
        }
    }

    /** How many of this stack the fighter takes (and, when apply, uses it). 0 = not interested. */
    public static int take(FighterEntity f, ItemStack s, boolean apply) {
        if (s.isEmpty()) return 0;
        Item item = s.getItem();
        int n = s.getCount();
        String id = Registries.ITEM.getId(item).getPath();
        if (item == Items.GOLDEN_APPLE || item == Items.ENCHANTED_GOLDEN_APPLE) {
            if (apply) f.gapples += n;
            return n;
        }
        if (item == Items.TOTEM_OF_UNDYING) {
            if (apply) f.totemStock += n;
            return n;
        }
        if (item == Items.ENDER_PEARL) {
            if (apply) {
                f.pearls += n;
                f.canPearl = true;
            }
            return n;
        }
        if (item == Items.WIND_CHARGE) {
            if (!f.canMace) return 0;
            if (apply) f.windCharges += n;
            return n;
        }
        if (item == Items.COBWEB) {
            if (apply) f.webs += n;
            return n;
        }
        if (item == Items.WATER_BUCKET) {
            if (f.waterBucket) return 0;
            if (apply) f.waterBucket = true;
            return 1;
        }
        if (item == Items.LAVA_BUCKET) {
            if (f.lavaBucket || f.rank < 3) return 0;
            if (apply) f.lavaBucket = true;
            return 1;
        }
        if (BUILDING.contains(item)) {
            if (f.blocks >= 64) return 0;
            int t = Math.min(n, 64 - f.blocks);
            if (apply) f.blocks += t;
            return t;
        }
        if (item == Items.SHIELD) {
            if (f.prefersShield) return 0;
            if (apply) f.prefersShield = true; // the off-hand logic raises it from now on
            return 1;
        }
        PotionContentsComponent pc = s.get(DataComponentTypes.POTION_CONTENTS);
        if (pc != null && pc.potion().isPresent()) {
            String p = pc.potion().get().getKey().map(k -> k.getValue().getPath()).orElse("");
            if (p.contains("strength")) {
                if (apply) {
                    f.strengthPots += n;
                    if (p.startsWith("strong_")) f.strengthLevel = 1;
                }
                return n;
            }
            if (p.contains("swiftness")) {
                if (apply) f.speedPots += n;
                return n;
            }
            if (p.contains("fire_resistance")) {
                if (apply) f.firePots += n;
                return n;
            }
            if (p.contains("healing")) {
                if (apply) f.healPotions += n;
                return n;
            }
            return 0;
        }
        EquipmentSlot slot = id.endsWith("_helmet") ? EquipmentSlot.HEAD : id.endsWith("_chestplate") ? EquipmentSlot.CHEST
                : id.endsWith("_leggings") ? EquipmentSlot.LEGS : id.endsWith("_boots") ? EquipmentSlot.FEET : null;
        if (slot != null) {
            ItemStack cur = f.getEquippedStack(slot);
            if (score(s) <= score(cur) + 0.05) return 0;
            if (apply) {
                if (!cur.isEmpty()) f.dropOld(cur.copy());
                f.equipStack(slot, s.copyWithCount(1));
            }
            return 1;
        }
        if (id.endsWith("_spear")) {
            if (score(s) <= score(f.spear) + 0.05) return 0;
            if (apply) f.giveSpear(s.copyWithCount(1));
            return 1;
        }
        if (id.endsWith("_sword") || id.endsWith("_axe")) {
            boolean axe = id.endsWith("_axe");
            String primaryId = Registries.ITEM.getId(f.primary.getItem()).getPath();
            boolean primaryMatches = axe ? primaryId.endsWith("_axe") : primaryId.endsWith("_sword");
            if (primaryMatches && score(s) > score(f.primary) + 0.05) {
                if (apply) {
                    f.dropOld(f.primary.copy());
                    f.setPrimary(s.copyWithCount(1));
                }
                return 1;
            }
            if (axe && !primaryMatches && score(s) > score(f.axe) + 0.05) {
                if (apply) f.giveAxe(s.copyWithCount(1));
                return 1;
            }
            return 0;
        }
        if (item == Items.MACE) {
            // the mace stays rare: only major characters know how to use one
            if (Characters.generic(f.charId) || f.canMace) return 0;
            if (apply) f.giveMace(s.copyWithCount(1));
            return 1;
        }
        if (s.contains(DataComponentTypes.FOOD)) {
            if (f.food >= 64) return 0;
            int t = Math.min(n, 64 - f.food);
            if (apply) f.food += t;
            return t;
        }
        return 0;
    }

    /** Gear quality: material, then enchantments, then durability left. */
    static double score(ItemStack s) {
        if (s.isEmpty()) return -1;
        String id = Registries.ITEM.getId(s.getItem()).getPath();
        double m = id.startsWith("netherite") ? 5 : id.startsWith("diamond") ? 4 : id.startsWith("iron") ? 3
                : id.startsWith("chainmail") || id.startsWith("turtle") ? 2.5 : id.startsWith("copper") ? 2.2 : id.startsWith("stone") ? 2
                : id.startsWith("golden") ? 1.5 : 1;
        int ench = 0;
        for (var e : s.getEnchantments().getEnchantmentEntries()) ench += e.getIntValue();
        double wear = s.isDamageable() && s.getMaxDamage() > 0 ? 0.5 * s.getDamage() / (double) s.getMaxDamage() : 0;
        return m + 0.35 * ench - wear;
    }

    /** Is there loot nearby this fighter wants? */
    private static ItemEntity findLoot(FighterEntity f, ServerWorld sw, double r) {
        ItemEntity best = null;
        double bestD = Double.MAX_VALUE;
        for (ItemEntity it : sw.getEntitiesByClass(ItemEntity.class, f.getBoundingBox().expand(r, 4, r), e -> e.isAlive())) {
            if (take(f, it.getStack(), false) <= 0) continue;
            double d = f.squaredDistanceTo(it);
            if (d < bestD) {
                bestD = d;
                best = it;
            }
        }
        return best;
    }

    // ------------------------------------------------------------------ potting up

    /** Clears the potion/web/lava cooldowns (tests, and story moments that want an instant reaction). */
    public static void resetCooldowns(FighterEntity f) {
        f.life.potCd = 0;
        f.life.webCd = 0;
        f.life.lavaCd = 0;
    }

    /** Splash strength / speed / fire resistance on yourself like a player. Returns true if it potted this tick. */
    public static boolean tryPot(FighterEntity f, ServerWorld sw, LivingEntity t, double dist) {
        State st = f.life;
        if (f.rank < 3 || st.potCd > 0) return false;
        boolean fireDanger = f.isOnFire() || f.isInLava() || (t != null && holdsFire(t)) || (f.lavaBucket && st.lavaCd <= 20 && dist < 6);
        if (f.firePots > 0 && fireDanger && !f.hasStatusEffect(StatusEffects.FIRE_RESISTANCE)) {
            f.firePots--;
            splash(f, sw, StatusEffects.FIRE_RESISTANCE, 20 * 180, 0, Potions.FIRE_RESISTANCE);
            return true;
        }
        boolean engaging = t == null || (dist > 4 && dist < 20);
        if (!engaging) return false;
        if (f.speedPots > 0 && !f.hasStatusEffect(StatusEffects.SPEED)) {
            f.speedPots--;
            splash(f, sw, StatusEffects.SPEED, 20 * 90, 1, Potions.STRONG_SWIFTNESS);
            return true;
        }
        if (f.strengthPots > 0 && !f.hasStatusEffect(StatusEffects.STRENGTH)) {
            f.strengthPots--;
            splash(f, sw, StatusEffects.STRENGTH, 20 * 90, f.strengthLevel, f.strengthLevel > 0 ? Potions.STRONG_STRENGTH : Potions.STRENGTH);
            return true;
        }
        return false;
    }

    private static boolean holdsFire(LivingEntity t) {
        ItemStack m = t.getMainHandStack();
        return m.isOf(Items.LAVA_BUCKET) || m.isOf(Items.FLINT_AND_STEEL) || m.isOf(Items.FIRE_CHARGE)
                || t.getOffHandStack().isOf(Items.LAVA_BUCKET);
    }

    private static void splash(FighterEntity f, ServerWorld sw, RegistryEntry<StatusEffect> effect, int ticks, int amp, RegistryEntry<Potion> potion) {
        f.life.potCd = 30;
        f.swingHand(Hand.MAIN_HAND);
        f.setPitch(85F); // looks down at their feet, like a real pot
        int color = PotionContentsComponent.createStack(Items.SPLASH_POTION, potion).getOrDefault(DataComponentTypes.POTION_CONTENTS, PotionContentsComponent.DEFAULT).getColor();
        sw.syncWorldEvent(net.minecraft.world.WorldEvents.SPLASH_POTION_SPLASHED, f.getBlockPos(), color);
        f.addStatusEffect(new StatusEffectInstance(effect, ticks, amp));
    }

    // ------------------------------------------------------------------ combat tricks

    /**
     * Player behaviour in a fight beyond swinging: pot up, run away to heal, cobwebs, lava, pillaring, breaking your pillar.
     * Returns true when the tick was used up (the rest of the fight logic is skipped).
     */
    public static boolean combat(FighterEntity f, ServerWorld sw, LivingEntity t, double dist) {
        State st = f.life;
        if (st.foodEat > 0) {
            runFrom(f, sw, t);
            return true;
        }
        if (tryPot(f, sw, t, dist)) return false;
        if (breakTick(f, sw)) return true;

        // ---- heal & retreat
        boolean totemSafe = f.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING);
        boolean canHeal = f.gapples > 0 || f.healPotions > 0 || f.food > 0;
        if (st.retreat <= 0 && st.retreatCd <= 0 && f.rank >= 3 && f.getHealth() < 8 && !totemSafe && canHeal) { st.retreat = 220; Builder.coverWall(f, sw, t); } // wall up and run
        if (st.retreat > 0) {
            st.retreat--;
            if (f.getHealth() >= 16 || st.retreat == 0 || !canHeal || (t.getHealth() <= 6F && f.getHealth() >= 10F)) { // healed, or you're weak: back in
                st.retreat = 0;
                st.retreatCd = 400;
                return false;
            }
            if (dist < 3.5 && f.webs > 0 && st.webCd <= 0 && f.rank >= 4) web(f, sw, t);
            else if (dist < 4 && f.blocks > 0 && f.rank >= 4 && st.blockCd <= 0 && f.isOnGround()) pillarStep(f, sw);
            if (dist > 7 && f.gapples <= 0 && f.food > 0 && st.eatCd <= 0) {
                f.food--;
                st.foodEat = 32;
                st.eatCd = 60;
                f.equipStack(EquipmentSlot.MAINHAND, new ItemStack(Items.COOKED_BEEF));
            }
            runFrom(f, sw, t);
            return true;
        }

        // ---- the enemy pillars up: break the pillar under them
        if (f.rank >= 3 && t.getY() - f.getY() >= 2 && horizontal(f, t) < 2.5) {
            for (int dy = 0; dy <= 3; dy++) {
                BlockPos p = t.getBlockPos().down(1 + dy);
                if (p.getY() < f.getBlockY()) break;
                if (BREAKABLE.contains(sw.getBlockState(p).getBlock()) && f.getEyePos().distanceTo(Vec3d.ofCenter(p)) < 4.6) {
                    startBreak(f, p);
                    return true;
                }
            }
        }

        // ---- stuck behind blocks: dig through player walls
        Vec3d now = f.getEntityPos();
        if (st.lastPos != null && now.squaredDistanceTo(st.lastPos) < 0.01 && dist > 3) st.stuck++;
        else st.stuck = 0;
        st.lastPos = now;
        if (st.stuck > 30 && f.rank >= 2) {
            st.stuck = 0;
            Vec3d dir = t.getEntityPos().subtract(now).multiply(1, 0, 1).normalize();
            BlockPos feet = BlockPos.ofFloored(now.add(dir.multiply(0.9)));
            for (BlockPos p : new BlockPos[]{feet, feet.up()}) {
                if (BREAKABLE.contains(sw.getBlockState(p).getBlock())) {
                    startBreak(f, p);
                    return true;
                }
            }
        }

        // ---- cobweb: trap them, then hit them while they're stuck
        if (f.rank >= 5 && f.webs > 0 && st.webCd <= 0 && dist < 3 && t.isOnGround() && f.getRandom().nextInt(6) == 0) {
            web(f, sw, t);
        }
        // ---- lava: bucket the enemy (fire resistance first), pick it back up two seconds later
        if (f.rank >= 5 && f.lavaBucket && st.lavaCd <= 0 && dist > 1.8 && dist < 4.5 && t.isOnGround() && !t.isTouchingWater()
                && !t.hasStatusEffect(StatusEffects.FIRE_RESISTANCE)) {
            if (f.firePots > 0 && !f.hasStatusEffect(StatusEffects.FIRE_RESISTANCE)) {
                f.firePots--;
                splash(f, sw, StatusEffects.FIRE_RESISTANCE, 20 * 180, 0, Potions.FIRE_RESISTANCE);
                return false;
            }
            BlockPos p = t.getBlockPos();
            if (sw.getBlockState(p).isAir() && sw.getBlockState(p.down()).isSolidBlock(sw, p.down())) {
                f.equipStack(EquipmentSlot.MAINHAND, new ItemStack(Items.LAVA_BUCKET));
                f.swingHand(Hand.MAIN_HAND);
                placeTemp(f, sw, p, Blocks.LAVA, 40);
                sw.playSound(null, p, SoundEvents.ITEM_BUCKET_EMPTY_LAVA, SoundCategory.HOSTILE, 1f, 1f);
                st.lavaCd = 500;
            }
        }
        return false;
    }

    /** A cobweb between this fighter's eyes and the target (including one it stands in), or null. */
    public static BlockPos webInTheWay(FighterEntity f, ServerWorld sw, LivingEntity t) {
        if (f.getEyePos().squaredDistanceTo(t.getEyePos()) > 36) return null;
        BlockPos eye = BlockPos.ofFloored(f.getEyePos()); // a web around your head blocks your swing, one at your feet doesn't
        if (sw.getBlockState(eye).isOf(Blocks.COBWEB)) return eye;
        var hit = sw.raycast(new net.minecraft.world.RaycastContext(f.getEyePos(), t.getEyePos(),
                net.minecraft.world.RaycastContext.ShapeType.OUTLINE, net.minecraft.world.RaycastContext.FluidHandling.NONE, f));
        if (hit.getType() == net.minecraft.util.hit.HitResult.Type.BLOCK && sw.getBlockState(hit.getBlockPos()).isOf(Blocks.COBWEB)) return hit.getBlockPos();
        return null;
    }

    public static boolean inWeb(FighterEntity f, ServerWorld sw) {
        return sw.getBlockState(f.getBlockPos()).isOf(Blocks.COBWEB) || sw.getBlockState(f.getBlockPos().up()).isOf(Blocks.COBWEB);
    }

    /** Start cutting a web (a sword cuts it in a few swings; it's mined like a player would). */
    public static void cutWeb(FighterEntity f, BlockPos p) {
        startBreak(f, p);
        f.getNavigation().stop();
    }

    private static double horizontal(FighterEntity f, LivingEntity t) {
        double dx = f.getX() - t.getX(), dz = f.getZ() - t.getZ();
        return Math.sqrt(dx * dx + dz * dz);
    }

    private static void runFrom(FighterEntity f, ServerWorld sw, LivingEntity t) {
        Vec3d friends = Tactics.retreatPoint(f, sw, t); // run to your friends, not just away
        if (friends != null) {
            f.setSprinting(true);
            f.getNavigation().startMovingTo(friends.x, friends.y, friends.z, 1.04);
            return;
        }
        Vec3d away = f.getEntityPos().subtract(t.getEntityPos()).multiply(1, 0, 1);
        if (away.lengthSquared() < 1.0E-4) away = new Vec3d(1, 0, 0);
        Vec3d to = f.getEntityPos().add(away.normalize().multiply(10));
        f.setSprinting(true);
        f.getNavigation().startMovingTo(to.x, to.y, to.z, 1.04);
    }

    private static void web(FighterEntity f, ServerWorld sw, LivingEntity t) {
        BlockPos p = t.getBlockPos();
        if (!sw.getBlockState(p).isAir()) return;
        f.webs--;
        f.life.webCd = 200;
        f.swingHand(Hand.MAIN_HAND);
        placeTemp(f, sw, p, Blocks.COBWEB, 120);
        sw.playSound(null, p, SoundEvents.BLOCK_WOOL_PLACE, SoundCategory.HOSTILE, 1f, 0.8f);
    }

    private static void pillarStep(FighterEntity f, ServerWorld sw) {
        BlockPos feet = f.getBlockPos();
        if (!sw.getBlockState(feet).isAir() || !sw.getBlockState(feet.up(2)).isAir()) return;
        f.blocks--;
        f.life.blockCd = 6;
        f.setPosition(f.getX(), feet.getY() + 1.0, f.getZ());
        placeTemp(f, sw, feet, Blocks.COBBLESTONE, 600);
        f.swingHand(Hand.MAIN_HAND);
        sw.playSound(null, feet, SoundEvents.BLOCK_STONE_PLACE, SoundCategory.HOSTILE, 1f, 1f);
    }

    private static void startBreak(FighterEntity f, BlockPos p) {
        if (p.equals(f.life.breaking)) return;
        f.life.breaking = p;
        f.life.breakTicks = 0;
    }

    /** Mining a block like a player: swing, crack animation, then it breaks (and drops). */
    private static boolean breakTick(FighterEntity f, ServerWorld sw) {
        State st = f.life;
        if (st.breaking == null) return false;
        BlockState bs = sw.getBlockState(st.breaking);
        if (bs.isAir() || !BREAKABLE.contains(bs.getBlock()) || f.getEyePos().distanceTo(Vec3d.ofCenter(st.breaking)) > 5) {
            sw.setBlockBreakingInfo(f.getId(), st.breaking, -1);
            st.breaking = null;
            return false;
        }
        float hardness = Math.max(0.3F, bs.getHardness(sw, st.breaking));
        int need = bs.isOf(Blocks.COBWEB) ? 8 : Math.min(160, (int) (6 + hardness * 7));
        f.getNavigation().stop();
        f.getLookControl().lookAt(Vec3d.ofCenter(st.breaking));
        if (st.breakTicks % 4 == 0) f.swingHand(Hand.MAIN_HAND);
        st.breakTicks++;
        sw.setBlockBreakingInfo(f.getId(), st.breaking, Math.min(9, st.breakTicks * 10 / need));
        if (st.breakTicks >= need) {
            sw.setBlockBreakingInfo(f.getId(), st.breaking, -1);
            sw.breakBlock(st.breaking, true, f);
            st.breaking = null;
        }
        return true;
    }

    /** Water clutch: falling hard with a water bucket, place water just before landing and scoop it back. */
    private static void clutch(FighterEntity f, ServerWorld sw) {
        State st = f.life;
        if (f.isOnGround() || f.isTouchingWater()) {
            st.clutched = false;
            return;
        }
        if (!f.waterBucket || st.clutched || f.fallDistance < 4 || f.getVelocity().y > -0.4) return;
        BlockPos p = f.getBlockPos();
        for (int i = 1; i <= 3; i++) {
            BlockPos below = p.down(i);
            if (!sw.getBlockState(below).isAir()) {
                BlockPos at = below.up();
                if (sw.getBlockState(below).isSolidBlock(sw, below) && sw.getBlockState(at).isAir()) {
                    st.clutched = true;
                    f.setPitch(90F);
                    f.swingHand(Hand.MAIN_HAND);
                    placeTemp(f, sw, at, Blocks.WATER, 12);
                    sw.playSound(null, at, SoundEvents.ITEM_BUCKET_EMPTY, SoundCategory.HOSTILE, 1f, 1f);
                }
                return;
            }
        }
    }

    // ------------------------------------------------------------------ temporary blocks

    public static void placeTemp(FighterEntity f, ServerWorld sw, BlockPos p, Block b, int ttl) {
        sw.setBlockState(p, b.getDefaultState());
        f.life.placed.add(new Temp(p.toImmutable(), b, ttl));
    }

    private static void tickPlaced(FighterEntity f, ServerWorld sw) {
        if (f.life.placed.isEmpty()) return;
        f.life.placed.removeIf(tp -> {
            if (--tp.ttl > 0) return false;
            remove(sw, tp);
            return true;
        });
    }

    private static void remove(ServerWorld sw, Temp tp) {
        BlockState bs = sw.getBlockState(tp.pos);
        if (!bs.isOf(tp.block)) return; // someone already changed it
        sw.setBlockState(tp.pos, Blocks.AIR.getDefaultState());
        if (tp.block == Blocks.WATER || tp.block == Blocks.LAVA)
            sw.playSound(null, tp.pos, tp.block == Blocks.LAVA ? SoundEvents.ITEM_BUCKET_FILL_LAVA : SoundEvents.ITEM_BUCKET_FILL, SoundCategory.HOSTILE, 0.8f, 1f);
    }

    /** The fighter is gone: take every block they placed back out of the world. */
    public static void cleanup(FighterEntity f) {
        if (!(f.getEntityWorld() instanceof ServerWorld sw)) return;
        for (Temp tp : f.life.placed) remove(sw, tp);
        f.life.placed.clear();
        if (f.life.breaking != null) sw.setBlockBreakingInfo(f.getId(), f.life.breaking, -1);
    }

    // ------------------------------------------------------------------ out of combat

    /** A hostile or allied fighter with nobody to fight: heal up, loot, then get on with life. */
    public static void noTarget(FighterEntity f, ServerWorld sw) {
        State st = f.life;
        if (f.home == null) f.home = f.getBlockPos();
        if (st.foodEat > 0) return;
        if (f.getHealth() < f.getMaxHealth() - 4 && f.food > 0 && st.eatCd <= 0) {
            f.food--;
            st.foodEat = 32;
            st.eatCd = 100;
            f.equipStack(EquipmentSlot.MAINHAND, new ItemStack(Items.COOKED_BEEF));
            f.getNavigation().stop();
            return;
        }
        if (--st.lootScan <= 0) {
            st.lootScan = 20;
            st.lootTarget = findLoot(f, sw, 16);
        }
        if (st.lootTarget != null && st.lootTarget.isAlive()) {
            // the last couple of blocks: step right onto it (path-finding stops a little short)
            if (f.squaredDistanceTo(st.lootTarget) < 6) f.getMoveControl().moveTo(st.lootTarget.getX(), st.lootTarget.getY(), st.lootTarget.getZ(), 1.0);
            else f.getNavigation().startMovingTo(st.lootTarget, 1.0);
            return;
        }
        st.lootTarget = null;
        dailyLife(f, sw, 10);
    }

    /** A passive story NPC (quest giver, merchant, villager in a scene): small daily life close to where they belong. */
    public static void idle(FighterEntity f, ServerWorld sw) {
        if (f.home == null) f.home = f.getBlockPos();
        int r = !f.shop.isEmpty() ? 2 : !f.questGiver.isEmpty() ? 4 : 6;
        dailyLife(f, sw, r);
    }

    private static void dailyLife(FighterEntity f, ServerWorld sw, int radius) {
        State st = f.life;
        PlayerEntity near = sw.getClosestPlayer(f, 12);
        if (near != null && st.chatCd <= 0 && f.getRandom().nextInt(40) == 0) {
            st.chatCd = 2400 + f.getRandom().nextInt(3600);
            Text line = Text.literal("<").append(Characters.styledName(f.charId)).append("> ")
                    .append(Text.literal(CHATTER[f.getRandom().nextInt(CHATTER.length)]).formatted(Formatting.GRAY));
            for (ServerPlayerEntity p : sw.getPlayers(p -> p.squaredDistanceTo(f) < 16 * 16)) p.sendMessage(line, false);
        }
        // someone came to talk: stop and look at them
        if ((near != null && f.squaredDistanceTo(near) < 16) || (f.getCustomer() != null)) {
            endActivity(f);
            f.getNavigation().stop();
            if (near != null) f.getLookControl().lookAt(near, 30f, 30f);
            return;
        }
        // drifted too far from home: walk back
        if (f.home.getSquaredDistance(f.getBlockPos()) > (radius + 6) * (radius + 6)) {
            endActivity(f);
            f.getNavigation().startMovingTo(f.home.getX() + 0.5, f.home.getY(), f.home.getZ() + 0.5, 0.8);
            return;
        }
        if (--st.idleTicks <= 0) pickActivity(f, sw, radius);
        BlockPos at = st.activityPos;
        switch (st.activity) {
            case 1 -> { // wander
                if (at != null && f.getNavigation().isIdle()) f.getNavigation().startMovingTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0.7);
            }
            case 2 -> { // sit by the campfire
                if (at == null || !CampfireBlock.isLitCampfire(sw.getBlockState(at))) {
                    st.idleTicks = 0;
                    return;
                }
                if (f.squaredDistanceTo(Vec3d.ofCenter(at)) > 6) f.getNavigation().startMovingTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0.7);
                else {
                    f.getNavigation().stop();
                    f.setPose(EntityPose.CROUCHING);
                    f.getLookControl().lookAt(Vec3d.ofCenter(at));
                }
            }
            case 3, 4 -> { // chop a tree / mine stone (the tool comes out, the world stays intact)
                if (at == null) return;
                if (f.squaredDistanceTo(Vec3d.ofCenter(at)) > 7) {
                    f.getNavigation().startMovingTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0.8);
                    return;
                }
                f.getNavigation().stop();
                f.getLookControl().lookAt(Vec3d.ofCenter(at));
                if (st.idleTicks % 6 == 0) {
                    BlockState bs = sw.getBlockState(at);
                    f.swingHand(Hand.MAIN_HAND);
                    sw.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, bs), at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, 6, 0.3, 0.3, 0.3, 0.05);
                    sw.playSound(null, at, bs.getSoundGroup().getHitSound(), SoundCategory.NEUTRAL, 0.5f, 0.8f);
                }
            }
            case 5 -> { // harvest and replant a ripe crop
                if (at == null) return;
                BlockState bs = sw.getBlockState(at);
                if (!(bs.getBlock() instanceof CropBlock crop) || !crop.isMature(bs)) {
                    st.idleTicks = 0;
                    return;
                }
                if (f.squaredDistanceTo(Vec3d.ofCenter(at)) > 5) {
                    f.getNavigation().startMovingTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0.7);
                    return;
                }
                f.swingHand(Hand.MAIN_HAND);
                sw.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, bs), at.getX() + 0.5, at.getY() + 0.3, at.getZ() + 0.5, 8, 0.3, 0.2, 0.3, 0.05);
                sw.playSound(null, at, SoundEvents.BLOCK_CROP_BREAK, SoundCategory.NEUTRAL, 0.7f, 1f);
                sw.setBlockState(at, crop.withAge(0));
                f.food = Math.min(64, f.food + 1);
                st.idleTicks = 0;
            }
            default -> { // stand around and look about
                if (f.getRandom().nextInt(60) == 0) f.setYaw(f.getYaw() + f.getRandom().nextInt(120) - 60);
            }
        }
    }

    private static void pickActivity(FighterEntity f, ServerWorld sw, int radius) {
        State st = f.life;
        endActivity(f);
        int roll = f.getRandom().nextInt(100);
        BlockPos home = f.home;
        st.activityPos = null;
        if (roll < 20 && (st.activityPos = find(sw, home, radius + 4, bs -> CampfireBlock.isLitCampfire(bs), null)) != null) {
            st.activity = 2;
            st.idleTicks = 200 + f.getRandom().nextInt(300);
        } else if (roll < 35 && (st.activityPos = find(sw, home, radius + 4, bs -> bs.getBlock() instanceof CropBlock c && c.isMature(bs), null)) != null) {
            st.activity = 5;
            st.idleTicks = 200;
        } else if (roll < 50 && (st.activityPos = find(sw, home, radius + 4, bs -> bs.isIn(BlockTags.LOGS), BotLife::isTree)) != null) {
            st.activity = 3;
            st.idleTicks = 160 + f.getRandom().nextInt(120);
            f.equipStack(EquipmentSlot.MAINHAND, new ItemStack(f.axe.isEmpty() ? Items.IRON_AXE : f.axe.getItem()));
        } else if (roll < 62 && (st.activityPos = find(sw, home, radius + 4, bs -> bs.isIn(BlockTags.BASE_STONE_OVERWORLD) || bs.isIn(BlockTags.COAL_ORES) || bs.isIn(BlockTags.IRON_ORES), BotLife::exposed)) != null) {
            st.activity = 4;
            st.idleTicks = 160 + f.getRandom().nextInt(120);
            f.equipStack(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_PICKAXE));
        } else if (roll < 85) {
            st.activity = 1;
            st.activityPos = home.add(f.getRandom().nextInt(radius * 2 + 1) - radius, 0, f.getRandom().nextInt(radius * 2 + 1) - radius);
            st.idleTicks = 100 + f.getRandom().nextInt(100);
        } else {
            st.activity = 0;
            st.idleTicks = 80 + f.getRandom().nextInt(120);
        }
    }

    private static void endActivity(FighterEntity f) {
        State st = f.life;
        if (f.getPose() == EntityPose.CROUCHING) f.setPose(EntityPose.STANDING);
        if (st.activity == 3 || st.activity == 4) {
            if (!f.primary.isEmpty()) f.equipStack(EquipmentSlot.MAINHAND, f.primary.copy());
            else f.equipStack(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        }
        st.activity = 0;
    }

    private interface PosTest {
        boolean ok(ServerWorld sw, BlockPos p);
    }

    private static BlockPos find(ServerWorld sw, BlockPos c, int r, java.util.function.Predicate<BlockState> what, PosTest extra) {
        List<BlockPos> hits = new ArrayList<>();
        BlockPos.Mutable m = new BlockPos.Mutable();
        for (int dx = -r; dx <= r; dx++)
            for (int dz = -r; dz <= r; dz++)
                for (int dy = -3; dy <= 4; dy++) {
                    m.set(c.getX() + dx, c.getY() + dy, c.getZ() + dz);
                    if (!sw.isChunkLoaded(m.getX() >> 4, m.getZ() >> 4)) continue;
                    if (what.test(sw.getBlockState(m)) && (extra == null || extra.ok(sw, m))) hits.add(m.toImmutable());
                }
        return hits.isEmpty() ? null : hits.get(sw.random.nextInt(hits.size()));
    }

    /** A natural tree (leaves above the log), never the timber of a house. */
    private static boolean isTree(ServerWorld sw, BlockPos p) {
        for (int i = 1; i <= 5; i++) if (sw.getBlockState(p.up(i)).isIn(BlockTags.LEAVES)) return true;
        return false;
    }

    private static boolean exposed(ServerWorld sw, BlockPos p) {
        for (net.minecraft.util.math.Direction d : net.minecraft.util.math.Direction.values())
            if (d != net.minecraft.util.math.Direction.DOWN && sw.getBlockState(p.offset(d)).isAir()) return true;
        return false;
    }

    // ------------------------------------------------------------------ saving & drops

    public static void write(FighterEntity f, NbtCompound n) {
        n.putInt("webs", f.webs);
        n.putInt("blocks", f.blocks);
        n.putInt("food", f.food);
        n.putInt("potStr", f.strengthPots);
        n.putInt("potStrLvl", f.strengthLevel);
        n.putInt("potSpd", f.speedPots);
        n.putInt("potFire", f.firePots);
        n.putBoolean("water", f.waterBucket);
        n.putBoolean("lava", f.lavaBucket);
        if (f.home != null) {
            n.putInt("homeX", f.home.getX());
            n.putInt("homeY", f.home.getY());
            n.putInt("homeZ", f.home.getZ());
        }
    }

    public static void read(FighterEntity f, NbtCompound n) {
        f.webs = n.getInt("webs", 0);
        f.blocks = n.getInt("blocks", 0);
        f.food = n.getInt("food", 0);
        f.strengthPots = n.getInt("potStr", 0);
        f.strengthLevel = n.getInt("potStrLvl", 0);
        f.speedPots = n.getInt("potSpd", 0);
        f.firePots = n.getInt("potFire", 0);
        f.waterBucket = n.getBoolean("water", false);
        f.lavaBucket = n.getBoolean("lava", false);
        if (n.contains("homeX")) f.home = new BlockPos(n.getInt("homeX", 0), n.getInt("homeY", 0), n.getInt("homeZ", 0));
    }

    /** Everything a fighter carries besides gear: you get it when they die. */
    public static void dropSupplies(FighterEntity f, boolean full, double chance) {
        java.util.function.Consumer<ItemStack> drop = f::dropOld;
        if (f.webs > 0 && (full || f.getRandom().nextDouble() < chance)) drop.accept(new ItemStack(Items.COBWEB, Math.min(64, f.webs)));
        if (f.blocks > 0 && (full || f.getRandom().nextDouble() < chance)) drop.accept(new ItemStack(Items.COBBLESTONE, Math.min(64, f.blocks)));
        if (f.food > 0 && (full || f.getRandom().nextDouble() < chance)) drop.accept(new ItemStack(Items.COOKED_BEEF, Math.min(64, f.food)));
        if (f.windCharges > 0 && (full || f.getRandom().nextDouble() < chance)) drop.accept(new ItemStack(Items.WIND_CHARGE, Math.min(64, f.windCharges)));
        if (f.waterBucket && (full || f.getRandom().nextDouble() < chance)) drop.accept(new ItemStack(Items.WATER_BUCKET));
        if (f.lavaBucket && (full || f.getRandom().nextDouble() < chance)) drop.accept(new ItemStack(Items.LAVA_BUCKET));
        for (int i = 0; i < f.strengthPots; i++) if (full || f.getRandom().nextDouble() < chance)
            drop.accept(PotionContentsComponent.createStack(Items.SPLASH_POTION, f.strengthLevel > 0 ? Potions.STRONG_STRENGTH : Potions.STRENGTH));
        for (int i = 0; i < f.speedPots; i++) if (full || f.getRandom().nextDouble() < chance)
            drop.accept(PotionContentsComponent.createStack(Items.SPLASH_POTION, Potions.STRONG_SWIFTNESS));
        for (int i = 0; i < f.firePots; i++) if (full || f.getRandom().nextDouble() < chance)
            drop.accept(PotionContentsComponent.createStack(Items.SPLASH_POTION, Potions.FIRE_RESISTANCE));
    }
}
