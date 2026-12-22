/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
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
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package net.raphimc.viabedrock.api.resourcepack.definition;

import com.viaversion.viaversion.util.Key;
import net.pistonmaster.cubeconverter.resource.BlockEntry;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.logging.Level;

// https://wiki.bedrock.dev/blocks/blocks-intro.html
public class BlockDefinitions {

    private final Map<String, BlockDefinition> blocks = new HashMap<>();

    public BlockDefinitions(final ResourcePackStorage resourcePackStorage) {
        for (ResourcePack pack : resourcePackStorage.getPackStackBottomToTop()) {
            if (pack.content().contains("blocks.json")) {
                try {
                    final var result = BlockEntry.RECOVERING_DOCUMENT.tryDecode(pack.content().getJson("blocks.json"),
                            pack.key() + "/blocks.json");
                    result.errors().forEach(error -> ViaBedrock.getPlatform().getLogger().warning(error.toString()));
                    if (result.value() == null) {
                        continue;
                    }
                    result.value().forEach((name, block) -> {
                        final String identifier = Key.namespaced(name);
                        this.blocks.put(identifier, new BlockDefinition(identifier, block.sound(), block.textures()));
                    });
                } catch (final Throwable e) {
                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Failed to parse blocks.json in pack " + pack.key(), e);
                }
            }
        }
    }

    public BlockDefinition get(final String identifier) {
        return this.blocks.get(identifier);
    }

    public Map<String, BlockDefinition> blocks() {
        return Collections.unmodifiableMap(this.blocks);
    }

    public record BlockDefinition(String identifier, String sound, Map<String, String> textures) {
        public BlockDefinition {
            textures = Map.copyOf(textures);
        }
    }

}
