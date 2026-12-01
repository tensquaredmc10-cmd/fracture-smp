package com.fracturesmp.story;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** New Game+: every finished or fallen run is remembered across worlds. */
public final class Echo {
    private Echo() {}

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("fracture_echo.json");
    }

    public static JsonObject load() {
        try {
            if (Files.exists(file())) return GSON.fromJson(Files.readString(file(), StandardCharsets.UTF_8), JsonObject.class);
        } catch (Exception ignored) {
        }
        return new JsonObject();
    }

    public static void record(StoryState s) {
        JsonObject o = load();
        o.addProperty("runs", Json.num(o, "runs", 0) + 1);
        o.addProperty("bestArc", Math.max(Json.num(o, "bestArc", 0), s.arc));
        o.addProperty("lastEnding", s.ending);
        JsonObject seen = o.has("endings") ? o.getAsJsonObject("endings") : new JsonObject();
        seen.addProperty(s.ending, true);
        o.add("endings", seen);
        try {
            Files.writeString(file(), GSON.toJson(o), StandardCharsets.UTF_8);
        } catch (Exception ignored) {
        }
    }
}
