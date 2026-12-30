package com.fracturesmp.entity;

import com.fracturesmp.compat.NbtX;
import com.fracturesmp.story.Characters;
import com.fracturesmp.story.StoryDirector;
import com.fracturesmp.story.StoryState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LightningEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.TntEntity;
import net.minecraft.entity.ai.goal.SwimGoal;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.entity.projectile.TridentEntity;
import net.minecraft.entity.projectile.thrown.EnderPearlEntity;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.item.AxeItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.potion.Potions;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.potion.Potion;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;

import java.util.Comparator;
import java.util.List;

/**
 * A story fighter that plays by the same rules as a player: same weapons, cooldowns, armour,
 * totems and reach. It wins with technique (crits, strafing, shield breaking, pearls, mace dives,
 * totem baiting, potions, crossbows, tridents, TNT) and adapts to the hero's habits.
 */
public class FighterEntity extends HostileEntity implements net.minecraft.village.Merchant {
    private static final TrackedData<String> SKIN = DataTracker.registerData(FighterEntity.class, TrackedDataHandlerRegistry.STRING);

    // identity
    public String charId = "raider";
    public String tier = "grunt";
    public String kit = "sword";
    public boolean hostile = true;
    public boolean passive = false;
    /** Driven by a story mission (patrol, escort, chase): no AI of its own. */
    public boolean scripted = false;
    /** Boss toughness: share of each hit it actually takes, and the most one hit can do (0 = no cap). */
    public float damageTaken = 1F, hitCap = 0F;
    /** A scripted passive character was hit by a player (a guard who notices, a runner who's caught). */
    public boolean alerted = false;
    public boolean yields = false;
    public boolean surrendered = false;
    /** -1 = a normal fighter; >= 0 = only here to talk, leaves after a minute of silence. */
    public int ambientIdle = -1;
    public int level = 1;
    /**
     * PvP skill rank, independent of gear: 1 = LT5 ... 10 = HT1 (same scale as {@link com.fracturesmp.story.Ranks#NAMES}).
     * Most fighters sit around HT5-LT4, LT3 and above is rare, HT1 is the single best fighter alive.
     */
    public int rank = 2;
    public String questGiver = "";
    public java.util.UUID questOwner = null;

    // resources
    public int totemStock = 0;
    public int pearls = 0;
    /** Golden apples carried (eaten when low, or as a pre-fight gap by champions); leftovers drop on death. */
    public int gapples = 0;
    /** Non-empty = this NPC is a merchant (see Shops). */
    public String shop = "";
    private PlayerEntity customer;
    private net.minecraft.village.TradeOfferList offers;
    private int eating = 0, gapCd = 0;
    /** Fraction of max health at which this bot eats a gapple: about half (0.45 to 0.55). */
    private final float gapAt = 0.45F + (float) Math.random() * 0.1F;
    private boolean preGapped = false;
    public int healPotions = 0;
    public int splashPotions = 0;
    public boolean prefersShield = false;
    // player-like supplies (see BotLife)
    public int webs, blocks, food, strengthPots, strengthLevel, speedPots, firePots;
    public boolean waterBucket, lavaBucket;
    public net.minecraft.util.math.BlockPos home;
    public final BotLife.State life = new BotLife.State();
    /** Personality, hesitation, mercy, tilt: see Humanity. */
    public final Humanity.H human = new Humanity.H();

    public void humanJump() {
        if (isOnGround()) jump();
    }

    // abilities
    public boolean canPearl, canMace, canPotion, canCrossbow, canTrident, canTnt, canMedic, dodgesDives, followsPearls, axeBreaker;

    // weapons
    ItemStack primary = ItemStack.EMPTY;
    ItemStack axe = ItemStack.EMPTY;
    ItemStack mace = ItemStack.EMPTY;
    /** 1.21.11 spear: jab at long reach, or couch it and charge (vanilla kinetic damage). */
    ItemStack spear = ItemStack.EMPTY;
    public boolean canSpear;
    private int chargeCd = 4, charging = 0;
    private boolean chargePassed;
    private ItemStack crossbow = ItemStack.EMPTY;
    private ItemStack trident = ItemStack.EMPTY;

    // runtime
    private int attackCooldown, pearlCd = 40, potionCd = 60, diveCd = 60, shotCd = 30, tntCd = 80, throwCd = 60, healCd = 0, lightningCd = 200;
    private int swapDelay = -1, drinking = 0, burstTicks = 0, inReachTicks = 0, diveImmune = 0, strafeDir = 1, strafeSwitch = 0;
    private Vec3d pendingTeleport = null;
    private int teleportTicks = 0;
    private float lastTargetHealth = 20f;
    private float lastTargetAbsorption = 0f;
    private Vec3d lastTargetPos = null;
    private boolean diving = false;
    private boolean critPlan = true;
    /** Wind charges for mace launches (a mace fighter without them has to fight on the ground). */
    public int windCharges = 0;
    /** Shield disabled by an axe hit (ticks), shield locked down right after its own swing, and reaction delay to raise it. */
    private int shieldOff = 0, shieldLock = 0, shieldReact = 0;
    // HT1 signature techniques
    private int baitTicks = 0, baitCd = 0, pearlCritCd = 200, slamTicks = 0;
    private boolean baitSawSwing = false, baitArmed = false;
    private int sprintBack = 0;

    public FighterEntity(EntityType<? extends HostileEntity> type, World world) {
        super(type, world);
        this.experiencePoints = 0;
        this.setPersistent();
        for (EquipmentSlot slot : EquipmentSlot.values()) this.setEquipmentDropChance(slot, 0.0F);
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return HostileEntity.createHostileAttributes()
                .add(EntityAttributes.MAX_HEALTH, 20.0)
                .add(EntityAttributes.MOVEMENT_SPEED, 0.275)
                .add(EntityAttributes.ATTACK_DAMAGE, 1.0)
                .add(EntityAttributes.FOLLOW_RANGE, 48.0);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        super.initDataTracker(builder);
        builder.add(SKIN, "steve");
    }

    public String getSkin() {
        return this.dataTracker.get(SKIN);
    }

    public void setSkin(String skin) {
        this.dataTracker.set(SKIN, skin);
    }

    @Override
    protected void initGoals() {
        this.goalSelector.add(0, new SwimGoal(this));
    }

    @Override
    public boolean canPickUpLoot() {
        return false;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.ENTITY_PLAYER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.ENTITY_PLAYER_DEATH;
    }

    // ------------------------------------------------------------------ setup

    /** The fighter's name without the [rank] tag in front. */
    public net.minecraft.text.Text plainName() {
        net.minecraft.text.Text n = getCustomName();
        if (n == null) return getName();
        java.util.List<net.minecraft.text.Text> parts = n.getSiblings();
        if (parts.size() >= 2 && parts.get(0).getString().startsWith("[")) {
            net.minecraft.text.MutableText out = net.minecraft.text.Text.empty();
            for (int i = 1; i < parts.size(); i++) out.append(parts.get(i));
            return out;
        }
        return n;
    }

    /** The rank tag shown over a fighter: their real PvP skill, not their gear. */
    public net.minecraft.text.MutableText rankTag() {
        return com.fracturesmp.story.Ranks.tag(rank);
    }

    /** 0 (LT5) .. 1 (HT1). Every skill-based decision scales with this. */
    private float skill() {
        return (MathHelper.clamp(rank, 1, 10) - 1) / 9f;
    }

    /**
     * A big fight (bounty target, battle commander): this fighter is better than the crowd and carries totems.
     * Re-applies the name tag with the new rank.
     */
    public void makeBoss(int minRank, int totems, net.minecraft.text.Text name) {
        rank = Math.max(rank, minRank);
        totemStock = Math.max(totemStock, totems);
        setCustomName(net.minecraft.text.Text.empty().append(rankTag()).append(name));
        setCustomNameVisible(true);
    }

    /** Old gear-based label, kept for reference; fighters now show {@link #rankTag()}. */
    @Deprecated
    public static net.minecraft.text.MutableText tierTag(String tier, int arc, boolean named) {
        int t; // 5 = weakest band, 1 = strongest
        switch (tier) {
            case "champion", "netherite" -> t = named ? 1 : 2;
            case "elite", "diamond" -> t = 3;
            default -> t = arc >= 7 ? 4 : 5;
        }
        boolean high = arc >= (t == 1 ? 10 : 7);
        String label = (high ? "HT" : "LT") + t;
        net.minecraft.util.Formatting c = switch (t) {
            case 1 -> net.minecraft.util.Formatting.DARK_RED;
            case 2 -> net.minecraft.util.Formatting.GOLD;
            case 3 -> net.minecraft.util.Formatting.LIGHT_PURPLE;
            case 4 -> net.minecraft.util.Formatting.AQUA;
            default -> net.minecraft.util.Formatting.GRAY;
        };
        return net.minecraft.text.Text.literal("[" + label + "] ").formatted(c, net.minecraft.util.Formatting.BOLD);
    }

