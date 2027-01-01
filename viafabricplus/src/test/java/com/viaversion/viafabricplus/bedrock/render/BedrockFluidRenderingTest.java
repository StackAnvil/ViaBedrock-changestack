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

import com.viaversion.viafabricplus.bedrock.injection.access.IBedrockNativeBlockView;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class BedrockFluidRenderingTest {

    @Test
    void resolvesEachCellIndependentlyAndDistinguishesDryFromUnknownNativeData() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        final var world = mock(BlockGetter.class, withSettings().extraInterfaces(IBedrockNativeBlockView.class));
        final var nativeView = (IBedrockNativeBlockView) world;
        final var origin = new BlockPos(-17, -1, -33);
        final var water = Fluids.WATER.defaultFluidState();
        final var lava = Fluids.LAVA.getFlowing(3);
        final var dry = Fluids.EMPTY.defaultFluidState();
        when(nativeView.viaFabricPlusBedrock$fluidState(origin.getX(), origin.getY(), origin.getZ())).thenReturn(water);
        when(nativeView.viaFabricPlusBedrock$fluidState(origin.getX(), origin.getY() + 1, origin.getZ())).thenReturn(lava);
        when(nativeView.viaFabricPlusBedrock$fluidState(origin.getX(), origin.getY() - 1, origin.getZ())).thenReturn(dry);
        assertSame(water, BedrockFluidRendering.fluid(world, origin, dry));
        assertSame(lava, BedrockFluidRendering.fluid(world, origin.above(), dry));
        assertSame(dry, BedrockFluidRendering.fluid(world, origin.below(), water));
        assertSame(water, BedrockFluidRendering.fluid(world, origin.north(), water));
        assertSame(water, BedrockFluidRendering.fluid(mock(BlockGetter.class), origin, water));
    }

}
