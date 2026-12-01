package com.fracturesmp.story;

/**
 * Tiny condition language used by the story script.
 * Examples: "flag:joined_hexel", "!flag:x", "alive:ivy", "dead:orrin", "trust:ivy<-20", "fear>=40",
 * "pages>=13", "keys>=5", "named_kills==0", "alivecount:draxis,sola,corr>=2".
 * Combine with && and || (&& binds tighter, no brackets).
 */
public final class Conditions {
    private Conditions() {}

    public static boolean test(StoryState s, String cond) {
        if (cond == null || cond.isBlank() || cond.equals("true")) return true;
        for (String any : cond.split("\\|\\|")) {
            boolean all = true;
            for (String part : any.split("&&")) {
                if (!atom(s, part.trim())) {
                    all = false;
                    break;
                }
            }
            if (all) return true;
        }
        return false;
    }

    private static boolean atom(StoryState s, String c) {
        if (c.startsWith("!")) return !atom(s, c.substring(1).trim());
        if (c.startsWith("flag:")) return s.flags.contains(c.substring(5));
        if (c.startsWith("alive:")) return s.alive(c.substring(6));
        if (c.startsWith("dead:")) return !s.alive(c.substring(5));
        String[] ops = {">=", "<=", "==", "!=", ">", "<"};
        for (String op : ops) {
            int i = c.indexOf(op);
            if (i > 0) {
                String left = c.substring(0, i).trim();
                int right = Integer.parseInt(c.substring(i + op.length()).trim());
                return compare(value(s, left), op, right);
            }
        }
        return false;
    }

    private static int value(StoryState s, String key) {
        if (key.startsWith("trust:")) return s.trust(key.substring(6));
        if (key.startsWith("alivecount:")) {
            int n = 0;
            for (String who : key.substring(11).split(",")) if (s.alive(who.trim())) n++;
            return n;
        }
        return switch (key) {
            case "fear" -> s.fear;
            case "renown" -> s.renown;
            case "crown" -> s.crown;
            case "named_kills" -> s.namedKills;
            case "pages" -> s.count("page_");
            case "keys" -> s.count("key_");
            case "secrets" -> s.count("secret_");
            case "arc" -> s.arc;
            default -> 0;
        };
    }

    private static boolean compare(int a, String op, int b) {
        return switch (op) {
            case ">=" -> a >= b;
            case "<=" -> a <= b;
            case "==" -> a == b;
            case "!=" -> a != b;
            case ">" -> a > b;
            case "<" -> a < b;
            default -> false;
        };
    }
}
