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

import javax.imageio.ImageIO;
import net.minecraft.client.gui.GuiPipeline;
import com.mojang.blaze3d.platform.NativeImage;
import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import com.viaversion.viafabricplus.bedrock.render.BedrockDynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.repository.PackSource;
import net.raphimc.viabedrock.protocol.rewriter.resourcepack.CartographyUiResourceRewriter;

import java.io.ByteArrayOutputStream;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** Resolves accepted server overrides first, with bundled native images underneath. */
public final class BedrockCartographyImages implements AutoCloseable {

    private final Map<String, Image> images = new LinkedHashMap<>();
    private boolean closed;
    private boolean loading = true;

    public BedrockCartographyImages() {
        CompletableFuture.supplyAsync(() -> {
            final Map<String, byte[]> bytes = new LinkedHashMap<>();
            try {
                final var library = BedrockServerResources.library();
                for (final String name : CartographyUiResourceRewriter.IMAGES) {
                    final byte[] file = library.particleTexture("textures/ui/" + name);
                    if (file != null) {
                        final var image = BedrockParticleTexture.read(file);
                        if (image.getWidth() > 1024 || image.getHeight() > 1024) {
                            continue;
                        }
                        final var encoded = new ByteArrayOutputStream();
                        ImageIO.write(image, "png", encoded);
                        bytes.put(name, encoded.toByteArray());
                    }
                }
            } catch (final Exception error) {
                ViaFabricPlusBedrock.impl().logger().warn("Could not load native cartography images", error);
            }
            return bytes;
        }).thenAccept(bytes -> Minecraft.getInstance().execute(() -> {
            this.loading = false;
            if (this.closed) {
                return;
            }
            for (final var entry : bytes.entrySet()) {
                try {
                    final NativeImage pixels = NativeImage.read(entry.getValue());
                    if (pixels.getWidth() > 1024 || pixels.getHeight() > 1024) {
                        pixels.close();
                        continue;
                    }
                    final Identifier id = Identifier.fromNamespaceAndPath("viafabricplus-bedrock",
                        "cartography/" + UUID.randomUUID() + '/' + entry.getKey());
                    Minecraft.getInstance().getTextureManager().registerProvider(id, new BedrockDynamicTexture(id::toString, pixels));
                    this.images.put(entry.getKey(), new Image(id, pixels.getWidth(), pixels.getHeight()));
                } catch (final Exception _) {
                    // A missing image does not change the server's recipe or result.
                }
            }
        }));
    }

    public boolean draw(final GuiGraphicsExtractor graphics, final String name, final int x, final int y,
                        final int width, final int height) {
        final var minecraft = Minecraft.getInstance();
        final Identifier server = Identifier.fromNamespaceAndPath("viabedrock", "textures/cartography/" + name + ".png");
        final var resource = minecraft.getResourceManager().getResource(server);
        if (resource.isPresent() && resource.get().source().location().source() == PackSource.SERVER) {
            graphics.blit(GuiPipeline.TEXTURED, server, x, y, 0, 0, width, height,
                width, height, width, height);
            return true;
        }
        final Image image = this.images.get(name);
        if (image == null) {
            return false;
        }
        graphics.blit(GuiPipeline.TEXTURED, image.id, x, y, 0, 0, width, height,
            image.width, image.height, image.width, image.height);
        return true;
    }

    public boolean loading() {
        return this.loading;
    }

    @Override
    public void close() {
        this.closed = true;
        for (final Image image : this.images.values()) {
            Minecraft.getInstance().getTextureManager().release(image.id);
        }
        this.images.clear();
    }

    private record Image(Identifier id, int width, int height) {
    }

}
