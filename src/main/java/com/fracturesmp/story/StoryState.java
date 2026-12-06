package com.fracturesmp.story;

import com.fracturesmp.compat.NbtX;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.PersistentState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Everything the story remembers, saved with the world. Choices carry over through all 13 arcs. */
public class StoryState extends PersistentState {
    public static final com.mojang.serialization.Codec<StoryState> CODEC = NbtCompound.CODEC.xmap(n -> StoryState.fromNbt(n, null), st -> st.writeNbt(new NbtCompound(), null));
    public static final net.minecraft.world.PersistentStateType<StoryState> TYPE =
            new net.minecraft.world.PersistentStateType<>("fracture_story", StoryState::new, CODEC, net.minecraft.datafixer.DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

    public static StoryState get(MinecraftServer server) {
        return server.getOverworld().getPersistentStateManager().getOrCreate(TYPE);
    }

    // progress
    public boolean started;
    public boolean finished;
    public UUID hero;
    public BlockPos anchor = BlockPos.ORIGIN;
    public int arc = 1;
    public int step = 0;
    public boolean entered;
    public int timer;
    public String ending = "";

    // scores
    public final Map<String, Integer> trust = new HashMap<>();
    public int fear, renown, crown, namedKills;
    public final Set<String> flags = new HashSet<>();
    public final Set<String> dead = new HashSet<>();
    public final Map<String, Integer> habits = new HashMap<>();
    public final Map<String, Integer> meetings = new HashMap<>();

    // live world links
    public final Map<String, BlockPos> places = new HashMap<>();
    public final List<UUID> fightHostiles = new ArrayList<>();
    public final List<UUID> fightAllies = new ArrayList<>();
    public final Map<String, UUID> surrendered = new HashMap<>();
    public final Map<String, UUID> npcs = new HashMap<>();
    public final List<BlockPos> destroyTargets = new ArrayList<>();
    public final List<Secret> secrets = new ArrayList<>();
    public final List<Relay> relays = new ArrayList<>();
    public final Set<UUID> fallenPlayers = new HashSet<>();
    public final Map<UUID, Integer> rankPoints = new HashMap<>();
    public final Map<UUID, Integer> rankBest = new HashMap<>();
    public final Map<String, UUID> rescue = new HashMap<>();
    public int rescued;
    public final Set<String> regionsBuilt = new HashSet<>();
    public final Set<String> regionsQueued = new HashSet<>();
    public final Map<String, UUID> givers = new HashMap<>();
    public int battleSpawned, battleProgress;
    public UUID battleCommander;

    public static class Secret {
        public BlockPos pos;
        public String item;
        public String name;
        public List<String> ops = new ArrayList<>();
        public int arc;
        public String dim = "overworld";
    }

    public static class Relay {
        public UUID owner;
        public BlockPos pos;
    }

    // ---------- helpers ----------

    public int trust(String who) {
        return trust.getOrDefault(who, 0);
    }

    public void addTrust(String who, int delta) {
        trust.put(who, Math.max(-100, Math.min(100, trust(who) + delta)));
        markDirty();
    }

    public boolean alive(String who) {
        return !dead.contains(who);
    }

    public int count(String prefix) {
        int n = 0;
        for (String f : flags) if (f.startsWith(prefix)) n++;
        return n;
    }

    public void habit(String key) {
        habits.merge(key, 1, Integer::sum);
        markDirty();
    }

    public int habitCount(String key) {
        return habits.getOrDefault(key, 0);
    }

    /** Wipes the story so a new run can begin. */
    public void clear() {
        started = false;
        finished = false;
        hero = null;
        anchor = BlockPos.ORIGIN;
        arc = 1;
        step = 0;
        entered = false;
        timer = 0;
        ending = "";
        trust.clear();
        fear = renown = crown = namedKills = 0;
        flags.clear();
        dead.clear();
        habits.clear();
        meetings.clear();
        places.clear();
        fightHostiles.clear();
        fightAllies.clear();
        surrendered.clear();
        npcs.clear();
        destroyTargets.clear();
        secrets.clear();
        relays.clear();
        fallenPlayers.clear();
        rescue.clear();
        rescued = 0;
        regionsBuilt.clear();
        regionsQueued.clear();
        givers.clear();
        markDirty();
    }

    // ---------- saving ----------

        public NbtCompound writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup lookup) {
        nbt.putBoolean("started", started);
        nbt.putBoolean("finished", finished);
        if (hero != null) NbtX.putUuid(nbt, "hero", hero);
        nbt.putLong("anchor", anchor.asLong());
        nbt.putInt("arc", arc);
        NbtCompound rp = new NbtCompound();
        rankPoints.forEach((k, v) -> rp.putInt(k.toString(), v));
        nbt.put("rankPoints", rp);
        NbtCompound rb = new NbtCompound();
        rankBest.forEach((k, v) -> rb.putInt(k.toString(), v));
        nbt.put("rankBest", rb);
        nbt.putInt("step", step);
        nbt.putBoolean("entered", entered);
        nbt.putInt("timer", timer);
        nbt.putString("ending", ending);
        nbt.put("trust", writeIntMap(trust));
        nbt.putInt("fear", fear);
        nbt.putInt("renown", renown);
        nbt.putInt("crown", crown);
        nbt.putInt("namedKills", namedKills);
        nbt.put("flags", writeStrings(flags));
        nbt.put("dead", writeStrings(dead));
        nbt.put("habits", writeIntMap(habits));
        nbt.put("meetings", writeIntMap(meetings));
        NbtCompound placesNbt = new NbtCompound();
        places.forEach((k, v) -> placesNbt.putLong(k, v.asLong()));
        nbt.put("places", placesNbt);
        nbt.put("fightHostiles", writeUuids(fightHostiles));
        nbt.put("fightAllies", writeUuids(fightAllies));
        nbt.put("surrendered", writeUuidMap(surrendered));
        nbt.put("npcs", writeUuidMap(npcs));
        nbt.put("rescue", writeUuidMap(rescue));
        nbt.putInt("rescued", rescued);
        nbt.put("fallen", writeUuids(new ArrayList<>(fallenPlayers)));
        NbtList targets = new NbtList();
        for (BlockPos p : destroyTargets) {
            NbtCompound t = new NbtCompound();
            t.putLong("p", p.asLong());
            targets.add(t);
        }
        nbt.put("destroy", targets);
        NbtList sec = new NbtList();
        for (Secret s : secrets) {
            NbtCompound t = new NbtCompound();
            t.putLong("pos", s.pos.asLong());
            t.putString("item", s.item);
            t.putString("name", s.name);
            t.putInt("arc", s.arc);
            t.putString("dim", s.dim);
            t.put("ops", writeStrings(s.ops));
            sec.add(t);
        }
        nbt.put("secrets", sec);
        NbtList rel = new NbtList();
        for (Relay r : relays) {
            NbtCompound t = new NbtCompound();
            NbtX.putUuid(t, "owner", r.owner);
            t.putLong("pos", r.pos.asLong());
            rel.add(t);
        }
        nbt.put("relays", rel);
        nbt.put("regionsBuilt", writeStrings(regionsBuilt));
        nbt.put("regionsQueued", writeStrings(regionsQueued));
        nbt.put("givers", writeUuidMap(givers));
        nbt.putInt("battleSpawned", battleSpawned);
        nbt.putInt("battleProgress", battleProgress);
        if (battleCommander != null) NbtX.putUuid(nbt, "battleCommander", battleCommander);
        return nbt;
    }

