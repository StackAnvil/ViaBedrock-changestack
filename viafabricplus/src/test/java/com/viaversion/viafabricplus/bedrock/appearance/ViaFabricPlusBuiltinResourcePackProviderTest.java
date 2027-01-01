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

import com.viaversion.viafabricplus.bedrock.render.BedrockActorMaterialDefinitions;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.api.resourcepack.BaseGameVersion;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.raphimc.viabedrock.platform.ViaBedrockPlatform;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

final class ViaFabricPlusBuiltinResourcePackProviderTest {

    @Test
    void joiningAwaitsTheStartupLoadAndLaterJoinsReuseIt() throws Exception {
        final var started = new CountDownLatch(1);
        final var finish = new CountDownLatch(1);
        final var reads = new AtomicInteger();
        final var library = BedrockResourceLibrary.read(Map.of("library/vanilla/textures/items/shared.png", new byte[] {1}));
        try (var provider = new ViaFabricPlusBuiltinResourcePackProvider(() -> {
            reads.incrementAndGet();
            started.countDown();
            try {
                if (!finish.await(5, TimeUnit.SECONDS)) {
                    throw new IOException("Timed out waiting for startup load");
                }
            } catch (final InterruptedException error) {
                Thread.currentThread().interrupt();
                throw new IOException(error);
            }
            return library;
        })) {
            provider.prepare();
            assertTrue(started.await(5, TimeUnit.SECONDS));
            provider.prepare();
            final var join = CompletableFuture.supplyAsync(() -> {
                try {
                    return provider.load(null, BaseGameVersion.CURRENT);
                } catch (final IOException error) {
                    throw new CompletionException(error);
                }
            });
            assertFalse(join.isDone());
            finish.countDown();
            assertArrayEquals(new byte[] {1}, join.get(5, TimeUnit.SECONDS).getFirst().content().get("textures/items/shared.png"));
            provider.load(null, BaseGameVersion.CURRENT);
            assertEquals(1, reads.get());
        } finally {
            finish.countDown();
        }
    }

    @Test
    void startupFailureRemainsTheJoinFailureWithoutRetrying() {
        final var failure = new IOException("Bundled manifest mismatch");
        final var reads = new AtomicInteger();
        try (var provider = new ViaFabricPlusBuiltinResourcePackProvider(() -> {
            reads.incrementAndGet();
            throw failure;
        })) {
            provider.prepare();
            assertSame(failure, assertThrows(IOException.class, () -> provider.load(null, BaseGameVersion.CURRENT)));
            assertSame(failure, assertThrows(IOException.class, () -> provider.load(null, BaseGameVersion.CURRENT)));
            assertEquals(1, reads.get());
        }
    }

    @Test
    void loadsBundledImagesWithoutAnAccount() throws Exception {
        final var packs = new ViaFabricPlusBuiltinResourcePackProvider().load(null, BaseGameVersion.CURRENT);
        assertFalse(packs.isEmpty());
        assertTrue(packs.stream().anyMatch(pack -> pack.content().get("textures/items/bread.png") != null));
    }

    @Test
    void resolvesActualBundledNativeMaterialFamilies() throws Exception {
        final ResourcePackStorage stack;
        try (var viaBedrock = Mockito.mockStatic(ViaBedrock.class)) {
            final var platform = Mockito.mock(ViaBedrockPlatform.class);
            Mockito.when(platform.getLogger()).thenReturn(Logger.getAnonymousLogger());
            viaBedrock.when(ViaBedrock::getPlatform).thenReturn(platform);
            stack = new ResourcePackStorage(List.of(), new ViaFabricPlusBuiltinResourcePackProvider().load(null, BaseGameVersion.CURRENT));
        }
        assertNotNull(stack.getModels().getEntityModel("geometry.shield"));
        final var materials = BedrockActorMaterialDefinitions.load(stack);
        for (final String family : List.of("entity", "entity_nocull", "entity_emissive", "entity_alphatest", "entity_alphatest_one_sided",
                "entity_emissive_alpha", "entity_emissive_alpha_one_sided")) {
            final var material = materials.material(family).orElseThrow();
            assertEquals(!Set.of("entity_nocull", "entity_alphatest", "entity_emissive_alpha").contains(family), material.cull());
            assertEquals(family.contains("alpha"), material.alphaTest());
            assertEquals(family.startsWith("entity_emissive"), material.emissive());
        }
        assertTrue(stack.getPackStackTopToBottom().stream()
                .anyMatch(pack -> !pack.content().files("attachables/", ".json").isEmpty()));
    }

    @Test
    void reportsDamagedBundledResources() {
        final var provider = new ViaFabricPlusBuiltinResourcePackProvider(() -> {
            throw new IOException();
        });
        assertThrows(IOException.class, () -> provider.load(null, BaseGameVersion.CURRENT));
    }

