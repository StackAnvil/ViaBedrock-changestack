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
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import static org.junit.jupiter.api.Assertions.*;

final class BedrockAttachableBindingsTest {

    @Test
    void distinguishesNonNamesFromEmptyStringsWithoutDiscardingOtherBoneBindings() throws Exception {
        for (final var expression : List.of("19", "''", "' '", "'missing'")) {
            final var binding = new BedrockAttachableBindings(JsonParser.parseString("{\"bones\":[{\"name\":\"grip\",\"binding\":\""
                    + expression + "\"},{\"name\":\"tip\",\"binding\":\"'head'\"}]}").getAsJsonObject());
            final var empty = new JsonObject();
            final var playback = BedrockActorAnimation.read(empty, Map.of(), empty, empty, "1.10.0").playback();
            playback.sample(0, new BedrockActorAnimation.Frame(Map.of(), Map.of()));
            final var resolved = playback.bindings(binding);
            assertEquals(Set.of("grip", "tip"), resolved.declared());
            assertEquals("head", resolved.targets().get("tip"));
            assertEquals(!expression.equals("19"), resolved.targets().containsKey("grip"));
            assertThrows(UnsupportedOperationException.class, () -> resolved.declared().clear());
            assertThrows(UnsupportedOperationException.class, () -> resolved.targets().clear());
        }
        final var unavailable = new BedrockAttachableBindings(JsonParser.parseString("""
            {"bones":[{"name":"grip","binding":"q.unavailable"}]}
            """).getAsJsonObject());
        assertThrows(IOException.class, () -> evaluate(unavailable, new BedrockActorAnimation.Frame(Map.of(), Map.of())));
    }

    @Test
    void resolvesNativeSlotsAndMovesTheUsingSpyglassWithoutSwappingTheOwnerSkeleton() throws Exception {
        final var binding = new BedrockAttachableBindings(JsonParser.parseString("""
            {"bones":[{"name":"scope","binding":"q.item_slot_to_bone_name(q.main_hand_item_use_duration > 0 ? 'head' : c.item_slot)"}]}
            """).getAsJsonObject());
        final var transforms = Map.of("rightitem", 5F, "leftitem", -5F, "head", 0F, "waist", 13F, "scope_anchor", 27F);
        for (final boolean leftHanded : new boolean[]{false, true}) {
            final var queries = new HashMap<>(BedrockAttachableBindings.queries(0));
            queries.put("is_left_handed", leftHanded);
            queries.put("main_hand_item_use_duration", 0F);
            final var slots = Map.of("main_hand", 5F, "off_hand", -5F, "head", 0F, "waist", 13F, "scope_anchor", 27F);
            for (final var slot : slots.entrySet()) {
                final var resolved = evaluate(binding, new BedrockActorAnimation.Frame(queries, Map.of(), Map.of("item_slot", slot.getKey())));
                assertEquals(slot.getValue(), transforms.get(resolved.get("scope")));
            }
            queries.put("main_hand_item_use_duration", 1F);
            assertEquals(0F, transforms.get(evaluate(binding, new BedrockActorAnimation.Frame(queries, Map.of(), Map.of("item_slot", "main_hand"))).get("scope")));
        }
    }

    @Test
    void usesTheFirstNativeStringArgumentAndRetainsEmptyNamesForLocalResolution() throws Exception {
        final var binding = new BedrockAttachableBindings(JsonParser.parseString("""
            {"bones":[{"name":"grip","binding":"q.item_slot_to_bone_name(c.item_slot, 17)"}]}
            """).getAsJsonObject());
        final var queries = BedrockAttachableBindings.queries(0);
        final var ownerOffsets = Map.of("custom_anchor", 19F);
        assertEquals(19F, ownerOffsets.get(evaluate(binding, new BedrockActorAnimation.Frame(queries, Map.of(),
            Map.of("item_slot", "custom_anchor"))).get("grip")));
        assertEquals("", evaluate(binding, new BedrockActorAnimation.Frame(queries, Map.of(), Map.of("item_slot", 19))).get("grip"));
        final var query = (BedrockActorAnimation.Query) queries.get("item_slot_to_bone_name");
        assertEquals("", query.evaluate(List.of()));
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_NATIVE_ATTACHABLE_SLOTS", matches = ".+")
    void matchesTheUnchangedNativeSlotCallback() throws Exception {
        final var reference = JsonParser.parseString(Files.readString(Path.of(System.getenv("STACKANVIL_NATIVE_ATTACHABLE_SLOTS")))).getAsJsonObject();
        assertEquals("537c0aee2e79afbdc94b44b28e00f466ae62bc50e2733d953b430db9dbaa9ee7", reference.get("sha256").getAsString());
        final var query = (BedrockActorAnimation.Query) BedrockAttachableBindings.queries(0).get("item_slot_to_bone_name");
        int checked = 0;
        for (final var value : reference.getAsJsonArray("rows")) {
            final var row = value.getAsJsonObject();
            // The client installs this query only while evaluating an actual equipped owner's graph.
            if (!row.get("hasOwner").getAsBoolean()) {
                continue;
            }
            final var arguments = new ArrayList<Object>();
            final int count = row.get("count").getAsInt();
            if (count > 0) {
                arguments.add(row.get("argument").isJsonNull() ? 19D : row.get("argument").getAsString());
            }
            while (arguments.size() < count) {
                arguments.add(17D);
            }
            final String actual = (String) query.evaluate(arguments);
            long hash = actual.isEmpty() ? 0L : 0xCBF29CE484222325L;
            for (int index = 0; index < actual.length(); index++) {
                hash = hash * 0x100000001B3L ^ actual.charAt(index);
            }
            assertEquals(Long.parseUnsignedLong(row.get("resultHash").getAsString(), 16), hash, row.toString());
            checked++;
        }
        assertEquals(52, checked);
    }

    private static Map<String, String> evaluate(final BedrockAttachableBindings bindings,
                                               final BedrockActorAnimation.Frame frame) throws Exception {
        final var empty = new JsonObject();
        final var playback = BedrockActorAnimation.read(empty, Map.of(), empty, empty, "1.10.0").playback();
        playback.sample(0, frame);
        return playback.bindings(bindings).targets();
    }

}
