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

import net.pistonmaster.cubeconverter.resource.TextureAtlas;
import net.pistonmaster.cubeconverter.resource.Flipbook;
import com.viaversion.viaversion.libs.gson.JsonElement;
import com.viaversion.viaversion.libs.gson.JsonParser;
import com.viaversion.viaversion.libs.gson.JsonObject;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;

import java.util.*;
import java.util.logging.Level;

public class TextureDefinitions {

    private final Map<String, List<ItemTextureDefinition>> itemTextures = new HashMap<>();
    private final Map<String, Flipbook> flipbooks = new HashMap<>();
    private final Map<String, String> terrainTextures = new HashMap<>();
    private final Map<String, TextureAtlas.Tile> terrainTextureVariants = new HashMap<>();
    private final Set<String> serverTerrainTextures = new HashSet<>();

    public TextureDefinitions(final ResourcePackStorage resourcePackStorage) {
        for (ResourcePack pack : resourcePackStorage.getPackStackBottomToTop()) {
            if (pack.content().contains("textures/terrain_texture.json")) {
                try {
                    final var atlas = TextureAtlas.read(pack.content().getJson("textures/terrain_texture.json"));
                    for (var entry : atlas.tiles().entrySet()) {
                        final String path = entry.getValue().path(0);
                        if (path == null) {
                            continue;
                        }
                        this.terrainTextures.put(entry.getKey(), path);
                        this.terrainTextureVariants.put(entry.getKey(), entry.getValue());
                        if (resourcePackStorage.isServerPack(pack)) {
                            this.serverTerrainTextures.add(entry.getKey());
                        }
                    }
                } catch (final Throwable e) {
                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Failed to parse terrain_texture.json in pack " + pack.key(), e);
                }
            }
            if (pack.content().contains("textures/flipbook_textures.json")) {
                try {
                    for (final JsonElement entry : JsonParser.parseString(pack.content().getString("textures/flipbook_textures.json")).getAsJsonArray()) {
                        if (entry instanceof JsonObject tile) {
                            this.readFlipbook(tile);
                        }
                    }
                } catch (final RuntimeException e) {
                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Failed to parse flipbook textures in pack " + pack.key(), e);
                }
            }
            if (pack.content().contains("textures/item_texture.json")) {
                try {
                    final var atlas = TextureAtlas.read(pack.content().getJson("textures/item_texture.json"));
                    if (atlas.name() == null || atlas.name().equals("atlas.items")) {
                        atlas.tiles().forEach((name, tile) -> {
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
                } catch (final Throwable e) {
                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Failed to parse item_texture.json in pack " + pack.key(), e);
                }
            }
        }
    }

    public Map<String, List<ItemTextureDefinition>> itemTextures() {
        return Collections.unmodifiableMap(this.itemTextures);
    }

    private void readFlipbook(final JsonObject tile) {
        try {
            // The custom block compiler currently selects the first terrain variant.
            final Flipbook animation = Flipbook.CODEC.decode(tile);
            if (animation.atlasIndex() == 0 && animation.variant() == 0) {
                this.flipbooks.put(animation.tile(), animation);
            }
        } catch (final RuntimeException ignored) {
            // A malformed tile must not suppress the other animations in the pack.
        }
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