    /** Called once when the story spawns this fighter. */
    public void setup(String charId, String tier, String kit, boolean hostile, boolean yields, int level, int arc, ServerPlayerEntity hero, StoryState state) {
        // The mace is rare: only major named characters carry one. Generic soldiers, bandits and raiders
        // who were written with a mace kit fight with an axe and shield instead.
        if ("mace".equals(kit) && Characters.generic(charId)) kit = "axe_shield";
        this.charId = charId;
        this.tier = tier;
        this.kit = kit;
        this.hostile = hostile;
        this.yields = yields;
        this.level = level;
        this.setSkin(Characters.skin(charId));
        boolean named = !Characters.generic(charId);
        this.rank = com.fracturesmp.story.Ranks.fighterRank(charId, arc, random);
        this.setCustomName(net.minecraft.text.Text.empty().append(rankTag()).append(Characters.styledName(charId)));
        this.setCustomNameVisible(true);
        Kits.apply(this, kit, tier, arc, hero);
        // Totems are rare: only plot characters carry them, and only enough for a real boss fight.
        if (!"copy".equals(kit)) {
            if (!named) totemStock = 0;
            else if ("champion".equals(tier)) totemStock = rank >= 9 ? 3 : rank >= 6 ? 2 : 1;
            else totemStock = arc >= 8 ? 1 : 0;
        }
        // Low-ranked fighters don't know to swap to an axe against a shield.
        if (rank < 3) axeBreaker = false;
        // HT1 has their own techniques and the tools for them: a shield (totem bait, cooldown reading),
        // an axe (stun slam) and pearls (pearl-crit).
        if (rank >= 10) {
            prefersShield = true;
            if (axe.isEmpty()) axe = new ItemStack(Items.NETHERITE_AXE);
            axeBreaker = true;
            pearls = Math.max(pearls, 4);
            canPearl = true;
        }
        BotLife.stock(this, arc);
        // Real SMP PvP loadouts: stacks of gaps. Important characters carry 2-3 stacks.
        this.gapples = switch (tier) {
            case "champion", "netherite" -> 100;
            case "elite", "diamond" -> 64;
            default -> 32;
        };
        if (!com.fracturesmp.story.Characters.generic(charId)) this.gapples = 128 + random.nextInt(69);

        // Adapt to how the hero fights (gets sharper with every rematch).
        if (state != null) {
            if (state.habitCount("block") > 20 && !"grunt".equals(tier)) axeBreaker = true;
            if (state.habitCount("mace") > 4 && !"grunt".equals(tier)) dodgesDives = true;
            if (state.habitCount("pearl") > 5 && pearls > 0) followsPearls = true;
        }
        if (!this.getMainHandStack().isEmpty()) primary = this.getMainHandStack().copy();
        if (axeBreaker && axe.isEmpty() && !"grunt".equals(tier)) axe = new ItemStack("champion".equals(tier) ? Items.NETHERITE_AXE : Items.DIAMOND_AXE);
        this.setHealth(this.getMaxHealth());
    }

    public void giveAxe(ItemStack stack) { this.axe = stack; this.axeBreaker = true; }
    public void giveMace(ItemStack stack) { this.mace = stack; this.canMace = true; this.windCharges = Math.max(this.windCharges, 16); }
    public void giveSpear(ItemStack stack) { this.spear = stack; this.canSpear = true; }
    public void giveCrossbow(ItemStack stack) { this.crossbow = stack; this.canCrossbow = true; }
    public void giveTrident(ItemStack stack) { this.trident = stack; this.canTrident = true; }
    /** Drop an item like a player throwing it out of their inventory. */
    public void dropOld(ItemStack s) {
        if (!s.isEmpty() && getEntityWorld() instanceof ServerWorld sw) dropStack(sw, s);
    }

    @Override
    public void remove(RemovalReason reason) {
        BotLife.cleanup(this); // take back every cobweb, block, water and lava they placed
        super.remove(reason);
    }

    public void setPrimary(ItemStack stack) { this.primary = stack.copy(); this.equipStack(EquipmentSlot.MAINHAND, stack); }

    // ------------------------------------------------------------------ surrender / damage