    public static StoryState fromNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup lookup) {
        StoryState s = new StoryState();
        s.started = nbt.getBoolean("started", false);
        s.finished = nbt.getBoolean("finished", false);
        if (NbtX.hasUuid(nbt, "hero")) s.hero = NbtX.getUuid(nbt, "hero");
        s.anchor = BlockPos.fromLong(nbt.getLong("anchor", 0L));
        s.arc = Math.max(1, nbt.getInt("arc", 0));
        NbtCompound rp = nbt.getCompoundOrEmpty("rankPoints");
        for (String k : rp.getKeys()) s.rankPoints.put(UUID.fromString(k), rp.getInt(k, 0));
        NbtCompound rb = nbt.getCompoundOrEmpty("rankBest");
        for (String k : rb.getKeys()) s.rankBest.put(UUID.fromString(k), rb.getInt(k, 0));
        s.step = nbt.getInt("step", 0);
        s.entered = nbt.getBoolean("entered", false);
        s.timer = nbt.getInt("timer", 0);
        s.ending = nbt.getString("ending", "");
        readIntMap(nbt.getCompoundOrEmpty("trust"), s.trust);
        s.fear = nbt.getInt("fear", 0);
        s.renown = nbt.getInt("renown", 0);
        s.crown = nbt.getInt("crown", 0);
        s.namedKills = nbt.getInt("namedKills", 0);
        readStrings(nbt.getListOrEmpty("flags"), s.flags);
        readStrings(nbt.getListOrEmpty("dead"), s.dead);
        readIntMap(nbt.getCompoundOrEmpty("habits"), s.habits);
        readIntMap(nbt.getCompoundOrEmpty("meetings"), s.meetings);
        NbtCompound placesNbt = nbt.getCompoundOrEmpty("places");
        for (String k : placesNbt.getKeys()) s.places.put(k, BlockPos.fromLong(placesNbt.getLong(k, 0L)));
        readUuids(nbt.getListOrEmpty("fightHostiles"), s.fightHostiles);
        readUuids(nbt.getListOrEmpty("fightAllies"), s.fightAllies);
        readUuidMap(nbt.getCompoundOrEmpty("surrendered"), s.surrendered);
        readUuidMap(nbt.getCompoundOrEmpty("npcs"), s.npcs);
        readUuidMap(nbt.getCompoundOrEmpty("rescue"), s.rescue);
        s.rescued = nbt.getInt("rescued", 0);
        List<UUID> fallen = new ArrayList<>();
        readUuids(nbt.getListOrEmpty("fallen"), fallen);
        s.fallenPlayers.addAll(fallen);
        NbtList targets = nbt.getListOrEmpty("destroy");
        for (int i = 0; i < targets.size(); i++) s.destroyTargets.add(BlockPos.fromLong(targets.getCompoundOrEmpty(i).getLong("p", 0L)));
        NbtList sec = nbt.getListOrEmpty("secrets");
        for (int i = 0; i < sec.size(); i++) {
            NbtCompound t = sec.getCompoundOrEmpty(i);
            Secret x = new Secret();
            x.pos = BlockPos.fromLong(t.getLong("pos", 0L));
            x.item = t.getString("item", "");
            x.name = t.getString("name", "");
            x.arc = t.getInt("arc", 0);
            x.dim = t.getString("dim", "overworld");
            List<String> ops = new ArrayList<>();
            Set<String> tmp = new HashSet<>();
            NbtList opsNbt = t.getListOrEmpty("ops");
            for (int j = 0; j < opsNbt.size(); j++) ops.add(opsNbt.getString(j, ""));
            x.ops = ops;
            s.secrets.add(x);
        }
        NbtList rel = nbt.getListOrEmpty("relays");
        for (int i = 0; i < rel.size(); i++) {
            NbtCompound t = rel.getCompoundOrEmpty(i);
            Relay r = new Relay();
            r.owner = NbtX.getUuid(t, "owner");
            r.pos = BlockPos.fromLong(t.getLong("pos", 0L));
            s.relays.add(r);
        }
        readStrings(nbt.getListOrEmpty("regionsBuilt"), s.regionsBuilt);
        readStrings(nbt.getListOrEmpty("regionsQueued"), s.regionsQueued);
        readUuidMap(nbt.getCompoundOrEmpty("givers"), s.givers);
        s.battleSpawned = nbt.getInt("battleSpawned", 0);
        s.battleProgress = nbt.getInt("battleProgress", 0);
        if (NbtX.hasUuid(nbt, "battleCommander")) s.battleCommander = NbtX.getUuid(nbt, "battleCommander");
        return s;
    }

    private static NbtCompound writeIntMap(Map<String, Integer> map) {
        NbtCompound c = new NbtCompound();
        map.forEach(c::putInt);
        return c;
    }

    private static void readIntMap(NbtCompound c, Map<String, Integer> out) {
        for (String k : c.getKeys()) out.put(k, c.getInt(k, 0));
    }

    private static NbtList writeStrings(Iterable<String> values) {
        NbtList list = new NbtList();
        for (String v : values) list.add(NbtString.of(v));
        return list;
    }

    private static void readStrings(NbtList list, Set<String> out) {
        for (int i = 0; i < list.size(); i++) out.add(list.getString(i, ""));
    }

    private static NbtList writeUuids(List<UUID> ids) {
        NbtList list = new NbtList();
        for (UUID id : ids) {
            NbtCompound c = new NbtCompound();
            NbtX.putUuid(c, "id", id);
            list.add(c);
        }
        return list;
    }

    private static void readUuids(NbtList list, List<UUID> out) {
        for (int i = 0; i < list.size(); i++) out.add(NbtX.getUuid(list.getCompoundOrEmpty(i), "id"));
    }

    private static NbtCompound writeUuidMap(Map<String, UUID> map) {
        NbtCompound c = new NbtCompound();
        map.forEach((k, v) -> NbtX.putUuid(c, k, v));
        return c;
    }

    private static void readUuidMap(NbtCompound c, Map<String, UUID> out) {
        for (String k : c.getKeys()) out.put(k, NbtX.getUuid(c, k));
    }
}
