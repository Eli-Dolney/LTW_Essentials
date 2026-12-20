package com.ltw.essentials.waystone;

import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Sits in the lower half of a waystone and remembers which {@link WaystoneManager} entry it is. */
public class WaystoneBlockEntity extends BlockEntity {
    @Nullable
    private UUID id;
    /** Set in the village structure file: this waystone came with the world rather than from a player. */
    private boolean generated;

    public WaystoneBlockEntity(BlockPos pos, BlockState state) {
        super(Waystones.WAYSTONE_BE.get(), pos, state);
    }

    @Nullable
    public UUID id() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
        this.generated = false;
        setChanged();
    }

    public boolean generated() {
        return generated;
    }

    /**
     * A waystone that arrives without an id was not placed by hand: it was generated with the world
     * or set by a command. It registers itself a moment later, once the chunk has finished loading.
     */
    @Override
    public void onLoad() {
        super.onLoad();
        if (id != null || !(level instanceof ServerLevel serverLevel)) return;
        MinecraftServer server = serverLevel.getServer();
        server.tell(new TickTask(server.getTickCount(), () -> Waystones.adopt(serverLevel, worldPosition)));
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (id != null) tag.putUUID("waystone", id);
        if (generated) tag.putBoolean("generated", true);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        id = tag.hasUUID("waystone") ? tag.getUUID("waystone") : null;
        generated = tag.getBoolean("generated");
    }
}
