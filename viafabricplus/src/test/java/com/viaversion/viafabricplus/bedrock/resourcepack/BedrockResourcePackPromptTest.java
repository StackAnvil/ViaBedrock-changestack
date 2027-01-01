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
package com.viaversion.viafabricplus.bedrock.resourcepack;

import java.util.List;
import java.util.UUID;
import net.pistonmaster.cubeconverter.resource.PackManifest;
import net.raphimc.viabedrock.protocol.provider.ResourcePackDownloadProvider.Choice;
import net.raphimc.viabedrock.protocol.provider.ResourcePackDownloadProvider.Offer;
import net.raphimc.viabedrock.protocol.provider.ResourcePackDownloadProvider.Pack;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class BedrockResourcePackPromptTest {

    private static final Pack ADD_ON = new Pack(new PackManifest.Id(UUID.randomUUID(), "1.0.0"), 1, true);
    private static final Pack TEXTURES = new Pack(new PackManifest.Id(UUID.randomUUID(), "1.0.0"), 1, false);

    @Test
    void onlyOptionalPacksCanBeSkippedWhileJoining() {
        assertEquals(List.of(Choice.DOWNLOAD_ALL, Choice.DOWNLOAD_NONE),
                BedrockResourcePackPrompt.of(new Offer(false, List.of(TEXTURES))).buttons());
        assertEquals(List.of(Choice.DOWNLOAD_ALL, Choice.DOWNLOAD_REQUIRED, Choice.LEAVE),
                BedrockResourcePackPrompt.of(new Offer(false, List.of(ADD_ON, TEXTURES))).buttons());
        assertEquals(List.of(Choice.DOWNLOAD_REQUIRED, Choice.LEAVE),
                BedrockResourcePackPrompt.of(new Offer(false, List.of(ADD_ON))).buttons());
        assertEquals(List.of(Choice.DOWNLOAD_ALL, Choice.LEAVE),
                BedrockResourcePackPrompt.of(new Offer(true, List.of(TEXTURES))).buttons());
    }

    @Test
    void warningOnlyNamesGroupsWithRayTracingAssets() {
        final Pack optional = new Pack(TEXTURES.key(), 1, false, true);
        final Pack required = new Pack(ADD_ON.key(), 1, true, true);
        final String prefix = "bedrock_resource_packs.viafabricplus.noRayTracingSupport.";
        assertNull(BedrockResourcePackPrompt.rayTracingWarningKey(new Offer(false, List.of(ADD_ON, TEXTURES))));
        assertEquals(prefix + "optional", BedrockResourcePackPrompt.rayTracingWarningKey(new Offer(false, List.of(ADD_ON, optional))));
        assertEquals(prefix + "required", BedrockResourcePackPrompt.rayTracingWarningKey(new Offer(false, List.of(required, TEXTURES))));
        assertEquals(prefix + "optionalAndRequired", BedrockResourcePackPrompt.rayTracingWarningKey(new Offer(false, List.of(optional, required))));
        assertEquals(prefix + "required", BedrockResourcePackPrompt.rayTracingWarningKey(new Offer(true, List.of(optional, required))));
    }

    @Test
    void downloadLabelsFollowBedrockPrecisionAndUnits() {
        assertEquals("0.00MB", BedrockResourcePackPrompt.formatSize(0));
        assertEquals("0.50MB", BedrockResourcePackPrompt.formatSize(512 * 1024));
        assertEquals("1.00MB", BedrockResourcePackPrompt.formatSize((1 << 20) - 1));
        assertEquals("1.0MB", BedrockResourcePackPrompt.formatSize(1 << 20));
        assertEquals("1024.0MB", BedrockResourcePackPrompt.formatSize((1 << 30) - 64));
        assertEquals("1.0GB", BedrockResourcePackPrompt.formatSize((1 << 30) - 1));
        assertEquals("1.5GB", BedrockResourcePackPrompt.formatSize(1536L << 20));
        assertEquals("17179869184.0GB", BedrockResourcePackPrompt.formatSize(-1L));
    }

}
