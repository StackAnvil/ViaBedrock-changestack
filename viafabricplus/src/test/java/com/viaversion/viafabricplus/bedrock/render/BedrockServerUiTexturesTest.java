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

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import javax.imageio.ImageIO;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.raphimc.viabedrock.api.resourcepack.BedrockResourcePackPayloads;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.api.resourcepack.content.Content;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.raphimc.viabedrock.api.resourcepack.ui.JsonUiProgram;
import net.raphimc.viabedrock.protocol.data.ProtocolConstants;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BedrockServerUiTexturesTest {

    private static final Identifier ICON = Identifier.parse(JsonUiProgram.textureId("textures/ui/icon.png"));

    @AfterEach
    void clear() {
        BedrockAcceptedResources.clear();
    }

    @Test
    void uiImagesResolveFromTheAcceptedPacksOfTheServerPackThatIndexesThem() throws Exception {
        final byte[] lower = image(0xFF1256AB);
        final byte[] upper = image(0xFFAB5612);
        final PackResources server = pack(PackSource.SERVER, payloads(lower, upper));
        final PackResources local = pack(PackSource.DEFAULT, payloads(upper, lower));
        final Resource resolved = new BedrockServerUiTextures().lookup(ICON, Optional.empty(), resources(server, local)).orElseThrow();
        // The higher accepted layer wins, and the image belongs to the server pack rather than a local pack.
        assertSame(server, resolved.source());
        try (InputStream input = resolved.open()) {
            assertArrayEquals(upper, input.readAllBytes());
        }
    }

    @Test
    void directIdentifiersUnknownImagesAndLocalPacksLeaveTheResultUnchanged() throws Exception {
        final PackResources server = pack(PackSource.SERVER, payloads(image(0xFF000000), image(0xFFFFFFFF)));
        final Optional<Resource> direct = Optional.of(new Resource(server, () -> new ByteArrayInputStream(new byte[]{1})));
        assertSame(direct, new BedrockServerUiTextures().lookup(ICON, direct, resources(server)));
        final Identifier unknown = Identifier.parse(JsonUiProgram.textureId("textures/ui/absent.png"));
        assertTrue(new BedrockServerUiTextures().lookup(unknown, Optional.empty(), resources(server)).isEmpty());
        final PackResources local = pack(PackSource.DEFAULT, payloads(image(0xFF000000), image(0xFFFFFFFF)));
        assertTrue(new BedrockServerUiTextures().lookup(ICON, Optional.empty(), resources(local)).isEmpty());
    }

    private static byte[] image(final int argb) throws Exception {
        final var pixels = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        pixels.setRGB(0, 0, argb);
        final var output = new ByteArrayOutputStream();
        ImageIO.write(pixels, "png", output);
        return output.toByteArray();
    }

    private static Content payloads(final byte[] lower, final byte[] upper) throws Exception {
        final InMemoryContent bottom = new InMemoryContent();
        final InMemoryContent top = new InMemoryContent();
        for (final var content : List.of(bottom, top)) {
            content.putString("manifest.json", "{\"format_version\":2,\"header\":{\"name\":\"test\",\"uuid\":\""
                    + UUID.randomUUID() + "\",\"version\":[1,0,0]}}");
        }
        bottom.put("textures/ui/icon.png", lower);
        top.put("textures/ui/icon.png", upper);
        return BedrockResourcePackPayloads.export(ProtocolConstants.BEDROCK_VERSION_NAME,
                List.of(new ResourcePack(bottom), new ResourcePack(top)), _ -> true);
    }

    private static PackResources pack(final PackSource source, final Content content) {
        final var location = new PackLocationInfo("test", Component.empty(), source, Optional.empty());
        return (PackResources) Proxy.newProxyInstance(PackResources.class.getClassLoader(), new Class[]{PackResources.class}, (_, method, arguments) -> {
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
            final byte[] bytes = content.get(path);
            return bytes == null ? null : (IoSupplier<InputStream>) () -> new ByteArrayInputStream(bytes);
        });
    }

    private static ResourceManager resources(final PackResources... packs) {
        return (ResourceManager) Proxy.newProxyInstance(ResourceManager.class.getClassLoader(), new Class[]{ResourceManager.class},
            (_, method, _) -> method.getName().equals("listPacks") ? List.of(packs).stream() : null);
    }

}
