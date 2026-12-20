package com.fracturesmp.story;

import com.fracturesmp.entity.ModEntities;
import com.fracturesmp.net.CinemaPayload;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Cutscenes: every player's view moves to an invisible camera that glides between shots
 * (smooth ease in/out, always looking at a point), with black letterbox bars and subtitles.
 * Players are frozen and can't be hurt while it plays.
 */
public final class Cinema {
    private Cinema() {}

    record Shot(Vec3d from, Vec3d to, Vec3d look, int ticks, String text) {}

    private static List<Shot> shots = null;
    private static String path = "";
    private static int elapsed = 0;
    private static int shot = 0, t = 0;
    private static ArmorStandEntity cam = null;
    private static final Map<UUID, Vec3d> held = new HashMap<>();

    /** Things to do when the current cutscene ends (e.g. an ending's title card after its last shot). */
    private static final List<Runnable> after = new ArrayList<>();

    public static void after(Runnable r) {
        if (shots == null) r.run();
        else after.add(r);
    }

    public static boolean playing() {
        return shots != null;
    }

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(Cinema::tick);
    }

    /** Build the shots of a "cutscene" story step and start it. */
    public static void start(MinecraftServer server, ServerWorld w, StoryState s, ServerPlayerEntity hero, JsonObject step) {
        List<Shot> list = new ArrayList<>();
        for (JsonElement e : Json.arr(step, "shots")) {
            JsonObject o = e.getAsJsonObject();
            String place = Json.str(o, "place", "");
            BlockPos base = !place.isEmpty() && s.places.containsKey(place) ? s.places.get(place) : hero.getBlockPos();
            Vec3d b = Vec3d.ofBottomCenter(base);
            int[] f = Json.ints(o, "from", 8, 6, 8), to = Json.ints(o, "to", f[0], f[1], f[2]), look = Json.ints(o, "look", 0, 1, 0);
            list.add(new Shot(b.add(f[0], f[1], f[2]), b.add(to[0], to[1], to[2]), b.add(look[0], look[1], look[2]),
                    Math.max(20, Json.num(o, "ticks", 80)), Json.str(o, "text", "")));
        }
        if (list.isEmpty()) return;
        stop(server);
        shots = list;
        shot = 0;
        t = 0;
        elapsed = 0;
        path = pathJson(list);
        cam = new ArmorStandEntity(ModEntities.CAMERA, w);
        cam.setInvisible(true);
        cam.setNoGravity(true);
        cam.setInvulnerable(true);
        cam.setSilent(true);
        cam.noClip = true;
        Shot first = list.get(0);
        place(first.from(), first.look());
        w.spawnEntity(cam);
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            held.put(p.getUuid(), p.getEntityPos());
            p.setInvulnerable(true);
            p.setCameraEntity(cam); // keeps the chunks around the shot loaded for this player
            ServerPlayNetworking.send(p, new CinemaPayload(2, path));
        }
    }

    /** The whole camera path, sent once: each client flies it smoothly on its own. */
    private static String pathJson(List<Shot> list) {
        JsonObject o = new JsonObject();
        o.addProperty("offset", 0);
        com.google.gson.JsonArray arr = new com.google.gson.JsonArray();
        for (Shot sh : list) {
            JsonObject s = new JsonObject();
            s.add("from", vec(sh.from()));
            s.add("to", vec(sh.to()));
            s.add("look", vec(sh.look()));
            s.addProperty("ticks", sh.ticks());
            s.addProperty("text", sh.text());
            arr.add(s);
        }
        o.add("shots", arr);
        return o.toString();
    }

    private static com.google.gson.JsonArray vec(Vec3d v) {
        com.google.gson.JsonArray a = new com.google.gson.JsonArray();
        a.add(v.x);
        a.add(v.y);
        a.add(v.z);
        return a;
    }

    private static void place(Vec3d pos, Vec3d look) {
        Vec3d d = look.subtract(pos);
        float yaw = (float) (MathHelper.atan2(d.z, d.x) * 57.2957795) - 90f;
        float pitch = (float) -(MathHelper.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)) * 57.2957795);
        cam.refreshPositionAndAngles(pos.x, pos.y, pos.z, yaw, pitch);
        cam.setHeadYaw(yaw);
        cam.setBodyYaw(yaw);
    }

    private static void tick(MinecraftServer server) {
        if (shots == null) return;
        if (cam == null || cam.isRemoved()) {
            stop(server);
            return;
        }
        Shot sh = shots.get(shot);
        double u = t / (double) sh.ticks();
        u = u * u * (3 - 2 * u); // ease in and out
        place(sh.from().lerp(sh.to(), u), sh.look());
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            Vec3d hold = held.get(p.getUuid());
            if (hold == null) {
                held.put(p.getUuid(), p.getEntityPos());
                p.setInvulnerable(true);
                p.setCameraEntity(cam);
                ServerPlayNetworking.send(p, new CinemaPayload(2, path.replaceFirst("\"offset\":0", "\"offset\":" + elapsed)));
                continue;
            }
            if (p.getCameraEntity() != cam) p.setCameraEntity(cam);
            p.setVelocity(Vec3d.ZERO);
            if (p.getEntityPos().squaredDistanceTo(hold) > 0.25) p.requestTeleport(hold.x, hold.y, hold.z);
        }
        elapsed++;
        if (++t > sh.ticks()) {
            t = 0;
            if (++shot >= shots.size()) stop(server);
        }
    }

    /** End the cutscene: views back to the players, bars away. */
    public static void stop(MinecraftServer server) {
        if (shots == null && cam == null) return;
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            p.setCameraEntity(p);
            if (held.containsKey(p.getUuid())) p.setInvulnerable(false);
            ServerPlayNetworking.send(p, new CinemaPayload(0, ""));
        }
        held.clear();
        if (cam != null) cam.discard();
        cam = null;
        shots = null;
        List<Runnable> todo = new ArrayList<>(after);
        after.clear();
        for (Runnable r : todo) r.run();
    }
}
