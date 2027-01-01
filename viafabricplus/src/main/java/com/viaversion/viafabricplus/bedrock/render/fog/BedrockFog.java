/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2027 RK_01/RaphiMC and contributors
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package com.viaversion.viafabricplus.bedrock.render.fog;

import net.pistonmaster.stackanvil.environment.FogSession;

import net.pistonmaster.stackanvil.environment.Weather;

import net.pistonmaster.stackanvil.environment.FogFrame;
import net.pistonmaster.stackanvil.environment.FogSetting;
import net.pistonmaster.stackanvil.environment.FogStack;
import net.pistonmaster.stackanvil.environment.FogTransition;
import net.pistonmaster.stackanvil.environment.SubmergedDim;
import com.viaversion.viafabricplus.bedrock.settings.base.FeelFeature;
import com.viaversion.viafabricplus.bedrock.render.light.BedrockLightmapExtractor;
import net.pistonmaster.stackanvil.environment.BedrockLightmapMath;
import com.viaversion.viafabricplus.bedrock.render.light.BedrockWaterSurface;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockEndSkyTexture;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.core.BlockPos;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.material.FogType;
import net.pistonmaster.stackanvil.environment.FogState;
import net.raphimc.viabedrock.protocol.data.enums.Dimension;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

public final class BedrockFog {

    private static final FogSession SESSION = new FogSession();
    private static final FogFrame STATE = new FogFrame();
    private static final UnderwaterLight UNDERWATER = new UnderwaterLight();
    private static final SubmergedDim SUBMERGED = new SubmergedDim();
    @Nullable
    private static ClientPacketListener owner;
    /** Native fog after the latest frame's blend, or null when that frame used Java fog. */
    @Nullable
    private static FogSetting frame;
    /** The fog distance that caps the latest frame, shorter while the camera is in water. */
    private static float frameDistance;
    private static boolean frameAir;
    /** Whether the latest frame rendered native water fog, the native underwater flag at player +0x968. */
    private static boolean frameWater;
    /** Native Weather+0x4c, advanced once per frame by 0x145ad0a70. */
    private static float weatherWeight;
    private static long frameNanos;
    // Sampling looks up the biome at every sample position, which took about 1% of render time each frame. The samples
    // change only when the camera enters another block, or within a second when a chunk loads its biomes.
    private static BiomeSamples cachedSamples;
    private static ClientLevel cachedLevel;
    private static long cachedOrigin;
    private static long cachedSecond;

