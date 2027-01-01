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

import net.pistonmaster.stackanvil.persona.PersonaSources;
import net.pistonmaster.stackanvil.persona.PersonaTint;

import com.google.gson.JsonObject;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockCharacterProfiles.ColorTarget;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockCharacterProfiles.Slot;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockCharacterProfiles.WardrobeItem;
import net.raphimc.minecraftauth.bedrock.BedrockAuthManager;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Resolves color controls from equipped, loaded persona pieces. */
final class BedrockPersonaColors {

    private BedrockPersonaColors() {
    }

    static List<ColorTarget> targets(final JsonObject metadata, final boolean loaded) throws IOException {
        if (!loaded || !PersonaTint.allowsOverride(metadata)) {
            return List.of();
        }
        return switch (metadata.has("piece_type") ? metadata.get("piece_type").getAsString() : "") {
            case "persona_skin" -> List.of(ColorTarget.SKIN);
            case "persona_hair" -> List.of(ColorTarget.HAIR);
            case "persona_facial_hair" -> List.of(ColorTarget.FACIAL_HAIR);
            case "persona_mouth" -> List.of(ColorTarget.MOUTH);
            case "persona_eyes" -> List.of(ColorTarget.IRIS, ColorTarget.EYEBROWS, ColorTarget.SCLERA);
            default -> List.of();
        };
    }

    static List<ColorTarget> available(final List<ColorTarget> requested,
                                      final Map<String, BedrockMarketplaceAssets.Pack> packs) throws IOException {
        final Map<String, List<ColorTarget>> byType = new LinkedHashMap<>();
        for (final var pack : packs.values()) {
            for (final var metadata : PersonaSources.metadata(pack)) {
                final String type = metadata.has("piece_type") ? metadata.get("piece_type").getAsString() : "";
                if (requested.stream().noneMatch(target -> target.pieceType().equals(type))) {
                    continue;
                }
                final List<ColorTarget> targets = targets(metadata, true);
                final List<ColorTarget> previous = byType.putIfAbsent(type, targets);
                if (previous != null && !previous.equals(targets)) {
                    throw new IOException("The equipped piece has ambiguous color controls");
                }
            }
        }
        return requested.stream().filter(target -> byType.values().stream().anyMatch(values -> values.contains(target))).toList();
    }

    static List<ColorTarget> load(final BedrockAuthManager account, final Slot slot,
                                 final List<ColorTarget> requested, final List<WardrobeItem> catalog) throws IOException {
        try {
            final List<String> builtins = new ArrayList<>();
            final List<BedrockPersonaAssets.Reference> references = new ArrayList<>();
            final List<WardrobeItem> items = new ArrayList<>(catalog);
            if (requested.contains(ColorTarget.SKIN) && slot.pieceIds().stream()
                    .noneMatch(id -> "persona_skin".equals(BedrockPersonaProfile.defaultType(id.split("/", 2)[0])))) {
                items.addAll(BedrockCharacterProfiles.loadItems(account, BedrockCharacterProfiles.Category.BASES).join());
            }
            for (final String recipe : slot.pieceIds()) {
                final String id = recipe.split("/", 2)[0];
                final String builtinType = BedrockPersonaProfile.defaultType(id);
                if (builtinType != null) {
                    if (requested.stream().anyMatch(target -> target.pieceType().equals(builtinType))) {
                        builtins.add(id);
                    }
                    continue;
                }
                final var item = items.stream().filter(candidate -> candidate.matches(recipe)).findFirst().orElse(null);
                if (item != null && requested.stream().anyMatch(target -> target.pieceType().equals(item.type()))) {
                    references.add(BedrockPersonaAssets.Reference.from(item));
                }
            }
            final Map<String, BedrockMarketplaceAssets.Pack> packs = new LinkedHashMap<>(BedrockPersonaAssets.load(account, references));
            if (!builtins.isEmpty()) {
                final var contents = BedrockBuiltinAssets.load();
                for (final String id : builtins) {
                    packs.put(id, contents.piece(id));
                }
            }
            return available(requested, packs);
        } catch (final IOException e) {
            throw e;
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Loading character color controls was interrupted", e);
        } catch (final Exception e) {
            throw new IOException("Could not load character color controls", e);
        }
    }

}
