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

import com.mojang.blaze3d.platform.NativeImage;
import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureHandle;
import com.viaversion.viafabricplus.bedrock.render.BedrockDynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import org.jetbrains.annotations.Nullable;

/** The world's selected licensed vanilla texture, below accepted server overrides. */
public final class BedrockEndSkyTexture {

    private static final Identifier LOCATION = Identifier.fromNamespaceAndPath("viafabricplus-bedrock", "environment/end_sky");
    private static long generation = -1;
    private static ResourceManager resources;
    private static CompletableFuture<byte[]> pending;
    private static TextureHandle texture;

    private BedrockEndSkyTexture() {
    }

    @Nullable
    public static TextureHandle get() {
        return generation == BedrockServerResources.generation()
            && resources == Minecraft.getInstance().getResourceManager() ? texture : null;
    }

    /** Upload before rendering begins. Texture writes are invalid inside an active sky pass. */
    public static void tick() {
        final var minecraft = Minecraft.getInstance();
        final long current = BedrockServerResources.generation();
        if (generation != current || resources != minecraft.getResourceManager()) {
            clear();
            generation = current;
            resources = minecraft.getResourceManager();
            final ResourceManager selected = resources;
            pending = CompletableFuture.supplyAsync(() -> {
                try {
                    final var library = BedrockServerResources.library(selected, BedrockBuiltinAssets.load());
                    return encode(library.particleTexture("textures/environment/end_sky"));
                } catch (final IOException | RuntimeException failure) {
                    throw new CompletionException(failure);
                }
            });
        }
        if (pending != null && pending.isDone()) {
            final var completed = pending;
            pending = null;
            try {
                final byte[] encoded = completed.join();
                if (encoded != null) {
                    final NativeImage pixels = NativeImage.read(encoded);
                    BedrockDynamicTexture loaded = null;
                    try {
                        loaded = new BedrockDynamicTexture(LOCATION::toString, pixels);
                        minecraft.getTextureManager().registerProvider(LOCATION, loaded);
                        texture = loaded;
                    } catch (final RuntimeException failure) {
                        if (loaded == null) {
                            pixels.close();
                        } else {
                            loaded.close();
                        }
                        throw failure;
                    }
                }
            } catch (final IOException | RuntimeException failure) {
                ViaFabricPlusBedrock.impl().logger().warn("Could not load the native End sky texture", failure);
            }
        }
    }

    private static byte @Nullable [] encode(final byte[] bytes) throws IOException {
        if (bytes == null) {
            return null;
        }
        final var image = BedrockParticleTexture.read(bytes);
        if (image.getWidth() > 4096 || image.getHeight() > 4096) {
            throw new IOException("End sky texture exceeds size limits");
        }
        final var encoded = new ByteArrayOutputStream();
        if (!ImageIO.write(image, "png", encoded)) {
            throw new IOException("Could not encode the End sky texture");
        }
        return encoded.toByteArray();
    }

    public static void clear() {
        if (pending != null) {
            pending.cancel(false);
        }
        pending = null;
        if (texture != null) {
            Minecraft.getInstance().getTextureManager().release(LOCATION);
        }
        texture = null;
        resources = null;
        generation = -1;
    }

}
