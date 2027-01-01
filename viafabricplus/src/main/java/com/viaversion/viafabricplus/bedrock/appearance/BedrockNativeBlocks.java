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

import com.viaversion.viafabricplus.bedrock.injection.access.IBedrockNativeBlockView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.Connection;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.raphimc.viabedrock.api.model.NativeBlockIdentifiers;
import net.pistonmaster.stackanvil.blocks.NativeBlockGeometry;
import net.raphimc.viabedrock.api.model.NativeBlockView;

/** Client lifecycle adapter for the core's authoritative block mirror. */
public final class BedrockNativeBlocks {

    private static final NativeBlockView VIEW = new NativeBlockView();
    private static final BedrockNativeBlockUpdates UPDATES = new BedrockNativeBlockUpdates(VIEW);
    private static volatile ClientLevel level;
    private static volatile long generation;

    private BedrockNativeBlocks() {
    }

    public static void accept(final Connection connection, final NativeBlockIdentifiers message) {
        final Minecraft minecraft = Minecraft.getInstance();
        final long receivedGeneration = generation;
        minecraft.execute(() -> {
            final var listener = minecraft.getConnection();
            if (receivedGeneration != generation || minecraft.level == null || !connection.isConnected()
                    || listener == null || listener.getConnection() != connection) {
                return;
            }
            synchronizeLevel(minecraft);
            final var dirty = UPDATES.accept(message);
            // A new Java chunk will invalidate its own sections when its packet follows the native snapshot.
            if (dirty != null && (!(message instanceof NativeBlockIdentifiers.Section section)
                    || minecraft.level.hasChunk(section.chunkX(), section.chunkZ()))) {
                minecraft.level.setSectionRangeDirty(dirty.minX(), dirty.minY(), dirty.minZ(), dirty.maxX(), dirty.maxY(), dirty.maxZ());
            }
        });
    }

    public static void clear() {
        final Minecraft minecraft = Minecraft.getInstance();
        final long clearedGeneration = ++generation;
        minecraft.execute(() -> {
            if (generation != clearedGeneration) {
                return;
            }
            UPDATES.clear();
            level = null;
        });
    }

    /** Immutable accepted world settings for this level, or null before its native reset. */
    public static NativeBlockIdentifiers.Reset worldSettings() {
        synchronizeLevel(Minecraft.getInstance());
        return VIEW.world();
    }

    /** Exact accepted StartGame version for this level, or null before its native reset. */
    public static String baseGameVersion() {
        final var world = worldSettings();
        return world == null ? null : world.baseGameVersion();
    }

    /** Exact native runtime identity and properties for either block layer on the client thread. */
    public static NativeBlockIdentifiers.Name state(final int x, final int y, final int z, final int layer) {
        synchronizeLevel(Minecraft.getInstance());
        return VIEW.state(x, y, z, layer);
    }

    /** Known physical data for this accepted level; null leaves unresolved classes with the existing renderer. */
    public static NativeBlockGeometry geometry(final BlockGetter owner, final BlockPos pos) {
        if (owner == null || owner != level) {
            return null;
        }
        final var state = VIEW.state(pos.getX(), pos.getY(), pos.getZ(), 0);
        return state == null ? null : state.geometry();
    }

    /** Extra terrain model for a snow cell in this level. Snow still owns collisions and targeting. */
    public static BlockState snowloggedPlant(final BlockGetter region, final int x, final int y, final int z, final BlockState primary) {
        if (!primary.is(Blocks.SNOW) || !(region instanceof IBedrockNativeBlockView view)
                || level == null || view.viaFabricPlusBedrock$blockLevel() != level) {
            return null;
        }
        return switch (VIEW.snowloggedPlant(x, y, z)) {
            case SHORT_GRASS -> Blocks.SHORT_GRASS.defaultBlockState();
            case FERN -> Blocks.FERN.defaultBlockState();
            case FIREFLY_BUSH -> Blocks.FIREFLY_BUSH.defaultBlockState();
            case BUSH -> Blocks.BUSH.defaultBlockState();
            case null -> null;
        };
    }

    /** Worker-safe fluid query. Null retains vanilla behavior until this world's native mirror is ready. */
    public static FluidState fluidState(final Level owner, final int x, final int y, final int z) {
        if (owner == null || owner != level) {
            return null;
        }
        return decodeFluid(VIEW.fluidJavaId(x, y, z));
    }

    static FluidState decodeFluid(final Integer javaId) {
        if (javaId == null) {
            return null;
        }
        if (javaId == -1) {
            return Fluids.EMPTY.defaultFluidState();
        }
        final var state = Block.BLOCK_STATE_REGISTRY.byId(javaId);
        if (state == null) {
            return null;
        }
        final var fluid = state.getFluidState();
        return fluid.getType() == Fluids.WATER
                || fluid.getType() == Fluids.LAVA ? fluid : null;
    }

    static BedrockParticleBlocks.World world() {
        final Minecraft minecraft = Minecraft.getInstance();
        synchronizeLevel(minecraft);
        return VIEW.ready() ? VIEW::block : null;
    }

    private static void synchronizeLevel(final Minecraft minecraft) {
        if (level == minecraft.level) {
            return;
        }
        UPDATES.clear();
        level = minecraft.level;
    }

}
