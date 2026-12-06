package com.fracturesmp.story;

import com.fracturesmp.FractureMod;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Loads the story script (arcs, characters, endings, lore) bundled inside the mod jar. */
public final class StoryData {
    private static final String ROOT = "/data/fracture/story/";
    public static final int ARC_COUNT = 13;

    private static final List<JsonObject> ARCS = new ArrayList<>();
    private static final List<Map<String, Integer>> LABELS = new ArrayList<>();
    private static JsonObject characters = new JsonObject();
    private static JsonObject endings = new JsonObject();
    private static JsonObject lore = new JsonObject();
    private static JsonArray recaps = new JsonArray();

    private StoryData() {}

    public static void load() {
        ARCS.clear();
        LABELS.clear();
        for (int i = 1; i <= ARC_COUNT; i++) {
            JsonObject arc = read(String.format("arcs/arc%02d.json", i));
            if (arc == null) {
                FractureMod.LOG.error("Missing story file for arc {}", i);
                arc = new JsonObject();
                arc.add("steps", new JsonArray());
            }
            ARCS.add(arc);
            Map<String, Integer> labels = new HashMap<>();
            JsonArray steps = Json.arr(arc, "steps");
            for (int s = 0; s < steps.size(); s++) {
                JsonObject step = steps.get(s).getAsJsonObject();
                if ("label".equals(Json.str(step, "type", ""))) labels.put(Json.str(step, "name", ""), s);
            }
            LABELS.add(labels);
        }
        JsonObject c = read("characters.json");
        if (c != null) characters = c;
        JsonObject e = read("endings.json");
        if (e != null) endings = e;
        JsonObject l = read("lore.json");
        if (l != null) lore = l;
        JsonObject r = read("recaps.json");
        if (r != null) recaps = Json.arr(r, "recaps");
    }

    private static JsonObject read(String path) {
        try (InputStream in = StoryData.class.getResourceAsStream(ROOT + path)) {
            if (in == null) return null;
            JsonElement el = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            return el.getAsJsonObject();
        } catch (Exception ex) {
            FractureMod.LOG.error("Could not read story file {}", path, ex);
            return null;
        }
    }

    public static int arcCount() {
        return ARCS.size();
    }

    public static JsonObject arc(int arc) {
        return ARCS.get(arc - 1);
    }

    public static JsonArray steps(int arc) {
        return Json.arr(arc(arc), "steps");
    }

    public static int label(int arc, String name) {
        Integer idx = LABELS.get(arc - 1).get(name);
        if (idx == null) {
            FractureMod.LOG.error("Arc {} has no label '{}'", arc, name);
            return Integer.MAX_VALUE / 2;
        }
        return idx;
    }

    public static JsonObject character(String id) {
        return characters.has(id) ? characters.getAsJsonObject(id) : null;
    }

    public static JsonObject ending(String id) {
        return endings.has(id) ? endings.getAsJsonObject(id) : null;
    }

    public static JsonObject characters() {
        return characters;
    }

    public static JsonObject lore() {
        return lore;
    }

    public static JsonObject endings() {
        return endings;
    }

    public static JsonArray recaps() {
        return recaps;
    }

    public static String[] lorePage(int page) {
        return Json.lines(lore, String.valueOf(page));
    }
}
