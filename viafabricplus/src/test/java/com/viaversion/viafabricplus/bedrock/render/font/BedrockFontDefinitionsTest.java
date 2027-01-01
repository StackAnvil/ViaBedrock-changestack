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
package com.viaversion.viafabricplus.bedrock.render.font;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.server.packs.resources.Resource;
import net.raphimc.viabedrock.api.resourcepack.BedrockResourcePackPayloads;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class BedrockFontDefinitionsTest {

    private static final Identifier DEFAULT = Identifier.withDefaultNamespace("default");

    @Test
    void javaFontsReplaceTheConvertedBedrockFontsWhenTurnedOff() {
        final Resource vanilla = definition(pack(PackSource.BUILT_IN, "{}"));
        final Resource otherServer = definition(pack(PackSource.SERVER, "{\"pack\":{}}"));
        final Resource converted = definition(pack(PackSource.SERVER, "{\"" + BedrockResourcePackPayloads.METADATA_SECTION + "\":{}}"));
        final List<Resource> stack = List.of(vanilla, otherServer, converted);

        assertEquals(stack, BedrockFontDefinitions.visible(stack, DEFAULT, true));
        assertEquals(List.of(vanilla, otherServer), BedrockFontDefinitions.visible(stack, DEFAULT, false));
        assertEquals(List.of(vanilla, otherServer), BedrockFontDefinitions.visible(stack, Identifier.withDefaultNamespace("alt"), false));
        // Server UI fonts have no Java counterpart, so the converted definition stays.
        assertEquals(stack, BedrockFontDefinitions.visible(stack, Identifier.fromNamespaceAndPath("viabedrock", "unicode"), false));
    }

    private static Resource definition(final PackResources pack) {
        return new Resource(pack, () -> new ByteArrayInputStream(new byte[0]));
    }

    private static PackResources pack(final PackSource source, final String metadata) {
        final PackLocationInfo location = new PackLocationInfo("fixture", Component.empty(), source, Optional.empty());
        final IoSupplier<InputStream> root = () -> new ByteArrayInputStream(metadata.getBytes(StandardCharsets.UTF_8));
        return (PackResources) Proxy.newProxyInstance(PackResources.class.getClassLoader(), new Class<?>[]{PackResources.class},
                (_, method, _) -> switch (method.getName()) {
                    case "location" -> location;
                    case "getRootResource" -> root;
                    default -> null;
                });
    }

}
