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
package com.viaversion.viafabricplus.bedrock.hud;

import net.pistonmaster.stackanvil.hud.LocatorBarProjection;

import net.minecraft.client.gui.GuiPipeline;
import com.mojang.blaze3d.platform.NativeImage;
import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiImages;
import java.io.IOException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import com.viaversion.viafabricplus.bedrock.render.BedrockDynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.raphimc.viabedrock.api.resourcepack.ui.JsonUiProgram;
import net.raphimc.viabedrock.api.resourcepack.ui.UiTextureSources;

/**
 * Uses accepted converted pack resources, including native defaults and server texture overrides. Without an
 * accepted pack, for example after a declined pack or with resource-pack translation off, the bundled native UI
 * images draw the bar, as Bedrock always has its built-in textures.
 */
final class LocatorBarImages {

    static final String BACKGROUND = "textures/ui/locator_bg";
    static final String ARROW_UP = "textures/ui/locator_arrow_up";
    static final String ARROW_DOWN = "textures/ui/locator_arrow_down";
    private static final List<String> MARKER_TEXTURES = List.of(
            "textures/ui/locator_bar_dot_0", "textures/ui/locator_bar_dot_1",
            "textures/ui/locator_bar_dot_2", "textures/ui/locator_bar_dot_3", ARROW_UP, ARROW_DOWN);
    private static final Object BUILTIN = new Object();
    private final Map<Identifier, Image> images = new LinkedHashMap<>(16, 0.75F, true);
    // Server waypoints name their textures, so a stream of distinct names that never resolve must not grow this.
    private final Map<Identifier, Object> failures = new LinkedHashMap<>() {
        @Override
        protected boolean removeEldestEntry(final Map.Entry<Identifier, Object> eldest) {
            return this.size() > 256;
        }
    };
    private final Map<Identifier, Image> builtinImages = new HashMap<>();

    Image marker(final String texture) {
        final Image marker = this.image(texture);
        return marker != null ? marker : this.image("textures/misc/missing_texture");
    }

    Image image(final String texture) {
        final Identifier id;
        try {
            id = Identifier.parse(JsonUiProgram.textureId(texture));
        } catch (final IllegalArgumentException _) {
            return null;
        }
        return this.resolvedImage(id);
    }

    Image resolvedImage(final Identifier id) {
        final var resources = Minecraft.getInstance().getResourceManager();
        final var resource = resources.getResource(id).orElse(null);
        if (resource != null) {
            return this.packImage(id, resource);
        }
        if (id.getPath().endsWith(".png")) {
            final Identifier jpeg = id.withPath(path -> path.substring(0, path.length() - 4) + ".jpg");
            final var replacement = resources.getResource(jpeg).orElse(null);
            if (replacement != null) {
                return this.packImage(jpeg, replacement);
            }
        }
        return this.builtinImage(id);
    }

    private Image packImage(final Identifier id, final Resource resource) {
        final var cached = this.images.get(id);
        if (cached != null && cached.source() == resource.source()) {
            return cached;
        }
        if (this.failures.get(id) == resource.source()) {
            return null;
        }
        try {
            final var decoded = NativeUiImages.readPackImage(id, resource);
            final var image = new Image(id, decoded.width(), decoded.height(), resource.source());
            this.images.put(id, image);
            if (this.images.size() > 256) {
                this.images.remove(this.images.keySet().iterator().next());
            }
            this.failures.remove(id);
            return image;
        } catch (final IOException | RuntimeException failure) {
            this.failures.put(id, resource.source());
            ViaFabricPlusBedrock.impl().logger().warn("Could not load native locator texture {}", id, failure);
            return null;
        }
    }

    private Image builtinImage(final Identifier id) {
        final var cached = this.builtinImages.get(id);
        if (cached != null) {
            return cached;
        }
        if (this.failures.get(id) == BUILTIN) {
            return null;
        }
        final byte[] bytes = builtin(id);
        if (bytes == null) {
            this.failures.put(id, BUILTIN);
            return null;
        }
        try {
            final NativeImage pixels = NativeImage.read(bytes);
            final Identifier texture = Identifier.fromNamespaceAndPath("viafabricplus-bedrock", "locator_builtin/" + id.getPath());
            Minecraft.getInstance().getTextureManager().registerProvider(texture, new BedrockDynamicTexture(texture::toString, pixels));
            final var image = new Image(texture, pixels.getWidth(), pixels.getHeight(), BUILTIN);
            this.builtinImages.put(id, image);
            return image;
        } catch (final IOException | RuntimeException failure) {
            this.failures.put(id, BUILTIN);
            ViaFabricPlusBedrock.impl().logger().warn("Could not load bundled locator texture {}", id, failure);
            return null;
        }
    }

