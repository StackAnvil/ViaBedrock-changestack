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

import net.pistonmaster.cubeconverter.resource.Flipbook;
import net.pistonmaster.cubeconverter.resource.TextureAtlas;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;

import java.util.*;

public class TextureDefinitions {

    private final Map<String, List<ItemTextureDefinition>> itemTextures = new HashMap<>();
    private final Map<String, Flipbook> flipbooks = new HashMap<>();
    private final Map<String, String> terrainTextures = new HashMap<>();
    private final Map<String, TextureAtlas.Tile> terrainTextureVariants = new HashMap<>();
    private final Set<String> serverTerrainTextures = new HashSet<>();

    public TextureDefinitions(final ResourcePackStorage resourcePackStorage) {
        final var resources = resourcePackStorage.resources();
        final var terrain = resources.terrainTextures();
        for (final String name : terrain.names()) {
            terrain.find(name).ifPresent(entry -> {
                this.terrainTextures.put(name, entry.value().path(0));
                this.terrainTextureVariants.put(name, entry.value());
                if (resourcePackStorage.getPackStackBottomToTop().stream().anyMatch(pack ->
                        resourcePackStorage.isServerPack(pack) && pack.content() == entry.source().layer().files())) {
                    this.serverTerrainTextures.add(name);
                }
            });
        }
        resources.flipbooks().forEach((key, animation) -> {
            if (key.atlasIndex() == 0 && key.variant() == 0) {
                this.flipbooks.put(key.tile(), animation);
            }
        });
        resourcePackStorage.resources().itemTextures().forEach((name, tile) -> {
            final List<ItemTextureDefinition> items = new ArrayList<>();
            for (int i = 0; i < tile.textures().groups().size(); i++) {
                final String path = tile.path(i);
                if (path != null) {
                    items.add(new ItemTextureDefinition(name, path));
                }
            }
            this.itemTextures.put(name, items);
        });
    }

    public Map<String, List<ItemTextureDefinition>> itemTextures() {
        return Collections.unmodifiableMap(this.itemTextures);
    }

    public Flipbook flipbook(final String tile) {
        return this.flipbooks.get(tile);
    }

    public Map<String, String> terrainTextures() {
        return Collections.unmodifiableMap(this.terrainTextures);
    }

    /** Bedrock auxiliary values select atlas entries, while a scalar override applies to every variant. */
    public String terrainTexture(final String name, final int index) {
        final TextureAtlas.Tile tile = this.terrainTextureVariants.get(name);
        return tile == null ? null : tile.path(index);
    }

    public Set<String> serverTerrainTextures() {
        return Collections.unmodifiableSet(this.serverTerrainTextures);
    }

    public record ItemTextureDefinition(String name, String texturePath) {
    }

}
