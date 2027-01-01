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

import net.pistonmaster.stackanvil.persona.PersonaAssembler;
import net.pistonmaster.stackanvil.persona.PersonaModel;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

import javax.imageio.ImageIO;

final class BedrockPersonaAssemblerTest {

    @ParameterizedTest
    @ValueSource(strings = {"", "f"})
    void retainsIndependentLimbTintsFromTheSameAnimatedPack(final String sourceFlags)
            throws Exception {
        final var preview =
                new PersonaModel.Converted(
                        new BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB),
                        """
                        {"minecraft:geometry":[{"description":{"identifier":"geometry.test","texture_width":128,"texture_height":128},
                          "bones":[{"name":"root"},{"name":"leftarm","parent":"root"},{"name":"rightarm","parent":"root"}]}]}
                        """,
                        "{\"geometry\":{\"default\":\"geometry.test\"}}",
                        List.of());
        final String id = UUID.randomUUID().toString();
        final var source = new BufferedImage(32, 64, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 64; y++) {
            for (int x = 0; x < 32; x++) {
                source.setRGB(x, y, 0xFFCC9966);
            }
        }
        final var png = new ByteArrayOutputStream();
        ImageIO.write(source, "png", png);
        final byte[] tga = new byte[18 + 32 * 64 * 4];
        tga[2] = 2;
        tga[12] = 32;
        tga[14] = 64;
        tga[16] = 32;
        tga[17] = 32;
        for (int pixel = 0; pixel < 32 * 64; pixel++) {
            tga[18 + pixel * 4 + 2] = (byte) 255;
        }
        final var pack =
                new BedrockMarketplaceAssets.Pack(
                        id,
                        Map.of(
                                "piece.meta.json",
                                """
                                {"piece_type":"persona_arms","tint_base_color":{"r_color":"#CC9966"},"geometry_sources":[
                                 {"geometry":"geometry.arms","texture":"source.png","tint_map":"mask.tga","animated":true,"frames":2}]}
                                """
                                        .getBytes(StandardCharsets.UTF_8),
                                "piece.geometry.json",
                                """
                                {"geometry.arms":{"bones":[
                                  {"name":"leftarm","parent":"root","cubes":[{"origin":[0,0,0],"size":[1,1,1],"uv":[0,0]}]},
                                  {"name":"rightarm","parent":"root","cubes":[{"origin":[0,0,0],"size":[1,1,1],"uv":[0,0]}]}]}}
                                """
                                        .getBytes(StandardCharsets.UTF_8),
                                "source.png",
                                png.toByteArray(),
                                "mask.tga",
                                tga));
        final var starter =
                BedrockPersonaProfileTest.starterSlot(BedrockCharacterProfiles.Starter.STEVE);
        final var profile = starter.profile().deepCopy();
        final var entries =
                profile.getAsJsonObject("personaCollection").getAsJsonArray("universalApp");
        entries.add(
                JsonParser.parseString(
                        "{\"id\":\""
                                + id
                                + "/"
                                + sourceFlags
                                + "l\",\"col\":[\"#FFB03020\",\"#0\",\"#0\",\"#0\"]}"));
        entries.add(
                JsonParser.parseString(
                        "{\"id\":\""
                                + id
                                + "/"
                                + sourceFlags
                                + "r\",\"col\":[\"#FF2030B0\",\"#0\",\"#0\",\"#0\"]}"));
        final var slot =
                new BedrockCharacterProfiles.Slot(
                        starter.number(),
                        starter.arm(),
                        starter.skinColor(),
                        starter.pieceIds(),
                        starter.profileHash(),
                        profile);
        final var assembled = PersonaAssembler.assemble(preview, slot, Map.of(id, pack));
        final var animation = assembled.animations().getFirst();
        final var bones =
                JsonParser.parseString(assembled.geometry())
                        .getAsJsonObject()
                        .getAsJsonArray("minecraft:geometry")
                        .get(1)
                        .getAsJsonObject()
                        .getAsJsonArray("bones");
        final int left =
                bones.get(1)
                        .getAsJsonObject()
                        .getAsJsonArray("cubes")
                        .get(0)
                        .getAsJsonObject()
                        .getAsJsonArray("uv")
                        .get(0)
                        .getAsInt();
        final int right =
                bones.get(2)
                        .getAsJsonObject()
                        .getAsJsonArray("cubes")
                        .get(0)
                        .getAsJsonObject()
                        .getAsJsonArray("uv")
                        .get(0)
                        .getAsInt();
        assertNotEquals(left, right);
        for (int frame = 0; frame < 2; frame++) {
            assertEquals(0xFFAF3020, animation.image().getRGB(left, frame * 32));
            assertEquals(0xFF202FB0, animation.image().getRGB(right, frame * 32));
        }
    }

    @Test
    void combinesDifferentLoopsAndFiltersUnusedBodyVariants() throws Exception {
        final var preview =
                new PersonaModel.Converted(
                        new BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB),
                        """
                        {"minecraft:geometry":[{"description":{"identifier":"geometry.test","texture_width":128,"texture_height":128},
                          "bones":[{"name":"root"},{"name":"leftarmarmor","parent":"root","cubes":[{}]}]}]}
                        """,
                        "{\"geometry\":{\"default\":\"geometry.test\"}}",
                        List.of());
        final String metadata =
                """
                {"geometry_sources":[
                  {"geometry":"geometry.left","texture":"first.png","animated":true,"frames":2,"arm_size":"wide","body_size":"medium"},
                  {"geometry":"geometry.right","texture":"second.png","animated":true,"frames":4,"arm_size":"wide","body_size":"medium"},
                  {"geometry":"geometry.unused","texture":"missing.png","animated":true,"frames":5,"arm_size":"slim","body_size":"medium"}]}
                """;
        final String geometry =
                """
                {"format_version":"1.8.0",
                 "geometry.left":{"bones":[{"name":"leftArmArmor","parent":"root","cubes":[{"origin":[0,0,0],"size":[1,1,1],"uv":[0,0]}]}]},
                 "geometry.right":{"bones":[{"name":"rightArmArmor","parent":"root","cubes":[{"origin":[0,0,0],"size":[1,1,1],"uv":{"north":{"uv":[0,0],"uv_size":[1,1]}}}]}]}}
                """;
        final var pack =
                new BedrockMarketplaceAssets.Pack(
                        "pack",
                        Map.of(
                                "piece.meta.json",
                                metadata.getBytes(StandardCharsets.UTF_8),
                                "piece.geometry.json",
                                geometry.getBytes(StandardCharsets.UTF_8),
                                "first.png",
                                strip(2),
                                "second.png",
                                strip(4)));
        final var slot =
                BedrockPersonaProfileTest.starterSlot(BedrockCharacterProfiles.Starter.STEVE);
        final var result = PersonaAssembler.assemble(preview, slot, Map.of(pack.id(), pack));
        final var animation = result.animations().getFirst();
        assertEquals(4, animation.frames());
        for (int frame = 0; frame < 4; frame++) {
            assertEquals(0xFF000001 + frame % 2, animation.image().getRGB(0, frame * 32));
            assertEquals(0xFF000001 + frame % 4, animation.image().getRGB(32, frame * 32));
        }
        final var models =
                JsonParser.parseString(result.geometry())
                        .getAsJsonObject()
                        .getAsJsonArray("minecraft:geometry");
        assertFalse(
                models.get(0)
                        .getAsJsonObject()
                        .getAsJsonArray("bones")
                        .get(1)
                        .getAsJsonObject()
                        .has("cubes"));
        final var bones = models.get(1).getAsJsonObject().getAsJsonArray("bones");
        final JsonObject right =
                bones.get(2).getAsJsonObject().getAsJsonArray("cubes").get(0).getAsJsonObject();
        assertEquals(
                32,
                right.getAsJsonObject("uv")
                        .getAsJsonObject("north")
                        .getAsJsonArray("uv")
                        .get(0)
                        .getAsInt());
        final JsonObject rightRecipe = slot.profile().deepCopy();
        final JsonObject arm = new JsonObject();
        arm.addProperty("id", pack.id() + "/r");
        rightRecipe.getAsJsonObject("personaCollection").getAsJsonArray("universalApp").add(arm);
        final var rightSlot =
                new BedrockCharacterProfiles.Slot(
                        slot.number(),
                        slot.arm(),
                        slot.skinColor(),
                        Stream.concat(
                                        slot.pieceIds().stream(),
                                        Stream.of(pack.id() + "/r"))
                                .toList(),
                        slot.profileHash(),
                        rightRecipe);
        final var rightOnly =
                PersonaAssembler.assemble(preview, rightSlot, Map.of(pack.id(), pack));
        final var rightModels =
                JsonParser.parseString(rightOnly.geometry())
                        .getAsJsonObject()
                        .getAsJsonArray("minecraft:geometry");
        assertTrue(
                rightModels
                        .get(0)
                        .getAsJsonObject()
                        .getAsJsonArray("bones")
                        .get(1)
                        .getAsJsonObject()
                        .has("cubes"));
        final var rightBones = rightModels.get(1).getAsJsonObject().getAsJsonArray("bones");
        assertFalse(rightBones.get(1).getAsJsonObject().has("cubes"));
        assertTrue(rightBones.get(2).getAsJsonObject().has("cubes"));
        assertTrue(
                JsonParser.parseString(preview.geometry())
                        .getAsJsonObject()
                        .getAsJsonArray("minecraft:geometry")
                        .get(0)
                        .getAsJsonObject()
                        .getAsJsonArray("bones")
                        .get(1)
                        .getAsJsonObject()
                        .has("cubes"));
    }

    private static byte[] strip(final int frames) throws Exception {
        final BufferedImage image = new BufferedImage(32, frames * 32, BufferedImage.TYPE_INT_ARGB);
        for (int frame = 0; frame < frames; frame++) {
            image.setRGB(0, frame * 32, 0xFF000001 + frame);
        }
        final ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(image, "png", output);
        return output.toByteArray();
    }

}
