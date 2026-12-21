package com.ltw.essentials;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/**
 * The client-only half of the mod's start-up. It gives the mod a settings screen, reached from
 * Mods > LTW Essentials > Config, built by NeoForge from the entries in {@link EssentialsConfig}.
 */
@Mod(value = Essentials.ID, dist = Dist.CLIENT)
public final class EssentialsClient {
    public EssentialsClient(ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
    }
}
