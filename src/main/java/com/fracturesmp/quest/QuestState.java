package com.fracturesmp.quest;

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
    public static final PersistentState.Type<QuestState> TYPE = new PersistentState.Type<>(QuestState::new, QuestState::fromNbt, null);

    public static QuestState get(MinecraftServer server) {
        return server.getOverworld().getPersistentStateManager().getOrCreate(TYPE, "fracture_quests");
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

    @Override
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
                    c.putUuid("id", u);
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
        NbtCompound players = nbt.getCompound("players");
        for (String key : players.getKeys()) {
            UUID id = UUID.fromString(key);
            NbtCompound p = players.getCompound(key);
            NbtList act = p.getList("active", NbtElement.COMPOUND_TYPE);
            for (int i = 0; i < act.size(); i++) {
                NbtCompound q = act.getCompound(i);
                Active a = new Active();
                a.id = q.getString("id");
                a.step = q.getInt("step");
                a.prepared = q.getBoolean("prepared");
                a.spawned = q.getBoolean("spawned");
                a.target = BlockPos.fromLong(q.getLong("target"));
                if (q.contains("chest")) a.chest = BlockPos.fromLong(q.getLong("chest"));
                NbtList f = q.getList("fighters", NbtElement.COMPOUND_TYPE);
                for (int j = 0; j < f.size(); j++) a.fighters.add(f.getCompound(j).getUuid("id"));
                s.active(id).add(a);
            }
            NbtList d = p.getList("done", NbtElement.STRING_TYPE);
            for (int i = 0; i < d.size(); i++) s.done(id).add(d.getString(i));
            s.emeraldsEarned.put(id, p.getInt("emeralds"));
        }
        return s;
    }
}
