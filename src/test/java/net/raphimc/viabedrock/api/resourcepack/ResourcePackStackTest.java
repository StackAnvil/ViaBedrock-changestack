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
package net.raphimc.viabedrock.api.resourcepack;

import net.pistonmaster.cubeconverter.resource.PackManifest;
import net.raphimc.viabedrock.api.resourcepack.content.Content;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.raphimc.viabedrock.api.resourcepack.content.ZipContent;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ResourcePackStackTest {

    @Test
    void serverPriorityOverridesDependencyOrder() {
        final ResourcePack base = pack(UUID.randomUUID(), null);
        final ResourcePack dependent = pack(UUID.randomUUID(), base.key());
        final ResourcePack independent = pack(UUID.randomUUID(), null);

        assertEquals(List.of(base, dependent, independent), PackManifest.orderTopToBottom(List.of(base, dependent, independent), ResourcePack::manifest));
        assertEquals(List.of(independent, dependent, base), PackManifest.orderTopToBottom(List.of(independent, dependent, base), ResourcePack::manifest));
    }

    @Test
    void dependenciesOutsideTheResourceStackDoNotChangeItsOrder() {
        final ResourcePack dependent = pack(UUID.randomUUID(), new PackManifest.Id(UUID.randomUUID(), "1.0.0"));
        final ResourcePack independent = pack(UUID.randomUUID(), null);

        assertEquals(List.of(dependent, independent), PackManifest.orderTopToBottom(List.of(dependent, independent), ResourcePack::manifest));
    }

    @Test
    void formatThreeDependencyVersionObjectMatchesPackVersion() {
        final ResourcePack base = pack(UUID.randomUUID(), null);
        final InMemoryContent content = new InMemoryContent();
        content.putString("manifest.json", "{\"format_version\":3,\"header\":{\"uuid\":\"" + UUID.randomUUID() + "\",\"version\":\"1.0.0\",\"name\":\"test\"},\"dependencies\":[{\"module_name\":\"@minecraft/server\",\"version\":\"1.0.0\"},{\"uuid\":\"" + base.id() + "\",\"version\":{\"major\":1,\"minor\":0,\"patch\":0}}]}");
        final ResourcePack dependent = new ResourcePack(content);

        assertEquals(List.of(base.key()), dependent.manifest().dependencies());
    }

    @Test
    void cyclicResourcePackDependenciesKeepTheHighestPriorityTranslation() {
        final UUID firstId = UUID.randomUUID();
        final UUID secondId = UUID.randomUUID();
        final ResourcePack first = pack(firstId, new PackManifest.Id(secondId, "1.0.0"));
        final ResourcePack second = pack(secondId, new PackManifest.Id(firstId, "1.0.0"));

        first.content().putString("texts/en_US.lang", "menu.settings=First\n");
        second.content().putString("texts/en_US.lang", "menu.settings=Second\n");

        assertEquals("First", new ResourcePackStorage(List.of(first, second)).getTexts().get("menu.settings"));
        assertEquals("Second", new ResourcePackStorage(List.of(second, first)).getTexts().get("menu.settings"));
    }

    @Test
    void serverPackUsesTierFiveUnlessTheServerSelectsAnotherFolder() {
        final InMemoryContent content = new InMemoryContent();
        content.putString("manifest.json", """
                {"format_version":2,"header":{"name":"test","uuid":"%s","version":[1,0,0],"min_engine_version":[1,99,0]},
                 "subpacks":[{"folder_name":"high","memory_performance_tier":5},{"folder_name":"low","memory_performance_tier":4}]}
                """.formatted(UUID.randomUUID()));
        content.putString("subpacks/high/value.txt", "high");
        content.putString("subpacks/low/value.txt", "low");
        final ResourcePack source = new ResourcePack(content);
        assertFalse(source.supportsCurrentEngine());
        assertEquals("high", source.selectSubpack("").content().getString("value.txt"));
        assertEquals("low", source.selectSubpack("low").content().getString("value.txt"));
    }

    @Test
    void selectedSubpackOverridesRootWithoutChangingSourcePack() {
        final InMemoryContent content = new InMemoryContent();
        content.putString("manifest.json", "{\"format_version\":3,\"header\":{\"uuid\":\"" + UUID.randomUUID() + "\",\"version\":\"1.0.0\",\"name\":\"test\"},\"subpacks\":[{\"folder_name\":\"small\",\"name\":\"Small\"},{\"folder_name\":\"large\",\"name\":\"Large\"}]}");
        content.putString("textures/root.png", "root");
        content.putString("textures/unchanged.png", "unchanged");
        content.putString("subpacks/small/textures/root.png", "small");
        content.putString("subpacks/large/textures/root.png", "large");
        content.putString("subpacks/large/textures/extra.png", "extra");
        final ResourcePack source = new ResourcePack(content);

        final ResourcePack selected = source.selectSubpack("large");
        assertArrayEquals("large".getBytes(StandardCharsets.UTF_8), selected.content().get("textures/root.png"));
        assertArrayEquals("unchanged".getBytes(StandardCharsets.UTF_8), selected.content().get("textures/unchanged.png"));
        assertTrue(selected.content().files("textures/", ".png").contains("textures/extra.png"));
        assertTrue(selected.content().files("subpacks/", ".png").isEmpty());
        assertTrue(selected.content().files("s", ".png").isEmpty());
        assertFalse(selected.content().files().stream().anyMatch(path -> path.startsWith("subpacks/")));
        assertArrayEquals("root".getBytes(StandardCharsets.UTF_8), source.content().get("textures/root.png"));
        final ResourcePack automatic = source.selectSubpack("");
        assertArrayEquals("large".getBytes(StandardCharsets.UTF_8), automatic.content().get("textures/root.png"));
        assertFalse(automatic.content().files().stream().anyMatch(path -> path.startsWith("subpacks/")));
    }

    @Test
    void wrappedClientMcpackPreservesOtherVariantsWhenExportingEdits(@TempDir final Path directory) throws Exception {
        final InMemoryContent archive = new InMemoryContent();
        archive.putString("client/manifest.json", """
                {"format_version":2,"header":{"name":"client","uuid":"%s","version":[1,0,0]},
                 "modules":[{"type":"resources","uuid":"%s","version":[1,0,0]}],
                 "subpacks":[{"folder_name":"high"},{"folder_name":"low"}]}
                """.formatted(UUID.randomUUID(), UUID.randomUUID()));
        archive.putString("client/textures/shared.txt", "base");
        archive.putString("client/subpacks/high/textures/detail.txt", "original");
        archive.putString("client/subpacks/low/textures/detail.txt", "low");
        final Path file = Files.write(directory.resolve("client.mcpack"), archive.toZip());
        final ResourcePack pack = new ResourcePack(new ZipContent(Files.readAllBytes(file)));
        final Content selected = pack.selectSubpack("high").content();
        assertEquals("base", selected.getString("textures/shared.txt"));
        assertEquals("original", selected.getString("textures/detail.txt"));
        selected.putString("textures/detail.txt", "edited");

        final ResourcePack exported = new ResourcePack(new ZipContent(selected.source().toZip()));
        assertEquals("edited", exported.selectSubpack("high").content().getString("textures/detail.txt"));
        assertEquals("low", exported.selectSubpack("low").content().getString("textures/detail.txt"));
        assertEquals("original", pack.selectSubpack("high").content().getString("textures/detail.txt"));
    }

    @Test
    void unknownServerSubpackUsesTheDeviceDefault() {
        final InMemoryContent content = new InMemoryContent();
        content.putString("manifest.json", "{\"format_version\":2,\"header\":{\"uuid\":\"" + UUID.randomUUID() + "\",\"version\":[0,0,1],\"name\":\"test\"},\"subpacks\":[{\"folder_name\":\"low\",\"name\":\"Low\"}]}");
        content.putString("textures/root.png", "root");
        content.putString("subpacks/low/textures/root.png", "low");
        final ResourcePack source = new ResourcePack(content);

        assertFalse(source.hasSubpack("HiveDR"));
        final ResourcePack selected = source.selectSubpack("HiveDR");
        assertArrayEquals("low".getBytes(StandardCharsets.UTF_8), selected.content().get("textures/root.png"));
        assertFalse(selected.content().files().stream().anyMatch(path -> path.startsWith("subpacks/")));
    }

    @Test
    void missingTextureInSubpackFallsThroughToLowerPack() {
        final Content upper = Content.of(new InMemoryContent().select("selected"));
        final InMemoryContent lower = new InMemoryContent();
        lower.putPngImage("textures/shared.png", new BufferedImage(2, 3, BufferedImage.TYPE_INT_ARGB));

        assertNull(upper.getShortnameImage("textures/shared"));
        assertNull(upper.getShortnameImage("textures/missing.png"));
        assertEquals(2, lower.getShortnameImage("textures/shared").getImage().getWidth());
        assertEquals(3, lower.getShortnameImage("textures/shared").getImage().getHeight());
    }

    @Test
    void dependentPackInheritsTheBestCompatibleEntityFromItsDependency() {
        final ResourcePack base = pack(UUID.randomUUID(), null);
        final ResourcePack dependent = pack(UUID.randomUUID(), base.key());
        final String actor = """
                {"minecraft:client_entity":{"description":{"identifier":"test:actor","min_engine_version":"%s",
                "animations":{"idle":"%s"}}}}
                """;
        base.content().putString("entity/old.json", actor.formatted("1.8.0", "animation.old"));
        base.content().putString("entity/current.json", actor.formatted("1.20.0", "animation.current"));
        base.content().putString("entity/future.json", actor.formatted("9.0.0", "animation.future"));
        dependent.content().putString("entity/override.json", """
                {"minecraft:client_entity":{"description":{"identifier":"test:actor","animations":{"run":"animation.run"}}}}
                """);

        final var storage = new ResourcePackStorage(List.of(dependent, base));
        final var animations = storage.resources().entities().get("test:actor").resources().animations();
        assertEquals("animation.current", animations.get("idle"));
        assertEquals("animation.run", animations.get("run"));
        assertEquals(List.of(dependent, base), storage.getPackStackTopToBottom().stream().limit(2).toList());
        final List<ResourcePack> bottomToTop = List.copyOf(storage.getPackStackBottomToTop());
        assertEquals(List.of(base, dependent), bottomToTop.subList(bottomToTop.size() - 2, bottomToTop.size()));
    }

    private static ResourcePack pack(final UUID id, final PackManifest.Id dependency) {
        final InMemoryContent content = new InMemoryContent();
        final String dependencyJson = dependency == null ? "" : ",\"dependencies\":[{\"uuid\":\"" + dependency.uuid() + "\",\"version\":[1,0,0]}]";
        content.putString("manifest.json", "{\"format_version\":2,\"header\":{\"uuid\":\"" + id + "\",\"version\":[1,0,0],\"name\":\"test\"}" + dependencyJson + "}");
        return new ResourcePack(content);
    }

}
