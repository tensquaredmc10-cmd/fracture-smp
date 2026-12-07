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
 * Fighters talk in chat like players: they answer what you type (English or Thai),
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

    /** What a message means: the strongest intent, plus whether it's a monologue, aimed at someone, or a question. */
    public record Read(String intent, int strength, boolean monologue, boolean toYou, boolean toAll, boolean question, String topic) {}

    // intent, weight, english phrases (|), thai phrases (|). Longer phrases weigh more.
    private static final Object[][] SIGNALS = {
            {"beg", 3, "please|pls|plz|mercy|spare me|i give up|i surrender|surrender|don't kill|dont kill|do not kill|truce|let me go|let me live|i'm sorry|im sorry|sorry", "ขอร้อง|อย่าฆ่า|ยอมแพ้|ไว้ชีวิต|สงบศึก|ขอโทษ|ปล่อยไป|พอแล้ว"},
            {"beg", 1, "stop|peace|wait", "หยุด|ยอม|เดี๋ยว"},
            {"help", 3, "help|save me|backup|need help|assist|cover me|heal me", "ช่วยด้วย|ช่วยหน่อย|ช่วย"},
            {"insult", 2, "noob|trash|ez|garbage|idiot|stupid|dumb|loser|skill issue|dog water|washed|you suck|u suck|bad at|so bad|clown|bozo|cry about it|cope", "กาก|กระจอก|โง่|ควาย|ห่วย|ขยะ|อ่อน|เกรียน|ไก่|ปัญญาอ่อน|โนบ"},
            {"insult", 1, "easy|bad|bot|weak|cry|lol bad", "ง่าย|บอท"},
            {"threat", 3, "i'll kill|ill kill|i will kill|you're dead|youre dead|ur dead|1v1|fight me|come here|i'm coming for|im coming for|you're next|youre next|watch your back", "จะฆ่า|ตายแน่|มาสู้|สู้กัน|วันวี|ตัวต่อตัว|มานี่|หนีไปไหน|เจอกันแน่"},
            {"threat", 1, "die|kill you|dead", "ฆ่า|ตาย"},
            {"gg", 3, "gg|good game|well played|wp|ggs", "จีจี|เกมดี"},
            {"thanks", 3, "thanks|thank you|thx|ty|tysm", "ขอบคุณ|ขอบใจ|แต๊งกิ้ว"},
            {"compliment", 2, "nice|good job|gj|wow|sick|insane|goat|respect|cracked|cool|not bad|well done|you're good|youre good|clean", "เก่ง|เทพ|โหด|สุดยอด|เจ๋ง|ดีมาก|โปร"},
            {"laugh", 2, "lol|lmao|lmfao|haha|hahaha|xd|555|rofl", "555|ฮ่า|ขำ"},
            {"who", 3, "who are you|your name|who r u|who is this|what's your name|whats your name", "เป็นใคร|ชื่ออะไร|ใครวะ"},
            {"bye", 2, "bye|cya|see ya|gtg|goodbye|i'm out|im out", "บาย|ลาก่อน|ไปละ|ไปก่อน"},
            {"greet", 2, "hi|hello|hey|yo|sup|wassup|hii|hiya|howdy|good morning", "สวัสดี|หวัดดี|ดีจ้า|ดีครับ|ดีค่ะ|ฮัลโหล|โย่"},
    };
    private static final String[][] TOPICS = {
            {"army", "army|armies|all of you|all of them|squad|team up|teamed|outnumbered|1v5|1v10|whole crew|entire", "กองทัพ|รุม|พวกนาย|ทั้งกลุ่ม"},
            {"lag", "lag|laggy|ping|lagging", "แลค|ปิง"},
            {"hacks", "hack|hacks|hacker|cheat|cheater|cheating|aimbot", "โปร|โกง|แฮก"},
            {"gear", "netherite|diamond|armor|armour|enchant|gear|sword", "เกราะ|เพชร|เนเธอไรต์|ดาบ|ของ"},
    };
    private static final String YOU = "you|u|ya|your|ur|you're|youre|yourself";
    private static final String ALL = "everyone|everybody|guys|y'all|yall|all of you|you all|chat";
    private static final String YOU_TH = "นาย|แก|มึง|เธอ|คุณ|เอ็ง|ตัวเอง";
    private static final String ALL_TH = "ทุกคน|พวกนาย|พวกแก|พวกมึง|พวกเธอ";
    private static final String Q_TH = "อะไร|ทำไม|ยังไง|ที่ไหน|ไหม|มั้ย|หรอ|เหรอ|ใคร|เมื่อไหร่|กี่|ป่ะ|ปะ";

    static String norm(String raw) {
        return " " + raw.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}' ]", " ").replaceAll("\\s+", " ").trim() + " ";
    }

    private static boolean has(String norm, String raw, String en, String th) {
        for (String k : en.split("\\|")) if (!k.isEmpty() && norm.contains(" " + k + " ")) return true;
        if (th != null) for (String k : th.split("\\|")) if (!k.isEmpty() && raw.contains(k)) return true;
        return false;
    }

    public static Read read(String raw) {
        String t = norm(raw);
        boolean th = thai(raw);
        int words = t.trim().isEmpty() ? 0 : t.trim().split(" ").length;
        Map<String, Integer> score = new HashMap<>();
        for (Object[] sig : SIGNALS) {
            String in = (String) sig[0];
            int w = (int) sig[1];
            for (String k : ((String) sig[2]).split("\\|"))
                if (t.contains(" " + k + " ")) score.merge(in, w + (k.contains(" ") ? 1 : 0), Integer::sum);
            for (String k : ((String) sig[3]).split("\\|"))
                if (raw.contains(k)) score.merge(in, w + (k.length() > 3 ? 1 : 0), Integer::sum);
        }
        // "don't kill me" is begging, not a threat
        if (score.containsKey("beg") && score.containsKey("threat") && (t.contains(" don't kill ") || t.contains(" dont kill ") || raw.contains("อย่าฆ่า"))) score.remove("threat");
        boolean question = raw.trim().endsWith("?") || t.startsWith(" what ") || t.startsWith(" why ") || t.startsWith(" how ") || t.startsWith(" where ")
                || t.startsWith(" who ") || t.startsWith(" when ") || t.startsWith(" are you ") || t.startsWith(" do you ") || t.startsWith(" can you ") || has(" ", raw, "", Q_TH);
        boolean toAll = has(t, raw, ALL, ALL_TH);
        boolean toYou = toAll || has(t, raw, YOU, YOU_TH);
        boolean monologue = th ? raw.replace(" ", "").length() >= 30 : words >= 9;
        if (raw.contains("...") || raw.contains("…")) monologue |= words >= 5 || raw.length() >= 20;
        // a greeting only counts as one when the message is short or opens with it
        if (score.containsKey("greet") && (monologue || (words > 4 && !t.startsWith(" hi ") && !t.startsWith(" hey ") && !t.startsWith(" hello ") && !t.startsWith(" yo ")))) score.remove("greet");
        if (monologue && score.containsKey("greet")) score.remove("greet");
        String best = "none";
        int bestScore = 0;
        String[] order = {"beg", "help", "gg", "threat", "insult", "who", "thanks", "compliment", "bye", "laugh", "greet"};
        for (String in : order) {
            int s = score.getOrDefault(in, 0);
            if (s > bestScore) {
                best = in;
                bestScore = s;
            }
        }
        String topic = null;
        for (String[] tp : TOPICS) if (has(t, raw, tp[1], tp[2])) { topic = tp[0]; break; }
        // a long line only counts as a direct intent if that intent is strong
        if (monologue && bestScore < 3) {
            best = toYou ? "speech" : "narrate";
        } else if (best.equals("none")) {
            best = question ? "question" : topic != null && toYou ? "topic" : "default";
        }
        return new Read(best, bestScore, monologue, toYou, toAll, question, topic);
    }

    public static String intent(String raw) {
        return read(raw).intent();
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
        lines("speech", R, "big speech for someone about to lose|nice speech. still gonna lose|you talk too much|save it for your video|cool story|are you done?", "พูดเยอะจริง|พูดสวย แต่ยังแพ้|เก็บไว้พูดในคลิปเถอะ|เรื่องเยอะ|พูดจบยัง");
        lines("speech", N, "...that's deep|dang ok, poetic|bro's got a whole speech|ok that was kinda hard", "ลึกซึ้งมาก|โห มาเป็นกลอน|พูดซะซึ้งเลย|อันนี้เท่อะ");
        lines("speech", S, "...|...ok", "...|...โอเค");
        lines("narrate", R, "who are you talking to|bro is narrating", "คุยกับใครอยู่|พากย์อยู่หรอ");
        lines("narrate", N, "who are you talking to lol|is he narrating?", "คุยกับใครอะ 555|พากย์อยู่หรอ");
        lines("narrate", S, "...?", "...?");
        lines("question", R, "why would i tell you|figure it out|not my problem", "ทำไมต้องบอก|หาเองสิ|ไม่ใช่เรื่องของฉัน");
        lines("question", N, "idk|good question|no idea tbh|hmm not sure", "ไม่รู้|ถามดี|ไม่รู้เหมือนกัน|ไม่แน่ใจอะ");
        lines("question", S, "...idk", "...ไม่รู้");
        lines("topic_army", R, "you're just outnumbered|more of us than you|should've brought friends", "แค่นายสู้ไม่ไหวเอง|พวกเราเยอะกว่า|ไปหาเพื่อนมาดิ");
        lines("topic_army", N, "it's not an army, we're friends|we just roll together", "ไม่ใช่กองทัพ เพื่อนกัน|ก็มาด้วยกันอะ");
        lines("topic_army", S, "...wasn't my idea", "...ไม่ใช่ความคิดเรานะ");
        lines("topic_lag", R, "lag isn't real|excuses|blame your wifi", "แลคไม่มีจริง|ข้ออ้าง|โทษเน็ตเลย");
        lines("topic_lag", N, "yeah it's kinda laggy|rip ping", "แลคจริงอะ|ปิงพัง");
        lines("topic_lag", S, "...", "...");
        lines("topic_hacks", R, "it's called skill|clip it then|report me lol", "เรียกว่าฝีมือ|คลิปไว้ดิ|รีพอร์ตเลย 555");
        lines("topic_hacks", N, "no hacks i swear|i just got lucky", "ไม่ได้โปรนะ สาบาน|ฟลุ๊คเฉยๆ");
        lines("topic_hacks", S, "...no", "...เปล่า");
        lines("topic_gear", R, "nice gear. still bad|gear won't save you|that's all you got?", "ของดีนะ แต่ยังกาก|ของไม่ช่วยหรอก|มีแค่นี้หรอ");
        lines("topic_gear", N, "your gear's cool|where'd you get that?", "เกราะสวยนะ|ได้มาจากไหนอะ");
        lines("topic_gear", S, "...nice", "...สวยดี");
        lines("gg_early", R, "it's not over|gg? we're still fighting|gg when you're dead", "ยังไม่จบ|จีจีอะไร ยังสู้อยู่|จีจีตอนนายตายแล้ว");
        lines("gg_early", N, "not yet!|we're still going", "ยังไม่จบนะ!|ยังสู้อยู่เลย");
        lines("gg_early", S, "...not yet", "...ยัง");
        lines("beg_mock", R, "should've thought of that earlier|too late now|beg harder", "สายไปแล้ว|คิดได้ช้าไป|ขอให้ดังกว่านี้");
        lines("insult_repeat", R, "you said that already|new material please|that's all you've got?", "พูดซ้ำอีกละ|มีคำใหม่ไหม|ด่าได้แค่นี้หรอ");
        lines("insult_repeat", N, "ok you've made your point|alright, i get it", "เข้าใจแล้วๆ|โอเค รู้แล้ว");
        lines("insult_repeat", S, "...", "...");
        lines("compliment_suspicious", R, "now you're nice?|what do you want", "อ้าว ตอนนี้มาดีหรอ|ต้องการอะไร");
        lines("compliment_suspicious", N, "oh, so we're friends now?|thanks... i think", "อ้าว เป็นเพื่อนกันแล้วหรอ|ขอบใจ... มั้ง");
        lines("compliment_suspicious", S, "...sure", "...ก็ได้");
        lines("idle", N, "anyone got food|bored|nice day|what do we do now", "มีใครมีของกินไหม|เบื่อจัง|อากาศดีนะ|ทำอะไรกันดี");
        lines("idle", R, "so boring here|anyone wanna fight|this server is dead", "น่าเบื่อจัง|มีใครอยากสู้ไหม|เซิร์ฟเงียบจัง");
        lines("idle", S, "...", "...");
    }

    // ------------------------------------------------------------------ hearing

    /** The player typed something. Nearby fighters may answer and react, depending on what it means and what's going on. */
    public static void heard(ServerPlayerEntity p, String text, boolean spoken) {
        text = text == null ? "" : text.trim();
        if (text.isEmpty() || text.startsWith("/")) return;
        boolean th = false; // bots always answer in English (Thai is still understood)
        if (!Humanity.ENABLED) return;
        ServerWorld w = (ServerWorld) p.getEntityWorld();
        List<FighterEntity> near = w.getEntitiesByClass(FighterEntity.class, p.getBoundingBox().expand(32), f -> f.isAlive() && !f.charId.isEmpty());
        if (near.isEmpty()) return;
        near.sort((a, b) -> Double.compare(a.squaredDistanceTo(p), b.squaredDistanceTo(p)));
        Read r = read(text);
        // who is it aimed at? a name beats everything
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
        // the one you're fighting is the one "you" means
        FighterEntity enemy = null;
        for (FighterEntity f : near) if (f.getTarget() == p && f.hostile) { enemy = f; break; }
        boolean combat = enemy != null;
        String in = r.intent();
        FighterEntity first = named != null ? named : (r.toYou() && !r.toAll() && enemy != null ? enemy : near.get(0));

        switch (in) {
            case "narrate" -> { // talking to yourself: let it breathe. Very rarely someone notices.
                if (named == null) {
                    if (RND.nextDouble() < 0.06 && first.squaredDistanceTo(p) < 12 * 12) react(first, p, "narrate", th, 0, combat);
                    return;
                }
                in = "speech";
            }
            case "speech" -> { // a speech aimed at someone: the one it's aimed at answers, after a beat, or just stares
                if (RND.nextDouble() < (named != null ? 0.9 : 0.6)) react(first, p, "speech", th, 1, combat);
                else first.getLookControl().lookAt(p, 30f, 30f);
                return;
            }
            case "topic" -> in = "topic_" + r.topic();
            case "default" -> {
                if (named != null) in = "name";
                else if (r.toYou() && first.squaredDistanceTo(p) < 10 * 10 && RND.nextDouble() < 0.35) in = "default";
                else return; // people don't answer everything
            }
            default -> {
            }
        }
        List<FighterEntity> who = new ArrayList<>();
        who.add(first);
        int extra = r.toAll() || in.equals("gg") || in.equals("laugh") || in.equals("help") ? 2 : in.equals("greet") ? 1 : 0;
        for (FighterEntity f : near) {
            if (who.size() > extra) break;
            if (!who.contains(f)) who.add(f);
        }
        for (int i = 0; i < who.size(); i++) {
            if (i > 0 && RND.nextDouble() < 0.5) continue;
            react(who.get(i), p, in, th, i, combat);
        }
    }

    private static final Map<String, Integer> INSULTS = new HashMap<>();

    private static void react(FighterEntity f, ServerPlayerEntity p, String in, boolean th, int order, boolean combat) {
        Personality pe = Humanity.of(f);
        Mood mood = pe.mood;
        boolean enemy = f.hostile && !f.passive && f.shop.isEmpty();
        String key = f.getUuid() + ":" + p.getUuid();
        boolean botLow = f.getHealth() < f.getMaxHealth() * 0.3F;
        boolean youLow = p.getHealth() < 6F;
        switch (in) {
            case "beg" -> {
                if (enemy && Characters.generic(f.charId) && (mood == Mood.NICE || (mood == Mood.SHY && RND.nextBoolean()) || botLow)) {
                    f.human.mercy = 20 * 20;
                    if (f.getTarget() == p) f.setTarget(null);
                    f.getNavigation().stop();
                    if (mood == Mood.RUDE) mood = Mood.NICE; // a hurt bully takes the deal
                } else if (youLow && mood == Mood.RUDE) in = "beg_mock";
            }
            case "insult" -> {
                int n = INSULTS.merge(key, 1, Integer::sum);
                f.human.tilt++;
                if (n >= 3) in = "insult_repeat";
                else if (mood == Mood.RUDE) f.human.crouch = 14;
            }
            case "compliment" -> {
                if (INSULTS.getOrDefault(key, 0) >= 2) in = "compliment_suspicious";
                INSULTS.computeIfPresent(key, (k, v) -> Math.max(0, v - 1));
            }
            case "threat" -> {
                if (botLow) mood = Mood.SHY;
                if (enemy && (pe == Personality.CAUTIOUS || botLow) && Characters.generic(f.charId)) {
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
            case "gg" -> {
                if (combat && enemy && f.getTarget() == p) in = "gg_early";
                else if (mood != Mood.SHY) f.human.crouch = 10;
            }
            case "greet" -> {
                if (mood != Mood.SHY) f.human.crouch = 10;
            }
            default -> {
            }
        }
        say(f, pick(in, mood, th, f), (in.equals("speech") ? 45 : 20) + order * 25 + RND.nextInt(20));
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
