package com.fracturesmp.story;

import com.google.gson.JsonObject;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/** Character lookups: display name, skin and colour come from characters.json. */
public final class Characters {
    private Characters() {}

    public static String name(String id) {
        JsonObject c = StoryData.character(id);
        return c == null ? id : Json.str(c, "name", id);
    }

    public static String skin(String id) {
        JsonObject c = StoryData.character(id);
        return c == null ? "steve" : Json.str(c, "skin", "steve");
    }

    public static Formatting color(String id) {
        JsonObject c = StoryData.character(id);
        Formatting f = c == null ? null : Formatting.byName(Json.str(c, "color", "white"));
        return f == null ? Formatting.WHITE : f;
    }

    /** Generic characters (guards, raiders) can be spawned many times and never count as named deaths. */
    public static boolean generic(String id) {
        JsonObject c = StoryData.character(id);
        return c == null || Json.bool(c, "generic", false);
    }

    public static MutableText styledName(String id) {
        return Text.literal(name(id)).formatted(color(id));
    }
}
