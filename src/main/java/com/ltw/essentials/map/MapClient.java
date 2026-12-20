package com.ltw.essentials.map;

import com.ltw.essentials.Essentials;
import com.ltw.essentials.EssentialsConfig;
import com.ltw.essentials.waystone.client.WaystoneClient;
import com.mojang.blaze3d.platform.InputConstants;
import java.nio.file.Path;
import javax.annotation.Nullable;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.event.level.ChunkEvent;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

/** Wires the map into the client: keys, the HUD layer, and opening/closing map storage per world. */
@EventBusSubscriber(modid = Essentials.ID, value = Dist.CLIENT)
public final class MapClient {
    /** Minimap scale in pixels per block for each zoom step. */
    static final float[] ZOOM_STEPS = {0.5f, 1.0f, 2.0f, 4.0f};
    private static final String CATEGORY = "key.categories.ltwessentials";
    private static final String STYLE = "v2";

    public static final KeyMapping WORLD_MAP_KEY = new KeyMapping("key.ltwessentials.world_map", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_M, CATEGORY);
    public static final KeyMapping NEW_WAYPOINT_KEY = new KeyMapping("key.ltwessentials.new_waypoint", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_N, CATEGORY);
    public static final KeyMapping ZOOM_IN_KEY = new KeyMapping("key.ltwessentials.zoom_in", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_EQUAL, CATEGORY);
    public static final KeyMapping ZOOM_OUT_KEY = new KeyMapping("key.ltwessentials.zoom_out", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_MINUS, CATEGORY);
    public static final KeyMapping TOGGLE_KEY = new KeyMapping("key.ltwessentials.toggle_minimap", InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), CATEGORY);

    /** Camera state from the last world render, used to place waypoint labels on screen. */
    static final Matrix4f MODEL_VIEW = new Matrix4f();
    static final Matrix4f PROJECTION = new Matrix4f();
    static Vec3 cameraPos = Vec3.ZERO;
    static boolean cameraValid;

    @Nullable private static ResourceKey<Level> openDimension;
    private static boolean wasDead;

    private MapClient() {}

    @SubscribeEvent
    static void keys(RegisterKeyMappingsEvent event) {
        event.register(WORLD_MAP_KEY);
        event.register(NEW_WAYPOINT_KEY);
        event.register(ZOOM_IN_KEY);
        event.register(ZOOM_OUT_KEY);
        event.register(TOGGLE_KEY);
    }

    /** Map colours come from block textures, so they are worked out again when resource packs change. */
    @SubscribeEvent
    static void reloadListeners(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) manager -> MapColors.clear());
    }

    @SubscribeEvent
    static void layers(RegisterGuiLayersEvent event) {
        event.registerBelow(VanillaGuiLayers.DEBUG_OVERLAY, Essentials.id("minimap"), MinimapHud::render);
    }

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (mc.level == null || player == null) {
            closeWorld();
            return;
        }
        if (mc.level.dimension() != openDimension) openWorld(mc);
        MapData.tick(mc.level, player.getBlockX(), player.getBlockY(), player.getBlockZ());

        while (WORLD_MAP_KEY.consumeClick()) mc.setScreen(new WorldMapScreen());
        while (NEW_WAYPOINT_KEY.consumeClick()) {
            mc.setScreen(new WaypointScreen(null, player.getBlockX(), player.getBlockY(), player.getBlockZ()));
        }
        while (ZOOM_IN_KEY.consumeClick()) zoom(1);
        while (ZOOM_OUT_KEY.consumeClick()) zoom(-1);
        while (TOGGLE_KEY.consumeClick()) {
            EssentialsConfig.MINIMAP.set(!EssentialsConfig.MINIMAP.get());
            EssentialsConfig.MINIMAP.save();
        }

        boolean dead = player.isDeadOrDying();
        if (dead && !wasDead && EssentialsConfig.DEATH_WAYPOINTS.get()) {
            Waypoints.add(Component.translatable("gui.ltwessentials.death").getString(),
                player.getBlockX(), player.getBlockY(), player.getBlockZ(), dimensionId());
        }
        wasDead = dead;
    }

    private static void zoom(int delta) {
        int step = Math.clamp(EssentialsConfig.MINIMAP_ZOOM.get() + delta, 0, ZOOM_STEPS.length - 1);
        EssentialsConfig.MINIMAP_ZOOM.set(step);
        EssentialsConfig.MINIMAP_ZOOM.save();
    }

    /** Id of the dimension the client is in, e.g. minecraft:overworld. */
    static String dimensionId() {
        return openDimension == null ? "" : openDimension.location().toString();
    }

    private static void openWorld(Minecraft mc) {
        boolean sameWorld = openDimension != null;
        openDimension = mc.level.dimension();
        Path world = worldDirectory(mc);
        // The folder name carries the drawing style, so images in an older style are not mixed in.
        MapData.open(world.resolve(STYLE).resolve(sanitize(dimensionId())), mc.level.dimensionType().hasCeiling());
        if (!sameWorld) Waypoints.open(world);
        // Chunks that arrived before this tick were announced while no map was open, so queue
        // everything that is already loaded around the player.
        int distance = mc.options.getEffectiveRenderDistance();
        int chunkX = mc.player.chunkPosition().x;
        int chunkZ = mc.player.chunkPosition().z;
        for (int dx = -distance; dx <= distance; dx++) {
            for (int dz = -distance; dz <= distance; dz++) MapData.enqueue(chunkX + dx, chunkZ + dz);
        }
    }

    private static void closeWorld() {
        if (openDimension == null) return;
        openDimension = null;
        cameraValid = false;
        wasDead = false;
        MapData.close();
        Waypoints.close();
    }

    /** One folder per singleplayer save or multiplayer server address, under the game directory. */
    private static Path worldDirectory(Minecraft mc) {
        String key = "unknown";
        if (mc.getSingleplayerServer() != null) {
            key = "sp_" + mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT).normalize().getFileName();
        } else if (mc.getCurrentServer() != null) {
            key = "mp_" + mc.getCurrentServer().ip;
        }
        return mc.gameDirectory.toPath().resolve(Essentials.ID).resolve("map").resolve(sanitize(key));
    }

    private static String sanitize(String name) {
        return name.replaceAll("[^A-Za-z0-9._-]", "_");
    }

    @SubscribeEvent
    static void chunkLoaded(ChunkEvent.Load event) {
        if (event.getLevel().isClientSide()) MapData.enqueue(event.getChunk().getPos().x, event.getChunk().getPos().z);
    }

    @SubscribeEvent
    static void worldRendered(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        MODEL_VIEW.set(event.getModelViewMatrix());
        PROJECTION.set(event.getProjectionMatrix());
        cameraPos = event.getCamera().getPosition();
        cameraValid = true;
    }

    @SubscribeEvent
    static void loggedOut(ClientPlayerNetworkEvent.LoggingOut event) {
        closeWorld();
        WaystoneClient.clear();
    }
}
