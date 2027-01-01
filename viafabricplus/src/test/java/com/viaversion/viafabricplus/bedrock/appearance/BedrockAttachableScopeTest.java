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

import net.raphimc.viabedrock.api.resourcepack.BaseGameVersion;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.raphimc.viabedrock.api.resourcepack.NativeActorLibrary;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class BedrockAttachableScopeTest {

    @Test
    void sharesOrderedBindingWritesWithTheSampledGraphAndRenderControllers() throws Exception {
        final var packs = resources();
        final var playback = BedrockActorAnimation.serverAttachable(packs, "test:item").playback();
        final var controllers = controllers(packs);
        final var bindings = bindings();
        playback.sample(0, frame(false, "main_hand"));
        assertEquals(10F, playback.renderControllers(controllers).surfaces().getFirst().lightMultiplier());
        assertEquals(Map.of("z", "rightitem", "a", "head"), playback.bindings(bindings).targets());
        assertEquals(11F, playback.renderControllers(controllers).surfaces().getFirst().lightMultiplier());
        assertEquals(1F, playback.expression("v.binding_count", -1));
        // Rendering twice at one sample time must not repeat initialization or pre-animation.
        playback.sample(0, frame(false, "main_hand"));
        assertEquals(11F, playback.renderControllers(controllers).surfaces().getFirst().lightMultiplier());
        playback.sample(1, frame(false, "off_hand"));
        assertEquals(21F, playback.renderControllers(controllers).surfaces().getFirst().lightMultiplier());
        assertEquals(Map.of("z", "leftitem", "a", "head"), playback.bindings(bindings).targets());
        assertEquals(22F, playback.renderControllers(controllers).surfaces().getFirst().lightMultiplier());
    }

    @Test
    void keepsOwnersPerspectivesAndReplacementLifetimesIndependent() throws Exception {
        final var packs = resources();
        final var graph = BedrockActorAnimation.serverAttachable(packs, "test:item");
        final var body = graph.playback();
        final var hands = body.fork();
        final var otherOwner = graph.playback();
        final var controllers = controllers(packs);
        final var bindings = bindings();
        for (int time = 0; time < 3; time++) {
            body.sample(time, frame(false, "main_hand"));
            assertEquals("geometry.body", body.renderControllers(controllers).surfaces().getFirst().geometry());
            assertEquals(Map.of("z", "rightitem", "a", "head"), body.bindings(bindings).targets());
        }
        hands.sample(0, frame(true, "off_hand"));
        assertEquals("geometry.hands", hands.renderControllers(controllers).surfaces().getFirst().geometry());
        assertEquals(Map.of("z", "leftitem", "a", "head"), hands.bindings(bindings).targets());
        otherOwner.sample(0, frame(false, "custom_anchor"));
        otherOwner.renderControllers(controllers);
        assertEquals(Map.of("z", "custom_anchor", "a", "head"), otherOwner.bindings(bindings).targets());
        assertEquals(3F, body.expression("v.binding_count", -1));
        assertEquals(1F, hands.expression("v.binding_count", -1));
        assertEquals(1F, otherOwner.expression("v.binding_count", -1));

        body.sample(0, frame(false, "head"));
        assertEquals(10F, body.renderControllers(controllers).surfaces().getFirst().lightMultiplier());
        assertEquals(Map.of("z", "head", "a", "head"), body.bindings(bindings).targets());
        final var replacement = graph.playback();
        replacement.sample(0, frame(false, "waist"));
        assertEquals(10F, replacement.renderControllers(controllers).surfaces().getFirst().lightMultiplier());
        assertEquals(Map.of("z", "waist", "a", "head"), replacement.bindings(bindings).targets());
    }

    @Test
    void usesTheStandaloneControllerScopeWhenTheRawGraphIsUnavailable() throws Exception {
        final var packs = resources();
        final var first = controllers(packs);
        final var second = controllers(packs);
        final var bindings = new BedrockAttachableBindings(JsonParser.parseString("""
            {"bones":[{"name":"grip","binding":"v.bound=(v.bound ?? 0)+1;return v.samples == v.bound && v.initialized == 1 ? q.item_slot_to_bone_name(c.item_slot) : 'head';"}]}
            """).getAsJsonObject());
        for (int time = 0; time < 2; time++) {
            final var frame = frame(false, "main_hand");
            first.select(time, Map.of(), frame.queries(), frame.variables(), frame.context());
            assertEquals(Map.of("grip", "rightitem"), first.bindings(bindings).targets());
        }
        final var frame = frame(true, "off_hand");
        second.select(0, Map.of(), frame.queries(), frame.variables(), frame.context());
        assertEquals(Map.of("grip", "leftitem"), second.bindings(bindings).targets());
    }

    @Test
    void inspectsDeclarationsWithoutExecutingBindingsAndSeparatesAbsentNames() throws Exception {
        final var packs = resources();
        final var playback = BedrockActorAnimation.serverAttachable(packs, "test:item").playback();
        final var bindings = bindings();
        assertEquals(Set.of("z", "a"), bindings.bones());
        assertThrows(UnsupportedOperationException.class, () -> bindings.bones().clear());
        playback.sample(0, frame(false, "main_hand"));
        playback.renderControllers(controllers(packs));
        assertEquals(Map.of("z", "rightitem", "a", "head"), playback.bindings(bindings).targets());
        for (final String expression : List.of("19", "''")) {
            final var geometry = JsonParser.parseString("{\"bones\":[{\"name\":\"grip\",\"binding\":\"" + expression + "\"}]}").getAsJsonObject();
            final var resolved = playback.bindings(new BedrockAttachableBindings(geometry));
            assertEquals(Set.of("grip"), resolved.declared());
            assertEquals(expression.equals("19") ? Map.of() : Map.of("grip", ""), resolved.targets());
        }
    }

    @Test
    void cyclesFramesFromTheOwnersLevelTick() throws Exception {
        // Hive's Chroma Crown picks one of 20 colour frames every 3 level ticks.
        final var packs = ResourcePackStorage.nativeActors(List.of(new NativeActorLibrary.Layer(true, Map.of(
            "manifest.json", ("{\"format_version\":3,\"header\":{\"uuid\":\"" + UUID.randomUUID()
                + "\",\"version\":\"1.0.0\",\"name\":\"fixture\"}}").getBytes(StandardCharsets.UTF_8),
            "attachables/crown.json", """
                {"format_version":"1.10.0","minecraft:attachable":{"description":{
                 "identifier":"test:crown","scripts":{"pre_animation":["v.chroma_frame = math.floor(math.mod(query.time_stamp, 60) / 3);"]},
                 "geometry":{"default":"geometry.crown"},"textures":{"default":"textures/crown"},
                 "materials":{"default":"entity_alphatest"}}}}
                """.getBytes(StandardCharsets.UTF_8)))), BaseGameVersion.CURRENT);
        final var playback = BedrockActorAnimation.serverAttachable(packs, "test:crown").playback();
        final var crown = new BedrockAttachableBindings(JsonParser.parseString("""
            {"bones":[{"name":"crown","binding":"q.item_slot_to_bone_name(c.item_slot)"}]}
            """).getAsJsonObject());
        playback.sample(0, new BedrockActorAnimation.Frame(BedrockAttachableBindings.queries(125), Map.of(), Map.of("item_slot", "head")));
        assertEquals(Map.of("crown", "head"), playback.bindings(crown).targets());
        assertEquals(1F, playback.expression("v.chroma_frame", -1));
        playback.sample(1, new BedrockActorAnimation.Frame(BedrockAttachableBindings.queries(179), Map.of(), Map.of("item_slot", "head")));
        assertEquals(19F, playback.expression("v.chroma_frame", -1));
    }

    private static BedrockAttachableBindings bindings() throws IOException {
        return new BedrockAttachableBindings(JsonParser.parseString("""
            {"bones":[
             {"name":"z","binding":"v.binding_count=(v.binding_count ?? 0)+1;return q.item_slot_to_bone_name(c.item_slot);"},
             {"name":"a","binding":"return v.binding_count == v.samples && v.initialized == 1 && v.entered == 7 && v.selected == v.samples+7 ? 'head' : 'waist';"}]}
            """).getAsJsonObject());
    }

    private static BedrockActorAnimation.Frame frame(final boolean firstPerson, final String slot) {
        return new BedrockActorAnimation.Frame(BedrockAttachableBindings.queries(0), Map.of(),
                Map.of("item_slot", slot, "is_first_person", firstPerson ? 1 : 0));
    }

    private static BedrockPlayerControllers controllers(final ResourcePackStorage packs) throws IOException {
        return new BedrockPlayerControllers(packs.getAttachables().attachables().get("test:item").attachableData(),
                packs.getRenderControllers().renderControllers());
    }

    private static ResourcePackStorage resources() throws IOException {
        return ResourcePackStorage.nativeActors(List.of(new NativeActorLibrary.Layer(true, Map.of(
            "manifest.json", ("{\"format_version\":3,\"header\":{\"uuid\":\"" + UUID.randomUUID()
                + "\",\"version\":\"1.0.0\",\"name\":\"fixture\"}}").getBytes(StandardCharsets.UTF_8),
            "attachables/test.json", """
                {"format_version":"1.10.0","minecraft:attachable":{"description":{
                 "identifier":"test:item","animations":{"pose":"controller.animation.pose"},
                 "scripts":{"initialize":["v.initialized=(v.initialized ?? 0)+1;v.samples=0;"],
                  "pre_animation":["v.samples=v.samples+1;"],"animate":["pose"]},
                 "render_controllers":["controller.render.item"],
                 "geometry":{"default":"geometry.body","hands":"geometry.hands"},
                 "textures":{"default":"textures/item"},"materials":{"default":"entity_alphatest"}}}}
                """.getBytes(StandardCharsets.UTF_8),
            "animation_controllers/pose.json", """
                {"format_version":"1.10.0","animation_controllers":{"controller.animation.pose":{
                 "states":{"default":{"on_entry":["v.entered=7;"]}}}}}
                """.getBytes(StandardCharsets.UTF_8),
            "render_controllers/item.json", """
                {"format_version":"1.8.0","render_controllers":{"controller.render.item":{
                 "geometry":"v.selected=v.samples+(v.entered ?? 0);return c.is_first_person ? Geometry.hands : Geometry.default;",
                 "textures":["Texture.default"],"materials":[{"*":"Material.default"}],
                 "light_color_multiplier":"v.samples*10+(v.binding_count ?? 0)"}}}
                """.getBytes(StandardCharsets.UTF_8)))), BaseGameVersion.CURRENT);
    }

}
