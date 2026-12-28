package com.fracturesmp.item.strike;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LightningEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Orbital strike (from the Orbital Railgun Nuke mod): a railgun shot from orbit, then the payload.
 *  ARROW     - rings of one-shot arrows, center outward
 *  THUNDER   - rings of lightning bolts, center outward
 *  TNT_STACK - a column of TNT minecarts on one spot that drills down
 *  TNT_NUKE  - rings of TNT minecarts, center outward
 * TNT minecarts explode as soon as they land.
 */
public class OrbitalStrike {
    public static final double DROP_HEIGHT = 45;
    public static final int CHARGE_TICKS = 0; // fires instantly, no charge-up

    // Arrow
    public static final int ARROW_RINGS = 10;
    public static final double ARROW_RING_STEP = 1.5;
    public static final double ARROW_SPACING = 1.5;
    public static final double ARROW_DAMAGE = 2.0;  // vanilla arrow base damage
    public static final double ARROW_SPEED = 33.75; // damage = 2 x 33.75 = 67.5: leaves full Prot IV netherite at ~1 heart
    public static final int ARROWS_PER_CART = 7; // arrows along each cart ring, per cart (every 7th sits right above a cart)
    public static final int ARROW_LIFETIME = 50;
    public static final double FILL_RING_STEP = 1.0; // extra arrow ring every block between the cart rings
    public static final double FILL_SPACING = 1.0;   // an extra arrow every block
    public static final int FILL_VISIBLE_EVERY = 4; // every 4th extra arrow is a real arrow you can see
    public static final int ARROW_WAVES = 1;
    public static final int ARROW_WAVE_GAP = 10; // ticks between waves

    // Thunder
    public static final int THUNDER_RINGS = 10;
    public static final double THUNDER_RING_STEP = 2.0;
    public static final double THUNDER_SPACING = 3.0;
    public static final float THUNDER_BOLT_DAMAGE = 14f;   // per bolt, ignores hit cooldown
    public static final double THUNDER_BOLT_RADIUS = 3.5;
    public static final float THUNDER_FINAL_DAMAGE = 40f;  // final center strike
    public static final double THUNDER_FINAL_RADIUS = 8;

    // TNT
    public static final int STACK_CARTS = 30;
    public static final float STACK_POWER = 4.5f;
    public static final int NUKE_RINGS = 3;
    public static final double NUKE_RING_STEP = 10.0;
    public static final double NUKE_SPACING = 5.0;
    public static final float NUKE_POWER = 4.0f;
    public static final int CART_MAX_AGE = 120;

    private final ServerWorld world;
    private final Vec3d c;
    private final UUID owner;
    private final ShotType type;
    private final List<Entity> spawned = new ArrayList<>();
    private final List<Integer> born = new ArrayList<>();
    private int age = 0;

    public OrbitalStrike(ServerWorld world, Vec3d target, UUID owner, ShotType type) {
        this.world = world;
        this.c = target;
        this.owner = owner;
        this.type = type;
    }

    private int payloadTicks() {
        return switch (type) {
            case ARROW -> ARROW_WAVES * ARROW_WAVE_GAP + 14;
            case THUNDER -> 26;
            case TNT_STACK -> 3;
            case TNT_NUKE -> 3;
        };
    }

    public boolean tick(MinecraftServer server) {
        age++;
        ServerPlayerEntity caster = server.getPlayerManager().getPlayer(owner);

        {
            int t = age - CHARGE_TICKS;
            if (t == 1) railgunShot();
            switch (type) {
                case ARROW -> {
                    // every ring at the same moment
                    // 3 waves, every ring of a wave at the same moment
                    for (int w = 0; w < ARROW_WAVES; w++) {
                        int start = 1 + w * ARROW_WAVE_GAP;
                        if (t == start) { for (int ring = 0; ring <= NUKE_RINGS; ring++) arrowRing(ring, caster); }
                        if (t == start + 11) impactFlash(ARROW_RINGS * ARROW_RING_STEP);
                    }
                }
                case THUNDER -> {
                    // wave 1 and wave 2: every ring at the same moment
                    if (t == 1 || t == 12) for (int ring = 0; ring <= THUNDER_RINGS; ring++) thunderRing(ring, caster);
                    // final judgment strike
                    if (t == 24) thunderFinal(caster);
                }
                case TNT_STACK -> {
                    // the whole stack drops at once, one cart per block of height
                    if (t == 1) for (int i = 0; i < STACK_CARTS; i++) dropCart(c.x, c.z, -2.5, i);
                }
                case TNT_NUKE -> {
                    if (t == 1) for (int ring = 0; ring <= NUKE_RINGS; ring++) cartRing(ring);
                }
            }
        }

        updateSpawned();
        return age > CHARGE_TICKS + payloadTicks() && spawned.isEmpty();
    }

