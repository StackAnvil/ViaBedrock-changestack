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

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockActorAnimation;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockItemAnimation;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockBoneAnimation;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.pistonmaster.cubeconverter.model.impl.bedrock.BedrockGeometryModel;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

final class BedrockGeometryQueriesTest {

    @Test
    void samplesAbsoluteBindPivotsAcrossParentAnimationAndRenderConversion() throws Exception {
        final var geometry = BedrockGeometryModel.fromJson("""
                {"minecraft:geometry":[{"description":{"identifier":"geometry.query","texture_width":64,"texture_height":64},
                 "bones":[{"name":"body","pivot":[0,24,0],"rotation":[0,30,0]},
                  {"name":"rightArm","parent":"body","pivot":[-5,22,0]},
                  {"name":"rightItem","parent":"rightArm","pivot":[-6,15,1]}]}]}
                """).getFirst();
        final var queries = BedrockGeometryQueries.of(geometry);
        final var animation = BedrockBoneAnimation.parse(JsonParser.parseString("""
                {"bones":{"body":{"position":[0,12,0],"rotation":[20,40,0]},
                 "rightitem":{"position":[0,"q.get_default_bone_pivot('rightarm',1) - q.get_default_bone_pivot('rightitem','y') - 7", "-q.get_default_bone_pivot('rightitem',2)"]}}}
                """).getAsJsonObject());
        final var pose = animation.playback().sample(0, queries);
        assertEquals(0, pose.get("rightitem").position().y());
        assertEquals(-1, pose.get("rightitem").position().z());
        final var model = BedrockGeometry.animatedModel(geometry, Map.of());
        model.pose(pose);
        assertEquals(-5, pivot(queries, List.of("rightarm", 0)));
        assertEquals(22, pivot(queries, List.of("rightarm", "y")));
        assertEquals(-6, pivot(queries, List.of("rightitem", "x")));
        assertEquals(15, pivot(queries, List.of("rightitem", 1.9)));
        assertEquals(-6, pivot(queries, List.of("rightitem", -0.9)));
        assertEquals(0, pivot(queries, List.of("rightarm", 3)));
        assertEquals(0, pivot(queries, List.of("rightarm", -1)));
        assertEquals(0, pivot(queries, List.of("missing", 1)));
        assertEquals(0, pivot(queries, List.of("rightarm", "Y")));
        assertEquals(0, pivot(queries, List.of(0, 1)));
        assertEquals(0, pivot(queries, List.of("rightarm")));
        assertEquals(0, pivot(queries, List.of("rightArm", 1)));
        final var inputs = BedrockFirstPersonInput.bind(new BedrockActorAnimation.Frame(queries, Map.of()), new BedrockItemAnimation(
                BedrockItemAnimation.Item.EMPTY,
                BedrockItemAnimation.Item.EMPTY,
                BedrockItemAnimation.Item.EMPTY,
                BedrockItemAnimation.Item.EMPTY, 0), 1, 1, 1, 1, .5F);
        assertEquals(0F, inputs.variables().get("short_arm_offset_right"));
    }

    @Test
    void measuresArmorOffsetsFromTheOwningBonePivot() throws Exception {
        final var document = com.viaversion.viaversion.libs.gson.JsonParser.parseString("""
                {"minecraft:geometry":[{"description":{"identifier":"geometry.owner","texture_width":64,"texture_height":64},
                  "bones":[{"name":"head","pivot":[0,31,0],"rotation":[0,30,0],
                    "locators":{"armor_offset.helmet":{"offset":[2,7,-3],"rotation":[0,90,0]}}}]}]}
                """).getAsJsonObject();
        final var model = BedrockGeometryModel.fromJson(document.toString()).getFirst();
        final var queries = BedrockGeometryQueries.of(model, BedrockModelLocators.nativeOffsets(BedrockModelLocators.model(model, true)));
        final var offset = (BedrockActorAnimation.Query) queries.get("get_root_locator_offset");
        final var animation = BedrockBoneAnimation.parse(JsonParser.parseString("""
                {"bones":{"head":{"position":["q.get_root_locator_offset('armor_offset.helmet',0)",
                  "q.get_root_locator_offset('armor_offset.helmet',1)","q.get_root_locator_offset('armor_offset.helmet',2)"]}}}
                """).getAsJsonObject());
        final var pose = animation.playback().sample(0, queries);
        assertEquals(new BedrockBoneAnimation.Vector(2, -24, -3), pose.get("head").position());
        BedrockGeometry.animatedModel(model, Map.of()).pose(pose);
        assertEquals(-24F, ((Number) offset.evaluate(List.of("armor_offset.helmet", "y"))).floatValue());
        assertEquals(0F, ((Number) offset.evaluate(List.of("missing", 0))).floatValue());
        assertEquals(0F, ((Number) offset.evaluate(List.of("armor_offset.helmet", 3))).floatValue());
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_BONE_QUERIES", matches = ".+")
    void matchesTargetExecutablePivotResults() throws Exception {
        final var fixture = JsonParser.parseString(Files.readString(Path.of(System.getenv("STACKANVIL_BONE_QUERIES")))).getAsJsonObject();
        final JsonObject description = new JsonObject();
        description.addProperty("identifier", "geometry.native_query_fixture");
        description.addProperty("texture_width", 64);
        description.addProperty("texture_height", 64);
        final JsonObject definition = new JsonObject();
        definition.add("description", description);
        final JsonArray bones = new JsonArray();
        for (final var entry : fixture.getAsJsonObject("pivots").entrySet()) {
            final JsonObject bone = new JsonObject();
            bone.addProperty("name", entry.getKey());
            bone.add("pivot", entry.getValue());
            bones.add(bone);
        }
        definition.add("bones", bones);
        final JsonObject document = new JsonObject();
        final JsonArray definitions = new JsonArray();
        definitions.add(definition);
        document.add("minecraft:geometry", definitions);
        final var queries = BedrockGeometryQueries.of(BedrockGeometryModel.fromJson(document.toString()).getFirst());
        final var empty = BedrockGeometryQueries.of(BedrockGeometryModel.fromJson("""
                {"minecraft:geometry":[{"description":{"identifier":"geometry.empty","texture_width":64,"texture_height":64},"bones":[]}]}
                """).getFirst());
        for (final var value : fixture.getAsJsonArray("bone")) {
            final var row = value.getAsJsonObject();
            final List<Object> arguments = new ArrayList<>();
            for (final JsonElement argument : row.getAsJsonArray("args")) {
                arguments.add(argument.getAsJsonPrimitive().isString() ? argument.getAsString() : argument.getAsDouble());
            }
            if (row.has("axis_bits")) {
                arguments.set(1, Float.intBitsToFloat(row.get("axis_bits").getAsInt()));
            }
            final boolean missing = row.has("model") && (!row.get("model").getAsBoolean()
                    || !row.get("actor").getAsBoolean() || !row.get("client").getAsBoolean());
            assertEquals(row.get("value").getAsFloat(), pivot(missing ? empty : queries, arguments));
        }
    }

    private static float pivot(final Map<String, Object> queries, final List<Object> arguments) {
        return ((Number) ((BedrockActorAnimation.Query) queries.get("get_default_bone_pivot")).evaluate(arguments)).floatValue();
    }

}
