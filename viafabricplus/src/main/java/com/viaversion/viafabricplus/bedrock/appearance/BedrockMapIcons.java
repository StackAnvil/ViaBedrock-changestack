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
package com.viaversion.viafabricplus.bedrock.appearance;

import net.pistonmaster.stackanvil.maps.MapIcons;

import com.mojang.blaze3d.platform.NativeImage;
import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import net.minecraft.client.Minecraft;
import com.viaversion.viafabricplus.bedrock.render.BedrockDynamicTexture;
import net.minecraft.resources.Identifier;
import net.raphimc.viabedrock.api.model.MapDecorationsMessage;

import javax.imageio.ImageIO;
import java.io.ByteArrayOutputStream;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Draws Bedrock map decorations with their native icons and colors. ViaBedrock lists the native type and color of
 * each Java decoration in order. Types 0 to 15 are cells of the 4 by 4 textures/map/map_icons atlas, and types 17
 * to 29 have one texture each, as in the native map renderer. Until the textures load, or without a native
 * resource context, the Java icons stay.
 */
public final class BedrockMapIcons {

    static final String ATLAS = MapIcons.ATLAS;
    private static final Map<Integer, List<MapDecorationsMessage.Decoration>> DECORATIONS = new HashMap<>();
    private static final Map<String, Identifier> TEXTURES = new HashMap<>();
    private static boolean loading;
    private static long generation;

    private BedrockMapIcons() {
    }

    public static void accept(final MapDecorationsMessage message) {
        DECORATIONS.put(message.mapId(), message.decorations());
        if (!loading && TEXTURES.isEmpty()) {
            load();
        }
    }

    /** Returns the native icon for a Java decoration, or null to keep the Java icon. */
    public static Icon icon(final int mapId, final int index, final int javaDecorations) {
        final var decorations = DECORATIONS.get(mapId);
        if (decorations == null || decorations.size() != javaDecorations || index >= decorations.size()) {
            return null;
        }
        final var decoration = decorations.get(index);
        final Region region = region(decoration.type());
        if (region == null) {
            return null;
        }
        final Identifier texture = TEXTURES.get(region.path());
        return texture == null ? null : new Icon(texture, region.u0(), region.v0(), region.u1(), region.v1(), decoration.argb());
    }

    /** The native texture region for a decoration type, or null for NoDraw and unknown types. */
    static Region region(final int type) {
        final var icon = MapIcons.region(type);
        return icon == null ? null : new Region(icon.path(), icon.u0(), icon.v0(), icon.u1(), icon.v1());
    }

    public static void clear() {
        DECORATIONS.clear();
        generation++;
        loading = false;
        for (final Identifier texture : TEXTURES.values()) {
            Minecraft.getInstance().getTextureManager().release(texture);
        }
        TEXTURES.clear();
    }

    private static void load() {
        loading = true;
        final long expected = generation;
        CompletableFuture.supplyAsync(() -> {
            final Map<String, byte[]> images = new LinkedHashMap<>();
            try {
                final var library = BedrockServerResources.library();
                for (final String path : paths()) {
                    final byte[] file = library.particleTexture(path);
                    if (file == null) {
                        continue;
                    }
                    final var image = BedrockParticleTexture.read(file);
                    if (image.getWidth() > 256 || image.getHeight() > 256) {
                        continue;
                    }
                    final var encoded = new ByteArrayOutputStream();
                    ImageIO.write(image, "png", encoded);
                    images.put(path, encoded.toByteArray());
                }
            } catch (final Exception error) {
                ViaFabricPlusBedrock.impl().logger().warn("Could not load native map icons", error);
            }
            return images;
        }).thenAccept(images -> Minecraft.getInstance().execute(() -> {
            if (generation != expected) {
                return;
            }
            for (final var entry : images.entrySet()) {
                try {
                    final NativeImage pixels = NativeImage.read(entry.getValue());
                    final Identifier id = Identifier.fromNamespaceAndPath("viafabricplus-bedrock",
                        "map_icons/" + UUID.randomUUID() + '/' + entry.getKey());
                    Minecraft.getInstance().getTextureManager().registerProvider(id, new BedrockDynamicTexture(id::toString, pixels));
                    TEXTURES.put(entry.getKey(), id);
                } catch (final Exception _) {
                    // That icon keeps its Java sprite.
                }
            }
        }));
    }

    private static List<String> paths() {
        return MapIcons.paths();
    }

    record Region(String path, float u0, float v0, float u1, float v1) {
    }

    public record Icon(Identifier texture, float u0, float v0, float u1, float v1, int argb) {
    }

}