    private BedrockFog() {
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            final Dimension dimension = BedrockLightmapExtractor.dimension(client);
            if (dimension == Dimension.END) {
                BedrockEndSkyTexture.tick();
            }
            final ClientLevel level = client.level;
            if (level != null && dimension != null && owner != null && owner == client.getConnection()) {
                final Camera camera = client.gameRenderer.mainCamera();
                final FogType fluid = camera.getFogType();
                // The client read light 0 inside lava, where Java reports the lava's own emission.
                final int light = fluid == FogType.LAVA ? 0 : level.getRawBrightness(camera.blockPosition(), level.getSkyDarken());
                SUBMERGED.tick(fluid == FogType.WATER || fluid == FogType.LAVA || fluid == FogType.POWDER_SNOW,
                    dimension == Dimension.END, BedrockLightmapMath.levels(dimension == Dimension.NETHER).at(light));
            }
        });
        PayloadTypeRegistry.clientboundPlay().register(FogPayload.TYPE, FogPayload.CODEC);
        ClientPlayConnectionEvents.INIT.register((listener, client) -> {
            BedrockEndSkyTexture.clear();
            owner = listener;
            clearFrame();
            final long generation = SESSION.begin(FeelFeature.NATIVE_FOG.enabled());
            BedrockWaterSurface.biomeTransparency(Map.of());
            ClientPlayNetworking.registerReceiver(FogPayload.TYPE, (payload, _) -> {
                if (client.getConnection() != listener || !SESSION.accept(generation, payload.state())) {
                    return;
                }
                final Map<String, Float> transparency = SESSION.snapshot().waterOpacity();
                if (transparency.isEmpty() && !BedrockWaterSurface.hasBiomeTransparency()) {
                    return;
                }
                BedrockWaterSurface.biomeTransparency(transparency);
                // Water meshed before the payload arrived still carries the default transparency.
                if (client.level != null) {
                    client.levelExtractor.allChanged();
                }
            });
        });
        ClientPlayConnectionEvents.DISCONNECT.register((listener, client) -> client.execute(() -> {
            // Disconnect can run on Netty; retire GPU resources on the client thread, for this listener only.
            if (owner == listener) {
                owner = null;
                clearFrame();
                SESSION.clear();
                BedrockWaterSurface.biomeTransparency(Map.of());
                BedrockEndSkyTexture.clear();
            }
        }));
    }

    /**
     * Advances the native fog once per frame, before vision and camera modifiers, and returns its color.
     *
     * @return the blended color, or null to keep Java's fog for this frame
     */
    @Nullable
    public static Vector3f frameColor(final Camera camera, final ClientLevel level, final int renderChunks) {
        final Dimension dimension = BedrockLightmapExtractor.dimension(Minecraft.getInstance());
        final FogType fluid = camera.getFogType();
        final boolean spectator = camera.entity() instanceof Player player && player.isSpectator();
        final boolean fireResistant = camera.entity() instanceof LivingEntity living && living.hasEffect(MobEffects.FIRE_RESISTANCE);
        final String medium = owner != null && owner == Minecraft.getInstance().getConnection() && SESSION.snapshot() != FogState.EMPTY
            ? medium(dimension, fluid, spectator, fireResistant, level.getRainLevel(1F), level.getThunderLevel(1F)) : null;
        final long now = System.nanoTime();
        final float seconds = frameNanos == 0L ? 0F : (now - frameNanos) / 1.0E9F;
        frameNanos = now;
        final boolean water = fluid == FogType.WATER;
        final float distance = water ? submergedDistance(fogDistance(renderChunks * 16F)) : fogDistance(renderChunks * 16F);
        final BiomeSamples samples = medium == null ? BiomeSamples.EMPTY : biomes(camera, level);
        if (medium != null) {
            weatherWeight = weatherWeight(weatherWeight, level.getRainLevel(0F), samples.wet());
        }
        final List<@Nullable String> biomeKeys = samples.keys();
        final FogSetting target = medium == null ? null : medium.equals("weather")
            ? weatherTarget(biomeKeys, distance)
            : FogStack.resolve(SESSION.snapshot(), medium, biomeKeys, distance);
        if (target == null) {
            clearFrame();
            return null;
        }
        final long time = level.getOverworldClockTime();
        FogTransition transition = FogTransition.NONE;
        if (water) {
            transition = FogStack.resolveTransition(SESSION.snapshot(), medium, biomeKeys, distance);
        }
        // Native multiplies the target color by the submerged dim (0x145373c82) before the blend at 0x145373e20.
        final float dim = SUBMERGED.factor(Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false));
        final FogSetting modulated = modulate(target, dimension, medium, time);
        frame = STATE.advance(water, fluid == FogType.LAVA, fluid == FogType.POWDER_SNOW,
            modulated.withColor(modulated.red() * dim, modulated.green() * dim, modulated.blue() * dim),
            transition, seconds, (float) camera.position().y, level.getSeaLevel());
        frameDistance = distance;
        frameAir = medium.equals("air");
        frameWater = water;
        final var color = new Vector3f(frame.red(), frame.green(), frame.blue());
        if (water) {
            UNDERWATER.advance(level, camera.blockPosition(), level.getSkyDarken());
            UNDERWATER.brighten(color);
        }
        if (dimension == Dimension.OVERWORLD && fluid == FogType.NONE) {
            final var forward = camera.forwardVector();
            applySunrise(color, BedrockLightmapMath.overworldAngle(time, 0F), forward.x(), forward.y(), weatherWeight);
        }
        return color;
    }

    /** Applies the classic dry-air tint after the fog blend, using the computed direction weight in 0x145372970. */
    static void applySunrise(final Vector3f color, final float angle, final float lookX, final float lookY,
                             final float weather) {
        final var result = Weather.applySunrise(new Weather.SkyColor(color.x, color.y, color.z), angle, lookX, lookY, weather);
        color.set(result.x(), result.y(), result.z());
    }

    /**
     * Returns the underwater strength of the light image. Native input builder 0x145aeca80 copies the underwater flag
     * (player +0x968) and the eased visibility (player +0x1060) that also brightens the fog, and the per-pixel builder
     * 0x145aee4c0 normalizes each texel toward its brightest channel by that visibility while the flag is set.
     */
    public static float underwaterLightVision() {
        return frameWater ? UNDERWATER.vision() : 0F;
    }

    /** Whether the latest frame rendered native water fog instead of Java's water vision ramp. */
    public static boolean nativeWater(final Camera camera) {
        return frame != null && camera.getFogType() == FogType.WATER;
    }

    private static FogSetting modulate(final FogSetting setting, final @Nullable Dimension dimension, final String medium,
                                       final long time) {
        final Vector3f rgb = mediumColor(new Vector3f(setting.red(), setting.green(), setting.blue()), dimension, medium, time);
        return setting.withColor(rgb.x, rgb.y, rgb.z);
    }

    /**
     * Applies the Overworld clock modulation to every medium except water and lava. Paired Fancy frames of the
     * 1.26.60.5 client draw lava fog (76, 13, 0) at noon and at midnight, and its underwater fog keeps the same
     * channel ratios at midnight; only the submerged dim and underwater brightening darken them. Powder snow frames
     * match native at noon and midnight with the modulation, so it keeps it.
     */
    static Vector3f mediumColor(final Vector3f rgb, final @Nullable Dimension dimension, final String medium, final long time) {
        return switch (medium) {
            case "water", "lava", "lava_resistance" -> rgb;
            default -> color(rgb, dimension, time);
        };
    }

    private static void clearFrame() {
        frame = null;
        frameWater = false;
        cachedSamples = null;
        cachedLevel = null;
        weatherWeight = 0F;
        STATE.reset();
        UNDERWATER.reset();
        SUBMERGED.reset();
    }

    /**
     * Blends the native air and weather media. Writer 0x145ad0a70 advances Weather+0x4c once per frame by
     * {@code w = 0.99 w + 0.01 clamp(0.1 * rain * wetSamples, 0, 1)}; the reader at 0x145373218 blends medium 0 and
     * medium 1 with it.
     */
    static float weatherWeight(final float previous, final float rain, final int wetSamples) {
        return Weather.weatherWeight(previous, rain, wetSamples);
    }

    static FogSetting weatherBlend(final FogSetting air, final FogSetting weather, final float weight) {
        return Weather.weatherBlend(air, weather, weight);
    }

    @Nullable
    private static FogSetting weatherTarget(final List<@Nullable String> biomes, final float distance) {
        final FogSetting air = FogStack.resolve(SESSION.snapshot(), "air", biomes, distance);
        if (air == null) {
            return null;
        }
        final FogSetting weather = FogStack.resolve(SESSION.snapshot(), "weather", biomes, distance);
        // A world that omits the weather medium keeps the native air setting rather than dropping to Java fog.
        return weather == null ? air : weatherBlend(air, weather, weatherWeight);
    }

    /** The camera biome at each native sample position around the floored camera position. */
    private static BiomeSamples biomes(final Camera camera, final ClientLevel level) {
        final BlockPos origin = camera.blockPosition();
        // Wall-clock time, since a server can freeze the game clock.
        final long second = System.nanoTime() / 1_000_000_000L;
        if (cachedSamples != null && cachedLevel == level && cachedOrigin == origin.asLong() && cachedSecond == second) {
            return cachedSamples;
        }
        cachedSamples = sample(origin, level);
        cachedLevel = level;
        cachedOrigin = origin.asLong();
        cachedSecond = second;
        return cachedSamples;
    }

    private static BiomeSamples sample(final BlockPos origin, final ClientLevel level) {
        final var position = new BlockPos.MutableBlockPos();
        final List<@Nullable String> biomes = new ArrayList<>(FogStack.BIOME_SAMPLES.length);
        int wet = 0;
        for (final int[] offset : FogStack.BIOME_SAMPLES) {
            position.setWithOffset(origin, offset[0], offset[1], offset[2]);
            final var biome = level.getBiome(position);
            biomes.add(biome.unwrapKey().map(key -> key.identifier().toString()).orElse(null));
            if (biome.value().hasPrecipitation()) {
                wet++;
            }
        }
        return new BiomeSamples(biomes, wet);
    }

    public static boolean endSky() {
        final var minecraft = Minecraft.getInstance();
        return minecraft.level != null && BedrockLightmapExtractor.dimension(minecraft) == Dimension.END && frame != null && frameAir;
    }

    /**
     * Native selects the medium per frame (0x145383570): water, then lava and powder snow unless the camera's player
     * is a spectator, then weather or air. Writer 0x145ad0a70 advances the weather weight (Weather+0x4c), which the
     * fog reader at 0x145373218 blends between air and weather. In lava a player with fire resistance sees the
     * {@code lava_resistance} distances: paired Fancy frames of the 1.26.60.5 client show the floor through 2 to 4 blocks
     * of lava fog with the effect and none without it.
     *
     * @return the fog medium, or null to keep Java's fog
     */
    @Nullable
    static String medium(final @Nullable Dimension dimension, final FogType fluid, final boolean spectator,
                                   final boolean fireResistant, final float rain, final float thunder) {
        if (dimension == null) {
            return null;
        }
        if (fluid == FogType.WATER) {
            return "water";
        }
        if (fluid == FogType.LAVA && !spectator) {
            return fireResistant ? "lava_resistance" : "lava";
        }
        if (fluid == FogType.POWDER_SNOW && !spectator) {
            return "powder_snow";
        }
        return rain > 0 ? "weather" : "air";
    }

    public static Vector3f color(final Vector3f rgb, final @Nullable Dimension dimension, final long time) {
        if (dimension == Dimension.OVERWORLD) {
            final float angle = BedrockLightmapMath.overworldAngle(time, 0F);
            final float daylight = Math.clamp((float) Math.cos(angle * ((float) Math.PI * 2F)) * 2F + 0.5F, 0F, 1F);
            rgb.mul(daylight * 0.94F + 0.06F, daylight * 0.94F + 0.06F, daylight * 0.91F + 0.09F);
        }
        return rgb;
    }

    public static void applyDistance(final FogData fog, final Camera camera, final ClientLevel level, final float renderDistance) {
        final Dimension dimension = BedrockLightmapExtractor.dimension(Minecraft.getInstance());
        if (frame == null || dimension == null) {
            return;
        }
        boolean livingDragon = false;
        if (dimension == Dimension.END && frameAir) {
            // Native retains an admitted dragon across a distant teleport, until its actor lifetime ends.
            for (final var entity : level.entitiesForRendering()) {
                if (entity.getType() == EntityTypes.ENDER_DRAGON && entity.isAlive()) {
                    livingDragon = true;
                    break;
                }
            }
        }
        final Range range = range(dimension, livingDragon, frame, frameDistance);
        if (range == null) {
            return;
        }
        fog.environmentalStart = range.start;
        fog.environmentalEnd = range.end;
        fog.skyEnd = Math.min(renderDistance, range.end);
        fog.cloudEnd = Math.min(fog.cloudEnd, range.end);
    }

    /**
     * @param distance the native fog distance for this frame, from {@link #fogDistance} or {@link #submergedDistance}
     */
    @Nullable
    static Range range(final @Nullable Dimension dimension, final boolean livingDragon,
                                 final @Nullable FogSetting setting, final float distance) {
        if (dimension == null) {
            return null;
        }
        // The dragon replaces distances with 0..100 even without a command, before the render distance cap.
        // The ordinary color path remains intact.
        if (dimension == Dimension.END && livingDragon) {
            return cap(0, 100, distance);
        }
        return setting == null ? null : cap(setting.start(), setting.end(), distance);
    }

    /** Native fog reaches the render distance in blocks less a margin of 1/16, 8 or 16 blocks. */
    static float fogDistance(final float renderDistance) {
        final float margin = renderDistance <= 64 ? renderDistance / 16F : renderDistance <= 80 ? 8F : 16F;
        return renderDistance - margin;
    }

    /**
     * In water, native shortens the fog distance by clamp(distance / 2, 48, 160) - 36 blocks (0x14537157a..0x14537159d,
     * written to the fog distance at +0x40c). That distance scales render-relative settings and caps the final fog.
     * Native skips this when a render-mode service reports true (0x1453716d8, vtable +0x228); the same check selects the
     * alternate fog registry 0x152946200 in 0x145372970. The classic renderer modeled here takes the shorter distance.
     */
    static float submergedDistance(final float distance) {
        return distance - (Math.clamp(distance * 0.5F, 48F, 160F) - 36F);
    }

    /** Native final fog keeps the end within 0..distance and starts at least 4 to 96 blocks before it. */
    private static Range cap(final float start, final float end, final float distance) {
        final float startLimit = distance - Math.clamp((distance - 40F) * 0.5F, 4F, 96F);
        return new Range(Math.min(start, startLimit), Math.clamp(end, 0F, distance));
    }

    /** Native Weather+0x4c counts the samples whose biome sets the precipitation bit. */
    private record BiomeSamples(List<@Nullable String> keys, int wet) {
        private static final BiomeSamples EMPTY = new BiomeSamples(List.of(), 0);
    }

    record Range(float start, float end) {
    }

}
