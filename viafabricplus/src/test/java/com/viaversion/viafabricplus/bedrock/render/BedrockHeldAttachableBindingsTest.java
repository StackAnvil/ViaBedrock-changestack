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

import net.raphimc.viabedrock.api.resourcepack.BaseGameVersion;

import com.google.gson.JsonParser;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockActorAnimation;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockAttachableBindings;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.raphimc.viabedrock.api.resourcepack.NativeActorLibrary;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import net.pistonmaster.cubeconverter.model.impl.bedrock.BedrockGeometryModel;
import org.junit.jupiter.api.Test;
import org.joml.Matrix4f;
import static org.junit.jupiter.api.Assertions.*;

final class BedrockHeldAttachableBindingsTest {

    @Test
    void routesSlotQueriesAndLeavesUnresolvedDeclarationsInTheirLocalHierarchy() throws Exception {
        final String bones = """
            {"name":"socket","pivot":[0,0,0],"binding":"q.item_slot_to_bone_name(c.item_slot)"},
            {"name":"blade","parent":"socket","pivot":[2,3,4],
             "cubes":[{"origin":[1,2,3],"size":[2,2,2],"uv":[0,0]}]}
            """;
        final var geometry = geometry(bones);
        final var resolver = new BedrockAttachableBindings(JsonParser.parseString("{\"bones\":[" + bones + "]}").getAsJsonObject());
        final var ancestry = new BedrockHeldAttachableBindings(geometry);
        final var packs = ResourcePackStorage.nativeActors(List.of(new NativeActorLibrary.Layer(true, Map.of(
            "manifest.json", ("{\"format_version\":3,\"header\":{\"uuid\":\"" + UUID.randomUUID()
                + "\",\"version\":\"1.0.0\",\"name\":\"fixture\"}}").getBytes(StandardCharsets.UTF_8),
            "attachables/test.json", """
                {"format_version":"1.10.0","minecraft:attachable":{"description":{"identifier":"test:item"}}}
                """.getBytes(StandardCharsets.UTF_8)))), BaseGameVersion.CURRENT);
        final var playback = BedrockActorAnimation.serverAttachable(packs, "test:item").playback();
        int frame = 0;
        final var model = BedrockGeometry.animatedModel(geometry, Map.of());
        final var socket = model.model().root().getChild("socket");
        final var blade = socket.getChild("blade");
        final var right = new Matrix4f().translation(6, 22, 2).rotateY(.4F).scale(2, 1, .5F);
        final var left = new Matrix4f().translation(-6, 22, 2).rotateX(-.3F);
        final var custom = new Matrix4f().translation(1, 7, -3).rotateZ(.8F).scale(-1, 2, 3);
        final var owners = Map.of("rightitem", right, "leftitem", left, "customanchor", custom);
        final var slots = Map.of("main_hand", right, "off_hand", left, "custom_anchor", custom);
        for (int pass = 0; pass < 2; pass++) {
            for (final var slot : slots.entrySet()) {
                playback.sample(frame++, new BedrockActorAnimation.Frame(BedrockAttachableBindings.queries(0),
                    Map.of(), Map.of("item_slot", slot.getKey())));
                final var bindings = playback.bindings(resolver);
                assertTrue(ancestry.hasBindingPath(bindings.declared()));
                model.pose(Map.of());
                model.bind(Map.of(), owners, bindings);
                assertTrue(new Matrix4f(slot.getValue()).translate(0, 24, 0).equals(model.boneMatrices().get("socket"), .000002F));
                final var expected = new Matrix4f(slot.getValue()).translate(2, 21, 4);
                expected.m30(expected.m30() / 16F).m31(expected.m31() / 16F).m32(expected.m32() / 16F);
                assertArrayEquals(expected.get(new float[16]), model.drawingMatrices().get(blade).get(new float[16]), .000002F);
            }
        }
        for (final var slot : List.of("missing", "", " ")) {
            playback.sample(frame++, new BedrockActorAnimation.Frame(BedrockAttachableBindings.queries(0), Map.of(), Map.of("item_slot", slot)));
            final var bindings = playback.bindings(resolver);
            assertTrue(ancestry.hasBindingPath(bindings.declared()));
            model.pose(Map.of());
            model.bind(Map.of("socket", new Matrix4f().translation(101, 202, 303)), owners, bindings);
            assertArrayEquals(new Matrix4f().translation(0, 24, 0).get(new float[16]), model.boneMatrices().get("socket").get(new float[16]), .000002F, slot + bindings);
            final var expected = new Matrix4f().translation(2F / 16F, 21F / 16F, 4F / 16F);
            assertArrayEquals(expected.get(new float[16]), model.drawingMatrices().get(blade).get(new float[16]), .000002F);
        }
    }

