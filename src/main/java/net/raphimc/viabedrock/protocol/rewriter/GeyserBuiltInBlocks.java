/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.protocol.rewriter;

import net.raphimc.viabedrock.api.model.BedrockBlockState;
import net.raphimc.viabedrock.api.model.BlockState;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Geyser registers custom blocks named after Java blocks that Bedrock cannot express: obsidian with Java's
 * mining time, mushroom blocks with independent faces, and test blocks. Their Java counterpart is exact.
 */
final class GeyserBuiltInBlocks {

    private static final String NAMESPACE = "geyser_custom";
    // GeyserMC/Geyser BuiltInMappings.registerBlocks
    private static final Set<String> JAVA_BLOCKS = Set.of("obsidian", "crying_obsidian", "brown_mushroom_block",
            "red_mushroom_block", "mushroom_stem", "test_block", "test_instance_block");

    private GeyserBuiltInBlocks() {
    }

    /**
     * Returns the custom states that need a converted model on a carrier. A built-in block with a Java state uses that
     * state, so a carrier model for it would only make the join wait for a block supplement pack that nothing uses.
     */
    static List<BedrockBlockState> needingVisuals(final List<BedrockBlockState> customStates, final Map<BlockState, Integer> javaStates) {
        return customStates.stream().filter(state -> {
            final BlockState javaState = javaState(state);
            return javaState == null || !javaStates.containsKey(javaState);
        }).toList();
    }

    /** Returns the Java state for a Geyser built-in block, or null for any other block. */
    static BlockState javaState(final BlockState bedrockState) {
        if (!NAMESPACE.equals(bedrockState.namespace()) || !JAVA_BLOCKS.contains(bedrockState.identifier())) {
            return null;
        }
        final Map<String, String> properties = new LinkedHashMap<>();
        for (final Map.Entry<String, String> property : bedrockState.properties().entrySet()) {
            final String name = property.getKey().substring(property.getKey().indexOf(':') + 1);
            // Geyser encodes boolean properties as bytes.
            final String value = switch (property.getValue()) {
                case "0" -> "false";
                case "1" -> "true";
                default -> property.getValue();
            };
            properties.put(name, value);
        }
        return new BlockState("minecraft", bedrockState.identifier(), properties);
    }

}