    private void updateSpawned() {
        for (int i = spawned.size() - 1; i >= 0; i--) {
            Entity e = spawned.get(i);
            int life = age - born.get(i);
            if (e.isRemoved()) {
                remove(i);
            } else if (e instanceof ArrowEntity) {
                if (life > ARROW_LIFETIME) {
                    e.discard();
                    remove(i);
                }
            } else {
                // TNT minecart: explode on landing
                if (landing(e) || life > CART_MAX_AGE) {
                    float power = type == ShotType.TNT_STACK ? STACK_POWER : NUKE_POWER;
                    double x = e.getX(), y = e.getY(), z = e.getZ();
                    e.discard();
                    remove(i);
                    world.createExplosion(null, x, y, z, power, World.ExplosionSourceType.TNT);
                }
            }
        }
    }

    /** True the moment a cart touches ground, or would touch it during this tick's movement. */
    private boolean landing(Entity e) {
        if (e.isOnGround() || e.verticalCollision) return true;
        double vy = Math.min(e.getVelocity().y, 0);
        BlockPos.Mutable m = new BlockPos.Mutable();
        for (double d = 0; d <= -vy + 0.6; d += 0.5) {
            m.set(MathHelper.floor(e.getX()), MathHelper.floor(e.getY() - d), MathHelper.floor(e.getZ()));
            if (!world.getBlockState(m).getCollisionShape(world, m).isEmpty()) return true;
        }
        return false;
    }

    private void remove(int i) {
        spawned.remove(i);
        born.remove(i);
    }

    public void cleanup() {
        for (Entity e : spawned) if (!e.isRemoved()) e.discard();
        spawned.clear();
        born.clear();
    }

    private void track(Entity e) {
        if (world.spawnEntity(e)) {
            spawned.add(e);
            born.add(age);
        }
    }

    // ---------------------------------------------------------------- shared phases


    private void railgunShot() {
        StrikeFx.sound(world, c, SoundEvents.ENTITY_WARDEN_SONIC_BOOM, 16f, 1.4f);
        StrikeFx.sound(world, c, SoundEvents.ENTITY_LIGHTNING_BOLT_THUNDER, 16f, 1.5f);
        StrikeFx.sound(world, c, SoundEvents.BLOCK_BEACON_DEACTIVATE, 16f, 2f);
    }

    private void impactFlash(double r) {
        StrikeFx.sound(world, c, SoundEvents.ENTITY_GENERIC_EXPLODE.value(), 16f, 0.5f);
        StrikeFx.sound(world, c, SoundEvents.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 16f, 0.6f);
    }

    private static int pointsOnRing(int ring, double r, double spacing) {
        return ring == 0 ? 1 : Math.max(6, (int) (2 * Math.PI * r / spacing));
    }

    /** Top of the ground near a column, scanning downward. */
    private double groundY(double x, double z, double fromY, double toY) {
        BlockPos.Mutable m = new BlockPos.Mutable();
        for (int y = MathHelper.floor(fromY); y >= MathHelper.floor(toY); y--) {
            m.set(MathHelper.floor(x), y, MathHelper.floor(z));
            if (!world.getBlockState(m).getCollisionShape(world, m).isEmpty()) {
                m.set(m.getX(), y + 1, m.getZ());
                if (world.getBlockState(m).getCollisionShape(world, m).isEmpty()) return y + 1;
            }
        }
        return c.y;
    }

    // ---------------------------------------------------------------- Arrow

