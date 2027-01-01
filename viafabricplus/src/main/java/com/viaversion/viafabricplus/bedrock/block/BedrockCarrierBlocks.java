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

import net.fabricmc.api.ModInitializer;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.raphimc.viabedrock.api.model.BlockState;
import net.raphimc.viabedrock.protocol.BedrockProtocol;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Reserves block states at startup so Bedrock custom blocks need not borrow vanilla states. Java cannot add blocks
 * after its registries freeze, so the pool has a fixed size; set the system property
 * {@value #SIZE_PROPERTY} to change it.
 */
public final class BedrockCarrierBlocks implements ModInitializer {

    public static final String SIZE_PROPERTY = "viafabricplus.bedrock.reservedBlockStates";
    public static final String NAMESPACE = "viafabricplus-bedrock";
    public static final String EMPTY_MODEL = NAMESPACE + ":block/reserved_empty";
    private static final int DEFAULT_SIZE = 32_768;
    private static final List<Block> BLOCKS = new ArrayList<>();
    private static boolean protocolLoaded;
    private static boolean reserved;

    static List<Identifier> carrierIds() {
        final int requested = Integer.getInteger(SIZE_PROPERTY, DEFAULT_SIZE);
        final int blocks = Math.ceilDiv(Math.max(0, requested), BedrockCarrierBlock.STATES);
        final List<Identifier> ids = new ArrayList<>(blocks);
        for (int index = 0; index < blocks; index++) {
            ids.add(Identifier.fromNamespaceAndPath(NAMESPACE, "custom_carrier_" + index));
        }
        return ids;
    }

    @Override
    public void onInitialize() {
        for (final Identifier id : carrierIds()) {
            final ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, id);
            BLOCKS.add(Registry.register(BuiltInRegistries.BLOCK, key,
                    new BedrockCarrierBlock(BlockBehaviour.Properties.of().setId(key).noOcclusion().noLootTable())));
        }
        reserve();
    }

    /** ViaFabricPlus can load protocol translation before or after Fabric runs the main entrypoints. */
    public static synchronized void onProtocolTranslationLoaded() {
        protocolLoaded = true;
        reserve();
    }

    /** Hands the registered state ids to ViaBedrock, which prefers them over vanilla carrier states. */
    private static synchronized void reserve() {
        if (reserved || !protocolLoaded || BLOCKS.isEmpty()) {
            return;
        }
        reserved = true;
        final Map<String, Integer> blocks = new HashMap<>();
        final Map<BlockState, Integer> states = new HashMap<>();
        for (final Block block : BLOCKS) {
            final Identifier identifier = BuiltInRegistries.BLOCK.getKey(block);
            blocks.put(identifier.toString(), BuiltInRegistries.BLOCK.getId(block));
            for (final var state : block.getStateDefinition().getPossibleStates()) {
                states.put(new BlockState(identifier.getNamespace(), identifier.getPath(),
                        Map.of(BedrockCarrierBlock.SLOT.getName(), state.getValue(BedrockCarrierBlock.SLOT).toString(),
                                BedrockCarrierBlock.WATERLOGGED.getName(), state.getValue(BedrockCarrierBlock.WATERLOGGED).toString())), Block.getId(state));
            }
        }
        BedrockProtocol.MAPPINGS.reserveJavaBlockStates(blocks, states, EMPTY_MODEL);
    }

}
