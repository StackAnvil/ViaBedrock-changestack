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
package net.raphimc.viabedrock.protocol.rewriter.blockentity;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.viafabricplus.bedrock.block.BedrockMovingPistonBlockEntity;
import com.viaversion.viaversion.api.type.Types;
import io.netty.buffer.Unpooled;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.piston.MovingPistonBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.StairsShape;
import net.minecraft.world.level.storage.TagValueInput;
import net.raphimc.viabedrock.api.model.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

/** Runs the core producer against Minecraft's real decoder without widening its production API. */
class NativePistonBlockEntityCodecTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void translatedCarriedStatesDecodeWithTheirPropertiesAndMotion() throws Exception {
        final var registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        final BlockGetter level = mock(BlockGetter.class);
        final var carried = new BlockState[]{
                BlockState.fromString("minecraft:stone"),
                BlockState.fromString("minecraft:oak_stairs[facing=west,half=top,shape=inner_right,waterlogged=true]")};
        final var expected = new net.minecraft.world.level.block.state.BlockState[]{
                Blocks.STONE.defaultBlockState(),
                Blocks.OAK_STAIRS.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST)
                        .setValue(BlockStateProperties.HALF, Half.TOP).setValue(BlockStateProperties.STAIRS_SHAPE, StairsShape.INNER_RIGHT)
                        .setValue(BlockStateProperties.WATERLOGGED, true)};
        for (final Direction facing : Direction.values()) {
            final var base = BlockState.fromString(
                    "minecraft:sticky_piston[extended=false,facing=" + facing.name().toLowerCase(Locale.ROOT) + "]");
            for (final boolean extending : new boolean[]{false, true}) {
                final var moving = new CompoundTag();
                moving.putByte("expanding", (byte) (extending ? 1 : 0));
                final var arm = new CompoundTag();
                arm.putByte("State", (byte) (extending ? 1 : 3));
                arm.putFloat("Progress", extending ? 0.25F : 0.75F);
                for (int index = 0; index < carried.length; index++) {
                    final var buffer = new FriendlyByteBuf(Unpooled.buffer());
                    try {
                        Types.COMPOUND_TAG.write(buffer, MovingBlockBlockEntityRewriter.javaData(moving, carried[index], base, arm));
                        final var tag = buffer.readNbt();
                        assertFalse(buffer.isReadable());
                        final var state = Blocks.MOVING_PISTON.defaultBlockState().setValue(MovingPistonBlock.FACING, Direction.EAST);
                        final var piston = new BedrockMovingPistonBlockEntity(BlockPos.ZERO, state);
                        final var problems = new ProblemReporter.Collector();
                        piston.loadCustomOnly(TagValueInput.create(problems, registries, tag));
                        assertTrue(!problems.hasAnyProblems(), problems.getReport());
                        assertSame(expected[index], piston.getMovedState());
                        assertSame(facing, piston.getDirection());
                        assertEquals(extending, piston.isExtending());
                        assertEquals(0.25F, piston.getProgress(1F));
                        assertFalse(piston.awaitingData());
                        assertFalse(piston.getCollisionShape(level, BlockPos.ZERO).isEmpty());
                    } finally {
                        buffer.release();
                    }
                }
            }
        }
    }

}
