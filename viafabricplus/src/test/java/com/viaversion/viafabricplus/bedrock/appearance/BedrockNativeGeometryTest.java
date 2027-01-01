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

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.pistonmaster.stackanvil.blocks.CustomBlockOffset;
import net.pistonmaster.stackanvil.blocks.CustomBlockVisual;
import net.pistonmaster.stackanvil.blocks.NativeBlockGeometry;
import net.raphimc.viabedrock.api.model.NativeBlockIdentifiers;
import net.raphimc.viabedrock.api.model.NativeBlockSection;
import net.raphimc.viabedrock.api.model.NativeBlockView;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BedrockNativeGeometryTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void requiresTheAcceptedLevelAndClearsPhysicalDataWithTheWorldMirror() throws Exception {
        final var field = BedrockNativeBlocks.class.getDeclaredField("level");
        field.setAccessible(true);
        final var viewField = BedrockNativeBlocks.class.getDeclaredField("VIEW");
        viewField.setAccessible(true);
        final var view = (NativeBlockView) viewField.get(null);
        final var previous = field.get(null);
        final var owner = mock(ClientLevel.class);
        final var other = mock(ClientLevel.class);
        final var position = new BlockPos(-17, -64, 93);
        try {
            field.set(null, owner);
            view.clear();
            assertNull(BedrockNativeBlocks.geometry(owner, position));
            view.accept(new NativeBlockIdentifiers.Reset(0, -64, 384, 0));
            final var geometry = new NativeBlockGeometry(List.of(new CustomBlockVisual.Box(.125, .0625, .25, .375, .5625, .875)), CustomBlockOffset.NONE);
            view.accept(new NativeBlockIdentifiers.Dictionary(0, List.of(new NativeBlockIdentifiers.Name(1, "probe:shape", Map.of(), -1, .6F, geometry))));
            view.accept(new NativeBlockIdentifiers.Section(0, -2, -4, 5, 0, NativeBlockSection.create(_ -> 1)));
            assertEquals(geometry, BedrockNativeBlocks.geometry(owner, position));
            assertNull(BedrockNativeBlocks.geometry(other, position));
            view.clear();
            assertNull(BedrockNativeBlocks.geometry(owner, position));
        } finally {
            view.clear();
            field.set(null, previous);
        }
    }

}