    private void arrowRing(int ring, ServerPlayerEntity caster) {
        // same rings and same points as the TNT Cart Nuke, so each cart has an arrow right above it
        double r = ring * NUKE_RING_STEP;
        int n = pointsOnRing(ring, r, NUKE_SPACING) * (ring == 0 ? 1 : ARROWS_PER_CART);
        for (int i = 0; i < n; i++) {
            double a = 2 * Math.PI * i / n;
            double x = c.x + Math.cos(a) * r, z = c.z + Math.sin(a) * r;
            double y = c.y + DROP_HEIGHT + 2;
            ArrowEntity arrow = new ArrowEntity(world, x, y, z, new ItemStack(Items.ARROW), null);
            if (caster != null) arrow.setOwner(caster);
            arrow.pickupType = PersistentProjectileEntity.PickupPermission.DISALLOWED;
            arrow.setDamage(ARROW_DAMAGE);
            arrow.setCritical(false); // no random crit bonus, so damage stays predictable
            arrow.setFireTicks(2000); // flaming: sets off TNT minecarts it hits
            // straight down from the sky, pointing down (also sets the arrow's rotation)
            arrow.setVelocity(0, -1, 0, (float) ARROW_SPEED, 0f);
            track(arrow);
            railHit(arrow, x, y, z, caster);
        }
        StrikeFx.sound(world, new Vec3d(c.x, c.y + 10, c.z), SoundEvents.ENTITY_ARROW_SHOOT, 6f, 0.5f + ring * 0.08f);
    }

    /** Extra rows of railgun arrows between the cart rings, so the whole area gets hit. */
    private void fillerArrows(ServerPlayerEntity caster) {
        double maxR = NUKE_RINGS * NUKE_RING_STEP;
        double y = c.y + DROP_HEIGHT + 2;
        for (double r = FILL_RING_STEP; r < maxR + 0.01; r += FILL_RING_STEP) {
            if (Math.abs(r / NUKE_RING_STEP - Math.round(r / NUKE_RING_STEP)) < 0.01) continue; // cart ring already has arrows
            int n = Math.max(6, (int) (2 * Math.PI * r / FILL_SPACING));
            double offset = Math.PI / n; // stagger so rows don't line up
            ArrowEntity shared = makeArrow(c.x, y, c.z, caster); // damage source for the hidden hits on this ring
            for (int i = 0; i < n; i++) {
                double a = 2 * Math.PI * i / n + offset;
                double x = c.x + Math.cos(a) * r, z = c.z + Math.sin(a) * r;
                ArrowEntity src = shared;
                if (i % FILL_VISIBLE_EVERY == 0) {
                    src = makeArrow(x, y, z, caster);
                    track(src);
                }
                railHit(src, x, y, z, caster);
            }
        }
    }

    private ArrowEntity makeArrow(double x, double y, double z, ServerPlayerEntity caster) {
        ArrowEntity arrow = new ArrowEntity(world, x, y, z, new ItemStack(Items.ARROW), null);
        if (caster != null) arrow.setOwner(caster);
        arrow.pickupType = PersistentProjectileEntity.PickupPermission.DISALLOWED;
        arrow.setDamage(ARROW_DAMAGE);
        arrow.setCritical(false); // no random crit bonus, so damage stays predictable
        arrow.setFireTicks(2000);
        arrow.setVelocity(0, -1, 0, (float) ARROW_SPEED, 0f);
        return arrow;
    }

    /**
     * Railgun hit: everything in the arrow's straight-down path from the sky to the ground
     * takes the arrow's damage (vanilla base damage x speed) right away, because vanilla
     * collision can skip targets at this speed. A roof stops the shot.
     */
    private void railHit(ArrowEntity arrow, double x, double topY, double z, ServerPlayerEntity caster) {
        double ground = groundY(x, z, topY, c.y - 40);
        Box column = new Box(x - 0.6, ground, z - 0.6, x + 0.6, topY, z + 0.6);
        float damage = (float) (ARROW_DAMAGE * ARROW_SPEED);
        DamageSource src = world.getDamageSources().arrow(arrow, caster);
        for (Entity e : world.getOtherEntities(arrow, column, e -> e.isAlive()
                && !(e instanceof PersistentProjectileEntity) && !(e instanceof ItemEntity)
                && !(e instanceof PlayerEntity p && (p.isCreative() || p.isSpectator())))) {
            e.damage(world, src, damage);
        }
    }

