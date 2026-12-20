package com.fracturesmp.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.Perspective;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;

/**
 * Smooth cutscene camera, played entirely on this client (the server only says what to film).
 * The camera is sampled every tick on an eased path and the game interpolates between ticks every frame,
 * so it glides instead of stepping. Shots that join up flow into each other; hard cuts dip through black.
 */
public final class CinemaCamera {
    private CinemaCamera() {}

    record Shot(Vec3d from, Vec3d to, Vec3d look, int len, String text, boolean joinPrev, boolean joinNext) {}

    static final int FADE = 6;
    private static final List<Shot> shots = new ArrayList<>();
    private static int time = 0, total = 0;
    private static ArmorStandEntity cam;
    private static Perspective savedPerspective;
    static boolean active = false;

    // ------------------------------------------------------------------ start / stop

    static void play(String json) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null || mc.player == null) return;
        JsonObject o = JsonParser.parseString(json).getAsJsonObject();
        List<Shot> raw = new ArrayList<>();
        JsonArray arr = o.getAsJsonArray("shots");
        Vec3d[][] pts = new Vec3d[arr.size()][];
        for (int i = 0; i < arr.size(); i++) {
            JsonObject s = arr.get(i).getAsJsonObject();
            pts[i] = new Vec3d[]{vec(s.getAsJsonArray("from")), vec(s.getAsJsonArray("to")), vec(s.getAsJsonArray("look"))};
        }
        shots.clear();
        total = 0;
        for (int i = 0; i < arr.size(); i++) {
            JsonObject s = arr.get(i).getAsJsonObject();
            boolean joinPrev = i > 0 && pts[i - 1][1].squaredDistanceTo(pts[i][0]) < 2.25;
            boolean joinNext = i + 1 < arr.size() && pts[i][1].squaredDistanceTo(pts[i + 1][0]) < 2.25;
            int len = s.get("ticks").getAsInt() + 1;
            shots.add(new Shot(pts[i][0], pts[i][1], pts[i][2], len, s.has("text") ? s.get("text").getAsString() : "", joinPrev, joinNext));
            total += len;
        }
        if (shots.isEmpty()) return;
        time = o.has("offset") ? o.get("offset").getAsInt() : 0;
        if (cam == null || cam.getEntityWorld() != mc.world) {
            cam = new ArmorStandEntity(EntityType.ARMOR_STAND, mc.world);
            cam.setInvisible(true);
            cam.setNoGravity(true);
        }
        if (!active) savedPerspective = mc.options.getPerspective();
        mc.options.setPerspective(Perspective.FIRST_PERSON);
        active = true;
        place(time, time + 1);
        mc.setCameraEntity(cam);
    }

    static void stop() {
        if (!active) return;
        active = false;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player != null) mc.setCameraEntity(mc.player);
        if (savedPerspective != null) mc.options.setPerspective(savedPerspective);
        savedPerspective = null;
    }

    static void tick(MinecraftClient mc) {
        if (!active) return;
        if (mc.world == null || mc.player == null || cam == null) {
            stop();
            return;
        }
        time++;
        if (time >= total + 10) { // the server normally ends it first
            stop();
            return;
        }
        place(time, time + 1);
        if (mc.getCameraEntity() != cam) mc.setCameraEntity(cam);
    }

    // ------------------------------------------------------------------ the path

    private static Vec3d vec(JsonArray a) {
        return new Vec3d(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble());
    }

    /** Index of the shot playing at global tick t, and the tick inside it. */
    private static int[] at(int t) {
        int start = 0;
        for (int i = 0; i < shots.size(); i++) {
            Shot s = shots.get(i);
            if (t < start + s.len() || i == shots.size() - 1) return new int[]{i, Math.min(t - start, s.len() - 1)};
            start += s.len();
        }
        return new int[]{0, 0};
    }

    /** The shot playing at (fractional) time t, and the exact time inside it. */
    private static double[] atD(double t) {
        int start = 0;
        for (int i = 0; i < shots.size(); i++) {
            Shot s = shots.get(i);
            if (t < start + s.len() || i == shots.size() - 1) return new double[]{i, MathHelper.clamp(t - start, 0, s.len() - 1)};
            start += s.len();
        }
        return new double[]{0, 0};
    }

    private static double ease(double u, boolean in, boolean out) {
        u = MathHelper.clamp(u, 0, 1);
        if (in && out) return u * u * u * (u * (u * 6 - 15) + 10);      // smootherstep: soft start and stop
        if (in) return 1 - Math.cos(u * Math.PI / 2);                    // soft start, keeps its speed into the next shot
        if (out) return Math.sin(u * Math.PI / 2);                       // arrives with speed, settles at the end
        return u;
    }

    /** Camera position and look point at global time t, exact to the frame (with a faint handheld drift). */
    private static Vec3d[] sample(double t) {
        double[] a = atD(t);
        int i = (int) a[0];
        Shot s = shots.get(i);
        double u = s.len() <= 1 ? 1 : a[1] / (s.len() - 1);
        double e = ease(u, !s.joinPrev(), !s.joinNext());
        Vec3d pos = s.from().lerp(s.to(), e);
        Vec3d look = s.look();
        if (s.joinPrev()) look = shots.get(i - 1).look().lerp(s.look(), ease(u, true, true));
        double d = t * 0.05;
        pos = pos.add(Math.sin(d * 1.3) * 0.05, Math.sin(d * 0.9) * 0.035, Math.cos(d * 1.1) * 0.05);
        return new Vec3d[]{pos, look};
    }

    /** Armor stand eye height: the camera sits this far above the path point, as it always has. */
    private static final double EYE = 1.7775;

    /**
     * For the camera mixin: where the camera is this very frame, and its yaw/pitch. Worked out per frame from the path
     * itself instead of blending two ticks, so it never steps, never lags behind, and never spins at the yaw seam.
     */
    public static double[] frame() {
        if (!active || shots.isEmpty()) return null;
        MinecraftClient mc = MinecraftClient.getInstance();
        float delta = mc.getRenderTickCounter().getTickProgress(true);
        Vec3d[] p = sample(Math.min(time + delta, total - 1));
        float[] r = angles(p[0], p[1]);
        return new double[]{p[0].x, p[0].y + EYE, p[0].z, r[0], r[1]};
    }

    private static void place(int t0, int t1) {
        Vec3d[] a = sample(t0), b = sample(t1);
        float[] ra = angles(a[0], a[1]), rb = angles(b[0], b[1]);
        // a cut: don't let the game interpolate across it
        if (a[0].squaredDistanceTo(b[0]) > 9) {
            a = b;
            ra = rb;
        }
        rb[0] = ra[0] + MathHelper.wrapDegrees(rb[0] - ra[0]); // never spin the long way round at the yaw seam
        setPrev(a[0], ra);
        cam.setPosition(b[0].x, b[0].y, b[0].z);
        cam.setYaw(rb[0]);
        cam.setPitch(rb[1]);
        cam.setHeadYaw(rb[0]);
    }

    private static void setPrev(Vec3d p, float[] r) {
        cam.lastX = p.x;
        cam.lastY = p.y;
        cam.lastZ = p.z;
        cam.lastRenderX = p.x;
        cam.lastRenderY = p.y;
        cam.lastRenderZ = p.z;
        cam.lastYaw = r[0];
        cam.lastPitch = r[1];
        cam.lastHeadYaw = r[0];
    }

    private static float[] angles(Vec3d pos, Vec3d look) {
        Vec3d d = look.subtract(pos);
        float yaw = (float) (MathHelper.atan2(d.z, d.x) * 57.2957795) - 90f;
        float pitch = (float) -(MathHelper.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)) * 57.2957795);
        return new float[]{yaw, pitch};
    }

    // ------------------------------------------------------------------ for the overlay

    /** Current subtitle, its opacity (fades in and out with its shot), and how black the screen is (cuts, start, end). */
    static String subtitle() {
        return active ? shots.get(at(time)[0]).text() : "";
    }

    static float subtitleAlpha(float delta) {
        if (!active) return 0f;
        int[] a = at(time);
        Shot s = shots.get(a[0]);
        float lt = a[1] + delta;
        return MathHelper.clamp(Math.min((lt - 4) / 10f, (s.len() - lt) / 8f), 0f, 1f);
    }

    static float black(float delta) {
        if (!active) return 0f;
        float t = time + delta;
        float k = 0f;
        k = Math.max(k, 1f - t / 10f);                        // fade in from black
        k = Math.max(k, 1f - (total - t) / 8f);               // fade out at the end
        int start = 0;
        for (int i = 0; i < shots.size() - 1; i++) {          // dip to black on hard cuts
            start += shots.get(i).len();
            if (shots.get(i).joinNext()) continue;
            k = Math.max(k, 1f - Math.abs(t - start) / FADE);
        }
        return MathHelper.clamp(k, 0f, 1f);
    }
}
