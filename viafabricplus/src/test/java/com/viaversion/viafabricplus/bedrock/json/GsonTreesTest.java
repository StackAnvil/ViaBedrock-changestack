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
package com.viaversion.viafabricplus.bedrock.json;

import com.google.gson.JsonParser;
import com.viaversion.viaversion.libs.gson.JsonArray;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class GsonTreesTest {

    private static final String DOCUMENT = """
        {"format": 1, "scale": 0.1, "huge": 18446744073709551616, "exact": 1.50, "flag": false, "none": null,
         "text": "minecraft:player", "bones": [{"pivot": [0, 24.0, -1e3]}, []]}""";

    @Test
    void copiesMatchParsingTheSerializedTreeInBothDirections() {
        final var minecraft = JsonParser.parseString(DOCUMENT);
        final var viaVersion = com.viaversion.viaversion.libs.gson.JsonParser.parseString(DOCUMENT);

        assertEquals(minecraft, GsonTrees.toMinecraft(viaVersion));
        assertEquals(viaVersion, GsonTrees.toViaVersion(minecraft));
        assertEquals("1.50", GsonTrees.toViaVersion(minecraft).getAsJsonObject().get("exact").getAsString());
        assertEquals("18446744073709551616", GsonTrees.toMinecraft(viaVersion).getAsJsonObject().get("huge").getAsString());
    }

    @Test
    void rejectsNestingThatGsonWouldNotParse() {
        final String deep = "[".repeat(GsonTrees.MAX_DEPTH + 1) + "]".repeat(GsonTrees.MAX_DEPTH + 1);
        final var lenient = new JsonArray();
        var current = lenient;
        for (int depth = 0; depth < GsonTrees.MAX_DEPTH; depth++) {
            final var child = new JsonArray();
            current.add(child);
            current = child;
        }
        assertThrows(RuntimeException.class, () -> JsonParser.parseString(deep));
        assertThrows(IllegalArgumentException.class, () -> GsonTrees.toMinecraft(lenient));
    }

}
