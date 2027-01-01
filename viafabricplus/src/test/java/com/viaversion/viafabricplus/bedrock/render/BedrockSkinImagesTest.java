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
package com.viaversion.viafabricplus.bedrock.render;

import java.awt.image.BufferedImage;
import java.util.List;
import net.raphimc.viabedrock.protocol.model.SkinData;
import net.pistonmaster.cubeconverter.model.element.Cube;
import net.pistonmaster.cubeconverter.model.element.Bone;
import net.pistonmaster.cubeconverter.model.impl.bedrock.BedrockGeometryModel;
import net.pistonmaster.cubeconverter.util.element.Vec2;
import net.pistonmaster.cubeconverter.util.element.Vec3;
import net.pistonmaster.cubeconverter.util.element.UVMap;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BedrockSkinImagesTest {

    @Test
    void doubleSizeTexturesUseTheDeclaredGeometryAtlasForEveryHeadFace() {
        final BufferedImage source = new BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 128; y++) {
            for (int x = 0; x < 128; x++) {
                source.setRGB(x, y, 0xFF000000 | y << 12 | x);
            }
        }
        for (final int nativeSize : new int[] {64, 128}) {
            final var model = head(nativeSize);
            final BufferedImage atlas = BedrockSkinImages.javaHeadTexture(source, model);
            if (nativeSize == 64) {
                assertSame(source, atlas);
            } else {
                assertNotSame(source, atlas);
            }
            for (final int offset : new int[] {0, 32}) {
                for (final var uv : UVMap.fromBoxUV(new Vec3(8, 8, 8), new Float[]{(float) offset, 0F}, false).getUvMap().values()) {
                    for (int y = Math.round(Math.min(uv[1], uv[3]) * 2); y < Math.round(Math.max(uv[1], uv[3]) * 2); y++) {
                        for (int x = Math.round(Math.min(uv[0], uv[2]) * 2); x < Math.round(Math.max(uv[0], uv[2]) * 2); x++) {
                            assertEquals(source.getRGB(x * 64 / nativeSize, y * 64 / nativeSize), atlas.getRGB(x, y));
                        }
                    }
                }
            }
        }
        assertEquals(0xFF018018, source.getRGB(24, 24));
    }

    private static BedrockGeometryModel head(final int textureSize) {
        final var model = new BedrockGeometryModel("geometry.head", new Vec2(textureSize, textureSize));
        final var bone = new Bone("head", new Vec3(0, 0, 0), new Vec3(0, 0, 0));
        for (final int offset : new int[] {0, 32}) {
            final var cube = new Cube(new Vec3(0, 0, 0), new Vec3(-4, 24, -4), new Vec3(8, 8, 8),
                new Vec3(0, 0, 0), false, UVMap.fromBoxUV(new Vec3(8, 8, 8), new Float[]{(float) offset, 0F}, false));
            cube.setInflate(offset == 0 ? 0 : .25F);
            bone.getCubes().put(offset, cube);
        }
        model.bones().add(bone);
        return model;
    }

    @Test
    void legacyHeadAndHatKeepTheirPixelsAtJavaGlyphCoordinates() {
        for (final int scale : new int[] {1, 2, 4}) {
            final BufferedImage legacy = new BufferedImage(64 * scale, 32 * scale, BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < legacy.getHeight(); y++) {
                for (int x = 0; x < legacy.getWidth(); x++) {
                    legacy.setRGB(x, y, 0xFF000000 | y << 12 | x);
                }
            }
            final BufferedImage square = BedrockSkinImages.javaHeadTexture(legacy);
            assertEquals(64 * scale, square.getHeight());
            for (final int faceX : new int[] {8, 40}) {
                for (int y = 8 * scale; y < 16 * scale; y++) {
                    for (int x = faceX * scale; x < (faceX + 8) * scale; x++) {
                        assertEquals(legacy.getRGB(x, y), square.getRGB(x, y));
                    }
                }
            }
            assertEquals(0, square.getRGB(8 * scale, 40 * scale));
            assertEquals(32 * scale, legacy.getHeight());
        }
    }

    @Test
    void squareAndCustomAtlasImagesRemainUnchanged() {
        for (final int[] size : new int[][] {{64, 64}, {128, 128}, {32, 32}, {256, 128 + 1}}) {
            final BufferedImage source = new BufferedImage(size[0], size[1], BufferedImage.TYPE_INT_ARGB);
            assertSame(source, BedrockSkinImages.javaHeadTexture(source));
        }
    }

    @Test
    void bulkPixelsKeepStraightAlphaAndSwapRedAndBlueForEveryImageLayout() {
        for (final int type : new int[]{BufferedImage.TYPE_INT_ARGB, BufferedImage.TYPE_4BYTE_ABGR}) {
            final BufferedImage image = new BufferedImage(2, 2, type);
            image.setRGB(0, 0, 0x80FF0000);
            image.setRGB(1, 0, 0x0000FF00);
            image.setRGB(0, 1, 0xFF123456);
            image.setRGB(1, 1, 0x40000080);
            assertArrayEquals(new int[]{0x800000FF, 0x0000FF00, 0xFF563412, 0x40800000}, BedrockSkinImages.abgrPixels(image));
        }
    }

    @Test
    void croppedSkinsCompareAndUploadOnlyTheVisiblePixelsAcrossLayouts() {
        final BufferedImage atlas = new BufferedImage(6, 5, BufferedImage.TYPE_INT_ARGB);
        final BufferedImage crop = atlas.getSubimage(2, 1, 2, 2);
        final BufferedImage copy = new BufferedImage(2, 2, BufferedImage.TYPE_4BYTE_ABGR);
        atlas.setRGB(0, 0, 0xFFFFFFFF);
        atlas.setRGB(3, 2, 0x80123456);
        copy.setRGB(1, 1, 0x80123456);
        assertTrue(BedrockSkinImages.sameSkin(crop, copy));
        assertArrayEquals(new int[]{0, 0, 0, 0x80563412}, BedrockSkinImages.abgrPixels(crop));
        atlas.setRGB(3, 2, 0x81123456);
        assertFalse(BedrockSkinImages.sameSkin(crop, copy));
    }

    @Test
    void repeatedSkinTransportsMatchByPixelsAndEveryOtherSkinValue() {
        final SkinData skin = skin(0xFF336699, 0x80FFFFFF, 2F, "{}");
        assertTrue(BedrockSkinImages.sameSkin(skin, skin(0xFF336699, 0x80FFFFFF, 2F, "{}")),
                "A republished transport decodes new images with the same pixels");
        assertFalse(BedrockSkinImages.sameSkin(skin, skin(0xFF336699, 0x81FFFFFF, 2F, "{}")), "A cape alpha change is a new skin");
        assertFalse(BedrockSkinImages.sameSkin(skin, skin(0xFF336698, 0x80FFFFFF, 2F, "{}")), "A body pixel change is a new skin");
        assertFalse(BedrockSkinImages.sameSkin(skin, skin(0xFF336699, 0x80FFFFFF, 3F, "{}")), "An animation frame count change is a new skin");
        assertFalse(BedrockSkinImages.sameSkin(skin, skin(0xFF336699, 0x80FFFFFF, 2F, "{\"format_version\":\"1.12.0\"}")),
                "A geometry change is a new skin");
    }

    private static SkinData skin(final int body, final int cape, final float frames, final String geometry) {
        return new SkinData("skin", "{\"geometry\":{\"default\":\"geometry.humanoid.custom\"}}", image(64, body),
                List.of(new SkinData.AnimationData(image(32, body), 1, frames, 0)), image(16, cape), geometry, "1.21.0", "",
                false, false, false, false, "cape", "skin-full", "wide", "#0", List.of(), List.of(), false, "", "");
    }

    private static BufferedImage image(final int size, final int argb) {
        final BufferedImage image = new BufferedImage(size, size / 2, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < size; x++) {
                image.setRGB(x, y, argb);
            }
        }
        return image;
    }

}