    @Override
    public boolean damage(ServerWorld world, DamageSource source, float amount) {
        boolean forced = source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY);
        if (!forced && damageTaken < 1F) amount *= damageTaken;
        if (!forced && hitCap > 0F) amount = Math.min(amount, hitCap);
        // explosions hit fighters like players: scaled by difficulty (Hard x1.5), so an instacart that one-taps a
        // fully geared player on Hard one-taps a fully geared fighter too
        if (source.isIn(DamageTypeTags.IS_EXPLOSION) && !forced) {
            switch (world.getDifficulty()) {
                case PEACEFUL -> amount = 0F;
                case EASY -> amount = Math.min(amount / 2F + 1F, amount);
                case HARD -> amount = amount * 1.5F;
                default -> {
                }
            }
        }
        if (passive && scripted && source.getAttacker() instanceof PlayerEntity) alerted = true;
        if (passive && !forced) return false;
        if (surrendered && !forced) return false;
        if (!getEntityWorld().isClient()) Humanity.onHurt(this, source, amount);
        if (yields && !forced && totemStock <= 0 && !getOffHandStack().isOf(Items.TOTEM_OF_UNDYING)
                && getHealth() - amount <= 3.0F && !getEntityWorld().isClient()) {
            surrender();
            return false;
        }
        // Shield stun: an axe hit on a raised shield knocks it down for 5 seconds (like a player's), and the hit is blocked.
        // That is what makes a stun slam (axe, then mace in the same moment) work against fighters.
        if (isBlocking() && source.getAttacker() instanceof LivingEntity atk && atk.getMainHandStack().getItem() instanceof AxeItem && facing(atk)) {
            stopUsingItem();
            shieldOff = 100;
            getEntityWorld().playSound(null, getX(), getY(), getZ(), SoundEvents.ITEM_SHIELD_BREAK, SoundCategory.HOSTILE, 1.0F, 0.8F + random.nextFloat() * 0.4F);
            return false;
        }
        boolean hurt = super.damage(world, source, amount);
        if (hurt && drinking > 0) drinking = 0; // a hit interrupts drinking, like a player
        // Jump reset: good players jump the moment they're hit to take less knockback.
        if (hurt && rank >= 6 && source.getAttacker() != null && random.nextFloat() < 0.3F + 0.6F * skill()) {
            Vec3d v = getVelocity();
            setVelocity(v.x * 0.55, Math.max(v.y, 0.36), v.z * 0.55);
            knockedBack = true;
        }
        return hurt;
    }

    @Override
    protected net.minecraft.util.ActionResult interactMob(PlayerEntity player, Hand hand) {
        if (com.fracturesmp.shop.Shops.DAILY.equals(shop)) {
            if (player instanceof ServerPlayerEntity sp) com.fracturesmp.shop.DailyQuests.talk(sp, this);
            return net.minecraft.util.ActionResult.SUCCESS;
        }
        if (!shop.isEmpty()) {
            if (player instanceof ServerPlayerEntity sp) com.fracturesmp.shop.TradeService.open(sp, this);
            return net.minecraft.util.ActionResult.SUCCESS;
        }
        if (!questGiver.isEmpty()) {
            if (player instanceof ServerPlayerEntity sp) com.fracturesmp.quest.SideQuests.talk(sp, this);
            return net.minecraft.util.ActionResult.SUCCESS;
        }
        if (passive && !surrendered) {
            if (player instanceof ServerPlayerEntity sp) StoryDirector.onNpcTalk(sp, this);
            return net.minecraft.util.ActionResult.SUCCESS;
        }
        return super.interactMob(player, hand);
    }

    // ------------------------------------------------------------------ merchant (vanilla trading screen)

    @Override
    public void setCustomer(PlayerEntity c) {
        this.customer = c;
    }

    @Override
    public PlayerEntity getCustomer() {
        return customer;
    }

    @Override
    public net.minecraft.village.TradeOfferList getOffers() {
        if (offers == null) offers = new net.minecraft.village.TradeOfferList();
        return offers;
    }

    @Override
    public void setOffersFromServer(net.minecraft.village.TradeOfferList list) {
        this.offers = list;
    }

    @Override
    public void trade(net.minecraft.village.TradeOffer offer) {
        offer.use();
        playSound(SoundEvents.ENTITY_VILLAGER_YES, 0.8f, 1.1f);
    }

    @Override
    public void onSellingItem(ItemStack stack) {
    }

    @Override
    public int getExperience() {
        return 0;
    }

    @Override
    public void setExperienceFromServer(int experience) {
    }

    @Override
    public boolean isLeveledMerchant() {
        return false;
    }

    @Override
    public net.minecraft.sound.SoundEvent getYesSound() {
        return SoundEvents.ENTITY_VILLAGER_YES;
    }

    @Override
    public boolean isClient() {
        return getEntityWorld().isClient();
    }

    @Override
    public boolean canInteract(PlayerEntity player) {
        return customer == player && isAlive() && player.squaredDistanceTo(this) < 64;
    }

    public void surrender() {
        surrendered = true;
        setTarget(null);
        getNavigation().stop();
        stopUsingItem();
        equipStack(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        setHealth(Math.max(getHealth(), 4.0F));
        addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, 20 * 600, 0, false, false));
        if (getEntityWorld() instanceof ServerWorld sw) {
            sw.spawnParticles(ParticleTypes.WHITE_ASH, getX(), getY() + 1, getZ(), 30, 0.4, 0.6, 0.4, 0.01);
            StoryDirector.onSurrender(sw.getServer(), this);
            com.fracturesmp.quest.SideQuests.onFighterGone(sw.getServer(), getUuid());
        }
    }

    @Override
    public boolean handleFallDamage(double fallDistance, float damageMultiplier, DamageSource damageSource) {
        if (diveImmune > 0) {
            diveImmune = 0;
            diving = false;
            return false;
        }
        return super.handleFallDamage(fallDistance, damageMultiplier, damageSource);
    }

    // ------------------------------------------------------------------ the brain

    @Override
    protected void mobTick(ServerWorld world) {
        super.mobTick(world);
        if (!(getEntityWorld() instanceof ServerWorld sw)) return;
        tickTimers();
        chargeCd--;

        if (pendingTeleport != null && --teleportTicks <= 0) {
            Vec3d safe = safeLanding(sw, pendingTeleport);
            if (safe == null) safe = getEntityPos(); // the pearl hit a wall it can't fit into: wasted, like a bad throw
            requestTeleport(safe.x, safe.y, safe.z);
            sw.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_ENDERMAN_TELEPORT, SoundCategory.HOSTILE, 1f, 1f);
            pendingTeleport = null;
            fallDistance = 0;
        }
        if (age % 10 == 0 && isInsideWall()) { // stuck in a wall (a bad pearl, a block placed on top): climb out like a player would
            Vec3d out = safeLanding(sw, getEntityPos());
            if (out != null) requestTeleport(out.x, out.y, out.z);
        }
        BotLife.everyTick(this, sw);
        Humanity.crouchTick(this);

        if (scripted && !surrendered) return; // a mission moves it
        if (passive || surrendered) {
            if (ambientIdle >= 0 && ++ambientIdle > 1200) {
                sw.spawnParticles(net.minecraft.particle.ParticleTypes.POOF, getX(), getY() + 1, getZ(), 12, 0.3, 0.5, 0.3, 0.02);
                discard();
                return;
            }
            if (passive && !surrendered && ambientIdle < 0) {
                BotLife.idle(this, sw);
                return;
            }
            getNavigation().stop();
            PlayerEntity near = sw.getClosestPlayer(this, 8.0);
            if (near != null) getLookControl().lookAt(near, 30f, 30f);
            return;
        }

        if (baitTicks <= 0) manageOffhand();

        LivingEntity t = Humanity.filterTarget(this, findTarget(sw));
        setTarget(t);
        boolean hesitating = Humanity.tick(this, sw, t);
        if (t == null) {
            if (canMedic) medicTick(sw, null);
            BotLife.noTarget(this, sw);
            return;
        }
        if (hesitating) return;
        double dist = distanceTo(t);
        getLookControl().lookAt(t, 40f, 40f);
        lookAtEntity(t, 30f, 30f);

        recordHabits(sw, t);
        detectTotemPop(t);

        // Spear charge in progress: nothing else until it ends.
        if (charging > 0) {
            spearChargeTick(sw, t, dist);
            return;
        }
        if (followsPearls && lastTargetPos != null && t.getEntityPos().distanceTo(lastTargetPos) > 8 && pearls > 0 && pearlCd <= 0) {
            pearlTo(sw, t, false); // chase a pearl like a real player
        }
        lastTargetPos = t.getEntityPos();

        if (canMedic) medicTick(sw, t);

        // Eating a golden apple: 32 ticks like a player, moving slowly away while chewing.
        gapCd--;
        if (eating > 0) {
            getNavigation().stop();
            getMoveControl().strafeTo(dist < 6 ? -0.3F : 0F, 0.2F * strafeDir);
            if (eating % 4 == 0) sw.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_GENERIC_EAT, SoundCategory.HOSTILE, 0.7f, 0.9f + random.nextFloat() * 0.2f);
            if (--eating == 0) {
                addStatusEffect(new StatusEffectInstance(StatusEffects.REGENERATION, 100, 1));
                addStatusEffect(new StatusEffectInstance(StatusEffects.ABSORPTION, 2400, 0));
                sw.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_PLAYER_BURP, SoundCategory.HOSTILE, 0.6f, 1f);
                equipStack(EquipmentSlot.MAINHAND, primary.copy());
            }
            return;
        }
        // Gap at about half health, like a player: each bot has its own threshold around 5 hearts.
        if (gapples > 0 && drinking <= 0 && gapCd <= 0 && getHealth() <= getMaxHealth() * gapAt) {
            gapples--;
            gapCd = 40;
            eating = 32;
            Builder.coverWall(this, sw, t); // wall up while chewing
            equipStack(EquipmentSlot.MAINHAND, new ItemStack(Items.GOLDEN_APPLE, Math.min(64, gapples + 1)));
            return;
        }

        // Drinking a potion: stand and drink, exactly 32 ticks like a player.
        if (drinking > 0) {
            getNavigation().stop();
            if (--drinking == 0) {
                addStatusEffect(new StatusEffectInstance(StatusEffects.INSTANT_HEALTH, 1, 1));
                if ("champion".equals(tier)) addStatusEffect(new StatusEffectInstance(StatusEffects.STRENGTH, 20 * 30, 0));
                equipStack(EquipmentSlot.MAINHAND, primary.copy());
                sw.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_GENERIC_DRINK, SoundCategory.HOSTILE, 1f, 1f);
            }
            return;
        }

        // Low health: escape with a pearl, or back off and drink.
        if (rank >= 6 && getHealth() < 8 && pearls > 0 && pearlCd <= 0 && totemStock <= 0 && !getOffHandStack().isOf(Items.TOTEM_OF_UNDYING)) {
            pearlAway(sw, t);
            return;
        }
        if (getHealth() < 10 && healPotions > 0 && dist > 5 && healCd <= 0) {
            healPotions--;
            healCd = 200;
            drinking = 32;
            Builder.coverWall(this, sw, t); // wall up while drinking
            equipStack(EquipmentSlot.MAINHAND, PotionContentsComponent.createStack(Items.POTION, Potions.HEALING));
            return;
        }

        // Player habits beyond the sword: potting up, running to heal, cobwebs, lava, pillaring, digging.
        if (BotLife.combat(this, sw, t, dist)) return;

        Builder.tick(this);
        Builder.maceRoof(this, sw, t); // a roof over their head when you dive at them
        // Dodge a falling mace user, like a player who saw it coming: only if you've been spamming the mace lately,
        // one dash per dive, a human reaction delay, and a real chance to misread it. Steep, close dives are too fast to read.
        if (dodgeRun > 0) { dodgeRunTick(t); return; } // sprinting out from under the slam
        if (dodgesDives) diveDodge(t);

        // Ranged and utility options.
        if (canSpear && !spear.isEmpty() && isOnGround() && dist > 6 && dist < 16 && chargeCd <= 0 && !diving
                && drinking <= 0 && canSee(t) && Math.abs(t.getY() - getY()) < 2.5 && Tactics.mayCommit(this, sw, t) && !Builder.blocked(this)) {
            startCharge(sw, t);
            return;
        }
        if (canCrossbow && dist > 7 && dist < 32 && shotCd <= 0) shootCrossbow(sw, t, dist);
        if (canTrident && dist > 6 && dist < 24 && throwCd <= 0) throwTrident(sw, t, dist);
        if (canPotion && splashPotions > 0 && dist > 3.5 && dist < 9 && potionCd <= 0) throwSplash(sw, t, dist);
        if (canPearl && pearls > 0 && dist > 14 && pearlCd <= 0 && Tactics.mayCommit(this, sw, t)) pearlTo(sw, t, true);
        if (canMace && windCharges > 0 && isOnGround() && dist > 3.5 && dist < 10 && diveCd <= 0 && Tactics.mayCommit(this, sw, t)) maceDive(sw, t);
        if (diving && !isOnGround()) {
            // in the air: steer toward the target like a player aiming the slam, and smash the moment it's in reach on the way down
            Vec3d to = t.getEntityPos().subtract(getEntityPos()).multiply(1, 0, 1);
            if (to.lengthSquared() > 0.04) {
                Vec3d v = getVelocity(), d = to.normalize().multiply(0.06);
                setVelocity(MathHelper.clamp(v.x + d.x, -0.7, 0.7), v.y, MathHelper.clamp(v.z + d.z, -0.7, 0.7));
                knockedBack = true;
            }
            if (getVelocity().y < 0 && fallDistance > 1.5 && inReach(t) && canSee(t) && attackCooldown <= 12) {
                if (!getMainHandStack().isOf(Items.MACE) && !mace.isEmpty()) equipStack(EquipmentSlot.MAINHAND, mace.copy());
                swingHand(Hand.MAIN_HAND);
                tryAttack(sw, t);
                attackCooldown = weaponCooldown();
                diving = false;
            }
        }
        if (canTnt && dist < 12 && dist > 3 && tntCd <= 0) throwTnt(sw, t);
        if (canTrident && sw.isThundering() && lightningCd <= 0 && dist < 20) callLightning(sw, t);

        // Weapon choice: axe against a raised shield, crossbow at range, main weapon up close.
        ItemStack want = primary;
        if (axeBreaker && t.isBlocking() && !axe.isEmpty()) want = axe;
        else if (diving && !mace.isEmpty()) want = mace;
        else if (canCrossbow && dist > 7 && !crossbow.isEmpty()) want = crossbow;
        if (!ItemStack.areItemsEqual(getMainHandStack(), want) && !want.isEmpty()) equipStack(EquipmentSlot.MAINHAND, want.copy());

        // What the opponent can do right now: a fully charged swing, or a drawn bow/crossbow.
        float sk = skill();
        boolean targetReady = targetSwingReady(t);
        boolean targetAiming = t.isUsingItem() && (t.getActiveItem().isOf(Items.BOW) || t.getActiveItem().isOf(Items.CROSSBOW) || t.getActiveItem().isOf(Items.TRIDENT));

        // ---- HT1 signature techniques
        if (rank >= 10) {
            if (ht1Techniques(sw, t, dist, targetReady)) return;
        }

        // Shield. Good players block exactly when the enemy's swing is charged or an arrow is coming, and drop it to hit back.
        // Bad players hold it up at random and get axed.
        if (getOffHandStack().isOf(Items.SHIELD)) {
            boolean raise;
            if (rank >= 4) raise = !diving && ((targetAiming && dist > 4) || (dist < 4.5 && targetReady && attackCooldown > 2));
            else raise = !diving && dist < 5 && attackCooldown > 5 && random.nextFloat() < 0.6F;
            // human limits: a shield knocked down by an axe stays down, it can't come up right after a swing,
            // and it takes a moment to react (faster for high ranks) - that's the window to bait and punish
            if (shieldOff > 0 || shieldLock > 0) raise = false;
            if (raise && !isUsingItem()) {
                if (++shieldReact >= Math.max(1, 7 - rank / 2)) setCurrentHand(Hand.OFF_HAND);
            } else if (!raise) shieldReact = 0;
            else if (!raise && isUsingItem() && getActiveHand() == Hand.OFF_HAND) stopUsingItem();
        }

        // Sprint resets (W-tap): good players re-sprint right after every hit so each hit deals sprint knockback.
        if (sprintBack > 0 && --sprintBack == 0) setSprinting(true);

        // Movement. High ranks space: stay just outside the enemy's reach while their own swing recharges,
        // then step in the moment it's ready (hit-and-run). Everyone strafes; better players strafe faster and less predictably.
        boolean jabbing = isSpear(getMainHandStack());
        double holdAt = jabbing ? 3.9 : 2.8;
        // HT1 reads cooldowns perfectly: never inside your reach while your swing is charged and theirs isn't.
        // Can't walk to you: bridge the gap or pillar up (see Builder).
        if (Builder.bridgeOrPillar(this, sw, t, dist)) return;
        Builder.stopCrouching(this);
        // Team play: take turns, flank, hold a ring, walk round shields (see Tactics).
        Vec3d tac = Tactics.moveTo(this, sw, t, dist);
        if (tac != null) {
            double dx = tac.x - getX(), dz = tac.z - getZ(), dd = dx * dx + dz * dz;
            if (dd > 2.25) {
                setSprinting(dd > 25);
                getNavigation().startMovingTo(tac.x, tac.y, tac.z, dd > 25 ? 1.0 + 0.04 * sk : 0.85);
            } else {
                getNavigation().stop();
                if (--strafeSwitch <= 0) {
                    strafeSwitch = 30 + random.nextInt(40);
                    strafeDir = random.nextBoolean() ? 1 : -1;
                }
                getMoveControl().strafeTo(0F, 0.22F * strafeDir);
            }
            getLookControl().lookAt(t, 30f, 30f);
            if (!inReach(t)) return;
        }
        boolean spacing = !jabbing && rank >= 5 && attackCooldown > 3 && targetReady && dist < (rank >= 10 ? 4.3 : 3.6) && burstTicks <= 0;
        if (spacing) {
            getNavigation().stop();
            getMoveControl().strafeTo(-0.45F, (0.3F + 0.3F * sk) * strafeDir);
        } else if (dist > holdAt) {
            if (sprintBack <= 0) setSprinting(true);
            getNavigation().startMovingTo(t, 1.0 + 0.04 * sk); // sprinting bots run at player sprint speed
        } else {
            getNavigation().stop();
            if (--strafeSwitch <= 0) {
                int base = (int) (40 - 28 * sk);
                strafeSwitch = base + random.nextInt(base + 1);
                strafeDir = random.nextBoolean() ? 1 : -1;
            }
            float fwd = jabbing ? (dist < 3.0 ? -0.4F : 0.15F) : (dist < 2.0 ? -0.3F : 0.35F);
            getMoveControl().strafeTo(fwd, (0.2F + 0.45F * sk) * strafeDir);
        }

        // Crit timing: jump so the swing lands while falling. High ranks crit almost every hit; LT5s rarely bother.
        // Cobwebs: like a player, a fighter can't hit through a web (its own or yours) and can't crit while stuck in one.
        // It swings at the web to cut it first.
        net.minecraft.util.math.BlockPos web = BotLife.webInTheWay(this, sw, t);
        if (web != null) {
            BotLife.cutWeb(this, web);
            return;
        }
        boolean webbed = BotLife.inWeb(this, sw);
        if (webbed) critPlan = false;
        if (critPlan && isOnGround() && dist < 3.6 && attackCooldown <= 6 && attackCooldown >= 3 && !isTouchingWater()) {
            getJumpControl().setActive();
        }

        // Swing: reaction time and aim both scale with rank.
        if (inReach(t)) inReachTicks++;
        else inReachTicks = 0;
        int reaction = Math.round(9 - 7 * sk);
        boolean falling = !isOnGround() && getVelocity().y < 0;
        boolean timingOk = falling || !critPlan || attackCooldown < -6 || burstTicks > 0;
        if (attackCooldown <= 0 && inReachTicks >= reaction && timingOk && canSee(t)) {
            if (isUsingItem()) stopUsingItem();
            swingHand(Hand.MAIN_HAND);
            lungeOnJab(t);
            if (random.nextFloat() < 0.22F * (1 - sk)) {
                // whiff: a low-rank swing that misses
                sw.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_PLAYER_ATTACK_NODAMAGE, SoundCategory.HOSTILE, 0.8f, 1f);
            } else {
                boolean axeOnShield = rank >= 10 && t.isBlocking() && getMainHandStack().getItem() instanceof AxeItem;
                if (tryAttack(sw, t) && rank >= 4) {
                    setSprinting(false);
                    sprintBack = 2 + random.nextInt(3); // W-tap
                }
                if (axeOnShield) slamTicks = 2; // stun slam: shield is down, the heavy hit comes next
            }
            attackCooldown = weaponCooldown();
            shieldLock = 4 + (10 - rank) / 2;
            if (burstTicks > 0) attackCooldown = Math.max(8, attackCooldown - 4);
            critPlan = random.nextFloat() < 0.15F + 0.85F * sk;
        }
    }

    private void tickTimers() {
        attackCooldown--;
        pearlCd--;
        potionCd--;
        diveCd--;
        shotCd--;
        tntCd--;
        throwCd--;
        healCd--;
        lightningCd--;
        if (burstTicks > 0) burstTicks--;
        if (shieldOff > 0) shieldOff--;
        if (shieldLock > 0) shieldLock--;
        if (diveImmune > 0) {
            diveImmune--;
            if (isOnGround() && diveImmune < 70) {
                diving = false;
            }
        }
    }

    private LivingEntity findTarget(ServerWorld sw) {
        LivingEntity cur = getTarget();
        if (cur != null && cur.isAlive() && valid(cur) && squaredDistanceTo(cur) < 48 * 48) return cur;
        Box box = getBoundingBox().expand(40);
        List<LivingEntity> list = sw.getEntitiesByClass(LivingEntity.class, box, e -> e != this && e.isAlive() && valid(e));
        return list.stream().min(Comparator.comparingDouble(this::squaredDistanceTo)).orElse(null);
    }

    private boolean valid(LivingEntity e) {
        if (e instanceof PlayerEntity p) return hostile && !p.isSpectator() && !p.isCreative() && !com.fracturesmp.story.Cinema.playing();
        if (e instanceof FighterEntity f) return !f.passive && !f.surrendered && f.hostile != this.hostile;
        return false;
    }

    private double horizontalDistance(Entity e) {
        double dx = e.getX() - getX(), dz = e.getZ() - getZ();
        return Math.sqrt(dx * dx + dz * dz);
    }

    /** Player reach: 3 blocks from the eyes to the nearest point of the target's hitbox. */
    private boolean inReach(LivingEntity t) {
        Box b = t.getBoundingBox();
        Vec3d eye = getEyePos();
        double cx = MathHelper.clamp(eye.x, b.minX, b.maxX);
        double cy = MathHelper.clamp(eye.y, b.minY, b.maxY);
        double cz = MathHelper.clamp(eye.z, b.minZ, b.maxZ);
        double dx = eye.x - cx, dy = eye.y - cy, dz = eye.z - cz;
        double reach = isSpear(getMainHandStack()) ? 4.5 : 3.0;
        return dx * dx + dy * dy + dz * dz <= reach * reach;
    }

    /**
     * The HT1's own techniques (nobody else uses these):
     *  - Fake totem bait: when low, hold the shield up instead of a totem; once you commit your swing into it,
     *    slam a totem into the off hand and punish your empty cooldown.
     *  - Pearl-crit: pearl over your head, land behind you and crit on the way down.
     *  - Stun slam: axe your shield to disable it, then instantly switch to the heaviest weapon for a second hit.
     *  - Cooldown reading: handled in the spacing/shield logic (never takes a hit with your swing charged).
     * Returns true when this tick was fully spent on a technique.
     */
    private boolean ht1Techniques(ServerWorld sw, LivingEntity t, double dist, boolean targetReady) {
        baitCd--;
        pearlCritCd--;

        // Stun slam follow-up.
        if (slamTicks > 0 && --slamTicks == 0 && dist < 4.0) {
            ItemStack heavy = !mace.isEmpty() ? mace : primary;
            equipStack(EquipmentSlot.MAINHAND, heavy.copy());
            swingHand(Hand.MAIN_HAND);
            tryAttack(sw, t);
            sw.playSound(null, getX(), getY(), getZ(), SoundEvents.ITEM_SHIELD_BREAK, SoundCategory.HOSTILE, 0.8F, 0.8F);
            attackCooldown = weaponCooldown();
            return true;
        }

        // Fake totem bait.
        boolean totemReady = totemStock > 0 || getOffHandStack().isOf(Items.TOTEM_OF_UNDYING);
        if (baitTicks <= 0 && baitCd <= 0 && getHealth() < 10 && totemReady && dist < 5) {
            baitTicks = 40;
            baitSawSwing = false;
            baitArmed = false;
            if (getOffHandStack().isOf(Items.TOTEM_OF_UNDYING)) totemStock++;
            equipStack(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
        }
        if (baitTicks > 0) {
            baitTicks--;
            getNavigation().stop();
            getMoveControl().strafeTo(-0.15F, 0.4F * strafeDir);
            if (!isUsingItem() && shieldOff <= 0) setCurrentHand(Hand.OFF_HAND);
            if (targetReady) baitArmed = true;
            else if (baitArmed) baitSawSwing = true; // they just committed a charged swing into the shield
            if (baitSawSwing || baitTicks == 0) {
                baitTicks = 0;
                baitCd = 400;
                stopUsingItem();
                if (totemStock > 0) {
                    totemStock--;
                    equipStack(EquipmentSlot.OFFHAND, new ItemStack(Items.TOTEM_OF_UNDYING));
                }
                burstTicks = 50;
                attackCooldown = Math.min(attackCooldown, 0);
                critPlan = true;
                sw.playSound(null, getX(), getY(), getZ(), SoundEvents.ITEM_ARMOR_EQUIP_GENERIC.value(), SoundCategory.HOSTILE, 0.8F, 0.7F);
            }
            return baitTicks > 0;
        }

        // Pearl-crit.
        if (pearlCritCd <= 0 && pearls > 0 && pendingTeleport == null && isOnGround() && dist > 4 && dist < 10 && canSee(t)) {
            Vec3d look = t.getRotationVec(1F).multiply(1, 0, 1);
            if (look.lengthSquared() < 1.0E-4) look = new Vec3d(0, 0, 1);
            Vec3d spot = t.getEntityPos().subtract(look.normalize().multiply(1.6)).add(0, 2.6, 0);
            pearls--;
            pearlCritCd = 240 + random.nextInt(120);
            pearlCd = 60;
            EnderPearlEntity pearl = new EnderPearlEntity(EntityType.ENDER_PEARL, sw);
            pearl.setPosition(getX(), getEyeY() - 0.1, getZ());
            pearl.setItem(new ItemStack(Items.ENDER_PEARL));
            Vec3d d = spot.subtract(getEntityPos());
            pearl.setVelocity(d.x, d.y + d.horizontalLength() * 0.3, d.z, 1.5F, 0.2F);
            sw.spawnEntity(pearl);
            sw.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_ENDER_PEARL_THROW, SoundCategory.HOSTILE, 0.8F, 0.6F);
            pendingTeleport = spot;
            teleportTicks = Math.max(5, (int) (d.length() / 1.4));
            critPlan = true;
            attackCooldown = Math.min(attackCooldown, teleportTicks + 2);
        }
        return false;
    }

    /** Is the opponent's swing charged (players: attack cooldown; fighters: their timer)? */
    private boolean targetSwingReady(LivingEntity t) {
        if (t instanceof PlayerEntity p) return p.getAttackCooldownProgress(0.5F) >= 0.9F;
        if (t instanceof FighterEntity f) return f.attackCooldown <= 1;
        return true;
    }

    private int weaponCooldown() {
        ItemStack w = getMainHandStack();
        if (w.isOf(Items.MACE)) return 34;
        if (w.getItem() instanceof AxeItem) return w.isOf(Items.NETHERITE_AXE) || w.isOf(Items.DIAMOND_AXE) ? 20 : 23;
        if (w.isOf(Items.TRIDENT)) return 23;
        if (isSpear(w)) {
            if (w.isOf(Items.NETHERITE_SPEAR)) return 23;
            if (w.isOf(Items.DIAMOND_SPEAR)) return 21;
            if (w.isOf(Items.WOODEN_SPEAR)) return 13;
            if (w.isOf(Items.STONE_SPEAR)) return 15;
            if (w.isOf(Items.COPPER_SPEAR)) return 17;
            return 19;
        }
        if (w.isEmpty()) return 5;
        return 13; // swords
    }

    // ------------------------------------------------------------------ spear (1.21.11)

    public String spearDebug() {
        LivingEntity t = getTarget();
        return "canSpear=" + canSpear + " spear=" + spear + " chargeCd=" + chargeCd + " charging=" + charging + " ground=" + isOnGround()
                + " target=" + (t == null ? "none" : t.getName().getString() + " d=" + String.format("%.1f", distanceTo(t)) + " see=" + canSee(t))
                + " using=" + isUsingItem() + " hand=" + getMainHandStack() + " aiDisabled=" + isAiDisabled();
    }

    public static boolean isSpear(ItemStack stack) {
        return stack.isIn(net.minecraft.registry.tag.ItemTags.SPEARS);
    }

    /** Couch the spear (hold "use") and sprint straight at the target; vanilla applies charge damage on contact. */
    private void startCharge(ServerWorld sw, LivingEntity t) {
        if (isUsingItem()) stopUsingItem();
        equipStack(EquipmentSlot.MAINHAND, spear.copy());
        setCurrentHand(Hand.MAIN_HAND);
        charging = 45;
        chargePassed = false;
        chargeCd = 160 + random.nextInt(80);
        sw.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_HORSE_BREATHE, SoundCategory.HOSTILE, 0.8f, 0.7f);
    }

    private void spearChargeTick(ServerWorld sw, LivingEntity t, double dist) {
        charging--;
        getNavigation().stop();
        setSprinting(true);
        if (!isUsingItem() || !isSpear(getMainHandStack())) setCurrentHand(Hand.MAIN_HAND);
        Vec3d to = t.getEntityPos().subtract(getEntityPos()).multiply(1, 0, 1);
        if (to.lengthSquared() > 1.0E-4) {
            Vec3d dir = to.normalize();
            float yaw = (float) (MathHelper.atan2(dir.z, dir.x) * 57.2957795) - 90f;
            setYaw(yaw);
            setHeadYaw(yaw);
            setBodyYaw(yaw);
            setPitch(0f);
            if (isOnGround()) setVelocity(dir.x * 0.42, getVelocity().y, dir.z * 0.42);
            knockedBack = true;
            if (horizontalCollision && isOnGround()) jump();
        }
        if (dist < 1.6) chargePassed = true;
        // Ends when it ran through the target, timed out, or got knocked off course.
        if (charging <= 0 || (chargePassed && dist > 3.5) || hurtTime > 0 && dist > 6) {
            charging = 0;
            stopUsingItem();
            setSprinting(false);
            equipStack(EquipmentSlot.MAINHAND, primary.copy());
        }
    }

    /** A jab with a Lunge spear pushes the jabber forward, like players. */
    private void lungeOnJab(LivingEntity t) {
        ItemStack w = getMainHandStack();
        if (!isSpear(w) || !(getEntityWorld() instanceof ServerWorld sw)) return;
        var lunge = sw.getRegistryManager().getOrThrow(net.minecraft.registry.RegistryKeys.ENCHANTMENT)
                .getOptional(net.minecraft.enchantment.Enchantments.LUNGE).orElse(null);
        int lvl = lunge == null ? 0 : net.minecraft.enchantment.EnchantmentHelper.getLevel(lunge, w);
        if (lvl <= 0 || distanceTo(t) < 2.5) return;
        Vec3d dir = t.getEntityPos().subtract(getEntityPos()).multiply(1, 0, 1).normalize();
        addVelocity(dir.x * 0.35 * lvl, 0.05, dir.z * 0.35 * lvl);
        knockedBack = true;
    }

    // ------------------------------------------------------------------ loot

    /**
     * Enemies drop part of what they carried. "balanced": a chance per piece that grows with tier, worn-down gear,
     * a few consumables; named characters always drop their weapon as a trophy. "full": everything. "none": nothing.
     */
    public void dropBattleLoot() {
        String mode = com.fracturesmp.FractureConfig.botDrops;
        if ("none".equals(mode) || passive || ambientIdle >= 0 || !hostile || !(getEntityWorld() instanceof ServerWorld sw)) return;
        boolean full = "full".equals(mode);
        boolean named = !com.fracturesmp.story.Characters.generic(charId);
        double gearChance = switch (tier) {
            case "champion", "netherite" -> 0.20;
            case "elite", "diamond" -> 0.10;
            default -> 0.06;
        };
        double weaponChance = gearChance * 1.75;
        // weapon (the trophy)
        ItemStack weapon = primary.isEmpty() ? getMainHandStack() : primary;
        if (!weapon.isEmpty() && (full || named || random.nextDouble() < weaponChance)) dropWorn(sw, weapon, full);
        // armour: each piece rolls; named characters always leave one piece behind
        EquipmentSlot[] armour = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        int guaranteed = named && !full ? random.nextInt(4) : -1;
        for (int i = 0; i < armour.length; i++) {
            ItemStack a = getEquippedStack(armour[i]);
            if (!a.isEmpty() && (full || i == guaranteed || random.nextDouble() < gearChance)) dropWorn(sw, a, full);
        }
        // side weapons
        if (canMace && !mace.isEmpty() && (full || random.nextDouble() < gearChance)) dropWorn(sw, mace, full);
        if (canSpearDrop() && (full || random.nextDouble() < gearChance)) dropWorn(sw, spearForLoot(), full);
        if (full && !getOffHandStack().isEmpty() && !getOffHandStack().isOf(Items.TOTEM_OF_UNDYING)) dropStack(sw, getOffHandStack().copy());
        BotLife.dropSupplies(this, full, gearChance);
        // consumables
        if (pearls > 0) {
            int n = full ? pearls : random.nextInt(Math.min(pearls, 3) + 1);
            if (n > 0) dropStack(sw, new ItemStack(Items.ENDER_PEARL, n));
        }
        int totems = totemStock + (getOffHandStack().isOf(Items.TOTEM_OF_UNDYING) ? 1 : 0);
        if (totems > 0 && (full || (named && random.nextDouble() < 0.25) || random.nextDouble() < 0.05)) dropStack(sw, new ItemStack(Items.TOTEM_OF_UNDYING, full ? totems : 1));
        int gaps = gapples + (eating > 0 ? 1 : 0);
        if (gaps > 0) {
            int n = full ? gaps : random.nextInt(gaps + 1) / 2;
            while (n > 64) {
                dropStack(sw, new ItemStack(Items.GOLDEN_APPLE, 64));
                n -= 64;
            }
            if (n > 0) dropStack(sw, new ItemStack(Items.GOLDEN_APPLE, n));
        }
        if (canCrossbow && (full || random.nextDouble() < 0.5)) dropStack(sw, new ItemStack(Items.ARROW, 2 + random.nextInt(6)));
        if (random.nextDouble() < 0.35) dropStack(sw, new ItemStack(random.nextBoolean() ? Items.BREAD : Items.COOKED_BEEF, 1 + random.nextInt(3)));
    }

    private boolean canSpearDrop() {
        return canSpear && !spear.isEmpty() && !isSpear(primary);
    }

    private ItemStack spearForLoot() {
        return spear;
    }

    /**
     * Fighters' armour wears down exactly like a player's: every hit the armour absorbs costs each piece
     * max(1, damage / 4) durability (Unbreaking applies), and pieces break mid-fight.
     */
    @Override
    public void damageArmor(net.minecraft.entity.damage.DamageSource source, float amount) {
        if (amount <= 0 || source.isIn(net.minecraft.registry.tag.DamageTypeTags.BYPASSES_ARMOR)) return;
        int dmg = Math.max(1, (int) (amount / 4.0F));
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack piece = getEquippedStack(slot);
            if (piece.isEmpty() || !piece.isDamageable()) continue;
            piece.damage(dmg, this, slot);
        }
    }

    /** Battle-worn: dropped gear has lost 25-70% of its durability (unless drops are "full"). */
    private void dropWorn(ServerWorld sw, ItemStack stack, boolean full) {
        ItemStack copy = stack.copy();
        if (!full && copy.isDamageable()) copy.setDamage(Math.max(copy.getDamage(), (int) (copy.getMaxDamage() * (0.25 + random.nextDouble() * 0.45))));
        dropStack(sw, copy);
    }

    // ------------------------------------------------------------------ offhand: shield vs totem

    /**
     * Off-hand switching like a player: shield up while healthy, totem in the off hand when the fight gets dangerous,
     * shield back once they're safe again. Re-totems after a pop. Every swap takes a moment (faster for high ranks):
     * that is the window good players bait.
     */
    private void manageOffhand() {
        ItemStack off = getOffHandStack();
        boolean hasTotem = off.isOf(Items.TOTEM_OF_UNDYING);
        float danger = rank >= 6 ? 12F : rank >= 3 ? 9F : 6F;
        boolean wantTotem = (totemStock > 0 || hasTotem) && (!prefersShield || getHealth() < danger);
        ItemStack goal;
        if (wantTotem) goal = hasTotem || totemStock > 0 ? new ItemStack(Items.TOTEM_OF_UNDYING) : ItemStack.EMPTY;
        else if (prefersShield) goal = hasTotem && getHealth() < danger + 4 ? off : new ItemStack(Items.SHIELD); // don't flicker back too early
        else goal = off;
        if (ItemStack.areItemsEqual(off, goal)) {
            swapDelay = -1;
            return;
        }
        if (swapDelay < 0) swapDelay = Math.max(3, 14 - rank) + random.nextInt(4);
        else if (--swapDelay <= 0) {
            if (isUsingItem() && getActiveHand() == Hand.OFF_HAND) stopUsingItem();
            if (hasTotem) totemStock++; // the totem goes back to the inventory
            if (goal.isOf(Items.TOTEM_OF_UNDYING)) totemStock--;
            equipStack(EquipmentSlot.OFFHAND, goal.copy());
            playSound(SoundEvents.ITEM_ARMOR_EQUIP_GENERIC.value(), 0.5F, 1.2F);
            swapDelay = -1;
        }
    }

    // ------------------------------------------------------------------ melee

    @Override
    public boolean tryAttack(ServerWorld world, Entity target) {
        if (!(getEntityWorld() instanceof ServerWorld sw)) return false;
        if (Humanity.whiff(this)) { // even good players miss sometimes
            swingHand(Hand.MAIN_HAND);
            return false;
        }
        float dmg = (float) getAttributeValue(EntityAttributes.ATTACK_DAMAGE);
        DamageSource src = getDamageSources().mobAttack(this);
        ItemStack weapon = getMainHandStack();
        dmg = net.minecraft.enchantment.EnchantmentHelper.getDamage(sw, weapon, target, src, dmg);
        boolean crit = fallDistance > 0.0F && !isOnGround() && !isTouchingWater() && !weapon.isOf(Items.MACE);
        if (crit) dmg *= 1.5F;
        boolean maceSmash = weapon.isOf(Items.MACE) && fallDistance > 1.5F;
        if (maceSmash) {
            float f = (float) fallDistance;
            dmg += f <= 3 ? 4 * f : f <= 8 ? 12 + 2 * (f - 3) : 22 + (f - 8);
        }
        if (maceSmash) dmg += densityBonus(weapon) * (float) fallDistance;
        faceTarget(target);
        boolean hit = target.damage(world, src, dmg);
        if (hit) {
            if (target instanceof LivingEntity living) {
                float kb = isSprinting() ? 0.9F : 0.45F;
                // pushed straight away from the attacker, whatever way its body is turned
                living.takeKnockback(kb, getX() - target.getX(), getZ() - target.getZ());
            }
            if (crit) sw.spawnParticles(ParticleTypes.CRIT, target.getX(), target.getBodyY(0.5), target.getZ(), 12, 0.3, 0.3, 0.3, 0.2);
            if (maceSmash) {
                sw.playSound(null, getX(), getY(), getZ(), SoundEvents.ITEM_MACE_SMASH_GROUND_HEAVY, SoundCategory.HOSTILE, 1f, 1f);
                fallDistance = 0;
                setVelocity(getVelocity().x * 0.2, 0.35, getVelocity().z * 0.2);
                knockedBack = true;
            }
            onAttacking(target);
        }
        return hit;
    }

    /** Density: +0.5 damage per block fallen per level. */
    private static float densityBonus(ItemStack weapon) {
        for (var e : weapon.getEnchantments().getEnchantmentEntries())
            if (e.getKey().getKey().map(k -> k.getValue().getPath().equals("density")).orElse(false)) return 0.5F * e.getIntValue();
        return 0F;
    }

    /** Turn head and body to the target, so every hit visibly comes from the front. */
    private void faceTarget(Entity target) {
        double dx = target.getX() - getX(), dz = target.getZ() - getZ();
        float yaw = (float) (MathHelper.atan2(dz, dx) * 57.2957795) - 90f;
        setYaw(yaw);
        setHeadYaw(yaw);
        setBodyYaw(yaw);
    }

    /** Is this attacker in front of us (inside the shield's cover)? */
    private boolean facing(Entity attacker) {
        Vec3d look = getRotationVec(1f).multiply(1, 0, 1);
        Vec3d to = attacker.getEntityPos().subtract(getEntityPos()).multiply(1, 0, 1);
        if (look.lengthSquared() < 1.0E-4 || to.lengthSquared() < 1.0E-4) return true;
        return look.normalize().dotProduct(to.normalize()) > 0;
    }

    private void detectTotemPop(LivingEntity t) {
        float h = t.getHealth();
        float abs = t.getAbsorptionAmount();
        if (lastTargetHealth <= 3.0F && h >= 1.0F && abs >= 3.0F && lastTargetAbsorption < 1.0F) {
            if (rank < 5) return;
            burstTicks = 60; // totem popped: punish the swap window
            attackCooldown = Math.min(attackCooldown, 2);
        }
        lastTargetHealth = h;
        lastTargetAbsorption = abs;
    }

    private int dodgeCd, dodgeReact = -1, dodgeRun;
    private double dodgeX, dodgeZ;
    /** Recent mace dives per player (game time), shared by every fighter, one entry per dive. */
    private static final java.util.Map<java.util.UUID, java.util.ArrayDeque<Long>> MACE_DIVES = new java.util.HashMap<>();

    static int recentMaceDives(LivingEntity p, long now) {
        var q = MACE_DIVES.get(p.getUuid());
        if (q == null) return 0;
        while (!q.isEmpty() && now - q.peekFirst() > 3600) q.pollFirst(); // the last 3 minutes
        return q.size();
    }

    private void dodgeRunTick(LivingEntity t) {
        dodgeRun--;
        setSprinting(true);
        getLookControl().lookAt(t, 30f, 30f); // keeps watching you while it runs, like a player backing off
        if (getNavigation().isIdle()) getNavigation().startMovingTo(dodgeX, getY(), dodgeZ, 1.05); // player sprint speed, no superhuman burst
        if (dodgeRun == 0) getNavigation().stop();
    }

    private void diveDodge(LivingEntity t) {
        if (dodgeCd > 0) dodgeCd--;
        boolean incoming = t.fallDistance > 1.0F && t.getY() > getY() + 2 && horizontalDistance(t) < 4.5
                && t.getMainHandStack().isOf(Items.MACE);
        if (!incoming) { dodgeReact = -1; return; }
        if (dodgeReact < 0) {
            if (dodgeCd > 0 || recentMaceDives(t, getEntityWorld().getTime()) < 3) return;
            double read = "champion".equals(tier) ? 0.6 : "elite".equals(tier) ? 0.45 : 0.3;
            if (Humanity.ENABLED) {
                read -= Math.min(0.2, human.tilt * 0.05); // tilted players misread things
                if (Humanity.of(this) == Humanity.Personality.TRYHARD) read += 0.1;
                if (Humanity.of(this) == Humanity.Personality.CHILL) read -= 0.1;
            } else read = 1.0;
            if (random.nextDouble() >= read) { dodgeCd = 30; return; } // didn't see it coming this dive
            dodgeReact = ("champion".equals(tier) ? 3 : 5) + random.nextInt(5);
            return;
        }
        if (dodgeReact > 0) { dodgeReact--; return; }
        dodgeReact = -1;
        dodgeCd = 60 + random.nextInt(40);
        boolean tooFast = t.getVelocity().y < -1.3 || t.getY() - getY() < 2.6;
        if (tooFast) return; // reacted too late
        Vec3d away = getEntityPos().subtract(t.getEntityPos()).multiply(1, 0, 1);
        if (away.lengthSquared() < 1.0E-4) away = new Vec3d(random.nextDouble() - 0.5, 0, random.nextDouble() - 0.5);
        double side = random.nextBoolean() ? 1 : -1; // run back and a bit to the side, never the same way twice
        Vec3d n = away.normalize();
        away = n.add(new Vec3d(-n.z, 0, n.x).multiply(0.6 * side)).normalize();
        dodgeX = getX() + away.x * 6;
        dodgeZ = getZ() + away.z * 6;
        dodgeRun = 12 + random.nextInt(8);
        setSprinting(true);
        getNavigation().startMovingTo(dodgeX, getY(), dodgeZ, 1.05); // player sprint speed, no superhuman burst
    }

    private void recordHabits(ServerWorld sw, LivingEntity t) {
        if (!(t instanceof ServerPlayerEntity p) || age % 20 != 0) return;
        StoryState s = StoryState.get(sw.getServer());
        if (p.isBlocking()) s.habit("block");
        if (p.fallDistance > 3 && p.getMainHandStack().isOf(Items.MACE)) {
            var q = MACE_DIVES.computeIfAbsent(p.getUuid(), k -> new java.util.ArrayDeque<>());
            long now = sw.getTime();
            if (q.isEmpty() || now - q.peekLast() > 40) { q.addLast(now); s.habit("mace"); } // one dive counts once, not once per fighter
        }
    }

    // ------------------------------------------------------------------ techniques

    /** Where a pearl can actually put this fighter: never inside blocks. Searches a little up and around, else null. */
    private Vec3d safeLanding(ServerWorld sw, Vec3d dest) {
        net.minecraft.util.math.Box box = getBoundingBox();
        double ox = getX(), oy = getY(), oz = getZ();
        int[][] offs = {{0,0},{1,0},{-1,0},{0,1},{0,-1},{1,1},{1,-1},{-1,1},{-1,-1},{2,0},{-2,0},{0,2},{0,-2}};
        for (int dy : new int[]{0, 1, 2, -1, 3}) {
            for (int[] o : offs) {
                double x = Math.floor(dest.x) + 0.5 + o[0], y = Math.floor(dest.y) + dy, z = Math.floor(dest.z) + 0.5 + o[1];
                if (o[0] == 0 && o[1] == 0 && dy == 0) { x = dest.x; y = dest.y; z = dest.z; }
                net.minecraft.util.math.Box b = box.offset(x - ox, y - oy, z - oz);
                if (sw.isSpaceEmpty(this, b) && !sw.containsFluid(b)) return new Vec3d(x, y, z);
            }
        }
        return null;
    }

    private void pearlTo(ServerWorld sw, LivingEntity t, boolean behind) {
        Vec3d look = t.getRotationVec(1f).multiply(1, 0, 1).normalize();
        Vec3d spot = behind ? t.getEntityPos().subtract(look.multiply(2.5)) : t.getEntityPos().add(random.nextDouble() * 4 - 2, 0, random.nextDouble() * 4 - 2);
        throwPearl(sw, spot);
    }

    private void pearlAway(ServerWorld sw, LivingEntity t) {
        Vec3d away = getEntityPos().subtract(t.getEntityPos()).multiply(1, 0, 1);
        if (away.lengthSquared() < 0.01) away = new Vec3d(1, 0, 0);
        away = away.normalize().multiply(14 + random.nextInt(6));
        throwPearl(sw, getEntityPos().add(away));
    }

    private void throwPearl(ServerWorld sw, Vec3d spot) {
        int x = MathHelper.floor(spot.x), z = MathHelper.floor(spot.z);
        sw.getChunk(x >> 4, z >> 4);
        int y = sw.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
        if (Math.abs(y - getY()) > 12) y = (int) getY();
        Vec3d dest = new Vec3d(x + 0.5, y, z + 0.5);
        pearls--;
        pearlCd = 80;
        EnderPearlEntity pearl = new EnderPearlEntity(EntityType.ENDER_PEARL, sw);
        pearl.setPosition(getX(), getEyeY() - 0.1, getZ());
        pearl.setItem(new ItemStack(Items.ENDER_PEARL));
        Vec3d d = dest.subtract(getEntityPos());
        pearl.setVelocity(d.x, d.y + d.horizontalLength() * 0.35, d.z, 1.5F, 0.5F);
        sw.spawnEntity(pearl);
        sw.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_ENDER_PEARL_THROW, SoundCategory.HOSTILE, 0.8F, 0.6F);
        pendingTeleport = dest;
        teleportTicks = Math.max(6, (int) (d.length() / 1.3));
    }

    private void maceDive(ServerWorld sw, LivingEntity t) {
        if (mace.isEmpty()) return;
        // a real wind charge thrown at its own feet: it shows in the hand and gets used up
        windCharges--;
        equipStack(EquipmentSlot.MAINHAND, new ItemStack(Items.WIND_CHARGE));
        swingHand(Hand.MAIN_HAND);
        setPitch(90F);
        sw.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_WIND_CHARGE_THROW, SoundCategory.HOSTILE, 0.8f, 1f);
        Vec3d d = t.getEntityPos().subtract(getEntityPos());
        double h = Math.max(0.1, d.horizontalLength());
        double speed = Math.min(0.9, h / 9.0);
        setVelocity(d.x / h * speed, 1.15, d.z / h * speed); // about a wind charge jump: 6-7 blocks
        knockedBack = true;
        diving = true;
        diveImmune = 80;
        diveCd = 120 - level * 8;
        equipStack(EquipmentSlot.MAINHAND, mace.copy());
        sw.spawnParticles(ParticleTypes.GUST, getX(), getY(), getZ(), 1, 0, 0, 0, 0);
        sw.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_WIND_CHARGE_WIND_BURST, SoundCategory.HOSTILE, 1f, 1f);
    }

    private void shootCrossbow(ServerWorld sw, LivingEntity t, double dist) {
        shotCd = 25;
        ArrowEntity arrow = new ArrowEntity(sw, this, new ItemStack(Items.ARROW), crossbow.isEmpty() ? null : crossbow);
        arrow.pickupType = PersistentProjectileEntity.PickupPermission.DISALLOWED;
        double dx = t.getX() - getX();
        double dy = t.getBodyY(0.4) - arrow.getY();
        double dz = t.getZ() - getZ();
        double inaccuracy = Math.max(0.5, 3.0 - level * 0.5);
        arrow.setVelocity(dx, dy + Math.sqrt(dx * dx + dz * dz) * 0.06, dz, 3.15F, (float) inaccuracy);
        arrow.setDamage(2.0 + ("champion".equals(tier) ? 1.5 : 0.5));
        sw.spawnEntity(arrow);
        sw.playSound(null, getX(), getY(), getZ(), SoundEvents.ITEM_CROSSBOW_SHOOT, SoundCategory.HOSTILE, 1f, 1f);
    }

    private void throwTrident(ServerWorld sw, LivingEntity t, double dist) {
        throwCd = 70;
        TridentEntity tr = new TridentEntity(sw, this, trident.isEmpty() ? new ItemStack(Items.TRIDENT) : trident.copy());
        tr.pickupType = PersistentProjectileEntity.PickupPermission.DISALLOWED;
        double dx = t.getX() - getX();
        double dy = t.getBodyY(0.33) - tr.getY();
        double dz = t.getZ() - getZ();
        tr.setVelocity(dx, dy + Math.sqrt(dx * dx + dz * dz) * 0.15, dz, 2.5F, (float) Math.max(1, 4 - level));
        sw.spawnEntity(tr);
        sw.playSound(null, getX(), getY(), getZ(), SoundEvents.ITEM_TRIDENT_THROW, SoundCategory.HOSTILE, 1f, 1f);
    }

    private void callLightning(ServerWorld sw, LivingEntity t) {
        lightningCd = 240;
        LightningEntity bolt = EntityType.LIGHTNING_BOLT.create(sw, net.minecraft.entity.SpawnReason.TRIGGERED);
        if (bolt == null) return;
        bolt.refreshPositionAfterTeleport(t.getX() + random.nextInt(3) - 1, t.getY(), t.getZ() + random.nextInt(3) - 1);
        sw.spawnEntity(bolt);
    }

    private void throwSplash(ServerWorld sw, LivingEntity t, double dist) {
        potionCd = 100;
        splashPotions--;
        RegistryEntry<Potion> potion;
        if ("assassin".equals(kit)) potion = Potions.STRONG_POISON;
        else if (t.hasStatusEffect(StatusEffects.SLOWNESS) || random.nextBoolean()) potion = "champion".equals(tier) ? Potions.STRONG_HARMING : Potions.HARMING;
        else potion = Potions.SLOWNESS;
        throwPotionAt(sw, t, potion);
    }

    private void throwPotionAt(ServerWorld sw, LivingEntity t, RegistryEntry<Potion> potion) {
        net.minecraft.entity.projectile.thrown.SplashPotionEntity p = new net.minecraft.entity.projectile.thrown.SplashPotionEntity(sw, this, PotionContentsComponent.createStack(Items.SPLASH_POTION, potion));
        Vec3d v = t.getVelocity();
        double dx = t.getX() + v.x - getX();
        double dy = t.getEyeY() - 1.1 - getY();
        double dz = t.getZ() + v.z - getZ();
        double h = Math.sqrt(dx * dx + dz * dz);
        p.setPitch(p.getPitch() + 20.0F);
        p.setVelocity(dx, dy + h * 0.2, dz, 0.75F, 6.0F);
        sw.spawnEntity(p);
        sw.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_SPLASH_POTION_THROW, SoundCategory.HOSTILE, 1f, 0.8F + random.nextFloat() * 0.4F);
    }

    private void throwTnt(ServerWorld sw, LivingEntity t) {
        tntCd = 100 - level * 6;
        TntEntity tnt = new TntEntity(sw, getX(), getEyeY(), getZ(), this);
        Vec3d d = t.getEntityPos().subtract(getEntityPos());
        tnt.setVelocity(d.x * 0.09, 0.35, d.z * 0.09);
        tnt.setFuse(40);
        sw.spawnEntity(tnt);
        sw.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_TNT_PRIMED, SoundCategory.HOSTILE, 1f, 1f);
    }

    /** Ivy-style support: splash healing on the hero and allies. */
    private void medicTick(ServerWorld sw, LivingEntity enemy) {
        if (potionCd > 0) return;
        Box box = getBoundingBox().expand(10);
        List<LivingEntity> friends = sw.getEntitiesByClass(LivingEntity.class, box, e -> e.isAlive() && e != this
                && ((e instanceof PlayerEntity p && !p.isSpectator()) || (e instanceof FighterEntity f && f.hostile == this.hostile)));
        for (LivingEntity f : friends) {
            if (f.getHealth() < f.getMaxHealth() * 0.6F) {
                potionCd = 160;
                throwPotionAt(sw, f, Potions.STRONG_HEALING);
                return;
            }
        }
    }

    // ------------------------------------------------------------------ save / load

    @Override
    protected void writeCustomData(net.minecraft.storage.WriteView view) {
        super.writeCustomData(view);
        NbtCompound f = new NbtCompound();
        f.putString("char", charId);
        f.putString("tier", tier);
        f.putString("kit", kit);
        f.putString("skin", getSkin());
        f.putBoolean("hostile", hostile);
        f.putBoolean("passive", passive);
        f.putBoolean("yields", yields);
        f.putBoolean("surrendered", surrendered);
        f.putInt("level", level);
        f.putInt("rank", rank);
        f.putInt("wind", windCharges);
        BotLife.write(this, f);
        f.putInt("totems", totemStock);
        f.putInt("pearls", pearls);
        f.putInt("gapples", gapples);
        f.putString("shop", shop);
        f.putInt("heals", healPotions);
        f.putInt("splash", splashPotions);
        f.putBoolean("shield", prefersShield);
        f.putBoolean("cPearl", canPearl);
        f.putBoolean("cMace", canMace);
        f.putBoolean("cPotion", canPotion);
        f.putBoolean("cCross", canCrossbow);
        f.putBoolean("cTrident", canTrident);
        f.putBoolean("cTnt", canTnt);
        f.putBoolean("cMedic", canMedic);
        f.putBoolean("dodge", dodgesDives);
        f.putBoolean("follow", followsPearls);
        f.putBoolean("axeBreaker", axeBreaker);
        f.putString("giver", questGiver);
        f.putInt("ambient", ambientIdle);
        if (questOwner != null) NbtX.putUuid(f, "owner", questOwner);
        view.put("Fighter", NbtCompound.CODEC, f);
        if (!spear.isEmpty()) view.put("FighterSpear", ItemStack.CODEC, spear);
    }

    @Override
    protected void readCustomData(net.minecraft.storage.ReadView view) {
        super.readCustomData(view);
        NbtCompound f = view.read("Fighter", NbtCompound.CODEC).orElse(new NbtCompound());
        view.read("FighterSpear", ItemStack.CODEC).ifPresent(this::giveSpear);
        charId = f.getString("char", "");
        tier = f.getString("tier", "");
        kit = f.getString("kit", "");
        setSkin(f.getString("skin", "").isEmpty() ? "steve" : f.getString("skin", ""));
        hostile = f.getBoolean("hostile", false);
        passive = f.getBoolean("passive", false);
        yields = f.getBoolean("yields", false);
        surrendered = f.getBoolean("surrendered", false);
        level = f.getInt("level", 0);
        rank = f.getInt("rank", 2);
        windCharges = f.getInt("wind", 0);
        BotLife.read(this, f);
        totemStock = f.getInt("totems", 0);
        pearls = f.getInt("pearls", 0);
        gapples = f.getInt("gapples", 0);
        shop = f.getString("shop", "");
        healPotions = f.getInt("heals", 0);
        splashPotions = f.getInt("splash", 0);
        prefersShield = f.getBoolean("shield", false);
        canPearl = f.getBoolean("cPearl", false);
        canMace = f.getBoolean("cMace", false);
        canPotion = f.getBoolean("cPotion", false);
        canCrossbow = f.getBoolean("cCross", false);
        canTrident = f.getBoolean("cTrident", false);
        canTnt = f.getBoolean("cTnt", false);
        canMedic = f.getBoolean("cMedic", false);
        dodgesDives = f.getBoolean("dodge", false);
        followsPearls = f.getBoolean("follow", false);
        axeBreaker = f.getBoolean("axeBreaker", false);
        questGiver = f.getString("giver", "");
        ambientIdle = f.getInt("ambient", -1);
        if (NbtX.hasUuid(f, "owner")) questOwner = NbtX.getUuid(f, "owner");
        primary = getMainHandStack().copy();
        if (axeBreaker) axe = new ItemStack(Items.DIAMOND_AXE);
        if (canMace) mace = new ItemStack(Items.MACE);
        if (canCrossbow) crossbow = new ItemStack(Items.CROSSBOW);
        if (canTrident) trident = new ItemStack(Items.TRIDENT);
    }

    public Text label() {
        return Characters.styledName(charId).append(Text.literal("").formatted(Formatting.RESET));
    }
}
