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
package net.raphimc.viabedrock.protocol.provider;

import java.util.List;
import java.util.UUID;
import net.pistonmaster.cubeconverter.resource.PackManifest;
import net.raphimc.viabedrock.protocol.provider.ResourcePackDownloadProvider.Choice;
import net.raphimc.viabedrock.protocol.provider.ResourcePackDownloadProvider.Offer;
import net.raphimc.viabedrock.protocol.provider.ResourcePackDownloadProvider.Pack;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ResourcePackDownloadProviderTest {

    private static final Pack ADD_ON = new Pack(new PackManifest.Id(UUID.randomUUID(), "1.0.0"), 3, true);
    private static final Pack TEXTURES = new Pack(new PackManifest.Id(UUID.randomUUID(), "1.0.0"), 5, false);

    @Test
    void joiningWithoutDownloadsStillFetchesRequiredAddOnPacks() {
        final Offer offer = new Offer(false, List.of(ADD_ON, TEXTURES));
        assertEquals(List.of(ADD_ON, TEXTURES), offer.downloads(Choice.DOWNLOAD_ALL));
        assertEquals(List.of(ADD_ON), offer.downloads(Choice.DOWNLOAD_REQUIRED));
        assertEquals(List.of(ADD_ON), offer.downloads(Choice.DOWNLOAD_NONE));
        assertEquals(List.of(), offer.downloads(Choice.LEAVE));
        assertEquals(3, offer.requiredSize());
        assertEquals(8, offer.size());
    }

    @Test
    void serverRequiredPacksDownloadForEveryJoiningChoice() {
        final Offer offer = new Offer(true, List.of(TEXTURES));
        assertEquals(List.of(TEXTURES), offer.downloads(Choice.DOWNLOAD_NONE));
        assertEquals(List.of(TEXTURES), offer.downloads(Choice.DOWNLOAD_REQUIRED));
        assertEquals(5, offer.requiredSize());
    }

}
