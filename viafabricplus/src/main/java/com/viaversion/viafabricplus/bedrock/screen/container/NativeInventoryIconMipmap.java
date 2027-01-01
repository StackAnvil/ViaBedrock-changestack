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
package com.viaversion.viafabricplus.bedrock.screen.container;

import com.google.common.collect.MapMaker;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import com.viaversion.viafabricplus.bedrock.render.BedrockDynamicTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.cuboid.ItemTransform;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * Mipmapped, blended block faces in native UI slots. Native 1.26.60.5 samples UI block icons with mipmaps and blends
 * them over the slot. In paired 1280 x 694 captures (UI scale 2) block tops show mip level 1: the oak leaves top mixes
 * the slot gray at alpha steps of 1/4, the 2 x 2 box average of the binary leaf alpha, and opaque tops look softened.
 * At 2560 x 1440 (UI scale 5) every face shows level 0. Java draws GUI block items from the block atlas without mipmaps
 * and with an alpha cutout.
 *
 * <p>Icons are flat-shaded orthographic quads, so the GPU's texel footprint is the same over a whole face. Each face
 * picks the level a nearest-mipmap sampler would: log2 of the larger texel step per screen pixel, rounded, with level 0
 * for magnified faces. Faces above level 0 draw that level's box-filtered sprite with the translucent item pipeline;
 * the item atlas stores premultiplied colors and blends them over the slot like native. Side faces stay at level 0
 * from UI scale 2 up, and every face does from UI scale 3 up.
 */
public final class NativeInventoryIconMipmap {

    private static final int MAX_TEXTURES = 256;
    private static final Map<ItemQuads, Mipped> MIPPED = new MapMaker().weakKeys().makeMap();
    private static final Map<Identifier, MipTexture> TEXTURES = new HashMap<>();

    private NativeInventoryIconMipmap() {
    }

    /** The quads a native UI slot draws at this many screen pixels per GUI unit, with minified faces mipmapped. */
    public static ItemQuads quads(final ItemTransform transform, final Matrix4fc localTransform, final int pixelsPerUnit,
                                  final ItemQuads quads) {
        final Mipped cached = MIPPED.get(quads);
        if (cached != null && cached.pixelsPerUnit == pixelsPerUnit && cached.transform.equals(transform)) {
            return cached.quads;
        }
        final Matrix4f toPixels = toPixels(transform, localTransform, pixelsPerUnit);
        final List<BakedQuad> result = new ArrayList<>(quads.all().size());
        boolean changed = false;
        for (final BakedQuad quad : quads.all()) {
            final BakedQuad mipped = mip(toPixels, quad);
            changed |= mipped != quad;
            result.add(mipped);
        }
        final ItemQuads output = changed ? ItemQuads.split(result) : quads;
        MIPPED.put(quads, new Mipped(transform, pixelsPerUnit, output));
        return output;
    }

    /** Model space to item atlas pixels, as GuiItemAtlas and the layer's item transform set up the pose. */
    static Matrix4f toPixels(final ItemTransform transform, final Matrix4fc localTransform, final int pixelsPerUnit) {
        final PoseStack pose = new PoseStack();
        pose.scale(16 * pixelsPerUnit, -16 * pixelsPerUnit, 16 * pixelsPerUnit);
        transform.apply(false, pose.last());
        pose.last().mulPose(localTransform);
        return new Matrix4f(pose.last().pose());
    }

    /**
     * The GPU level of detail of a flat parallelogram face under an orthographic view: log2 of the larger length of the
     * texel coordinate derivatives along screen x and y. Positions are in model space and texels in sprite texels. A
     * face seen edge-on has an infinite level of detail.
     */
    static float lod(final Matrix4fc toPixels, final Vector3fc[] positions, final float[][] texels) {
        final Vector3f a = toPixels.transformDirection(positions[1].sub(positions[0], new Vector3f()));
        final Vector3f b = toPixels.transformDirection(positions[2].sub(positions[1], new Vector3f()));
        final float det = a.x * b.y - b.x * a.y;
        if (Math.abs(det) < 1E-6F) {
            return Float.POSITIVE_INFINITY;
        }
        final float du1 = texels[1][0] - texels[0][0];
        final float dv1 = texels[1][1] - texels[0][1];
        final float du2 = texels[2][0] - texels[1][0];
        final float dv2 = texels[2][1] - texels[1][1];
        // d(texel)/d(screen) = T * inverse(J), with J = [a b] in screen x and y and T = [d1 d2] in texels.
        final float dudx = (du1 * b.y - du2 * a.y) / det;
        final float dvdx = (dv1 * b.y - dv2 * a.y) / det;
        final float dudy = (du2 * a.x - du1 * b.x) / det;
        final float dvdy = (dv2 * a.x - dv1 * b.x) / det;
        final double rho = Math.max(Math.hypot(dudx, dvdx), Math.hypot(dudy, dvdy));
        return (float) (Math.log(rho) / Math.log(2));
    }

    /** The level a nearest-mipmap sampler reads for this level of detail: the nearest level, 0 when magnified. */
    static int level(final float lod, final int maxLevel) {
        if (!(lod > .5F)) {
            return 0;
        }
        return (int) Math.min(maxLevel, Math.ceil(lod + .5F) - 1);
    }

