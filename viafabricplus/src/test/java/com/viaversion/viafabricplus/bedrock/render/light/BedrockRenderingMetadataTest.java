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
package com.viaversion.viafabricplus.bedrock.render.light;

import com.viaversion.viaversion.libs.gson.JsonObject;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.raphimc.viabedrock.api.resourcepack.BedrockResourcePackPayloads;
import net.raphimc.viabedrock.protocol.data.ProtocolConstants;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class BedrockRenderingMetadataTest {

    @AfterEach
    void clear() {
        BedrockRenderingMetadata.clear();
    }

    @Test
    void onlyAcceptsTheSupportedIntegerProtocolAndFormat() {
        final JsonObject data = metadata();
        assertTrue(BedrockRenderingMetadata.supported(data));
        data.addProperty("bedrock_protocol", ProtocolConstants.BEDROCK_PROTOCOL_VERSION + 0.5);
        assertFalse(BedrockRenderingMetadata.supported(data));
        data.addProperty("bedrock_protocol", ProtocolConstants.BEDROCK_PROTOCOL_VERSION - 1);
        assertFalse(BedrockRenderingMetadata.supported(data));
        data.addProperty("bedrock_protocol", String.valueOf(ProtocolConstants.BEDROCK_PROTOCOL_VERSION));
        assertFalse(BedrockRenderingMetadata.supported(data));
        data.addProperty("bedrock_protocol", ProtocolConstants.BEDROCK_PROTOCOL_VERSION);
        data.addProperty("format", 2);
        assertFalse(BedrockRenderingMetadata.supported(data));
    }

    @Test
    void localResourcePacksCannotActivateNativeRendering() {
        final var listener = new BedrockRenderingMetadata();
        final ResourceManager resources = resources(PackSource.DEFAULT);
        listener.apply(listener.prepare(resources, null), resources, null);
        assertFalse(BedrockRenderingMetadata.active());
    }

    @Test
    void serverPackReloadRemovalRestoresOrdinaryJavaRendering() {
        final var listener = new BedrockRenderingMetadata();
        final ResourceManager accepted = resources(PackSource.SERVER);
        listener.apply(listener.prepare(accepted, null), accepted, null);
        assertTrue(BedrockRenderingMetadata.active());
        final ResourceManager removed = resources();
        final var pending = listener.prepare(removed, null);
        assertTrue(BedrockRenderingMetadata.active());
        listener.apply(pending, removed, null);
        assertFalse(BedrockRenderingMetadata.active());
    }

    @Test
    void acceptedReloadKeepsTheExistingSessionActiveDuringPreparation() {
        final var listener = new BedrockRenderingMetadata();
        final ResourceManager accepted = resources(PackSource.SERVER);
        listener.apply(listener.prepare(accepted, null), accepted, null);
        final var pending = listener.prepare(accepted, null);
        assertTrue(BedrockRenderingMetadata.active());
        listener.apply(pending, accepted, null);
        assertTrue(BedrockRenderingMetadata.active());
    }

    @Test
    void staleReloadCompletionCannotReactivateAfterDisconnectOrTheReplacementReload() {
        final var listener = new BedrockRenderingMetadata();
        final ResourceManager accepted = resources(PackSource.SERVER);
        final var pending = listener.prepare(accepted, null);
        BedrockRenderingMetadata.clear();
        listener.apply(pending, accepted, null);
        assertFalse(BedrockRenderingMetadata.active());
        final var older = listener.prepare(accepted, null);
        final ResourceManager removed = resources();
        listener.apply(listener.prepare(removed, null), removed, null);
        listener.apply(older, accepted, null);
        assertFalse(BedrockRenderingMetadata.active());
    }

    private static JsonObject metadata() {
        final JsonObject metadata = new JsonObject();
        metadata.addProperty("format", 1);
        metadata.addProperty("bedrock_protocol", ProtocolConstants.BEDROCK_PROTOCOL_VERSION);
        return metadata;
    }

    private static ResourceManager resources(final PackSource... sources) {
        final JsonObject root = new JsonObject();
        root.add(BedrockResourcePackPayloads.METADATA_SECTION, metadata());
        final List<PackResources> packs = Arrays.stream(sources).map(source -> {
            final PackLocationInfo location = new PackLocationInfo("fixture", Component.empty(), source, Optional.empty());
            return (PackResources) Proxy.newProxyInstance(PackResources.class.getClassLoader(), new Class<?>[]{PackResources.class},
                (_, method, args) -> switch (method.getName()) {
                    case "location" -> location;
                    case "getRootResource" -> args.length == 1 && "pack.mcmeta".equals(((String[]) args[0])[0])
                        ? (IoSupplier<InputStream>) () -> new ByteArrayInputStream(root.toString().getBytes(StandardCharsets.UTF_8)) : null;
                    default -> null;
                });
        }).toList();
        return (ResourceManager) Proxy.newProxyInstance(ResourceManager.class.getClassLoader(), new Class<?>[]{ResourceManager.class},
            (_, method, _) -> method.getName().equals("listPacks") ? packs.stream() : null);
    }

}
