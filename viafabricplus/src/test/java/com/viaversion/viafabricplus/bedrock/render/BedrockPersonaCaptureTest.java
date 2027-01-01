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

import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonParser;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import net.raphimc.viabedrock.protocol.model.SkinData;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import static org.junit.jupiter.api.Assertions.*;

/** Runs against a private native login capture without adding account data to the test fixtures. */
final class BedrockPersonaCaptureTest {

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_PERSONA_CAPTURE", matches = ".+")
    void rendersEveryAnimatedSurfaceFromNativeClientData() throws Exception {
        final JsonObject capture = JsonParser.parseString(Files.readString(Path.of(System.getenv("STACKANVIL_PERSONA_CAPTURE")))).getAsJsonObject();
        final String geometry = decode(capture.get("SkinGeometryData").getAsString());
        final String patch = decode(capture.get("SkinResourcePatch").getAsString());
        final var image = image(capture.get("SkinData").getAsString(), capture.get("SkinImageWidth").getAsInt(),
            capture.get("SkinImageHeight").getAsInt());
        final List<SkinData.AnimationData> animations = new ArrayList<>();
        for (final var entry : capture.getAsJsonArray("AnimatedImageData")) {
            final JsonObject animation = entry.getAsJsonObject();
            animations.add(new SkinData.AnimationData(image(animation.get("Image").getAsString(),
                animation.get("ImageWidth").getAsInt(), animation.get("ImageHeight").getAsInt()),
                animation.get("Type").getAsInt(), animation.get("Frames").getAsFloat(),
                animation.get("AnimationExpression").getAsInt()));
        }
        final var parsed = PlayerSkinGeometry.personaGeometry(PlayerSkinGeometry.geometryName(patch, "default"), Map.of(
            1, PlayerSkinGeometry.geometryName(patch, "animated_face"),
            2, PlayerSkinGeometry.geometryName(patch, "animated_32x32"),
            3, PlayerSkinGeometry.geometryName(patch, "animated_128x128")), geometry, image, animations);
        assertNotNull(parsed);
        assertEquals(animations.size(), parsed.surfaces().size());
        for (final var surface : parsed.surfaces()) {
            final var animation = new BedrockSkinAnimation(surface.animation(), surface.model());
            final var first = animation.frame(0);
            final var last = animation.frame((int) surface.animation().frames() - 1);
            assertEquals(first.getWidth(), last.getWidth());
            assertEquals(first.getHeight(), last.getHeight());
            if (surface.animation().frames() > 1) {
                assertFalse(Arrays.equals(first.getRGB(0, 0, first.getWidth(), first.getHeight(), null, 0, first.getWidth()),
                    last.getRGB(0, 0, last.getWidth(), last.getHeight(), null, 0, last.getWidth())));
            }
        }
    }

    private static String decode(final String value) {
        return new String(Base64.getDecoder().decode(value), StandardCharsets.UTF_8);
    }

    private static BufferedImage image(final String value, final int width, final int height) {
        final byte[] data = Base64.getDecoder().decode(value);
        assertEquals(width * height * 4, data.length);
        final BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        for (int pixel = 0; pixel < width * height; pixel++) {
            final int offset = pixel * 4;
            image.setRGB(pixel % width, pixel / width, (data[offset + 3] & 255) << 24 | (data[offset] & 255) << 16
                | (data[offset + 1] & 255) << 8 | data[offset + 2] & 255);
        }
        return image;
    }

}
