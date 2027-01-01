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

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import net.raphimc.viabedrock.api.resourcepack.NativeActorLibrary;
import net.raphimc.viabedrock.api.resourcepack.definition.TextureDefinitions;
import net.raphimc.viabedrock.api.resourcepack.definition.VanillaItemIcons;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;

/**
 * Bedrock item icons for actors that draw items, such as dropped items. The icons come from the same native actor
 * layers as actor textures: the vanilla packs of the selected base game version and the server packs above them.
 */
public final class BedrockItemTextures {

    private static ResourcePackStorage source;
    private static CompletableFuture<BedrockItemTextures> textures;

    private final ResourcePackStorage packs;
    private final TextureDefinitions definitions;
    private final Map<String, Icon> icons = new ConcurrentHashMap<>();

    private BedrockItemTextures(final ResourcePackStorage packs) {
        this.packs = packs;
        this.definitions = new TextureDefinitions(packs);
    }

    /** The resolved icons for an accepted resource generation, or null while they load. */
    public static synchronized BedrockItemTextures get(final ResourcePackStorage accepted) {
        if (source != accepted) {
            source = accepted;
            textures = BedrockActorDependencies.get(accepted).thenApply(resolved -> {
                try {
                    return of(resolved);
                } catch (final IOException invalid) {
                    throw new CompletionException(invalid);
                }
            });
        }
        // A failed load leaves dropped items on their fallback mesh instead of failing every frame.
        return textures.isCompletedExceptionally() ? null : textures.getNow(null);
    }

    /** Item icon packs from the native actor layers: their manifests, materials, item textures and the item glint. */
    static BedrockItemTextures of(final BedrockActorDependencies.Resolved resolved) throws IOException {
        final List<NativeActorLibrary.Layer> layers = new ArrayList<>();
        for (final var layer : resolved.layers()) {
            final Map<String, byte[]> files = new LinkedHashMap<>();
            layer.resources().forEach((path, bytes) -> {
                if (path.equals("manifest.json") || path.startsWith("materials/")
                        || path.equals("textures/item_texture.json") || path.startsWith("textures/items/")
                        || path.startsWith("textures/misc/enchanted_item_glint")) {
                    files.put(path, bytes);
                }
            });
            layers.add(new NativeActorLibrary.Layer(layer.server(), files));
        }
        return new BedrockItemTextures(ResourcePackStorage.nativeActors(layers, resolved.library().baseGameVersion()));
    }

    public ResourcePackStorage packs() {
        return this.packs;
    }

    /**
     * The icon of an item identifier, or null when no pack defines one. Most vanilla icons use the identifier's path
     * as their item_texture.json key; VanillaItemIcons lists the exceptions.
     */
    public Icon icon(final String identifier) {
        final Icon icon = this.icons.computeIfAbsent(identifier, this::resolve);
        return icon == Icon.MISSING ? null : icon;
    }

    /** A texture of these packs by path, such as the item glint, or null when none defines it. */
    public BufferedImage image(final String path) {
        for (final var pack : this.packs.getPackStackTopToBottom()) {
            final var image = pack.content().getShortnameImage(path);
            if (image != null) {
                return image.getImage();
            }
        }
        return null;
    }

    private Icon resolve(final String identifier) {
        String key = VanillaItemIcons.icon(identifier);
        if (key == null) {
            key = identifier.substring(identifier.indexOf(':') + 1);
        }
        final var entries = this.definitions.itemTextures().get(key);
        if (entries == null || entries.isEmpty()) {
            return Icon.MISSING;
        }
        final String path = entries.getFirst().texturePath();
        final BufferedImage image = this.image(path);
        return image == null ? Icon.MISSING : new Icon(path, image);
    }

    public record Icon(String path, BufferedImage image) {
        private static final Icon MISSING = new Icon("", null);
    }

}
