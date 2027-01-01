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

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import javax.imageio.ImageIO;
import net.minecraft.world.phys.Vec3;
import net.raphimc.viabedrock.api.resourcepack.NativeActorLibrary;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import net.pistonmaster.cubeconverter.model.impl.bedrock.BedrockGeometryModel;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

final class BedrockResourceLibraryTest {

    @Test
    void serverOverridesStayLocalWhenActorsReuseTheBaseLibrary() throws Exception {
        final JsonObject entity = JsonParser.parseString("""
                {"animations":{"pose":"animation.pose"},"scripts":{"animate":["pose"]}}
                """).getAsJsonObject();
        final var base = BedrockResourceLibrary.withServerPacks(null, List.of(actorPack(1)));
        final var server = BedrockResourceLibrary.withServerPacks(base, List.of(actorPack(0)));
        for (final var library : List.of(base, server, base)) {
            final int expected = library == base ? 1 : 0;
            final var actor = BedrockActorAnimation.read(entity, Map.of(), library);
            final var pose = actor.playback().sample(0, new BedrockActorAnimation.Frame(Map.of(), Map.of()));
            assertEquals(expected, pose.get("head").position().x());
            assertEquals(Integer.toString(expected), actor.controllerColors().get("controller.render.test").red());
        }
    }

