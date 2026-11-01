/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.chunk.blockstate;

import com.viaversion.nbt.io.NBTIO;
import com.viaversion.nbt.limiter.TagLimiter;
import com.viaversion.nbt.tag.CompoundTag;
import net.raphimc.viabedrock.api.model.BedrockBlockState;
import net.raphimc.viabedrock.protocol.model.BlockProperties;

import java.io.DataInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.zip.GZIPInputStream;

public final class VanillaBlockStates {

    private static final Set<String> SERVER_DEFINED = loadServerDefined();

    private VanillaBlockStates() { }

    /** Data-driven vanilla blocks exist only when StartGame registers their definitions. */
    public static List<BedrockBlockState> forServer(final Collection<BedrockBlockState> canonical, final BlockProperties[] definitions) {
        final Set<String> registered = new HashSet<>();
        for (final BlockProperties definition : definitions) {
            if (definition.legacyId() != null) {
                registered.add(definition.name().toLowerCase(Locale.ROOT));
            }
        }
        final List<BedrockBlockState> states = new ArrayList<>(canonical.size());
        for (final BedrockBlockState state : canonical) {
            if (!SERVER_DEFINED.contains(state.namespacedIdentifier()) || registered.contains(state.namespacedIdentifier())) {
                states.add(state);
            }
        }
        return states;
    }

    private static Set<String> loadServerDefined() {
        final String path = "/assets/viabedrock/data/bedrock/data_driven_blocks.nbt";
        try (var input = VanillaBlockStates.class.getResourceAsStream(path)) {
            if (input == null) {
                throw new IllegalStateException("Missing server-defined vanilla block registry");
            }
            try (var data = new DataInputStream(new GZIPInputStream(input))) {
                final CompoundTag definitions = NBTIO.readTag(data, TagLimiter.create(8 << 20, 64), true, CompoundTag.class);
                if (definitions.isEmpty() || data.read() != -1) {
                    throw new IOException("Invalid server-defined vanilla block registry");
                }
                final Set<String> names = new HashSet<>();
                for (final var entry : definitions) {
                    if (!(entry.getValue() instanceof CompoundTag properties)
                            || new BlockProperties(entry.getKey(), properties).legacyId() == null) {
                        throw new IOException("Missing vanilla registration for " + entry.getKey());
                    }
                    names.add(entry.getKey());
                }
                return Set.copyOf(names);
            }
        } catch (final IOException error) {
            throw new IllegalStateException("Failed to load server-defined vanilla block registry", error);
        }
    }

}
