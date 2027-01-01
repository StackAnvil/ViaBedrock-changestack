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

import net.pistonmaster.cubeconverter.molang.runtime.value.MolangColor;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.raphimc.viabedrock.api.model.MolangVariables;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class BedrockMolangVariablesTest {

    private static JsonObject entry(final String name, final JsonElement value, final boolean members) {
        final JsonObject typed = new JsonObject();
        typed.addProperty("type", members ? "member_array" : "float");
        typed.add("value", value);
        final JsonObject result = new JsonObject();
        result.addProperty("name", name);
        result.add("value", typed);
        return result;
    }

    private static float evaluate(final BedrockMolang environment, final String expression) throws IOException {
        return environment.evaluate(BedrockMolang.Program.parse(new JsonPrimitive(expression), 0), 0);
    }

    @Test
    void preservesNativeMemberLookupAndCopiesValuesAcrossEmittersAndAssignments() throws IOException {
        final JsonArray members = new JsonArray();
        members.add(entry("R", new JsonPrimitive(9), false));
        members.add(entry("r", new JsonPrimitive(.25F), false));
        members.add(entry("r", new JsonPrimitive(.75F), false));
        final JsonArray roots = new JsonArray();
        roots.add(entry("variable.color", members, true));
        roots.add(entry("variable.scale", new JsonPrimitive(1), false));
        roots.add(entry("variable.scale", new JsonPrimitive(2), false));
        roots.add(entry("Variable.scale", new JsonPrimitive(3), false));
        final var environment = new BedrockMolang();
        environment.variables(MolangVariables.parse(roots.toString()));
        assertEquals(.25F, evaluate(environment, "v.color.r"));
        assertEquals(2, evaluate(environment, "v.scale"));
        final var copy = environment.copy();
        assertEquals(4, evaluate(copy, "v.color.r=4; return v.color.r;"));
        assertEquals(.25F, evaluate(environment, "v.color.r"));
        assertEquals(.25F, evaluate(environment, "v.alias=v.color; v.alias.r=3; return v.color.r;"));
        assertEquals(3, evaluate(environment, "v.alias.r"));
        environment.queries(Map.of("spellcolor", new MolangColor(.5F, .25F, .125F, 1)));
        assertEquals(.5F, evaluate(environment, "v.color=q.spellcolor; return v.color.r;"));
        assertEquals(7, evaluate(environment, "v.color.r=7; return v.color.r;"));
        assertEquals(.5F, evaluate(environment, "q.spellcolor.r"));
        environment.variable("SCALE", 4);
        assertEquals(4, evaluate(environment, "v.scale"));
    }

    @Test
    void readsUnsetVariablesAndMemberPathsAsZeroWithoutBreakingArrayIndexes() throws IOException {
        final var environment = new BedrockMolang();
        environment.binding("array", Map.of("skins", new String[]{"textures/first", "textures/second"}));
        assertEquals(0F, evaluate(environment, "variable.TropicalFish.Base"));
        assertEquals(1F, evaluate(environment, "!variable.TropicalFish.Base"));
        // Vanilla tropicalfish and ghast controllers index arrays with a path that only exists on some variants.
        final var first = environment.value(BedrockMolang.Program.parse(
                new JsonPrimitive("Array.skins[variable.TropicalFish.Base]"), 0));
        assertEquals("textures/first", first.getAsString());
    }

    @Test
    void bindsDottedActorInputsAsMutableStructMembers() throws IOException {
        final var environment = new BedrockMolang();
        environment.variables(Map.of("shulker.peekamount", .75F, "shulker.facingdirection", 4F));
        assertEquals(.75F, evaluate(environment, "variable.Shulker.PeekAmount"));
        assertEquals(4F, evaluate(environment, "variable.Shulker.FacingDirection"));
        assertEquals(1F, evaluate(environment, "variable.Shulker.WestFacing = variable.Shulker.FacingDirection == 4; return variable.Shulker.WestFacing;"));
        environment.variables(Map.of("shulker.peekamount", .25F));
        assertEquals(4.25F, evaluate(environment, "variable.Shulker.PeekAmount + variable.Shulker.FacingDirection"));
    }

}
