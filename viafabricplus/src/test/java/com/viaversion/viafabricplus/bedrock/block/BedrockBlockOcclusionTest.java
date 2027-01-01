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
package com.viaversion.viafabricplus.bedrock.block;

import com.viaversion.viafabricplus.bedrock.render.light.BedrockRenderingMetadata;
import net.minecraft.SharedConstants;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BedrockBlockOcclusionTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void modelDerivedBedFacesNeverHideTheFloorInAnAcceptedBedrockWorld() {
        try (var metadata = mockStatic(BedrockRenderingMetadata.class)) {
            metadata.when(BedrockRenderingMetadata::active).thenReturn(true);
            for (var part : BedPart.values()) {
                final var bed = Blocks.BED.red().defaultBlockState().setValue(BedBlock.PART, part);
                final var face = BedrockBlockOcclusion.select(bed, Direction.DOWN, Shapes.block());
                assertTrue(Shapes.joinIsNotEmpty(Shapes.block(), face, BooleanOp.ONLY_FIRST),
                        "The floor under the " + part + " must remain visible");
            }
            final var stone = BedrockBlockOcclusion.select(Blocks.STONE.defaultBlockState(), Direction.DOWN, Shapes.empty());
            assertFalse(Shapes.joinIsNotEmpty(Shapes.block(), stone, BooleanOp.ONLY_FIRST),
                    "A solid neighbor must still occlude the complete floor face");
        }
    }

    @Test
    void leavingTheAcceptedWorldRestoresTheModsCachedFaceWithoutMutatingIt() {
        try (var metadata = mockStatic(BedrockRenderingMetadata.class)) {
            final var bed = Blocks.BED.red().defaultBlockState();
            final var cached = Shapes.block();
            assertSame(cached, BedrockBlockOcclusion.select(bed, Direction.DOWN, cached));
            metadata.when(BedrockRenderingMetadata::active).thenReturn(true);
            assertTrue(BedrockBlockOcclusion.select(bed, Direction.DOWN, cached).isEmpty());
            metadata.when(BedrockRenderingMetadata::active).thenReturn(false);
            assertSame(cached, BedrockBlockOcclusion.select(bed, Direction.DOWN, cached));
        }
    }

}
