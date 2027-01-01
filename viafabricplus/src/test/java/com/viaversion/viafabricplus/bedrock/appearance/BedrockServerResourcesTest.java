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

import com.viaversion.viafabricplus.bedrock.render.BedrockAcceptedResources;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.raphimc.viabedrock.api.resourcepack.BedrockResourcePackPayloads;
import net.raphimc.viabedrock.api.resourcepack.content.Content;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.raphimc.viabedrock.api.resourcepack.BaseGameVersion;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class BedrockServerResourcesTest {

    @AfterEach
    void clear() {
        BedrockServerResources.clear();
    }

    @Test
    void refreshesDerivedEffectsAfterActorInvalidationAndResourceManagerReplacement() throws Exception {
        final var bytes = new AtomicReference<>(archive((byte) 1));
        final var manager = resources(bytes);
        final var first = BedrockServerResources.library(manager, null);
        assertArrayEquals(new byte[]{1}, first.file("textures/shared.png"));
        bytes.set(archive((byte) 2));
        assertSame(first, BedrockServerResources.library(manager, null));
        BedrockAcceptedResources.clear();
        final var refreshed = BedrockServerResources.library(manager, null);
        assertNotSame(first, refreshed);
        assertArrayEquals(new byte[]{2}, refreshed.file("textures/shared.png"));
        bytes.set(archive((byte) 3));
        final var replaced = BedrockServerResources.library(resources(bytes), null);
        assertNotSame(refreshed, replaced);
        assertArrayEquals(new byte[]{3}, replaced.file("textures/shared.png"));
    }

    @Test
    void refreshesTheWorldVersionWithoutLeakingThePreviousVanillaResources() throws Exception {
        final var raw = BedrockResourceLibrary.read(Map.of(
                "library/vanilla/textures/versioned.png", new byte[]{1},
                "library/vanilla_1.26.60/textures/versioned.png", new byte[]{9}));
        final var builtin = new BedrockBuiltinAssets.Contents("1.26.60.5", Map.of(), Map.of(), raw);
        final var bytes = new AtomicReference<>(archive((byte) 7, BaseGameVersion.CURRENT));
        final var manager = resources(bytes);
        final var latest = BedrockServerResources.library(manager, builtin);
        assertArrayEquals(new byte[]{9}, latest.file("textures/versioned.png"));
        final var older = BaseGameVersion.parse("1.20.0");
        bytes.set(archive((byte) 7, older));
        BedrockAcceptedResources.clear();
        final var previous = BedrockServerResources.library(manager, builtin);
        assertEquals(older, previous.baseGameVersion());
        assertArrayEquals(new byte[]{1}, previous.file("textures/versioned.png"));
        assertArrayEquals(new byte[]{7}, previous.file("textures/shared.png"));
        bytes.set(archive((byte) 8, BaseGameVersion.CURRENT));
        BedrockAcceptedResources.clear();
        final var returned = BedrockServerResources.library(manager, builtin);
        assertArrayEquals(new byte[]{9}, returned.file("textures/versioned.png"));
        assertArrayEquals(new byte[]{8}, returned.file("textures/shared.png"));
        assertArrayEquals(new byte[]{1}, previous.file("textures/versioned.png"));
        bytes.set(archive((byte) 7, older));
        BedrockAcceptedResources.clear();
        assertEquals(older, BedrockServerResources.library(manager, null).baseGameVersion());
    }

    @Test
    void refusesToGuessLatestResourcesWhenTheWorldContextIsAbsent() {
        final var manager = (ResourceManager) Proxy.newProxyInstance(ResourceManager.class.getClassLoader(), new Class[]{ResourceManager.class},
                (_, method, _) -> method.getName().equals("listPacks") ? Stream.empty() : null);
        assertThrows(IOException.class, () -> BedrockServerResources.library(manager, null));
    }

    private static Content archive(final byte texture) throws IOException {
        return archive(texture, BaseGameVersion.CURRENT);
    }

    private static Content archive(final byte texture, final BaseGameVersion version) throws IOException {
        final var content = new InMemoryContent();
        content.putString("manifest.json", "{\"format_version\":2,\"header\":{\"name\":\"test\",\"uuid\":\""
                + UUID.randomUUID() + "\",\"version\":[1,0,0]}}");
        content.put("textures/shared.png", new byte[]{texture});
        return BedrockResourcePackPayloads.export(version.toString(), List.of(new ResourcePack(content)), _ -> true);
    }

    private static ResourceManager resources(final AtomicReference<Content> bytes) {
        final var location = new PackLocationInfo("test", Component.empty(), PackSource.SERVER, Optional.empty());
        final var pack = (PackResources) Proxy.newProxyInstance(PackResources.class.getClassLoader(), new Class[]{PackResources.class}, (_, method, arguments) -> {
            if (method.getName().equals("location")) {
                return location;
            }
            final String path;
            if (method.getName().equals("getRootResource")) {
                path = String.join("/", (String[]) arguments[0]);
            } else if (method.getName().equals("getResource")) {
                final var id = (Identifier) arguments[1];
                path = "assets/" + id.getNamespace() + '/' + id.getPath();
            } else {
                return null;
            }
            final byte[] data = bytes.get().get(path);
            return data == null ? null : (IoSupplier<InputStream>) () -> new ByteArrayInputStream(data);
        });
        return (ResourceManager) Proxy.newProxyInstance(ResourceManager.class.getClassLoader(), new Class[]{ResourceManager.class},
                (_, method, _) -> method.getName().equals("listPacks") ? Stream.of(pack) : null);
    }

}