    @Test
    void preservesNativeLayersAndExactPathsWithCachedVisualPayloads() throws Exception {
        final Map<String, byte[]> files = new LinkedHashMap<>();
        files.put("library/vanilla_1.10/textures/items/shared.tga", new byte[] {10});
        files.put("library/vanilla/textures/items/shared.png", new byte[] {1});
        files.put("library/vanilla_1.9/textures/items/shared.png", new byte[] {9});
        files.put("library/vanilla_base/textures/items/CaseSensitive.jpg", new byte[] {2});
        files.put("library/vanilla/textures/item_texture.json", new byte[] {'{', '}'});
        files.put("library/vanilla/textures/terrain_texture.json", new byte[] {'{', '}'});
        files.put("library/vanilla/textures/unrelated.json", new byte[] {'{', '}'});
        files.put("library/vanilla/ui/ui_common.json", new byte[] {3});
        files.put("library/vanilla/textures/items/shared.json", new byte[] {4});
        files.put("library/vanilla/entity/player.entity.json", new byte[] {'{', '}'});
        files.put("library/vanilla_1.11/manifest.json", new byte[] {'{', '}'});
        final var library = BedrockResourceLibrary.read(files);
        final var packs = library.resourcePacks();
        assertEquals(4, packs.size());
        assertArrayEquals(new byte[] {1}, packs.get(0).content().get("textures/items/shared.png"));
        assertArrayEquals(new byte[] {3}, packs.get(0).content().get("ui/ui_common.json"));
        assertArrayEquals(new byte[] {4}, packs.get(0).content().get("textures/items/shared.json"));
        assertArrayEquals(new byte[] {2}, packs.get(1).content().get("textures/items/CaseSensitive.jpg"));
        assertNull(packs.get(1).content().get("textures/items/casesensitive.jpg"));
        assertArrayEquals(new byte[] {9}, packs.get(2).content().get("textures/items/shared.png"));
        assertArrayEquals(new byte[] {10}, packs.get(3).content().get("textures/items/shared.tga"));
        assertSame(files.get("library/vanilla/textures/item_texture.json"), packs.getFirst().content().get("textures/item_texture.json"));
        assertSame(files.get("library/vanilla/textures/terrain_texture.json"), packs.getFirst().content().get("textures/terrain_texture.json"));
        for (final ResourcePack pack : packs) {
            assertFalse(pack.content().contains("textures/unrelated.json"));
            assertFalse(pack.content().contains("entity/player.entity.json"));
        }
        assertEquals(4, packs.stream().map(ResourcePack::key).distinct().count());
        assertEquals(packs.stream().map(ResourcePack::key).toList(),
                library.resourcePacks().stream().map(ResourcePack::key).toList());
        assertSame(packs, library.resourcePacks());
        assertSame(files.get("library/vanilla/textures/items/shared.png"), packs.getFirst().content().get("textures/items/shared.png"));
    }

    @Test
    void resolvesHigherNativeExtensionsBelowServerOverrides() throws Exception {
        final var library = BedrockResourceLibrary.read(Map.of(
                "library/vanilla/textures/items/shared.png", new byte[] {1},
                "library/vanilla_1.26.51/textures/items/shared.tga", new byte[] {2}));
        final var provider = new ViaFabricPlusBuiltinResourcePackProvider(() -> library);
        final var builtin = provider.load(null, BaseGameVersion.CURRENT);
        final var stack = new ResourcePackStorage(List.of(), builtin);
        assertArrayEquals(new byte[] {2}, selectedImage(stack, "textures/items/shared"));

        final var serverContent = new InMemoryContent();
        serverContent.putString("manifest.json", "{\"format_version\":2,\"header\":{\"name\":\"server\","
                + "\"uuid\":\"6c9c1d60-6b4c-4ddb-b0be-8531a370f405\",\"version\":[1,0,0]}}");
        serverContent.put("textures/items/shared.png", new byte[] {3});
        final var server = new ResourcePack(serverContent);
        assertArrayEquals(new byte[] {3}, selectedImage(new ResourcePackStorage(List.of(server), builtin),
                "textures/items/shared"));
    }

    @Test
    void deliversBundledActorDependenciesAndMaterialInheritance() throws Exception {
        final Map<String, byte[]> files = new LinkedHashMap<>();
        final byte[] definition = "{}".getBytes(StandardCharsets.UTF_8);
        for (final String folder : List.of("models", "animations", "animation_controllers", "render_controllers")) {
            files.put("library/vanilla/" + folder + "/native.json", definition);
        }
        files.put("library/vanilla/materials/entity.material", definition);
        files.put("library/vanilla_1.26.10/attachables/native.json", definition);
        final var packs = new ViaFabricPlusBuiltinResourcePackProvider(() -> BedrockResourceLibrary.read(files)).load(null, BaseGameVersion.CURRENT);
        assertEquals(2, packs.size());
        for (final String folder : List.of("models", "animations", "animation_controllers", "render_controllers")) {
            assertArrayEquals(definition, packs.getFirst().content().get(folder + "/native.json"));
        }
        assertArrayEquals(definition, packs.getFirst().content().get("materials/entity.material"));
        assertArrayEquals(definition, packs.getLast().content().get("attachables/native.json"));
    }

    private static byte[] selectedImage(final ResourcePackStorage stack, final String path) {
        for (final ResourcePack pack : stack.getPackStackTopToBottom()) {
            final String fullPath = pack.content().resolvePath(path, "png", "jpg", "tga");
            if (fullPath != null) {
                return pack.content().get(fullPath);
            }
        }
        return null;
    }

}
