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

import net.pistonmaster.cubeconverter.resource.ActorDefinitions;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.raphimc.viabedrock.api.resourcepack.BaseGameVersion;
import net.raphimc.viabedrock.api.resourcepack.NativeActorLibrary;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class BedrockActorDependenciesTest {

    @Test
    void sharesTheLicensedPayloadAcrossCachedVisualAndActorSelections() throws Exception {
        final byte[] texture = new byte[2 * 1024 * 1024];
        final var builtin = BedrockResourceLibrary.read(Map.of(
                "library/vanilla/textures/entity/probe.png", texture));
        final var packs = builtin.resourcePacks();
        assertSame(packs, builtin.resourcePacks());
        assertSame(texture, packs.getFirst().content().get("textures/entity/probe.png"));
        final var layers = builtin.actorLayers();
        assertSame(layers, builtin.actorLayers());
        assertSame(texture, layers.getFirst().resources().get("textures/entity/probe.png"));
        assertThrows(UnsupportedOperationException.class, () -> layers.getFirst().resources().clear());
    }

    @Test
    void selectsBuiltinVisualPacksOnlyOnceAndRetainsServerOverrides() throws Exception {
        final byte[] texture = new byte[1024];
        final var builtin = BedrockResourceLibrary.read(Map.of(
                "library/vanilla/textures/entity/probe.png", texture,
                "library/vanilla/entity/probe.json", bytes("""
                {"minecraft:client_entity":{"description":{"identifier":"test:probe",
                  "textures":{"default":"textures/entity/probe","retained":"textures/entity/probe"}}}}
                """)));
        final var content = new InMemoryContent();
        content.putString("manifest.json", "{\"format_version\":2,\"header\":{\"name\":\"test\",\"uuid\":\""
                + UUID.randomUUID() + "\",\"version\":[1,0,0]}}");
        final byte[] override = new byte[] {17};
        content.put("textures/entity/probe.png", override);
        content.putString("entity/probe.json", """
                {"minecraft:client_entity":{"description":{"identifier":"test:probe",
                  "textures":{"default":"textures/entity/server"}}}}
                """);
        final var server = new ResourcePack(content);
        final var accepted = new ResourcePackStorage(List.of(server), builtin.resourcePacks());
        final var dependencies = BedrockActorDependencies.resolve(builtin, accepted);
        final var layers = dependencies.layers();
        assertEquals(accepted.getPackStackBottomToTop().size(), layers.size());
        assertEquals(1, layers.stream().filter(layer -> layer.resources().get("textures/entity/probe.png") == texture).count());
        final var highest = layers.getLast();
        assertTrue(highest.server());
        assertSame(override, highest.resources().get("textures/entity/probe.png"));
        assertSame(override, dependencies.library().file("textures/entity/probe.png"));
        final var textures = dependencies.library().entity("test:probe").getAsJsonObject("description").getAsJsonObject("textures");
        assertEquals("textures/entity/server", textures.get("default").getAsString());
        assertEquals("textures/entity/probe", textures.get("retained").getAsString());
    }

    @Test
    void copiedBuiltinVanillaPacksDoNotSelectLegacyClientEntities() throws Exception {
        // Over a proxy, the accepted archive carries copies of the bundled vanilla packs. A copied vanilla_trial
        // manifest (min_engine_version 1.2.6) on top must not turn the 1.26.10 horse back into horse_v2.
        final var builtin = BedrockResourceLibrary.read(Map.of(
                "library/vanilla/entity/current.json", bytes(versionedEntity("1.17.10", 3)),
                "library/vanilla/entity/legacy.json", bytes(versionedEntity("1.2.6", 2))));
        final var trial = bytes("{\"format_version\":2,\"header\":{\"name\":\"vanilla_trial\",\"uuid\":\"" + UUID.randomUUID()
                + "\",\"version\":[1,0,0],\"min_engine_version\":[1,2,6]}}");
        final var copied = ResourcePackStorage.nativeActors(List.of(
                new NativeActorLibrary.Layer(false, Map.of("manifest.json", trial))), BaseGameVersion.CURRENT);
        assertEquals(3, scale(BedrockActorDependencies.resolve(builtin, copied).library().entity("test:versioned")));
        final var server = ResourcePackStorage.nativeActors(List.of(
                new NativeActorLibrary.Layer(true, Map.of("manifest.json", trial))), BaseGameVersion.CURRENT);
        assertEquals(2, scale(BedrockActorDependencies.resolve(builtin, server).library().entity("test:versioned")));
    }

    private static String versionedEntity(final String version, final int scale) {
        return "{\"minecraft:client_entity\":{\"description\":{\"identifier\":\"test:versioned\",\"min_engine_version\":\""
                + version + "\",\"scripts\":{\"scale\":" + scale + "}}}}";
    }

    private static int scale(final JsonObject entity) {
        return entity.getAsJsonObject("description").getAsJsonObject("scripts").get("scale").getAsInt();
    }

    @Test
    void sharesParsedInheritedDefinitionsAndReplacesOnlyHigherIdentifiers() throws Exception {
        final var builtin = BedrockResourceLibrary.read(Map.of(
                "library/vanilla/animations/probe.json", bytes("""
                {"format_version":"1.10.0","animations":{
                  "animation.retained":{"loop":true},"animation.replaced":{"loop":false}}}
                """)));
        final var definitions = builtin.definitions(ActorDefinitions.ANIMATIONS);
        assertSame(definitions, builtin.definitions(ActorDefinitions.ANIMATIONS));
        final var accepted = BedrockResourceLibrary.withServerPacks(builtin, List.of(Map.of(
                "animations/server.json", bytes("""
                {"format_version":"1.26.0","animations":{"animation.replaced":{"loop":true}}}
                """))));
        final var inherited = accepted.definitions(ActorDefinitions.ANIMATIONS);
        assertSame(inherited, accepted.definitions(ActorDefinitions.ANIMATIONS));
        assertSame(definitions.get("animation.retained"), inherited.get("animation.retained"));
        assertNotSame(definitions.get("animation.replaced"), inherited.get("animation.replaced"));
        assertTrue(inherited.get("animation.replaced").value().get("loop").getAsBoolean());
        assertFalse(definitions.get("animation.replaced").value().get("loop").getAsBoolean());
        assertThrows(UnsupportedOperationException.class, () -> inherited.clear());
    }

    @Test
    void sharesParsedNativeBuffersWithoutCachingDifferentAcceptedDocuments() throws Exception {
        final byte[] nativeBytes = bytes("""
                {"animations":{"animation.probe":{"loop":true}}}
                """);
        final var builtin = BedrockResourceLibrary.read(Map.of("library/vanilla/animations/probe.json", nativeBytes));
        final var nativeDocument = builtin.document("animations/probe.json", nativeBytes);
        assertSame(nativeDocument, builtin.document("animations/probe.json", nativeBytes.clone()));
        final var acceptedBytes = bytes("""
                {"animations":{"animation.probe":{"loop":false}}}
                """);
        final var accepted = builtin.document("animations/probe.json", acceptedBytes);
        assertNotSame(nativeDocument, accepted);
        assertFalse(accepted.getAsJsonObject("animations").getAsJsonObject("animation.probe").get("loop").getAsBoolean());
        assertTrue(nativeDocument.getAsJsonObject("animations").getAsJsonObject("animation.probe").get("loop").getAsBoolean());
        assertNotSame(accepted, builtin.document("animations/probe.json", acceptedBytes));
        assertSame(nativeDocument.getAsJsonObject("animations").getAsJsonObject("animation.probe"),
                builtin.definitions(ActorDefinitions.ANIMATIONS).get("animation.probe").value());
    }

    @Test
    void acceptsCaseOnlyControllerOverridesWithoutDroppingTheInheritedClip() throws Exception {
        final var builtin = BedrockResourceLibrary.read(Map.of(
                "library/vanilla/animations/step.json", bytes("""
                        {"animations":{"animation.step":{"loop":true,"bones":{"arm":{"rotation":[15,0,0]}}}}}
                        """),
                "library/vanilla/animation_controllers/main.json", bytes("""
                        {"animation_controllers":{"controller.animation.walk":{"states":{"default":{}}}}}
                        """)));
        final var accepted = BedrockResourceLibrary.withServerPacks(builtin, List.of(Map.of(
                "animation_controllers/server.json", bytes("""
                        {"animation_controllers":{"controller.animation.WALK":{
                          "states":{"default":{"animations":["STEP"]}}}}}
                        """))));
        final var actor = BedrockActorAnimation.read(JsonParser.parseString("""
                {"animations":{"root":"controller.animation.walk","step":"ANIMATION.Step"},
                 "scripts":{"animate":["ROOT"]}}
                """).getAsJsonObject(), Map.of(), accepted).playback();
        final var pose = actor.sample(0, new BedrockActorAnimation.Frame(Map.of(), Map.of()));
        assertTrue(pose.containsKey("arm"));
        assertEquals(15F, pose.get("arm").rotation().x());
        assertEquals(1, accepted.definitions(ActorDefinitions.CONTROLLERS).size());
    }

    @Test
    void resolvesVisibilityAndTintFromTheSameWinningRenderController() throws Exception {
        final var library = BedrockResourceLibrary.read(Map.of(
                "library/vanilla/render_controllers/body.json", bytes("""
                        {"render_controllers":{"controller.render.BODY":{"geometry":"Geometry.default",
                         "part_visibility":[{"arm":false}],"color":{"r":0.5}}}}
                        """)));
        final var graph = BedrockActorAnimation.read(JsonParser.parseString("""
                {"geometry":{"default":"geometry.body"},"render_controllers":["controller.render.body"]}
                """).getAsJsonObject(), Map.of(), library);
        final var actor = graph.playback();
        actor.sample(0, new BedrockActorAnimation.Frame(Map.of(), Map.of()));
        assertTrue(actor.visibility().specified());
        assertFalse(actor.visibility().visible("arm"));
        assertNotNull(graph.controllerColors().get("controller.render.body"));
    }

    @Test
    void readsBoundsFromTheSelectedLegacyGeometryDespiteDifferentReferenceSpelling() throws Exception {
        final var library = BedrockResourceLibrary.read(Map.of(
                "library/vanilla/models/entity/armor.json", bytes("""
                        {"format_version":"1.8.0","geometry.Armor":{"bones":[
                          {"name":"arm","cubes":[{"origin":[3,0,0],"size":[4,1,1]}]}]}}
                        """),
                "library/vanilla/animations/armor.json", bytes("""
                        {"animations":{"animation.arm":{"loop":true,"bones":{"arm":{
                          "position":["t.b=q.bone_aabb('ARM');return t.b.max.x;",0,0]}}}}}
                        """)));
        final var actor = BedrockActorAnimation.read(JsonParser.parseString("""
                {"geometry":{"other":"geometry.absent","Default":"geometry.armor"},
                 "animations":{"pose":"animation.arm"},"scripts":{"animate":["pose"]}}
                """).getAsJsonObject(), Map.of(), library).playback();
        final var pose = actor.sample(0, new BedrockActorAnimation.Frame(Map.of(), Map.of()));
        assertEquals(7, pose.get("arm").position().x());
        assertSame(library.model("geometry.Armor"), library.model("geometry.armor"));
    }

    private static byte[] bytes(final String json) {
        return json.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void actorQueryReadsTheSelectedFaceRelativeToItsBoneAfterCubeRotation() throws Exception {
        final var library = BedrockResourceLibrary.read(Map.of(
                "library/vanilla/models/entity/panel.json", bytes("""
                        {"format_version":"1.21.0","minecraft:geometry":[{
                          "description":{"identifier":"geometry.panel"},
                          "bones":[{"name":"arm","pivot":[1,2,3],"cubes":[
                            {"origin":[-3,-4,-5],"size":[6,8,10],"pivot":[0,0,0],"rotation":[0,0,90],
                             "uv":{"west":{"uv":[0,0]}}}]}]}]}
                        """),
                "library/vanilla/animations/panel.json", bytes("""
                        {"animations":{"animation.arm":{"loop":true,"bones":{"arm":{
                          "position":["t.b=q.bone_aabb('ARM');return t.b.min.x;",
                                      "t.b=q.bone_aabb('arm');return t.b.min.y;",
                                      "t.b=q.bone_aabb('arm');return t.b.max.y;"]}}}}}
                        """)));
        final var actor = BedrockActorAnimation.read(JsonParser.parseString("""
                {"geometry":{"default":"geometry.panel"},
                 "animations":{"pose":"animation.arm"},"scripts":{"animate":["pose"]}}
                """).getAsJsonObject(), Map.of(), library).playback();
        final var arm = actor.sample(0, new BedrockActorAnimation.Frame(Map.of(), Map.of())).get("arm").position();
        assertEquals(-5, arm.x(), 0.00001);
        assertEquals(0, arm.y(), 0.00001);
        assertEquals(5, arm.z(), 0.00001);
    }

}
