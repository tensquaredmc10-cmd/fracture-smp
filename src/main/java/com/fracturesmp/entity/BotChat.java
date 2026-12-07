package com.fracturesmp.entity;

import com.fracturesmp.entity.Humanity.Mood;
import com.fracturesmp.entity.Humanity.Personality;
import com.fracturesmp.story.Characters;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * Fighters talk in chat like players: they answer what you type or say out loud (English or Thai),
 * trash-talk, say gg, beg, rage about lag, and their words come with a typing delay and the odd typo.
 * What they hear also changes what they do: begging can buy you a truce, insults tilt them, "help" calls allies.
 */
public final class BotChat {
    private BotChat() {}

    private static final Random RND = new Random();
    private static final Map<UUID, Boolean> THAI = new HashMap<>();
    private record Pending(MinecraftServer server, long at, Runnable run) {}
    private static final List<Pending> QUEUE = new ArrayList<>();
    private static long tick = 0;
    private static long lastAny = 0;

    // ------------------------------------------------------------------ what was said

    private static final String[][] INTENTS = {
            // intent, english keywords (|-separated), thai keywords
            {"beg", "please|pls|plz|mercy|spare me|stop|i give up|i surrender|surrender|don't kill|dont kill|truce|peace|sorry", "ขอร้อง|อย่าฆ่า|ยอมแพ้|ยอม|พอแล้ว|หยุด|ไว้ชีวิต|สงบศึก|ขอโทษ"},
            {"help", "help|save me|backup|need help|assist", "ช่วยด้วย|ช่วยหน่อย|ช่วย"},
            {"insult", "noob|trash|ez|easy|garbage|idiot|stupid|dumb|loser|skill issue|dog water|washed|bad|cry|you suck|u suck|bot", "กาก|กระจอก|โง่|ควาย|ห่วย|ง่าย|ขยะ|อ่อน|บอท|เกรียน|ไก่|กระจอก"},
            {"threat", "i'll kill|ill kill|you're dead|youre dead|ur dead|1v1|fight me|come here|i'm coming|die", "ฆ่า|ตายแน่|มาสู้|สู้กัน|วันวี|ตัวต่อตัว|มานี่|หนีไปไหน|ตาย"},
            {"gg", "gg|good game|well played|wp", "จีจี|เกมดี"},
            {"thanks", "thanks|thank you|thx|ty", "ขอบคุณ|ขอบใจ|แต๊งกิ้ว"},
            {"compliment", "nice|good job|gj|wow|sick|insane|goat|respect|cracked|cool|good", "เก่ง|เทพ|โหด|สุดยอด|เจ๋ง|ดีมาก"},
            {"laugh", "lol|lmao|lmfao|haha|xd|555", "555|ฮ่า|ขำ"},
            {"who", "who are you|your name|who r u|who is this", "ใคร|ชื่ออะไร"},
            {"bye", "bye|cya|see ya|gtg|later", "บาย|ลาก่อน|ไปละ|ไปก่อน"},
            {"greet", "hi|hello|hey|yo|sup|wassup|hii|hiya", "สวัสดี|หวัดดี|ดีจ้า|ดีครับ|ดีค่ะ|ฮัลโหล|ไง"},
    };