    private static Map<String, byte[]> actorPack(final int value) {
        return Map.of(
                "animations/pose.json", """
                        {"animations":{"animation.pose":{"loop":true,"bones":{"head":{"position":[%d,0,0]}}}}}
                        """.formatted(value).getBytes(StandardCharsets.UTF_8),
                "render_controllers/test.json", """
                        {"render_controllers":{"controller.render.test":{"color":{"red":%d}}}}
                        """.formatted(value).getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void decodesAndEmitsParticlesUsingPackRelativeTexturePaths() throws Exception {
        final var source = new BufferedImage(2, 1, BufferedImage.TYPE_INT_ARGB);
        source.setRGB(0, 0, 0xFFFF8000);
        source.setRGB(1, 0, 0x800080FF);
        final var encoded = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(source, "png", encoded));
        for (final String path : List.of("font/glyph_E1", "custom/atlas", "atlas")) {
            final var document = BedrockParticleEffectTest.burst();
            final var parameters = document.getAsJsonObject("particle_effect").getAsJsonObject("description")
                    .getAsJsonObject("basic_render_parameters");
            parameters.addProperty("texture", path);
            final var content = new InMemoryContent();
            content.putString("manifest.json", "{\"format_version\":2,\"header\":{\"name\":\"test\",\"uuid\":\""
                    + UUID.randomUUID() + "\",\"version\":[1,0,0]}}");
            content.putString("particles/probe.json", document.toString());
            content.put(path + ".png", encoded.toByteArray());
            final var pack = new ResourcePack(content);
            final var layers = NativeActorLibrary.resources(List.of(pack), _ -> true);
            final var resources = BedrockResourceLibrary.withServerPacks(null, layers.stream()
                    .map(NativeActorLibrary.Layer::resources).toList());
            final var effect = BedrockParticleEffect.read(resources.particle("test:burst"));
            final var image = BedrockParticleTexture.read(effect, resources).orElseThrow();
            assertEquals(2, image.getWidth());
            assertEquals(1, image.getHeight());
            assertEquals(source.getRGB(0, 0), image.getRGB(0, 0));
            assertEquals(source.getRGB(1, 0), image.getRGB(1, 0));
            final var emitter = effect.emitter(new BedrockMolang(), new Random(1), Vec3.ZERO);
            emitter.advance(0, 10, null, (_, _, _) -> List.of());
            assertEquals(2, BedrockParticleEffectTest.sample(emitter).size());
            parameters.addProperty("texture", "../" + path);
            assertThrows(IOException.class, () -> BedrockParticleEffect.read(document));
            assertThrows(IOException.class, () -> resources.particleTexture("../" + path));
        }
    }

    @Test
    void resolvesClipNamesIgnoringOnlyAsciiCaseAcrossAllActorSources() throws Exception {
        final String canonical = "animation.native.ÉİΣ😀upper";
        final String uppercase = "ANIMATION.Native.ÉİΣ😀UPPER";
        final JsonObject first = JsonParser.parseString("""
                {"format_version":"1.8.0","animations":{
                  "ANIMATION.Native.ÉİΣ😀UPPER":{"loop":true,"bones":{
                    "head":{"position":[1,0,0]},"body":{"position":[0,3,0]}}},
                  "animation.retained":{"loop":true,"bones":{"arm":{"position":[0,0,2]}}}}}
                """).getAsJsonObject();
        final JsonObject second = JsonParser.parseString("""
                {"format_version":"1.10.0","animations":{
                  "AnImAtIoN.nAtIvE.ÉİΣ😀UpPeR":{"loop":true,"bones":{"head":{"position":[4,0,0]}}}}}
                """).getAsJsonObject();
        final JsonObject rawAnimations = first.getAsJsonObject("animations").deepCopy();
        second.getAsJsonObject("animations").entrySet().forEach(entry -> rawAnimations.add(entry.getKey(), entry.getValue()));
        for (final String reference : List.of(canonical, uppercase)) {
            final JsonObject entity = JsonParser.parseString("""
                    {"animations":{"pose":"","retained":"animation.retained"},
                      "scripts":{"animate":["pose","retained"]}}
                    """).getAsJsonObject();
            entity.getAsJsonObject("animations").addProperty("pose", reference);
            final JsonObject description = new JsonObject();
            final JsonObject document = new JsonObject();
            description.add("description", entity);
            entity.addProperty("identifier", "minecraft:player");
            document.add("minecraft:client_entity", description);
            final Map<String, byte[]> files = new LinkedHashMap<>();
            put(files, "vanilla", "entity/player.json", document.toString());
            put(files, "vanilla", "animations/first.json", first.toString());
            put(files, "vanilla", "animations/second.json", second.toString());
            final Map<String, byte[]> accepted = new LinkedHashMap<>();
            files.forEach((path, bytes) -> accepted.put(path.substring("library/vanilla/".length()), bytes));
            final List<BedrockActorAnimation> actors = List.of(
                    BedrockActorAnimation.read(BedrockResourceLibrary.read(files), BedrockClassicOptions.EMPTY),
                    BedrockActorAnimation.read(BedrockResourceLibrary.withServerPacks(null, List.of(accepted)), BedrockClassicOptions.EMPTY),
                    BedrockActorAnimation.read(entity, Map.of(), rawAnimations, new JsonObject(), "1.10.0"));
            for (final var actor : actors) {
                final var pose = actor.playback().sample(0, new BedrockActorAnimation.Frame(Map.of(), Map.of()));
                assertEquals(4, pose.get("head").position().x());
                assertFalse(pose.containsKey("body"));
                assertEquals(2, pose.get("arm").position().z());
            }
        }
    }

    @Test
    void replacesRepeatedAnimationsInAdmissionOrderWithoutMergingTheirBones() throws Exception {
        final String entity = """
                {"minecraft:client_entity":{"description":{"identifier":"minecraft:player",
                  "animations":{"pose":"animation.shared","retained":"animation.retained"},
                  "scripts":{"animate":["pose","retained"]}}}}
                """;
        final String first = """
                {"format_version":"1.8.0","animations":{
                  "animation.shared":{"loop":true,"bones":{
                    "head":{"position":[1,0,0]},"body":{"position":[0,3,0]}}},
                  "animation.retained":{"loop":true,"bones":{"arm":{"position":[0,0,2]}}}}}
                """;
        final String second = """
                {"format_version":"1.10.0","animations":{
                  "animation.shared":{"loop":true,"bones":{"head":{"position":[4,0,0]}}}}}
                """;
        for (final boolean reversed : List.of(false, true)) {
            final Map<String, byte[]> files = new LinkedHashMap<>();
            put(files, "vanilla", "entity/player.json", entity);
            // Admission order is independent of the filenames' lexical order.
            put(files, "vanilla", "animations/z-first.json", reversed ? second : first);
            put(files, "vanilla", "animations/a-last.json", reversed ? first : second);
            final var builtin = BedrockResourceLibrary.read(files);
            final Map<String, byte[]> server = new LinkedHashMap<>();
            files.forEach((path, bytes) -> server.put(path.substring("library/vanilla/".length()), bytes));
            final var accepted = BedrockResourceLibrary.withServerPacks(null, List.of(server));
            for (final var library : List.of(builtin, accepted)) {
                final var frame = new BedrockActorAnimation.Frame(Map.of(), Map.of());
                final var pose = BedrockActorAnimation.read(library, BedrockClassicOptions.EMPTY).playback().sample(0, frame);
                assertEquals(reversed ? 1 : 4, pose.get("head").position().x());
                assertEquals(reversed, pose.containsKey("body"));
                assertEquals(2, pose.get("arm").position().z());
                // A later pack replaces the identifier while retaining unrelated lower-pack animations.
                final var higher = BedrockResourceLibrary.withServerPacks(library, List.of(Map.of(
                        "animations/higher.json", second.replace("[4,0,0]", "[7,0,0]").getBytes(StandardCharsets.UTF_8))));
                final var overridden = BedrockActorAnimation.read(higher, BedrockClassicOptions.EMPTY).playback().sample(0, frame);
                assertEquals(7, overridden.get("head").position().x());
                assertFalse(overridden.containsKey("body"));
                assertEquals(2, overridden.get("arm").position().z());
            }
        }
    }

    private static void put(
            final Map<String, byte[]> files,
            final String pack,
            final String path,
            final String json) {
        files.put("library/" + pack + "/" + path, json.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void aServerModelFileLargerThanEightMegabytesStillLoads() throws Exception {
        final String model = "{\"format_version\":\"1.12.0\",\"minecraft:geometry\":[{\"description\":"
                + "{\"identifier\":\"geometry.merged\"},\"bones\":[]}]" + " ".repeat(9 * 1024 * 1024) + "}";
        final var library = BedrockResourceLibrary.withServerPacks(null, List.of(Map.of(
                "models/blocks/merged_geometries.json", model.getBytes(StandardCharsets.UTF_8))));
        assertNotNull(library.model("geometry.merged"));
    }

    @Test
    void usesTheHigherVillagerModelAcrossGeometryFormats() throws Exception {
        final Map<String, byte[]> files = new LinkedHashMap<>();
        put(files, "vanilla", "models/entity/villager_v2.geo.json",
                "{\"format_version\":\"1.8.0\",\"geometry.villager_v2\":{\"bones\":[{\"name\":\"brim\",\"bind_pose_rotation\":[-90,0,0]}]}}");
        put(files, "vanilla_1.21.90", "models/entity/villager_v2.geo.json",
                "{\"format_version\":\"1.21.0\",\"minecraft:geometry\":[{\"description\":{\"identifier\":\"geometry.villager_v2\"},\"bones\":[{\"name\":\"brim\"}]}]}");
        put(files, "vanilla_1.21.90", "models/entity/override.geo.json",
                "{\"format_version\":\"1.8.0\",\"geometry.other\":{\"bones\":[{\"name\":\"upper\"}]}}");
        put(files, "vanilla", "models/entity/other.geo.json",
                "{\"format_version\":\"1.8.0\",\"geometry.other\":{\"bones\":[{\"name\":\"lower\"}]}}");
        final var library = BedrockResourceLibrary.read(files);
        assertEquals("brim", library.model("geometry.villager_v2").getAsJsonArray("minecraft:geometry")
                .get(0).getAsJsonObject().getAsJsonArray("bones").get(0).getAsJsonObject().get("name").getAsString());
        assertEquals("upper", library.model("geometry.other").getAsJsonObject("geometry.other")
                .getAsJsonArray("bones").get(0).getAsJsonObject().get("name").getAsString());
    }

    @Test
    void actorLibrariesShareBundledCaptionTablesAndOverlayOnlyServerLocales() throws Exception {
        final var builtin = BedrockResourceLibrary.read(Map.of(
                "library/vanilla/texts/de_DE.lang", "caption=localized\n".getBytes(StandardCharsets.UTF_8),
                "library/vanilla/texts/en_US.lang", "caption=english\nfallback=base\n".getBytes(StandardCharsets.UTF_8)));
        final var captions = BedrockResourceLibrary.class.getDeclaredField("translations");
        captions.setAccessible(true);
        for (int actor = 0; actor < 32; actor++) {
            final var selected = BedrockResourceLibrary.withServerPacks(builtin,
                    List.of(Map.of("textures/entity/fixture.png", new byte[]{(byte) actor})));
            assertSame(captions.get(builtin), captions.get(selected));
        }
        final var server = BedrockResourceLibrary.withServerPacks(builtin, List.of(Map.of(
                "texts/en_US.lang", "caption=server\nfallback=server\n".getBytes(StandardCharsets.UTF_8))));
        assertEquals("localized", server.translate("caption", "de_de"));
        assertEquals("server", server.translate("caption", "unknown"));
        assertEquals("server", server.translate("fallback", "de_de"));
    }

    @Test
    void usesTheSameMaterialColorForActorsAndParticles() throws Exception {
        final var library = BedrockResourceLibrary.withServerPacks(null, List.of(Map.of(
                "textures/entity/probe.texture_set.json", """
                        {"format_version":"1.21.30","minecraft:texture_set":{"color":[33,66,99,255]}}
                        """.getBytes(StandardCharsets.UTF_8))));
        assertEquals(0xFF214263, library.image("textures/entity/probe").getRGB(0, 0));
        assertNotNull(library.particleTexture("textures/entity/probe"));
    }

    @Test
    void samplesTheSameGrayscaleOpacityForActorsAndParticles() throws Exception {
        final var gray = new BufferedImage(1, 1, BufferedImage.TYPE_BYTE_GRAY);
        gray.getRaster().setSample(0, 0, 0, 42);
        final var encoded = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(gray, "png", encoded));
        final byte[] tga = {0, 0, 3, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 0, 1, 0, 8, 32, 42};
        final var library = BedrockResourceLibrary.withServerPacks(null, List.of(Map.of(
                "textures/entity/gray.png", encoded.toByteArray(), "textures/entity/gray.tga", tga)));
        for (final String path : List.of("textures/entity/gray.png", "textures/entity/gray.tga")) {
            assertEquals(0x2A2A2A2A, library.image(path).getRGB(0, 0));
            assertEquals(0x2A2A2A2A, BedrockParticleTexture.read(library.particleTexture(path)).getRGB(0, 0));
        }
    }

    @Test
    void selectsTheHighestTexturePackBeforeSelectingAnImageFormat() throws Exception {
        final var png = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        png.setRGB(0, 0, 0xFFFF0000);
        final var bytes = new ByteArrayOutputStream();
        ImageIO.write(png, "png", bytes);
        final var files = Map.of("library/vanilla/textures/entity/probe.png", bytes.toByteArray());
        final var lower = BedrockResourceLibrary.read(files);
        assertEquals(0xFFFF0000, lower.image("textures/entity/probe").getRGB(0, 0));

        final var tga = ByteBuffer.allocate(22).order(ByteOrder.LITTLE_ENDIAN);
        tga.put(2, (byte) 2);
        tga.putShort(12, (short) 1).putShort(14, (short) 1);
        tga.put(16, (byte) 32).put(17, (byte) 0x28);
        tga.putInt(18, 0xFF00FF00);
        final var higher = BedrockResourceLibrary.withServerPacks(lower,
            List.of(Map.of("textures/entity/probe.tga", tga.array())));
        assertEquals(0xFF00FF00, higher.image("textures/entity/probe").getRGB(0, 0));
        assertEquals(0xFFFF0000, higher.image("textures/entity/probe.png").getRGB(0, 0));
        final var invalid = BedrockResourceLibrary.withServerPacks(lower,
            List.of(Map.of("textures/entity/probe.png", new byte[] {0})));
        assertThrows(IOException.class, () -> invalid.image("textures/entity/probe"));
        final var brokenColor = BedrockResourceLibrary.withServerPacks(lower, List.of(Map.of(
                "textures/entity/probe.texture_set.json", """
                        {"format_version":"1.21.30","minecraft:texture_set":{"color":"override"}}
                        """.getBytes(StandardCharsets.UTF_8),
                "textures/entity/override.tga", new byte[]{1, 2},
                "textures/entity/override.png", bytes.toByteArray())));
        assertThrows(IOException.class, () -> brokenColor.image("textures/entity/probe"));
        assertThrows(IOException.class, () -> brokenColor.particleTexture("textures/entity/probe"));
        assertThrows(IOException.class, () -> higher.image("../probe"));
    }

    @Test
    void resolvesServerParticlesTexturesAndLevelSoundsAcrossPackOverrides() throws Exception {
        final List<ResourcePack> packs = new ArrayList<>();
        for (int index = 0; index < 2; index++) {
            final var content = new InMemoryContent();
            content.putString("manifest.json", "{\"format_version\":2,\"header\":{\"name\":\"test\",\"uuid\":\""
                    + UUID.randomUUID() + "\",\"version\":[1,0,0]}}");
            final var definition = BedrockParticleEffectTest.burst();
            final var parameters = definition.getAsJsonObject("particle_effect").getAsJsonObject("description").getAsJsonObject("basic_render_parameters");
            parameters.addProperty("texture", "textures/particles/shared");
            definition.getAsJsonObject("particle_effect").getAsJsonObject("components")
                    .getAsJsonObject("minecraft:emitter_rate_instant").addProperty("num_particles", index + 1);
            content.putString("particles/" + index + ".json", definition.toString());
            content.put("textures/particles/shared" + (index == 0 ? ".png" : ".tga"), new byte[] {(byte) index});
            content.put("textures/unrelated.png", new byte[] {42});
            final JsonObject configured = new JsonObject();
            configured.addProperty("sound", "test:level");
            configured.addProperty("volume", index == 0 ? 1 : .25F);
            configured.addProperty("pitch", index + 1);
            final JsonObject events = new JsonObject();
            final JsonObject individual = new JsonObject();
            final JsonObject root = new JsonObject();
            events.add("block.click", configured);
            individual.add("events", events);
            root.add("individual_event_sounds", individual);
            content.putString("sounds.json", root.toString());
            if (index == 0) {
                content.putString("sounds/sound_definitions.json", "{\"test:level\":{\"sounds\":[\"sounds/test\"]}}");
                final var wave = ByteBuffer.allocate(48).order(ByteOrder.LITTLE_ENDIAN);
                wave.putInt(0x46464952).putInt(40).putInt(0x45564157);
                wave.putInt(0x20746D66).putInt(16).putShort((short) 1).putShort((short) 1);
                wave.putInt(48000).putInt(96000).putShort((short) 2).putShort((short) 16);
                wave.putInt(0x61746164).putInt(4).putShort((short) 200).putShort((short) -400);
                content.put("sounds/test.wav", wave.array());
            }
            packs.add(new ResourcePack(content));
        }
        final var library = BedrockResourceLibrary.serverActors(null, new ResourcePackStorage(packs.reversed()));
        final var effect = BedrockParticleEffect.read(library.particle("test:burst"));
        final var emitter = effect.emitter(new BedrockMolang(), new Random(1), Vec3.ZERO);
        emitter.advance(0, 10, null, (_, _, _) -> List.of());
        assertEquals(2, emitter.size());
        assertArrayEquals(new byte[] {1}, library.particleTexture("textures/particles/shared"));
        assertArrayEquals(new byte[] {42}, library.particleTexture("textures/unrelated"));
        final var random = new Random(1);
        final var request = library.levelSound("block.click", random);
        assertNotNull(request);
        final var sound = library.soundEvent(request.name(), random::nextInt, request.volume(), request.pitch(), false);
        assertNotNull(sound);
        assertEquals(.25F, sound.selection().volume());
        assertEquals(2, sound.selection().pitch());
        assertArrayEquals(new byte[] {(byte) 200, 0, 112, (byte) 254}, sound.audio().pcm());
    }

    @Test
    void retainsEffectsWithPackRelativeOrMissingParticleTextures() throws Exception {
        final var content = new InMemoryContent();
        content.putString("manifest.json", "{\"format_version\":2,\"header\":{\"name\":\"test\",\"uuid\":\""
                + UUID.randomUUID() + "\",\"version\":[1,0,0]}}");
        final var visible = BedrockParticleEffectTest.burst();
        content.putString("particles/visible.json", visible.toString());
        content.put("textures/particles/test.png", new byte[] {17, 42});
        final var untextured = BedrockParticleEffectTest.burst();
        final var description = untextured.getAsJsonObject("particle_effect").getAsJsonObject("description");
        description.addProperty("identifier", "test:untextured");
        description.getAsJsonObject("basic_render_parameters").addProperty("texture", "_");
        content.putString("particles/untextured.json", untextured.toString());
        final var stack = new ResourcePackStorage(
                List.of(new ResourcePack(content)));
        final var library = BedrockResourceLibrary.serverActors(null, stack);
        assertArrayEquals(new byte[] {17, 42}, library.particleTexture("textures/particles/test"));
        assertNull(library.particleTexture("_"));
        final var emitter = BedrockParticleEffect.read(library.particle("test:burst"))
                .emitter(new BedrockMolang(), new Random(1), Vec3.ZERO);
        emitter.advance(0, 10, null, (_, _, _) -> List.of());
        assertEquals(2, emitter.size());
        assertThrows(IOException.class, () -> library.particleTexture("../particle"));
        description.getAsJsonObject("basic_render_parameters").addProperty("texture", "../particle");
        content.putString("particles/untextured.json", untextured.toString());
        final var updated = BedrockResourceLibrary.serverActors(null, stack);
        final String escapingTexture = updated.particle("test:untextured")
                .getAsJsonObject("particle_effect").getAsJsonObject("description")
                .getAsJsonObject("basic_render_parameters").get("texture").getAsString();
        assertThrows(IOException.class, () -> updated.particleTexture(escapingTexture));
        assertNotNull(updated.particle("test:burst"));
    }

    @Test
    void ordersNumericLayersAndOverridesIdentifiersAcrossDifferentFiles() throws Exception {
        final Map<String, byte[]> files = new LinkedHashMap<>();
        for (final String pack
                : List.of("vanilla_1.10.0", "vanilla_base", "vanilla_1.9.0", "vanilla")) {
            final int value =
                    pack.equals("vanilla_1.10.0")
                            ? 10
                            : pack.equals("vanilla_1.9.0")
                                    ? 9
                                    : pack.equals("vanilla_base") ? 2 : 1;
            put(
                    files,
                    pack,
                    "models/" + value + ".json",
                    "{\"geometry.test\":{\"bones\":[{\"name\":\"head\",\"pivot\":["
                            + value
                            + ",0,0]}]}}");
            put(
                    files,
                    pack,
                    "animations/" + value + ".json",
                    "{\"animations\":{\"animation.test\":{\"loop\":true,\"bones\":{\"head\":{\"position\":["
                            + value
                            + ",0,0]}}}}}");
        }
        put(
                files,
                "vanilla",
                "animations/retained.json",
                "{\"animations\":{\"animation.retained\":{\"bones\":{\"body\":{\"position\":[0,3,0]}}}}}");
        put(
                files,
                "vanilla",
                "entity/player.entity.json",
                "{\"minecraft:client_entity\":{\"description\":{\"identifier\":\"minecraft:player\",\"animations\":{\"root\":\"animation.absent\"},\"scripts\":{\"animate\":[\"root\"]}}}}");
        put(
                files,
                "vanilla_1.10.0",
                "entity/renamed.json",
                "{\"minecraft:client_entity\":{\"description\":{\"identifier\":\"minecraft:player\",\"animations\":{\"root\":\"animation.test\",\"retained\":\"animation.retained\"},\"scripts\":{\"animate\":[\"root\",\"retained\"]}}}}");
        final var library = BedrockResourceLibrary.read(files);
        final var pose =
                BedrockActorAnimation.read(library, BedrockClassicOptions.EMPTY)
                        .playback()
                        .sample(0, new BedrockActorAnimation.Frame(Map.of(), Map.of()));
        assertEquals(10, pose.get("head").position().x());
        assertEquals(3, pose.get("body").position().y());
        final var geometry =
                BedrockGeometryModel.fromJson(
                                BedrockClassicModel.read("{}", "geometry.test", library::model)
                                        .geometry())
                        .getFirst();
        assertEquals(10, geometry.bones().getFirst().getPivot().getX());
    }

    @Test
    void keepsControllerFormatsWhenHigherPacksAddOtherIdentifiers() throws Exception {
        final Map<String, byte[]> files = new LinkedHashMap<>();
        put(
                files,
                "vanilla",
                "entity/player.json",
                "{\"minecraft:client_entity\":{\"description\":{\"identifier\":\"minecraft:player\",\"animations\":{\"legacy\":\"controller.animation.legacy\",\"modern\":\"controller.animation.modern\",\"a\":\"animation.a\",\"b\":\"animation.b\",\"c\":\"animation.c\",\"d\":\"animation.d\"},\"scripts\":{\"animate\":[\"legacy\",\"modern\"]}}}}");
        put(
                files,
                "vanilla",
                "animations/pose.json",
                "{\"animations\":{\"animation.a\":{\"loop\":true,\"bones\":{\"legacy\":{\"position\":[1,0,0]}}},\"animation.b\":{\"loop\":true,\"bones\":{\"modern\":{\"position\":[2,0,0]}}},\"animation.c\":{\"loop\":true,\"bones\":{\"legacy\":{\"position\":[3,0,0]}}},\"animation.d\":{\"loop\":true,\"bones\":{\"modern\":{\"position\":[4,0,0]}}}}}");
        for (final String pack : List.of("vanilla", "vanilla_1.26.51")) {
            final boolean modern = !pack.equals("vanilla");
            put(
                    files,
                    pack,
                    "animation_controllers/shared.json",
                    "{\"format_version\":\""
                            + (modern ? "1.18.10" : "1.10.0")
                            + "\",\"animation_controllers\":{\"controller.animation."
                            + (modern ? "modern" : "legacy")
                            + "\":{\"states\":{\"default\":{\"animations\":[\""
                            + (modern ? "b" : "a")
                            + "\"],\"transitions\":[{\"next\":1}]},\"next\":{\"animations\":[\""
                            + (modern ? "d" : "c")
                            + "\"]}}}}}");
        }
        final var playback =
                BedrockActorAnimation.read(
                                BedrockResourceLibrary.read(files), BedrockClassicOptions.EMPTY)
                        .playback();
        final var frame = new BedrockActorAnimation.Frame(Map.of(), Map.of());
        final var first = playback.sample(0, frame);
        assertEquals(3, first.get("legacy").position().x());
        assertEquals(2, first.get("modern").position().x());
        assertEquals(4, playback.sample(0.1F, frame).get("modern").position().x());
    }

    @Test
    void invalidServerSoundMasksTheLowerEventWithoutChangingTheParentLibrary() throws Exception {
        final String path = "sounds/sound_definitions.json";
        final var lower = BedrockResourceLibrary.withServerPacks(null, List.of(Map.of(path, """
                {"shared":{"sounds":["sounds/base"]},"other":{"category":"ui"}}
                """.getBytes(StandardCharsets.UTF_8))));
        final var higher = BedrockResourceLibrary.withServerPacks(lower, List.of(Map.of(path, """
                {"sound_definitions":{"shared":{"sounds":[{"volume":1e100}]}}}
                """.getBytes(StandardCharsets.UTF_8))));
        assertNull(higher.soundDefinition("shared"));
        assertNotNull(lower.soundDefinition("shared"));
        assertEquals("ui", higher.soundDefinition("other").category());
    }

    @Test
    void preservesLongSampleNamesWhenTheMergedCatalogExceeds4096Events() throws Exception {
        final String path = "sounds/sound_definitions.json";
        final var lower = BedrockResourceLibrary.withServerPacks(null, List.of(Map.of(path, """
                {"base":{"sounds":["%s"]}}
                """.formatted("x".repeat(513)).getBytes(StandardCharsets.UTF_8))));
        final JsonObject additions = new JsonObject();
        for (int i = 0; i < 4096; i++) {
            additions.add("event" + i, new JsonObject());
        }
        final var pack = Map.of(path, additions.toString().getBytes(StandardCharsets.UTF_8));
        final var merged = BedrockResourceLibrary.withServerPacks(lower, List.of(pack));
        assertEquals(4097, merged.soundDefinitions().size());
        assertEquals("x".repeat(513), merged.soundDefinition("base").samples().getFirst().name());
        assertNotNull(merged.soundDefinition("event4095"));
    }

    @Test
    void mergesSoundCatalogEntriesAndResolvesOpaqueResourcesByPackOrder() throws Exception {
        final Map<String, byte[]> files = new LinkedHashMap<>();
        put(
                files,
                "vanilla",
                "sounds/sound_definitions.json",
                "{\"retained\":{\"sounds\":[\"old\"]},\"shared\":{\"category\":\"ambient\",\"sounds\":[\"old\"]}}");
        put(
                files,
                "vanilla_1.10.0",
                "sounds/sound_definitions.json",
                "{\"format_version\":\"1.14.0\",\"sound_definitions\":{\"shared\":{\"sounds\":[\"new\"],\"max_distance\":10}}}");
        put(
                files,
                "vanilla_1.9.0",
                "sounds/sound_definitions.json",
                "{\"shared\":{\"sounds\":[\"middle\"],\"max_distance\":9}}");
        for (final String path
                : List.of("particles/test.json", "sounds/test.fsb", "textures/particle/test.png")) {
            files.put("library/vanilla/" + path, new byte[] {1});
            files.put("library/vanilla_1.9.0/" + path, new byte[] {9});
            files.put("library/vanilla_1.10.0/" + path, new byte[] {10});
        }
        final var library = BedrockResourceLibrary.read(files);
        final var sounds = library.soundDefinitions();
        assertEquals(2, sounds.size());
        assertEquals(10, sounds.get("shared").maximumDistance());
        assertTrue(sounds.get("shared").category().isEmpty());
        for (final String path
                : List.of("particles/test.json", "sounds/test.fsb", "textures/particle/test.png")) {
            assertArrayEquals(new byte[] {10}, library.file(path));
        }
        assertThrows(IOException.class, () -> library.file("../outside"));
    }

    @Test
    void rejectsAmbiguousIdentifiersWithinOnePackAndInvalidLayerNames() throws Exception {
        final Map<String, byte[]> files = new LinkedHashMap<>();
        put(files, "vanilla", "models/one.json", "{\"geometry.test\":{\"bones\":[]}}");
        put(
                files,
                "vanilla",
                "models/two.json",
                "{\"geometry.test\":{\"bones\":[{\"name\":\"head\"}]}}");
        put(
                files,
                "vanilla",
                "models/blocks/test.json",
                "{\"minecraft:geometry\":[{\"description\":{\"identifier\":\"minecraft:geometry.test\"},\"bones\":[]}]}");
        final var library = BedrockResourceLibrary.read(files);
        assertThrows(IOException.class, () -> library.model("geometry.test"));
        assertNotNull(library.model("minecraft:geometry.test"));
        for (final String pack
                : List.of(
                        "vanilla_music",
                        "vanilla_1",
                        "vanilla_01.26.51",
                        "vanilla_1.26.2147483648",
                        "experimental_vanilla")) {
            assertThrows(
                    IOException.class,
                    () ->
                            BedrockResourceLibrary.read(
                                    Map.of("library/" + pack + "/manifest.json", new byte[] {})));
        }
        assertThrows(
                IOException.class,
                () ->
                        BedrockResourceLibrary.read(
                                Map.of(
                                        "library/vanilla_1.14/manifest.json",
                                        new byte[] {},
                                        "library/vanilla_1.14.0/manifest.json",
                                        new byte[] {})));
    }

    @Test
    void executesSplitScriptBlocksInOneScopeAndPreservesEarlyReturn() throws Exception {
        final var entity =
                JsonParser.parseString(
                                """
                                {"animations":{"pose":"animation.pose"},"scripts":{
                                  "initialize":["v.total=1;","v.tail=2;"],
                                  "pre_animation":["t.amount=4;","q.enabled ? {","v.total=v.total+t.amount;","};","1 ? { return 0; };","v.tail=999;"],
                                  "animate":["pose"]}}
                                """)
                        .getAsJsonObject();
        final var animations =
                JsonParser.parseString(
                                """
                                {"animation.pose":{"loop":true,"bones":{"head":{"position":["v.total","v.tail",0]}}}}
                                """)
                        .getAsJsonObject();
        final var playback =
                BedrockActorAnimation.read(
                                entity,
                                Map.of(),
                                animations,
                                new JsonObject(),
                                "1.10.0")
                        .playback();
        final var enabled = new BedrockActorAnimation.Frame(Map.of("enabled", true), Map.of());
        assertEquals(
                new BedrockBoneAnimation.Vector(5, 2, 0),
                playback.sample(0, enabled).get("head").position());
        assertEquals(
                new BedrockBoneAnimation.Vector(9, 2, 0),
                playback.sample(0.1F, enabled).get("head").position());
        assertEquals(
                new BedrockBoneAnimation.Vector(9, 2, 0),
                playback.sample(
                                0.2F,
                                new BedrockActorAnimation.Frame(Map.of("enabled", false), Map.of()))
                        .get("head")
                        .position());
        final var oversized = new JsonArray();
        for (int line = 0; line < 17; line++) {
            oversized.add(" ".repeat(4096));
        }
        assertThrows(IOException.class, () -> BedrockMolang.Program.script(oversized));
        final var invalid = new JsonArray();
        invalid.add(new JsonObject());
        assertThrows(IOException.class, () -> BedrockMolang.Program.script(invalid));
    }

    private static BedrockResourceLibrary licensedLibrary() throws IOException {
        final Map<String, byte[]> files =
                new LinkedHashMap<>(
                        NativeAssetFixture.read(
                                Path.of(System.getenv("STACKANVIL_OFFICIAL_PERSONA"))));
        for (final var entry
                : NativeAssetFixture.read(Path.of(System.getenv("STACKANVIL_VANILLA_OVERLAYS")))
                        .entrySet()) {
            final String[] path = entry.getKey().split("/", 3);
            if (path.length == 3
                    && path[0].equals("library")
                    && BedrockResourceLibrary.packName(path[1])) {
                files.put(entry.getKey(), entry.getValue());
            }
        }
        return BedrockResourceLibrary.read(files);
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_VANILLA_OVERLAYS", matches = ".+")
    void readsTheMatchingLicensedPlayerGraphAndSamplesEveryFrame() throws Exception {
        final var library = licensedLibrary();
        final var aliases = library.entity("minecraft:player")
                .getAsJsonObject("description").getAsJsonObject("animations");
        for (final var inherited : Map.of(
                "first_person_attack_rotation_item", "animation.player.first_person.attack_rotation_item",
                "first_person_crossbow_hold", "animation.player.first_person.crossbow_hold",
                "first_person_breathing_bob", "animation.player.first_person.breathing_bob",
                "fishing_rod", "animation.humanoid.fishing_rod").entrySet()) {
            assertEquals(inherited.getValue(), aliases.get(inherited.getKey()).getAsString());
        }
        final var playback =
                BedrockActorAnimation.read(library, BedrockClassicOptions.EMPTY).playback();
        final var frame =
                new BedrockActorAnimation.Frame(
                        Map.of("is_alive", true),
                        Map.of("is_paperdoll", 1F, "gliding_speed_value", 1F));
        for (int index = 0; index < 120; index++) {
            final var pose = playback.sample(index / 60F, frame);
            assertFalse(pose.isEmpty());
            for (final var bone : pose.values()) {
                assertTrue(Float.isFinite(bone.rotation().x()));
                assertTrue(Float.isFinite(bone.position().y()));
            }
        }
        assertTrue(library.soundDefinitions().size() >= 1800);
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_VANILLA_OVERLAYS", matches = ".+")
    void evaluatesLicensedSpearScriptsThroughTheActorAndBoneSampler() throws Exception {
        final var library = licensedLibrary();
        final var entity =
                library.entity("minecraft:player").getAsJsonObject("description").deepCopy();
        final var aliases = new JsonObject();
        aliases.addProperty("probe", "animation.probe");
        entity.add("animations", aliases);
        final var animate = new JsonArray();
        animate.add("probe");
        entity.getAsJsonObject("scripts").add("animate", animate);
        final var animation =
                JsonParser.parseString(
                                """
                                {"animation.probe":{"loop":true,"bones":{"arm":{"rotation":[
                                  "v.fp_melee_spear_use_attachable_rotation_z",0,0]}}}}
                                """)
                        .getAsJsonObject();
        final var playback =
                BedrockActorAnimation.read(entity, Map.of(), animation, new JsonObject(), "1.26.0")
                        .playback();
        final BedrockActorAnimation.Query equipped = _ -> true;
        for (int frame = 0; frame < 5; frame++) {
            final float ticks = 10 + frame * .25F;
            final var queries =
                    Map.<String, Object>of(
                            "equipped_item_any_tag", equipped,
                            "main_hand_item_use_duration", 999F - ticks,
                            "main_hand_item_max_duration", 1000F,
                            "kinetic_weapon_delay", 20F,
                            "kinetic_weapon_dismount_duration", 100F,
                            "kinetic_weapon_knockback_duration", 150F,
                            "kinetic_weapon_damage_duration", 200F);
            final var pose =
                    playback.sample(
                            frame / 60F,
                            new BedrockActorAnimation.Frame(
                                    queries, Map.of("gliding_speed_value", 1F)));
            assertEquals(-12.5F * frame, pose.get("arm").rotation().x(), .0001F);
        }
    }

    @Test
    void inheritsLicensedActorAliasesRootsAndScriptFieldsAcrossPartialOverlays() throws Exception {
        final Map<String, byte[]> files = new LinkedHashMap<>();
        put(files, "vanilla", "entity/player.json",
                "{\"minecraft:client_entity\":{\"description\":{\"identifier\":\"minecraft:player\","
                        + "\"animations\":{\"right\":\"animation.fixture.right\",\"left\":\"animation.fixture.left\"},"
                        + "\"scripts\":{\"animate\":[\"right\",\"left\"],\"scale\":0.9375}}}}");
        put(files, "vanilla", "animations/arms.json",
                "{\"animations\":{\"animation.fixture.right\":{\"loop\":true,\"bones\":{\"rightArm\":{\"position\":[2,3,4]}}},"
                        + "\"animation.fixture.left\":{\"loop\":true,\"bones\":{\"leftArm\":{\"position\":[1,6,-1]}}}}}");
        put(files, "vanilla_1.10.0", "entity/overlay.json",
                "{\"minecraft:client_entity\":{\"description\":{\"identifier\":\"minecraft:player\","
                        + "\"animations\":{\"right\":\"animation.fixture.overlay_right\"},\"scripts\":{\"scale\":0.875}}}}");
        put(files, "vanilla_1.10.0", "animations/overlay.json",
                "{\"animations\":{\"animation.fixture.overlay_right\":{\"loop\":true,\"bones\":{\"rightArm\":{\"position\":[8,9,10]}}}}}");
        final var library = BedrockResourceLibrary.read(files);
        final var playback = BedrockActorAnimation.read(library, BedrockClassicOptions.EMPTY).playback();
        final var pose = playback.sample(0, new BedrockActorAnimation.Frame(Map.of(), Map.of()));
        final var right = pose.get("rightArm").position();
        final var left = pose.get("leftArm").position();
        assertEquals(List.of(8F, 9F, 10F), List.of(right.x(), right.y(), right.z()));
        assertEquals(List.of(1F, 6F, -1F), List.of(left.x(), left.y(), left.z()));
        assertEquals(.875F, playback.scale().x());
        final var resolved = library.entity("minecraft:player");
        resolved.getAsJsonObject("description").remove("scripts");
        assertTrue(library.entity("minecraft:player").getAsJsonObject("description").has("scripts"));
        final var overlay = new JsonObject();
        overlay.addProperty("identifier", "minecraft:player");
        final var scripts = new JsonObject();
        scripts.add("animate", new JsonArray());
        overlay.add("scripts", scripts);
        final var entity = new JsonObject();
        entity.add("description", overlay);
        final var document = new JsonObject();
        document.add("minecraft:client_entity", entity);
        put(files, "vanilla_1.11.0", "entity/empty.json", document.toString());
        final var empty = BedrockActorAnimation.read(BedrockResourceLibrary.read(files), BedrockClassicOptions.EMPTY).playback();
        assertTrue(empty.sample(0, new BedrockActorAnimation.Frame(Map.of(), Map.of())).isEmpty());
        assertEquals(.875F, empty.scale().y());
    }

    @Test
    void selectsTheNewestCompatibleEntityAcrossLayers() throws Exception {
        final var files = new LinkedHashMap<String, byte[]>();
        put(files, "vanilla", "entity/current.json", entityVersion("1.20.0", 3));
        put(files, "vanilla", "entity/legacy.json", entityVersion("1.8.0", 2));
        put(files, "vanilla", "entity/old.json", entityVersion(null, 1));
        final var builtin = BedrockResourceLibrary.read(files);
        assertEquals(3, selectedEntityScale(builtin));
        final var oldTop = BedrockResourceLibrary.withServerPacks(builtin, List.of(Map.of(
                "manifest.json", "{\"header\":{\"min_engine_version\":[1,15,0]}}".getBytes(StandardCharsets.UTF_8))));
        assertEquals(2, selectedEntityScale(oldTop));
        final var override = BedrockResourceLibrary.withServerPacks(builtin, List.of(Map.of(
                "manifest.json", "{\"header\":{\"min_engine_version\":[1,20,0]}}".getBytes(StandardCharsets.UTF_8),
                "entity/override.json", entityVersion("1.8.0", 7).getBytes(StandardCharsets.UTF_8))));
        assertEquals(3, selectedEntityScale(override));
    }

    @Test
    void ignoresConflictsAmongUnselectedOldVersionsRegardlessOfCandidateOrder() throws Exception {
        final int[][] orders = {{1, 2, 3}, {1, 3, 2}, {2, 1, 3}, {2, 3, 1}, {3, 1, 2}, {3, 2, 1}};
        for (final int[] order : orders) {
            final var files = new LinkedHashMap<String, byte[]>();
            for (int index = 0; index < order.length; index++) {
                final int scale = order[index];
                put(files, "vanilla", "entity/candidate-" + index + ".json",
                        entityVersion(scale == 3 ? "1.20.0" : "1.8.0", scale));
            }
            assertEquals(3, selectedEntityScale(BedrockResourceLibrary.read(files)));
        }
    }

    @Test
    void equalVersionsUseTheLaterPathWithoutHidingOtherActors() throws Exception {
        final var files = new LinkedHashMap<String, byte[]>();
        put(files, "vanilla", "entity/a.json", entityVersion(null, 1));
        put(files, "vanilla", "entity/b.json", entityVersion(null, 2));
        put(files, "vanilla", "entity/c.json", entityVersion(null, 3).replace("test:versioned", "test:other"));
        final var library = BedrockResourceLibrary.read(files);
        assertEquals(2, selectedEntityScale(library));
        assertEquals(3, library.entity("test:other").getAsJsonObject("description")
                .getAsJsonObject("scripts").get("scale").getAsInt());
    }

    @Test
    void ordersEqualVersionsByPathAndGatesDefinitionsAboveTheTarget() throws Exception {
        final var files = new LinkedHashMap<String, byte[]>();
        put(files, "vanilla", "entity/current.json", entityVersion("1.20.0", 3));
        put(files, "vanilla", "entity/future.json", entityVersion("1.26.80", 9));
        final var builtin = BedrockResourceLibrary.read(files);
        final var futureTop = BedrockResourceLibrary.withServerPacks(builtin, List.of(Map.of(
                "manifest.json", "{\"header\":{\"min_engine_version\":[99,0,0]}}".getBytes(StandardCharsets.UTF_8),
                "textures/future.png", new byte[]{1})));
        assertNull(futureTop.file("textures/future.png"));
        assertEquals(3, selectedEntityScale(futureTop));
        put(files, "vanilla", "entity/conflicting.json", entityVersion("1.20.0", 4));
        final var conflict = BedrockResourceLibrary.read(files);
        assertEquals(3, selectedEntityScale(conflict));
    }

    private static String entityVersion(final String version, final int scale) {
        final var description = new JsonObject();
        description.addProperty("identifier", "test:versioned");
        if (version != null) {
            description.addProperty("min_engine_version", version);
        }
        final var scripts = new JsonObject();
        scripts.addProperty("scale", scale);
        description.add("scripts", scripts);
        final var entity = new JsonObject();
        entity.add("description", description);
        final var document = new JsonObject();
        document.addProperty("format_version", "1.8.0");
        document.add("minecraft:client_entity", entity);
        return document.toString();
    }

    private static int selectedEntityScale(final BedrockResourceLibrary library) throws Exception {
        return library.entity("test:versioned").getAsJsonObject("description")
                .getAsJsonObject("scripts").get("scale").getAsInt();
    }

}
