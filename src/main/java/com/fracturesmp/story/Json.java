package com.fracturesmp.story;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/** Small helpers for reading story JSON safely. */
public final class Json {
    private Json() {}

    public static String str(JsonObject o, String key, String def) {
        return o != null && o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString() : def;
    }

    public static int num(JsonObject o, String key, int def) {
        return o != null && o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsInt() : def;
    }

    public static boolean bool(JsonObject o, String key, boolean def) {
        return o != null && o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsBoolean() : def;
    }

    public static JsonArray arr(JsonObject o, String key) {
        return o != null && o.has(key) && o.get(key).isJsonArray() ? o.getAsJsonArray(key) : new JsonArray();
    }

    public static int[] ints(JsonObject o, String key, int... def) {
        if (o == null || !o.has(key) || !o.get(key).isJsonArray()) return def;
        JsonArray a = o.getAsJsonArray(key);
        int[] out = new int[Math.max(def.length, a.size())];
        System.arraycopy(def, 0, out, 0, def.length);
        for (int i = 0; i < a.size(); i++) out[i] = a.get(i).getAsInt();
        return out;
    }

    /** Accepts a string or an array of strings. */
    public static String[] lines(JsonObject o, String key) {
        if (o == null || !o.has(key)) return new String[0];
        JsonElement e = o.get(key);
        if (e.isJsonPrimitive()) return new String[]{e.getAsString()};
        JsonArray a = e.getAsJsonArray();
        String[] out = new String[a.size()];
        for (int i = 0; i < a.size(); i++) out[i] = a.get(i).getAsString();
        return out;
    }
}
