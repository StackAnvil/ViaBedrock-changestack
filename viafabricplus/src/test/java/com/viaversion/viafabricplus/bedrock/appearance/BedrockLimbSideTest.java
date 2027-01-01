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

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonParser;

import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.persona_PieceType;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

final class BedrockLimbSideTest {

    @Test
    void changesSidesWithoutLosingTheRecipeSource() throws Exception {
        final String id = UUID.randomUUID().toString();
        for (final String source : List.of(id, id + "/f", id + "/d")) {
            for (final var before : BedrockLimbSide.values()) {
                final String original = before.recipe(source);
                assertEquals(before, BedrockLimbSide.fromRecipe(original));
                assertEquals(source, BedrockLimbSide.BOTH.recipe(original));
                for (final var after : BedrockLimbSide.values()) {
                    final String changed = after.recipe(original);
                    assertEquals(after, BedrockLimbSide.fromRecipe(changed));
                    assertEquals(original, before.recipe(changed));
                }
            }
        }
    }

    @Test
    void rejectsRecipesWhoseFlagsDoNotDescribeTheLimb() {
        final String id = UUID.randomUUID().toString();
        for (final String flags : List.of("/", "/e", "/de", "/df", "/lr", "/unknown", "/f/l")) {
            final String recipe = id + flags;
            assertFalse(BedrockLimbSide.supportsSides(recipe));
            for (final var side : BedrockLimbSide.values()) {
                assertThrows(IOException.class, () -> side.recipe(recipe));
            }
        }
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_LIMB_RECIPE_RESULT", matches = ".+")
    void matchesNativeRecipeEncodingAndPacketTypes() throws Exception {
        final var rows =
                JsonParser.parseString(
                                Files.readString(
                                        Path.of(System.getenv("STACKANVIL_LIMB_RECIPE_RESULT"))))
                        .getAsJsonArray();
        assertEquals(18, rows.size());
        for (final var element : rows) {
            final var row = element.getAsJsonObject();
            final var nativeType = persona_PieceType.getByValue(row.get("pieceType").getAsInt());
            final var side =
                switch (nativeType) {
                    case LeftArm, LeftLeg -> BedrockLimbSide.LEFT;
                    case RightArm, RightLeg -> BedrockLimbSide.RIGHT;
                    case Arms, Legs -> BedrockLimbSide.BOTH;
                    default ->
                                throw new AssertionError(
                                        "The native fixture contains a non-limb piece");
                };
            final String recipe = row.get("recipe").getAsString();
            final String base = recipe.split("/", 2)[0];
            final String source =
                switch (row.get("source").getAsString()) {
                    case "owned" -> base;
                    case "free" -> base + "/f";
                    case "default" -> base + "/d";
                    default ->
                                throw new AssertionError(
                                        "The native fixture contains an unknown source");
                };
            assertEquals(recipe, side.recipe(source));
            assertEquals(side, BedrockLimbSide.fromRecipe(recipe));
            final String category = nativeType.getValue() < 22 ? "persona_legs" : "persona_arms";
            assertEquals(
                    nativeType,
                    persona_PieceType.getByName(
                            BedrockLimbSide.fromRecipe(recipe).packetType(category)));
        }
    }

}