    /** Returns the bundled native UI image for a converted UI texture identifier, or null when the add-on lacks it. */
    static byte[] builtin(final Identifier id) {
        return id.getNamespace().equals("viabedrock") ? Builtin.TEXTURES.resolve(id.getPath()) : null;
    }

    /** Returns whether the background resolves; without it the Java locator bar stays in place. */
    boolean hasBackground() {
        return this.image(BACKGROUND) != null;
    }

    boolean hasMarkerTextures() {
        for (final String texture : MARKER_TEXTURES) {
            if (this.image(texture) == null) {
                return false;
            }
        }
        return true;
    }

    void background(final GuiGraphicsExtractor graphics, final float x, final float y, final float width, final float height,
                    final float alpha, final LocatorBarGeometry.Borders borders) {
        final var image = this.image(BACKGROUND);
        if (image == null) {
            return;
        }
        // Native applies the texture's nineslice_size and base_size; the pinned default is [5, 1, 5, 1].
        final float sourceWidth = image.width();
        final float sourceHeight = image.height();
        final float baseWidth = borders.baseWidth() > 0 ? borders.baseWidth() : sourceWidth;
        final float baseHeight = borders.baseHeight() > 0 ? borders.baseHeight() : sourceHeight;
        final float borderLeft = Math.min(borders.left(), width / 2);
        final float borderRight = Math.min(borders.right(), width / 2);
        final float borderTop = Math.min(borders.top(), height / 2);
        final float borderBottom = Math.min(borders.bottom(), height / 2);
        final float sourceLeft = Math.min(borderLeft * sourceWidth / baseWidth, sourceWidth / 2);
        final float sourceRight = Math.min(borderRight * sourceWidth / baseWidth, sourceWidth / 2);
        final float sourceTop = Math.min(borderTop * sourceHeight / baseHeight, sourceHeight / 2);
        final float sourceBottom = Math.min(borderBottom * sourceHeight / baseHeight, sourceHeight / 2);
        final float[] targetX = {x, x + borderLeft, x + width - borderRight, x + width};
        final float[] targetY = {y, y + borderTop, y + height - borderBottom, y + height};
        final float[] sourceX = {0, sourceLeft, sourceWidth - sourceRight, sourceWidth};
        final float[] sourceY = {0, sourceTop, sourceHeight - sourceBottom, sourceHeight};
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 3; column++) {
                image.region(graphics, targetX[column], targetY[row], targetX[column + 1] - targetX[column],
                    targetY[row + 1] - targetY[row], sourceX[column], sourceY[row],
                    sourceX[column + 1] - sourceX[column], sourceY[row + 1] - sourceY[row],
                    LocatorBarProjection.alpha(-1, alpha));
            }
        }
    }

    void clear() {
        this.images.clear();
        this.failures.clear();
        for (final Image image : this.builtinImages.values()) {
            Minecraft.getInstance().getTextureManager().release(image.id());
        }
        this.builtinImages.clear();
    }

    private static final class Builtin {
        // The bundled layer alone: the same conversion the accepted lookup applies below server packs.
        private static final UiTextureSources TEXTURES = UiTextureSources.of(List.of());
    }

    record Image(Identifier id, int width, int height, Object source) {
        void draw(final GuiGraphicsExtractor graphics, final float x, final float y,
                  final float width, final float height, final int color) {
            final float left = markerEdge(x);
            final float top = markerEdge(y);
            this.region(graphics, left, top, markerEdge(x + width) - left, markerEdge(y + height) - top,
                    0, 0, this.width, this.height, color);
        }

        // At GUI x=256 the captured marker threshold moves from 3/8 to 1/4 of a pixel at scale two.
        // Quantize each vertex to binary16 before deciding which pixel owns the edge.
        static float markerEdge(final float coordinate) {
            return Float.float16ToFloat(Float.floatToFloat16(coordinate));
        }

        void region(final GuiGraphicsExtractor graphics, final float x, final float y,
                    final float width, final float height, final float u, final float v,
                    final float sourceWidth, final float sourceHeight, final int color) {
            if (!Float.isFinite(width) || !Float.isFinite(height) || width == 0 || height == 0
                    || sourceWidth <= 0 || sourceHeight <= 0) {
                return;
            }
            graphics.pose().pushMatrix();
            try {
                graphics.pose().translate(x, y);
                graphics.pose().scale(width / sourceWidth, height / sourceHeight);
                graphics.blit(GuiPipeline.TEXTURED, this.id, 0, 0, u, v,
                        (int) sourceWidth, (int) sourceHeight, (int) sourceWidth, (int) sourceHeight,
                        this.width, this.height, color);
            } finally {
                graphics.pose().popMatrix();
            }
        }
    }

}
