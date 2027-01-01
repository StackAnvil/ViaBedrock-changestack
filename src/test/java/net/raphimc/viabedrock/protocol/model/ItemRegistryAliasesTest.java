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
package net.raphimc.viabedrock.protocol.model;

import com.viaversion.viaversion.libs.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

final class ItemRegistryAliasesTest {

    @Test
    void matchesActualNativeRegistryAliasGetters() throws Exception {
        final String path = System.getenv("STACKANVIL_NATIVE_ITEM_ALIASES");
        assumeTrue(path != null && !path.isBlank(), "Native ItemRegistry alias corpus is optional");
        final var registry = new ItemRegistry(new ItemEntry[0]);
        try (var reader = Files.newBufferedReader(Path.of(path))) {
            final var reference = JsonParser.parseReader(reader).getAsJsonObject().getAsJsonObject("nativeIngredientRegistry");
            for (final var value : reference.getAsJsonArray("lookupRows")) {
                final var row = value.getAsJsonObject();
                final String name = row.get("name").getAsString();
                assertEquals(row.get("hasComplexAlias").getAsBoolean(), registry.hasComplexAlias(name), name);
                assertEquals(row.getAsJsonArray("members").asList().stream().map(member -> member.getAsString()).toList(),
                        registry.complexAliasMembers(name), name);
            }
        }
    }

}