    /** Box-filters ARGB pixels down by the given number of levels, averaging color and alpha separately like a mip chain. */
    static int[] downsample(final int[] argb, final int width, final int height, final int level) {
        int[] pixels = argb;
        int w = width;
        int h = height;
        for (int i = 0; i < level; i++) {
            final int nw = Math.max(1, w >> 1);
            final int nh = Math.max(1, h >> 1);
            final int[] next = new int[nw * nh];
            for (int y = 0; y < nh; y++) {
                for (int x = 0; x < nw; x++) {
                    final int x1 = Math.min(w - 1, x * 2 + 1);
                    final int y1 = Math.min(h - 1, y * 2 + 1);
                    next[y * nw + x] = average(pixels[y * 2 * w + x * 2], pixels[y * 2 * w + x1], pixels[y1 * w + x * 2], pixels[y1 * w + x1]);
                }
            }
            pixels = next;
            w = nw;
            h = nh;
        }
        return pixels;
    }

    private static int average(final int c0, final int c1, final int c2, final int c3) {
        int result = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            final int sum = (c0 >>> shift & 0xFF) + (c1 >>> shift & 0xFF) + (c2 >>> shift & 0xFF) + (c3 >>> shift & 0xFF);
            result |= (sum + 2 >> 2) << shift;
        }
        return result;
    }

    private static BakedQuad mip(final Matrix4fc toPixels, final BakedQuad quad) {
        final TextureAtlasSprite sprite = quad.materialInfo().sprite();
        if (sprite.contents().isAnimated()) {
            return quad;
        }
        final int width = sprite.contents().width();
        final int height = sprite.contents().height();
        final float spanU = sprite.getU1() - sprite.getU0();
        final float spanV = sprite.getV1() - sprite.getV0();
        final float[][] local = new float[4][2];
        for (int i = 0; i < 4; i++) {
            local[i][0] = (UVPair.unpackU(quad.packedUV(i)) - sprite.getU0()) / spanU;
            local[i][1] = (UVPair.unpackV(quad.packedUV(i)) - sprite.getV0()) / spanV;
        }
        final float[][] texels = new float[3][];
        for (int i = 0; i < 3; i++) {
            texels[i] = new float[]{local[i][0] * width, local[i][1] * height};
        }
        final int maxLevel = 31 - Integer.numberOfLeadingZeros(Math.min(width, height));
        final float lod = lod(toPixels, new Vector3fc[]{quad.position0(), quad.position1(), quad.position2()}, texels);
        // A face seen edge-on covers no pixels.
        final int level = Float.isFinite(lod) ? level(lod, maxLevel) : 0;
        if (level == 0) {
            return quad;
        }
        final Identifier texture = texture(sprite, level);
        if (texture == null) {
            return quad;
        }
        final var material = quad.materialInfo();
        return new BakedQuad(quad.position0(), quad.position1(), quad.position2(), quad.position3(),
                UVPair.pack(local[0][0], local[0][1]), UVPair.pack(local[1][0], local[1][1]),
                UVPair.pack(local[2][0], local[2][1]), UVPair.pack(local[3][0], local[3][1]), quad.direction(),
                new BakedQuad.MaterialInfo(sprite, material.layer(), RenderTypes.itemTranslucent(texture), material.itemGlintRenderType(),
                        material.itemGlintSpecialRenderType(), material.tintIndex(), material.shadeDirectionOverride(), material.lightEmission()));
    }

    /** The texture of one mip level of a sprite, made from its source image, or null when that image is unavailable. */
    private static Identifier texture(final TextureAtlasSprite sprite, final int level) {
        final Identifier name = sprite.contents().name();
        final Identifier id = Identifier.fromNamespaceAndPath("viafabricplus-bedrock",
                "ui_icon_mip/" + name.getNamespace() + "/" + name.getPath() + "/" + level);
        final MipTexture existing = TEXTURES.get(id);
        if (existing != null && existing.sprite == sprite) {
            return existing.available ? id : null;
        }
        final var textureManager = Minecraft.getInstance().getTextureManager();
        if (existing != null) {
            TEXTURES.remove(id);
            if (existing.available) {
                textureManager.release(id);
            }
        }
        if (TEXTURES.size() >= MAX_TEXTURES) {
            return null;
        }
        final int[] source = sourcePixels(name, sprite.contents().width(), sprite.contents().height());
        if (source == null) {
            TEXTURES.put(id, new MipTexture(sprite, false));
            return null;
        }
        final int width = Math.max(1, sprite.contents().width() >> level);
        final int height = Math.max(1, sprite.contents().height() >> level);
        final int[] pixels = downsample(source, sprite.contents().width(), sprite.contents().height(), level);
        final NativeImage image = new NativeImage(width, height, false);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                image.setPixel(x, y, pixels[y * width + x]);
            }
        }
        textureManager.registerProvider(id, new BedrockDynamicTexture(id::toString, image));
        TEXTURES.put(id, new MipTexture(sprite, true));
        return id;
    }

    /**
     * The first frame of a sprite's source image. The atlas copy fills fully transparent texels with their nearest
     * opaque color, but native's mip levels average the stored colors of those texels too.
     */
    private static int[] sourcePixels(final Identifier sprite, final int width, final int height) {
        final Optional<Resource> resource = Minecraft.getInstance().getResourceManager()
                .getResource(sprite.withPath(path -> "textures/" + path + ".png"));
        if (resource.isEmpty()) {
            return null;
        }
        try (InputStream input = resource.get().open();
             NativeImage image = NativeImage.read(input)) {
            if (image.getWidth() < width || image.getHeight() < height) {
                return null;
            }
            final int[] pixels = new int[width * height];
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    pixels[y * width + x] = image.getPixel(x, y);
                }
            }
            return pixels;
        } catch (final IOException _) {
            return null;
        }
    }

    private record Mipped(ItemTransform transform, int pixelsPerUnit, ItemQuads quads) {
    }

    private record MipTexture(TextureAtlasSprite sprite, boolean available) {
    }

}
