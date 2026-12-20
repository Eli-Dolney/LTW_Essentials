package com.ltw.essentials.waystone;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

/** Every waystone in the world, and which players have activated which. Saved with the overworld. */
public final class WaystoneManager extends SavedData {
    public record Waystone(UUID id, String name, ResourceKey<Level> dimension, BlockPos pos, @Nullable UUID owner) {}

    private static final String[] NAME_START = {"Ash", "Oak", "Stone", "Wind", "Frost", "Dawn", "Moss", "Iron", "Amber",
        "Raven", "Silver", "Thorn", "Mist", "Ember", "Willow", "Storm"};
    private static final String[] NAME_END = {"ford", "haven", "rest", "watch", "hollow", "gate", "reach", "fall",
        "crest", "mere", "stead", "brook", "spire", "vale"};

    private final Map<UUID, Waystone> waystones = new LinkedHashMap<>();
    private final Map<UUID, Set<UUID>> activated = new HashMap<>();

    public static WaystoneManager get(MinecraftServer server) {
        return server.overworld().getDataStorage()
            .computeIfAbsent(new Factory<>(WaystoneManager::new, WaystoneManager::load), "ltwessentials_waystones");
    }

    public Waystone create(ResourceKey<Level> dimension, BlockPos pos, @Nullable UUID owner, RandomSource random) {
        String name = NAME_START[random.nextInt(NAME_START.length)] + NAME_END[random.nextInt(NAME_END.length)];
        Waystone waystone = new Waystone(UUID.randomUUID(), name, dimension, pos.immutable(), owner);
        waystones.put(waystone.id(), waystone);
        setDirty();
        return waystone;
    }

    /** True if a waystone with no owner stands within {@code range} blocks, measured along the ground. */
    public boolean hasUnownedNear(ResourceKey<Level> dimension, BlockPos pos, int range) {
        for (Waystone waystone : waystones.values()) {
            if (waystone.owner() != null || !waystone.dimension().equals(dimension)) continue;
            int dx = waystone.pos().getX() - pos.getX();
            int dz = waystone.pos().getZ() - pos.getZ();
            if (dx * dx + dz * dz <= range * range) return true;
        }
        return false;
    }

    /** Every waystone in the world, in the order they were made. */
    public Collection<Waystone> all() {
        return Collections.unmodifiableCollection(waystones.values());
    }

    @Nullable
    public Waystone get(UUID id) {
        return waystones.get(id);
    }

    public void remove(UUID id) {
        if (waystones.remove(id) == null) return;
        activated.values().forEach(set -> set.remove(id));
        setDirty();
    }

    public void rename(UUID id, String name) {
        Waystone old = waystones.get(id);
        if (old == null) return;
        waystones.put(id, new Waystone(id, name, old.dimension(), old.pos(), old.owner()));
        setDirty();
    }

    /** Returns true when this is the first time the player has activated the waystone. */
    public boolean activate(UUID player, UUID waystone) {
        boolean added = activated.computeIfAbsent(player, p -> new HashSet<>()).add(waystone);
        if (added) setDirty();
        return added;
    }

    public boolean isActivated(UUID player, UUID waystone) {
        Set<UUID> set = activated.get(player);
        return set != null && set.contains(waystone);
    }

    public List<Waystone> activatedBy(UUID player) {
        List<Waystone> list = new ArrayList<>();
        Set<UUID> set = activated.get(player);
        if (set == null) return list;
        for (Waystone w : waystones.values()) {
            if (set.contains(w.id())) list.add(w);
        }
        return list;
    }

    private static WaystoneManager load(CompoundTag tag, HolderLookup.Provider registries) {
        WaystoneManager mgr = new WaystoneManager();
        for (Tag t : tag.getList("waystones", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            ResourceLocation dim = ResourceLocation.tryParse(c.getString("dimension"));
            if (dim == null) continue;
            UUID id = c.getUUID("id");
            BlockPos pos = NbtUtils.readBlockPos(c, "pos").orElse(BlockPos.ZERO);
            UUID owner = c.hasUUID("owner") ? c.getUUID("owner") : null;
            mgr.waystones.put(id, new Waystone(id, c.getString("name"), ResourceKey.create(Registries.DIMENSION, dim), pos, owner));
        }
        for (Tag t : tag.getList("players", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            Set<UUID> set = new HashSet<>();
            for (Tag idTag : c.getList("activated", Tag.TAG_INT_ARRAY)) {
                UUID id = NbtUtils.loadUUID(idTag);
                if (mgr.waystones.containsKey(id)) set.add(id);
            }
            mgr.activated.put(c.getUUID("player"), set);
        }
        return mgr;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Waystone w : waystones.values()) {
            CompoundTag c = new CompoundTag();
            c.putUUID("id", w.id());
            c.putString("name", w.name());
            c.putString("dimension", w.dimension().location().toString());
            c.put("pos", NbtUtils.writeBlockPos(w.pos()));
            if (w.owner() != null) c.putUUID("owner", w.owner());
            list.add(c);
        }
        tag.put("waystones", list);
        ListTag players = new ListTag();
        for (Map.Entry<UUID, Set<UUID>> e : activated.entrySet()) {
            if (e.getValue().isEmpty()) continue;
            CompoundTag c = new CompoundTag();
            c.putUUID("player", e.getKey());
            ListTag ids = new ListTag();
            for (UUID id : e.getValue()) ids.add(NbtUtils.createUUID(id));
            c.put("activated", ids);
            players.add(c);
        }
        tag.put("players", players);
        return tag;
    }
}