    // ---------------------------------------------------------------- Thunder

    private void thunderRing(int ring, ServerPlayerEntity caster) {
        double r = ring * THUNDER_RING_STEP;
        int n = pointsOnRing(ring, r, THUNDER_SPACING);
        for (int i = 0; i < n; i++) {
            double a = 2 * Math.PI * i / n;
            double x = c.x + Math.cos(a) * r, z = c.z + Math.sin(a) * r;
            double y = groundY(x, z, c.y + 20, c.y - 30);
            LightningEntity bolt = EntityType.LIGHTNING_BOLT.create(world, SpawnReason.TRIGGERED);
            if (bolt == null) continue;
            bolt.refreshPositionAfterTeleport(x, y, z);
            if (caster != null) bolt.setChanneler(caster);
            world.spawnEntity(bolt);
            hurtArea(x, y, z, THUNDER_BOLT_RADIUS, THUNDER_BOLT_DAMAGE, 0);
        }
    }

    private void thunderFinal(ServerPlayerEntity caster) {
        for (int i = 0; i < 12; i++) {
            double a = 2 * Math.PI * i / 12;
            double x = c.x + Math.cos(a) * 1.5, z = c.z + Math.sin(a) * 1.5;
            LightningEntity bolt = EntityType.LIGHTNING_BOLT.create(world, SpawnReason.TRIGGERED);
            if (bolt == null) continue;
            bolt.refreshPositionAfterTeleport(x, groundY(x, z, c.y + 20, c.y - 30), z);
            if (caster != null) bolt.setChanneler(caster);
            world.spawnEntity(bolt);
        }
        hurtArea(c.x, c.y, c.z, THUNDER_FINAL_RADIUS, THUNDER_FINAL_DAMAGE, 1.4);
        StrikeFx.sound(world, c, SoundEvents.ENTITY_LIGHTNING_BOLT_THUNDER, 16f, 0.5f);
        StrikeFx.sound(world, c, SoundEvents.ENTITY_WARDEN_SONIC_BOOM, 16f, 0.8f);
        StrikeFx.sound(world, c, SoundEvents.ENTITY_GENERIC_EXPLODE.value(), 16f, 0.7f);
    }

    /** Lightning damage around a point that ignores the hit cooldown, so overlapping bolts all count. */
    private void hurtArea(double x, double y, double z, double r, float damage, double launch) {
        Box box = new Box(x - r, y - r, z - r, x + r, y + r, z + r);
        double r2 = r * r;
        for (LivingEntity e : world.getEntitiesByClass(LivingEntity.class, box, e -> e.isAlive() && !e.isSpectator()
                && !(e instanceof PlayerEntity p && (p.isCreative()))
                && e.squaredDistanceTo(x, y, z) <= r2)) {
            e.timeUntilRegen = 0;
            e.damage(world, world.getDamageSources().lightningBolt(), damage);
            if (launch > 0) {
                e.setVelocity(e.getVelocity().x, launch, e.getVelocity().z);
                if (e instanceof ServerPlayerEntity sp) sp.networkHandler.sendPacket(new EntityVelocityUpdateS2CPacket(sp));
            }
        }
    }

    // ---------------------------------------------------------------- TNT minecarts

    private void dropCart(double x, double z, double speed, int stackIndex) {
        Entity cart = EntityType.TNT_MINECART.create(world, SpawnReason.TRIGGERED);
        if (cart == null) return;
        cart.refreshPositionAfterTeleport(x, c.y + DROP_HEIGHT + stackIndex, z);
        cart.setVelocity(0, speed, 0);
        track(cart);
    }

    private void cartRing(int ring) {
        double r = ring * NUKE_RING_STEP;
        int n = pointsOnRing(ring, r, NUKE_SPACING);
        for (int i = 0; i < n; i++) {
            double a = 2 * Math.PI * i / n;
            dropCart(c.x + Math.cos(a) * r, c.z + Math.sin(a) * r, -2.0, 0);
        }
        StrikeFx.sound(world, new Vec3d(c.x, c.y + 10, c.z), SoundEvents.ENTITY_TNT_PRIMED, 6f, 0.6f + ring * 0.08f);
    }
}
