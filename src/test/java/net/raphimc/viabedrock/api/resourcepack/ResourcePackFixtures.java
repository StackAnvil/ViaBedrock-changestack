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

import net.pistonmaster.cubeconverter.resource.PackResources;
import net.raphimc.viabedrock.protocol.data.ProtocolConstants;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;

import java.util.List;

import static org.mockito.Mockito.*;

public final class ResourcePackFixtures {

    private ResourcePackFixtures() {
    }

    public static ResourcePackStorage storage(final List<ResourcePack> bottomToTop) {
        final var storage = mock(ResourcePackStorage.class);
        final var layers = bottomToTop.stream().map(pack -> new PackResources.Layer(pack.toString(), pack.content())).toList();
        when(storage.getPackStackBottomToTop()).thenReturn(bottomToTop);
        when(storage.resources()).thenReturn(new PackResources(layers, ProtocolConstants.BEDROCK_VERSION_NAME, problem -> {
            throw new AssertionError(problem.path(), problem.cause());
        }));
        return storage;
    }

}
