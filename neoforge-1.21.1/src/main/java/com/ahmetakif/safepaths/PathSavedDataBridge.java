package com.ahmetakif.safepaths;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.core.HolderLookup;

public abstract class PathSavedDataBridge extends SavedData {
    private static final Factory<PathMemorySavedData> FACTORY = new Factory<>(PathMemorySavedData::new, PathSavedDataBridge::load);

    public static PathMemorySavedData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(FACTORY, "safepaths_memory");
    }

    public static PathMemorySavedData getIfPresent(ServerLevel level) {
        return level.getDataStorage().get(FACTORY, "safepaths_memory");
    }

    public static PathMemorySavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        return PathMemorySavedData.readMemory(tag);
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        return writeMemory(tag);
    }

    public abstract CompoundTag writeMemory(CompoundTag tag);
}
