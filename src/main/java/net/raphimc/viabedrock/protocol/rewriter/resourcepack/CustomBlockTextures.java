/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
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
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package net.raphimc.viabedrock.protocol.rewriter.resourcepack;

import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.api.resourcepack.content.Content;
import net.pistonmaster.cubeconverter.resource.Flipbook;
import net.raphimc.viabedrock.api.resourcepack.ui.JsonUiProgram;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;

import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;

/** Reuses decoded images and alpha summaries for one block compilation or conversion pass. */
public final class CustomBlockTextures {

    private static final String MISSING_TILE = "textures/blocks/missing_tile";

    private final ResourcePackStorage storage;
    private final Map<Flipbook, Boolean> animations = new HashMap<>();
    private final Map<String, Content.LazyImage> images = new HashMap<>();
    private final Map<Content.LazyImage, Transparency> transparency = new IdentityHashMap<>();
    private Content.LazyImage missingTile;
    private boolean missingTileResolved;

    public CustomBlockTextures(final ResourcePackStorage storage) {
        this.storage = storage;
    }

    public Content.LazyImage get(final String texture) {
        return this.get(texture, 0, 0);
    }

    public Content.LazyImage get(final String texture, final int index, final int variant) {
        final Flipbook animation = this.animation(texture, index, variant);
        return this.image(animation == null ? this.storage.getTextures().terrainTexture(texture, index) : animation.path());
    }

    public Flipbook animation(final String texture) {
        return this.animation(texture, 0, 0);
    }

    public Flipbook animation(final String texture, final int index, final int variant) {
        final Flipbook flipbook = this.storage.resources().flipbook(texture, index, variant);
        if (flipbook == null) {
            return null;
        }
        return this.animations.computeIfAbsent(flipbook, tile -> {
            final var strip = this.image(tile.path());
            final var pixels = strip == null ? null : strip.getImage();
            return pixels != null && tile.fits(pixels.getWidth(), pixels.getHeight());
        }) ? flipbook : null;
    }

    private Content.LazyImage image(final String path) {
        if (path == null) {
            return null;
        }
        if (!this.images.containsKey(path)) {
            this.images.put(path, this.find(path));
        }
        return this.images.get(path);
    }

    /**
     * Like {@link #get}, but a texture that does not resolve becomes the vanilla {@code missing_tile} sprite. Native
     * 1.26.60.5 drew that sprite for a material whose texture had no terrain entry and for one whose image file was
     * absent. Texture names with a vanilla Java sprite stay unresolved here, and their callers use that sprite.
     */
    public Content.LazyImage resolve(final String texture) {
        final Content.LazyImage image = this.get(texture);
        if (image != null || CustomBlockResourceRewriter.vanillaTexture(texture) != null) {
            return image;
        }
        if (!this.missingTileResolved) {
            this.missingTile = this.find(MISSING_TILE);
            if (this.missingTile == null) {
                final byte[] bundled = JsonUiProgram.builtinFile(MISSING_TILE + ".png");
                this.missingTile = bundled == null ? null : new Content.LazyImage(bundled, "png");
            }
            this.missingTileResolved = true;
        }
        return this.missingTile;
    }

    public boolean hasOpaquePixels(final Content.LazyImage texture) {
        return texture != null && this.transparency.computeIfAbsent(texture, CustomBlockTextures::analyze).opaque();
    }

    public boolean hasVisiblePixels(final Content.LazyImage texture, final String method) {
        return texture == null || method.equals("opaque")
                || this.transparency.computeIfAbsent(texture, CustomBlockTextures::analyze).visible(method);
    }

    private Content.LazyImage find(final String path) {
        for (ResourcePack pack : this.storage.getPackStackTopToBottom()) {
            final Content.LazyImage image = pack.content().getShortnameImage(path);
            if (image != null) {
                return image;
            }
        }
        return null;
    }

    static Transparency analyze(final Content.LazyImage texture) {
        final BufferedImage image;
        try {
            image = texture.getImage();
        } catch (final RuntimeException e) {
            return new Transparency(false, -1);
        }
        if (image == null) {
            return new Transparency(false, -1);
        }
        if (!image.getColorModel().hasAlpha()) {
            return new Transparency(true, 255);
        }
        boolean opaque = true;
        int maximumAlpha = 0;
        final int[] row = new int[image.getWidth()];
        for (int y = 0; y < image.getHeight(); y++) {
            image.getRGB(0, y, row.length, 1, row, 0, row.length);
            for (int pixel : row) {
                final int alpha = pixel >>> 24;
                opaque &= alpha == 255;
                maximumAlpha = Math.max(maximumAlpha, alpha);
            }
            if (!opaque && maximumAlpha == 255) {
                break;
            }
        }
        return new Transparency(opaque, maximumAlpha);
    }

    record Transparency(boolean opaque, int maximumAlpha) {

        boolean visible(final String method) {
            return this.maximumAlpha == -1 || this.maximumAlpha >= (method.startsWith("alpha_test") ? 128 : 1);
        }
    }

}
