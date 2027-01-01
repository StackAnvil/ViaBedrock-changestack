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

import com.google.gson.JsonObject;
import net.raphimc.viabedrock.api.resourcepack.BaseGameVersion;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import net.raphimc.viabedrock.api.resourcepack.NativeActorLibrary;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;

class BedrockAttachableSelectionTest {

    @Test
    void selectsOwnerBindingsBeforeGenericItemsAndReevaluatesFrameConditions() throws Exception {
        final String item = "minecraft:iron_chestplate";
        final String player = item + ".player";
        final var resources = Map.of(
                "manifest.json", ("{\"format_version\":3,\"header\":{\"uuid\":\"" + UUID.randomUUID() + "\",\"version\":\"1.0.0\",\"name\":\"fixture\"}}").getBytes(StandardCharsets.UTF_8),
                "attachables/generic.json", definition(item, null),
                "attachables/player.json", definition(player, "query.owner_identifier == 'minecraft:player' && query.property('test:enabled') && context.item_slot == 'chest'"));
        final var packs = ResourcePackStorage.nativeActors(List.of(new NativeActorLibrary.Layer(true, resources)), BaseGameVersion.CURRENT);
        final var selector = new BedrockAttachableSelection();
        final var wearer = new BedrockActorAnimation.Frame(Map.of("owner_identifier", "minecraft:player"), Map.of(), Map.of("item_slot", "chest"));
        assertEquals(player, selector.select(packs.getAttachables(), item, Map.of("test:enabled", true), wearer).identifier());
        assertEquals(item, selector.select(packs.getAttachables(), item, Map.of("test:enabled", false), wearer).identifier());
        final var mob = new BedrockActorAnimation.Frame(Map.of("owner_identifier", "minecraft:zombie"), Map.of(), Map.of("item_slot", "chest"));
        assertEquals(item, selector.select(packs.getAttachables(), item, Map.of("test:enabled", true), mob).identifier());
        assertNull(selector.select(packs.getAttachables(), "minecraft:apple", Map.of(), wearer));
        assertEquals(player, selector.select(packs.getAttachables(), item, Map.of("test:enabled", true), wearer).identifier());
    }

    private static byte[] definition(final String identifier, final String condition) {
        final var description = new JsonObject();
        description.addProperty("identifier", identifier);
        if (condition != null) {
            final var bindings = new JsonObject();
            bindings.addProperty("minecraft:iron_chestplate", condition);
            description.add("item", bindings);
        }
        final var attachable = new JsonObject();
        attachable.add("description", description);
        final var root = new JsonObject();
        root.addProperty("format_version", "1.10.0");
        root.add("minecraft:attachable", attachable);
        return root.toString().getBytes(StandardCharsets.UTF_8);
    }

}
