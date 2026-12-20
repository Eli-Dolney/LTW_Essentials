package com.ltw.essentials.xp;

import com.ltw.essentials.Essentials;
import com.ltw.essentials.EssentialsConfig;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.ExperienceOrb;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Fewer experience orbs: new orbs are folded into one already nearby, and pickup has no delay. */
@EventBusSubscriber(modid = Essentials.ID)
public final class XpOrbs {
    private static final double MERGE_RADIUS = 2.0;

    private XpOrbs() {}

    @SubscribeEvent
    static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || event.loadedFromDisk() || !(event.getEntity() instanceof ExperienceOrb orb)) return;
        if (!EssentialsConfig.XP_MERGING.get()) return;
        List<ExperienceOrb> nearby = event.getLevel().getEntitiesOfClass(ExperienceOrb.class,
            orb.getBoundingBox().inflate(MERGE_RADIUS), other -> other != orb && other.isAlive());
        if (nearby.isEmpty()) return;
        ExperienceOrb target = nearby.get(0);
        CompoundTag data = new CompoundTag();
        target.addAdditionalSaveData(data);
        long total = total(data) + total(orb);
        // Orbs save their value as a short, so a bigger sum would not survive a reload.
        if (total > Short.MAX_VALUE) return;
        data.putShort("Value", (short) total);
        data.putInt("Count", 1);
        target.readAdditionalSaveData(data);
        event.setCanceled(true);
    }

    private static long total(ExperienceOrb orb) {
        CompoundTag data = new CompoundTag();
        orb.addAdditionalSaveData(data);
        return total(data);
    }

    /** An orb is worth its value once for each of the vanilla-merged orbs it stands for. */
    private static long total(CompoundTag data) {
        return (long) data.getShort("Value") * Math.max(data.getInt("Count"), 1);
    }

    @SubscribeEvent
    static void onPlayerTick(PlayerTickEvent.Pre event) {
        if (event.getEntity().level().isClientSide || !EssentialsConfig.XP_INSTANT_PICKUP.get()) return;
        event.getEntity().takeXpDelay = 0;
    }
}
