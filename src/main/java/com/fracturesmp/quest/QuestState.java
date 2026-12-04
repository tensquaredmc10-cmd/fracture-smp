package com.fracturesmp.quest;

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

/** Side quest progress for every player, saved with the world. */
public class QuestState extends PersistentState {
    public static final com.mojang.serialization.Codec<QuestState> CODEC = NbtCompound.CODEC.xmap(n -> QuestState.fromNbt(n, null), st -> st.writeNbt(new NbtCompound(), null));
    public static final net.minecraft.world.PersistentStateType<QuestState> TYPE =
            new net.minecraft.world.PersistentStateType<>("fracture_quests", QuestState::new, CODEC, net.minecraft.datafixer.DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

    public static QuestState get(MinecraftServer server) {
        return server.getOverworld().getPersistentStateManager().getOrCreate(TYPE);
    }

    public static class Active {
        public String id;
        public int step;
        public boolean prepared;   // structure built / enemies placed for this step
        public boolean spawned;    // enemies spawned for this step
        public BlockPos target = BlockPos.ORIGIN;
        public BlockPos chest = null;
        public final List<UUID> fighters = new ArrayList<>();
    }

    public final Map<UUID, List<Active>> active = new HashMap<>();
    public final Map<UUID, Set<String>> done = new HashMap<>();
    public final Map<UUID, Integer> emeraldsEarned = new HashMap<>();

    public List<Active> active(UUID player) {
        return active.computeIfAbsent(player, k -> new ArrayList<>());
    }

    public Set<String> done(UUID player) {
        return done.computeIfAbsent(player, k -> new HashSet<>());
    }

    public void clear() {
        active.clear();
        done.clear();
        emeraldsEarned.clear();
        markDirty();
    }

        public NbtCompound writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup lookup) {
        NbtCompound players = new NbtCompound();
        Set<UUID> all = new HashSet<>(active.keySet());
        all.addAll(done.keySet());
        for (UUID id : all) {
            NbtCompound p = new NbtCompound();
            NbtList act = new NbtList();
            for (Active a : active(id)) {
                NbtCompound q = new NbtCompound();
                q.putString("id", a.id);
                q.putInt("step", a.step);
                q.putBoolean("prepared", a.prepared);
                q.putBoolean("spawned", a.spawned);
                q.putLong("target", a.target.asLong());
                if (a.chest != null) q.putLong("chest", a.chest.asLong());
                NbtList f = new NbtList();
                for (UUID u : a.fighters) {
                    NbtCompound c = new NbtCompound();
                    NbtX.putUuid(c, "id", u);
                    f.add(c);
                }
                q.put("fighters", f);
                act.add(q);
            }
            p.put("active", act);
            NbtList d = new NbtList();
            for (String s : done(id)) d.add(NbtString.of(s));
            p.put("done", d);
            p.putInt("emeralds", emeraldsEarned.getOrDefault(id, 0));
            players.put(id.toString(), p);
        }
        nbt.put("players", players);
        return nbt;
    }

    public static QuestState fromNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup lookup) {
        QuestState s = new QuestState();
        NbtCompound players = nbt.getCompoundOrEmpty("players");
        for (String key : players.getKeys()) {
            UUID id = UUID.fromString(key);
            NbtCompound p = players.getCompoundOrEmpty(key);
            NbtList act = p.getListOrEmpty("active");
            for (int i = 0; i < act.size(); i++) {
                NbtCompound q = act.getCompoundOrEmpty(i);
                Active a = new Active();
                a.id = q.getString("id", "");
                a.step = q.getInt("step", 0);
                a.prepared = q.getBoolean("prepared", false);
                a.spawned = q.getBoolean("spawned", false);
                a.target = BlockPos.fromLong(q.getLong("target", 0L));
                if (q.contains("chest")) a.chest = BlockPos.fromLong(q.getLong("chest", 0L));
                NbtList f = q.getListOrEmpty("fighters");
                for (int j = 0; j < f.size(); j++) a.fighters.add(NbtX.getUuid(f.getCompoundOrEmpty(j), "id"));
                s.active(id).add(a);
            }
            NbtList d = p.getListOrEmpty("done");
            for (int i = 0; i < d.size(); i++) s.done(id).add(d.getString(i, ""));
            s.emeraldsEarned.put(id, p.getInt("emeralds", 0));
        }
        return s;
    }
}