    public static String intent(String raw) {
        String t = " " + raw.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}' ]", " ").replaceAll("\\s+", " ").trim() + " ";
        for (String[] in : INTENTS) {
            for (String k : in[1].split("\\|")) if (t.contains(" " + k + " ")) return in[0];
            for (String k : in[2].split("\\|")) if (raw.contains(k)) return in[0];
        }
        return "default";
    }

    static boolean thai(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '฀' && c <= '๿') return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ lines: [mood][en|th]

    private static final Map<String, String[][]> LINES = new HashMap<>();

    private static void lines(String key, Mood mood, String en, String th) {
        String[][] slot = LINES.computeIfAbsent(key, k -> new String[Mood.values().length * 2][]);
        slot[mood.ordinal() * 2] = en.split("\\|");
        slot[mood.ordinal() * 2 + 1] = th.split("\\|");
    }

    static {
        Mood N = Mood.NICE, R = Mood.RUDE, S = Mood.SHY;
        lines("greet", R, "yo|who invited you|sup|oh great, you|hi. bye.", "ไง|มาทำไม|เออ ไง|อ้าว มาอีกแล้ว");
        lines("greet", N, "hey!|yo whats up|hii|oh hey|sup", "หวัดดี!|ไง สบายดีไหม|ดีๆ|โย่");
        lines("greet", S, "...hi|oh. hey", "...หวัดดี|อ่ะ ไง");
        lines("insult", R, "says the guy losing|cope|keep talking|u mad?|ok and|type less fight more|ratio", "พูดเก่งจัง|ปากดีนะ|มาดิ ไม่ต้องพูด|เดี๋ยวก็รู้|โกรธหรอ|พิมพ์น้อยๆ ตีเยอะๆ");
        lines("insult", N, "damn ok|chill bro|why so mean|ok that hurt|bro what did i do", "ใจเย็นดิ|แรงไปนะ|ทำไมพูดงี้|เจ็บนะเนี่ย|ทำอะไรผิดอะ");
        lines("insult", S, "...|ok|whatever", "...|ก็ได้|แล้วแต่");
        lines("beg", R, "no|nah|should've thought of that earlier|beg harder|lmao no", "ไม่|ไม่ได้หรอก|ขอให้ดังกว่านี้|สายไปแล้ว|555 ไม่");
        lines("beg", N, "ok ok, truce|fine. i'll back off|alright, relax|ok i'll stop", "โอเค พักรบ|ได้ๆ ไม่ตีละ|ก็ได้ ใจเย็น|โอเค หยุดก็ได้");
        lines("beg", S, "fine|ok just go", "ก็ได้|ไปเถอะ");
        lines("threat", R, "come then|bet|1v1 me then|big words|i'm right here", "มาดิ|ได้เลย|พูดใหญ่นะ|อยู่นี่ มาเลย");
        lines("threat", N, "woah calm down|ok scary|can we not|bro relax", "เฮ้ย ใจเย็น|น่ากลัวจัง|ไม่เอาน่า|ใจเย็นก่อน");
        lines("threat", S, "nope|i'm out|not worth it", "ไม่เอาด้วย|ไปละ|ไม่คุ้ม");
        lines("gg", R, "gg ez|gg|ggs i guess|gg go next", "จีจี|จีจี ง่ายไป|จีจีๆ");
        lines("gg", N, "gg!|gg wp|ggs|gg that was close", "จีจี!|จีจี เล่นดี|จีจี เกือบไป");
        lines("gg", S, "gg", "จีจี");
        lines("help", R, "nobody's coming|lol help|help yourself", "ไม่มีใครมาช่วยหรอก|ช่วยตัวเองนะ");
        lines("help", N, "where?|uh, good luck|what happened", "ตรงไหน?|สู้ๆนะ|เกิดอะไรขึ้น");
        lines("help", S, "...where|i guess", "ตรงไหน|ก็ได้");
        lines("help_ally", N, "coming!|on my way|hold on!|omw", "มาแล้ว!|กำลังไป|รอแปป!|ไปละๆ");
        lines("laugh", R, "what's funny|laugh now|lol", "ขำอะไร|ขำไปก่อน|555");
        lines("laugh", N, "lol|lmao|haha", "555|5555|ฮ่าๆ");
        lines("laugh", S, "heh", "หึ");
        lines("compliment", R, "i know|obviously|finally someone gets it|thx i guess", "รู้แล้ว|แน่นอนอยู่แล้ว|ขอบใจ");
        lines("compliment", N, "thanks!|aw ty|you too!|ty ty", "ขอบคุณ!|ขอบใจนะ|นายก็เก่ง!|เขินเลย");
        lines("compliment", S, "oh. thanks", "อ่อ ขอบใจ");
        lines("who", R, "{name}. remember it|{name}, the one who's gonna beat you", "{name} จำไว้|{name} ไง คนที่จะชนะนาย");
        lines("who", N, "i'm {name}|{name}! nice to meet you", "เราชื่อ {name}|{name} ยินดีที่ได้รู้จัก");
        lines("who", S, "{name}", "{name}");
        lines("thanks", R, "yeah yeah|np", "เออๆ|ไม่เป็นไร");
        lines("thanks", N, "np!|anytime|no problem", "ไม่เป็นไร!|ได้เสมอ|สบายมาก");
        lines("thanks", S, "mhm", "อืม");
        lines("bye", R, "finally|cya never|running?", "ไปเลย|ไปซะ|หนีหรอ");
        lines("bye", N, "cya!|bye!|see ya later", "บาย!|ไว้เจอกัน|บายๆ");
        lines("bye", S, "bye", "บาย");
        lines("default", R, "?|what|huh|ok", "?|อะไร|หา?|อ่อ");
        lines("default", N, "?|huh|what do you mean|lol ok", "?|หา?|หมายถึงไง|อ่อ โอเค");
        lines("default", S, "?", "?");
        lines("name", R, "what|what do you want|yeah?", "อะไร|ต้องการอะไร|ว่า?");
        lines("name", N, "yeah?|hm?|that's me!", "ว่าไง?|หืม?|เรียกเราหรอ!");
        lines("name", S, "...yes?", "...ครับ?");
        // things they say on their own
        lines("kill", R, "ez|next|sit|gg ez|too easy", "ง่าย|คนต่อไป|นั่งไป|จีจี ง่ายไป");
        lines("kill", N, "gg|sorry lol|gg wp", "จีจี|โทษทีนะ 555|จีจี เล่นดี");
        lines("kill", S, "gg", "จีจี");
        lines("died", R, "lag|bro what|hacks|that was lag|ok whatever", "แลค|อะไรวะ|โปรแน่ๆ|แลคอะ|เออ ช่างมัน");
        lines("died", N, "gg|gg wp|damn gg", "จีจี|จีจี เก่งอะ|จีจีๆ");
        lines("died", S, "gg", "จีจี");
        lines("low", R, "bro|wait|ok ok", "เดี๋ยว|เฮ้ย|โอเคๆ");
        lines("low", N, "ouch|help|im low", "โอ๊ย|ช่วยด้วย|เลือดน้อยละ");
        lines("low", S, "nope|i'm out", "ไม่ไหวละ|ไปละ");
        lines("spot", R, "found you|there he is|oh you're here", "เจอละ|อยู่นี่เอง|อ้าว อยู่นี่");
        lines("spot", N, "oh hi|uh oh", "อ้าว|ซวยละ");
        lines("spot", S, "...", "...");
        lines("hurt", R, "lucky|ok that hurt|stop spamming", "ฟลุ๊ค|เจ็บนะ|สแปมจัง");
        lines("hurt", N, "ow|ouch|bro", "โอ๊ย|เจ็บ|เฮ้ย");
        lines("hurt", S, "ow", "โอ๊ย");
        lines("betrayed", R, "oh it's like that|really?|ok now you're dead", "อ๋อ งี้นี่เอง|จริงดิ?|เอาละ ตายแน่");
        lines("betrayed", N, "wow. really?|i trusted you|seriously??", "จริงดิ?|เชื่อใจแท้ๆ|เอาจริงดิ??");
        lines("betrayed", S, "knew it", "ว่าแล้ว");
        lines("idle", N, "anyone got food|bored|nice day|what do we do now", "มีใครมีของกินไหม|เบื่อจัง|อากาศดีนะ|ทำอะไรกันดี");
        lines("idle", R, "so boring here|anyone wanna fight|this server is dead", "น่าเบื่อจัง|มีใครอยากสู้ไหม|เซิร์ฟเงียบจัง");
        lines("idle", S, "...", "...");
    }

    // ------------------------------------------------------------------ hearing

    /** The player typed or said something. Nearby fighters may answer and react. */
    public static void heard(ServerPlayerEntity p, String text, boolean spoken) {
        text = text == null ? "" : text.trim();
        if (text.isEmpty()) return;
        MinecraftServer server = p.getEntityWorld().getServer();
        boolean th = thai(text);
        THAI.put(p.getUuid(), th);
        if (spoken) {
            server.getPlayerManager().broadcast(Text.literal("🎙 ").formatted(Formatting.DARK_GRAY)
                    .append(Text.literal("<" + p.getName().getString() + "> ").formatted(Formatting.GRAY))
                    .append(Text.literal(text).formatted(Formatting.GRAY, Formatting.ITALIC)), false);
        }
        if (!Humanity.ENABLED && !spoken) return;
        ServerWorld w = (ServerWorld) p.getEntityWorld();
        List<FighterEntity> near = w.getEntitiesByClass(FighterEntity.class, p.getBoundingBox().expand(spoken ? 20 : 32), f -> f.isAlive() && !f.charId.isEmpty());
        if (near.isEmpty()) return;
        near.sort((a, b) -> Double.compare(a.squaredDistanceTo(p), b.squaredDistanceTo(p)));
        String in = intent(text);
        // someone called by name answers first
        String lower = text.toLowerCase(Locale.ROOT);
        FighterEntity named = null;
        for (FighterEntity f : near) {
            String n = f.plainName().getString().toLowerCase(Locale.ROOT);
            String first = n.contains(" ") ? n.substring(n.lastIndexOf(' ') + 1) : n;
            if ((n.length() >= 3 && lower.contains(n)) || (first.length() >= 3 && lower.contains(first))) {
                named = f;
                break;
            }
        }
        List<FighterEntity> who = new ArrayList<>();
        if (named != null) who.add(named);
        for (FighterEntity f : near) {
            if (who.size() >= (in.equals("gg") || in.equals("greet") || in.equals("laugh") || in.equals("help") ? 3 : 1)) break;
            if (!who.contains(f)) who.add(f);
        }
        for (int i = 0; i < who.size(); i++) {
            FighterEntity f = who.get(i);
            if (i > 0 && RND.nextDouble() < 0.5) continue;
            react(f, p, f == named && in.equals("default") ? "name" : in, th, i);
        }
    }

    private static void react(FighterEntity f, ServerPlayerEntity p, String in, boolean th, int order) {
        Personality pe = Humanity.of(f);
        Mood mood = pe.mood;
        boolean enemy = f.hostile && !f.passive && f.shop.isEmpty();
        switch (in) {
            case "beg" -> {
                if (enemy && Characters.generic(f.charId) && (mood == Mood.NICE || (mood == Mood.SHY && RND.nextBoolean()))) {
                    f.human.mercy = 20 * 20;
                    if (f.getTarget() == p) f.setTarget(null);
                    f.getNavigation().stop();
                }
            }
            case "insult" -> {
                f.human.tilt++;
                if (mood == Mood.RUDE) f.human.crouch = 14;
            }
            case "threat" -> {
                if (enemy && pe == Personality.CAUTIOUS && Characters.generic(f.charId)) {
                    f.human.mercy = 20 * 10;
                    f.getNavigation().startMovingTo(f.getX() + (f.getX() - p.getX()) * 2, f.getY(), f.getZ() + (f.getZ() - p.getZ()) * 2, 1.3);
                }
            }
            case "help" -> {
                if (!f.hostile && !f.passive) {
                    f.getNavigation().startMovingTo(p, 1.3);
                    in = "help_ally";
                    mood = Mood.NICE;
                }
            }
            case "greet", "gg" -> {
                if (mood != Mood.SHY) f.human.crouch = 10;
            }
            default -> {
            }
        }
        if (in.equals("default") && RND.nextDouble() < 0.5) return; // people don't answer everything
        say(f, pick(in, mood, th, f), 20 + order * 25 + RND.nextInt(20));
    }

    // ------------------------------------------------------------------ talking on their own

    /** Something happened to a fighter; it may comment on it in chat. */
    public static void event(FighterEntity f, PlayerEntity about, String key, double chance) {
        if (RND.nextDouble() > chance || !Humanity.ENABLED) return;
        if (!(about instanceof ServerPlayerEntity sp)) return;
        if (f.getEntityWorld().getTime() - f.human.lastChat < 60) return;
        boolean th = THAI.getOrDefault(sp.getUuid(), false);
        say(f, pick(key, Humanity.of(f).mood, th, f), 8 + RND.nextInt(20));
    }

    private static String pick(String key, Mood mood, boolean th, FighterEntity f) {
        String[][] slot = LINES.get(key);
        if (slot == null) return null;
        String[] arr = slot[mood.ordinal() * 2 + (th ? 1 : 0)];
        if (arr == null) arr = slot[Mood.NICE.ordinal() * 2 + (th ? 1 : 0)];
        if (arr == null || arr.length == 0) return null;
        String line = arr[RND.nextInt(arr.length)];
        String name = f.plainName().getString();
        return line.replace("{name}", name.contains(" ") ? name.substring(name.lastIndexOf(' ') + 1) : name);
    }

    private static void say(FighterEntity f, String line, int delay) {
        if (line == null || line.isBlank() || line.equals("...") && RND.nextBoolean()) return;
        MinecraftServer server = f.getEntityWorld().getServer();
        if (server == null) return;
        f.human.lastChat = f.getEntityWorld().getTime();
        int typing = delay + line.length() * 2;
        String text = line;
        String fix = null;
        if (!thai(line) && line.length() > 4 && RND.nextDouble() < 0.12) { // a typo, sometimes corrected
            int i = 1 + RND.nextInt(line.length() - 2);
            char a = line.charAt(i), b = line.charAt(i + 1);
            if (Character.isLetter(a) && Character.isLetter(b) && a != b) {
                text = line.substring(0, i) + b + a + line.substring(i + 2);
                String[] words = line.split(" ");
                for (String wd : words) if (line.indexOf(wd) <= i && line.indexOf(wd) + wd.length() > i) fix = "*" + wd;
                if (RND.nextBoolean()) fix = null;
            }
        }
        final String out = text;
        final String correction = fix;
        long at = Math.max(tick + typing, lastAny + 25);
        lastAny = at;
        QUEUE.add(new Pending(server, at, () -> post(server, f, out)));
        if (correction != null) QUEUE.add(new Pending(server, at + 18, () -> post(server, f, correction)));
    }

    private static void post(MinecraftServer server, FighterEntity f, String line) {
        if (f.isRemoved() && !f.isDead()) return;
        server.getPlayerManager().broadcast(Text.translatable("chat.type.text", f.plainName(), Text.literal(line)), false);
    }

    // ------------------------------------------------------------------ wiring

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            tick++;
            if (QUEUE.isEmpty()) {
                if (tick % 200 == 0) idleTalk(server);
                return;
            }
            Iterator<Pending> it = QUEUE.iterator();
            List<Runnable> due = new ArrayList<>();
            while (it.hasNext()) {
                Pending p = it.next();
                if (p.at() <= tick) {
                    due.add(p.run());
                    it.remove();
                }
            }
            due.forEach(Runnable::run);
        });
        ServerMessageEvents.CHAT_MESSAGE.register((message, sender, params) -> heard(sender, message.getContent().getString(), false));
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof FighterEntity f && source.getAttacker() instanceof PlayerEntity p) event(f, p, "died", 0.45);
            if (source.getAttacker() instanceof FighterEntity f && entity instanceof LivingEntity) {
                PlayerEntity p = f.getEntityWorld().getClosestPlayer(f, 32);
                if (p != null) {
                    event(f, p, "kill", entity instanceof PlayerEntity ? 0.8 : 0.3);
                    if (Humanity.of(f).mood == Mood.RUDE) f.human.crouch = 16; // the crouch-spam over a kill
                }
            }
        });
    }

    private static void idleTalk(MinecraftServer server) {
        if (!Humanity.ENABLED || RND.nextInt(4) != 0) return;
        for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
            ServerWorld w = (ServerWorld) p.getEntityWorld();
            List<FighterEntity> near = w.getEntitiesByClass(FighterEntity.class, p.getBoundingBox().expand(16), f -> f.isAlive() && f.getTarget() == null && !f.hostile);
            if (near.isEmpty()) continue;
            FighterEntity f = near.get(RND.nextInt(near.size()));
            if (w.getTime() - f.human.lastChat < 20 * 120) continue;
            event(f, p, "idle", 1.0);
        }
    }
}