    @Test
    void heldGeometryFollowsTheCopiedArmWithoutAnItemBone() throws Exception {
        for (final String arm : List.of("rightArm", "left_arm")) {
            final var probe = geometry("""
                    {"name":"body","pivot":[0,24,0]},
                    {"name":"%s","parent":"body","pivot":[-5,22,0]},
                    {"name":"grip","parent":"%s","pivot":[0,0,0]},
                    {"name":"tip","parent":"grip","pivot":[0,0,0],"cubes":[{"origin":[-2.5,-1.5,-7],"size":[5,5,10],"uv":[0,0]}]}
                    """.formatted(arm, arm));
            assertTrue(new BedrockHeldAttachableBindings(probe).hasBindingPath(Set.of()));
            final var model = BedrockGeometry.animatedModel(probe, Map.of());
            model.pose(Map.of());
            final var offset = new Matrix4f().translation(3, -2, 1).rotateX(.4F);
            final var expected = new Matrix4f(offset).mul(model.boneMatrix("tip"));
            model.bind(Map.of(arm.equals("rightArm") ? "rightarm" : "leftarm", offset));
            assertTrue(expected.equals(model.boneMatrix("tip"), .000002F));
        }
    }

    @Test
    void rejectsMobBodyEquipmentWithoutChangingBoundOrLegacyHeldModels() throws Exception {
        final var harness = geometry("""
                {"name":"body","pivot":[0,0,0],"cubes":[{"origin":[-33.5,0.5,-33.5],"size":[67,67,67],"uv":[0,0]}]},
                {"name":"goggles","parent":"body","pivot":[0,46,-22],"cubes":[{"origin":[-33.95,28.05,-33.95],"size":[67.9,23.9,23.9],"uv":[0,0]}]}
                """);
        assertFalse(new BedrockHeldAttachableBindings(harness).hasBindingPath(Set.of()));
        assertTrue(new BedrockHeldAttachableBindings(harness).hasBindingPath(Set.of("body")));
        assertFalse(new BedrockHeldAttachableBindings(harness).hasBindingPath(Set.of("goggles")));
        final var bow = geometry("""
                {"name":"rightitem","pivot":[-6,22,2],"cubes":[{"origin":[-7,16,2],"size":[2,12,1],"uv":[0,0]}]}
                """);
        assertTrue(new BedrockHeldAttachableBindings(bow).hasBindingPath(Set.of()));
        final var customLegacy = geometry("""
                {"name":"left_item","pivot":[0,0,0],"cubes":[{"origin":[0,0,0],"size":[1,1,1],"uv":[0,0]}]}
                """);
        assertTrue(new BedrockHeldAttachableBindings(customLegacy).hasBindingPath(Set.of()));
        final var shield = geometry("""
                {"name":"shield","pivot":[0,0,0]},
                {"name":"plate","parent":"shield","pivot":[0,0,0],"cubes":[{"origin":[-6,-11,-2],"size":[12,22,1],"uv":[0,0]}]}
                """);
        final var prepared = new BedrockHeldAttachableBindings(shield);
        assertTrue(prepared.hasBindingPath(Set.of("shield")));
        assertFalse(prepared.hasBindingPath(Set.of()));
    }

    @Test
    void preparesLegacyTextureMeshHandAncestryBeforeMeshMaterialization() throws Exception {
        final var bow = geometry("""
                {"name":"rightitem","pivot":[-6,22,2],"texture_meshes":[
                 {"texture":"default","position":[0,0,0],"rotation":[0,0,0],"local_pivot":[8,0,0]}]}
                """);
        assertTrue(bow.bones().getFirst().getCubes().isEmpty());
        final var prepared = new BedrockHeldAttachableBindings(bow, Set.of("rightitem"));
        assertTrue(prepared.hasBindingPath(Set.of()));
        assertFalse(new BedrockHeldAttachableBindings(bow).hasBindingPath(Set.of()));
    }

    @Test
    void rejectsDisconnectedUnboundSurfacesAndUnresolvedParentCycles() throws Exception {
        final var mixed = geometry("""
                {"name":"grip","pivot":[0,0,0],"cubes":[{"origin":[0,0,0],"size":[1,1,1],"uv":[0,0]}]},
                {"name":"body","pivot":[0,0,0],"cubes":[{"origin":[0,0,0],"size":[67,67,67],"uv":[0,0]}]}
                """);
        assertFalse(new BedrockHeldAttachableBindings(mixed).hasBindingPath(Set.of("grip")));
        assertTrue(new BedrockHeldAttachableBindings(mixed).hasBindingPath(Set.of("grip", "body")));
        final var cycle = geometry("""
                {"name":"one","parent":"two","pivot":[0,0,0],"cubes":[{"origin":[0,0,0],"size":[1,1,1],"uv":[0,0]}]},
                {"name":"two","parent":"one","pivot":[0,0,0]}
                """);
        assertFalse(new BedrockHeldAttachableBindings(cycle).hasBindingPath(Set.of("one", "two")));
    }

    private static BedrockGeometryModel geometry(final String bones) throws Exception {
        return BedrockGeometryModel.fromJson("{\"minecraft:geometry\":[{\"description\":{\"identifier\":\"geometry.test\","
                + "\"texture_width\":64,\"texture_height\":64},\"bones\":[" + bones + "]}]}").getFirst();
    }

}
