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
package net.raphimc.viabedrock.protocol.rewriter.resourcepack;

import com.viaversion.viaversion.libs.gson.JsonObject;
import net.raphimc.viabedrock.api.model.BlockState;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.api.resourcepack.content.Content;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.rewriter.ResourcePackRewriter;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Converts Bedrock full-cube terrain textures into unused Java note-block states. */
public class CustomBlockResourceRewriter implements ResourcePackRewriter.Rewriter {

    public static Map<String, Integer> assignedStates(final ResourcePackStorage storage) {
        if (storage.getTextures().serverTerrainTextures().isEmpty()) {
            return Map.of();
        }

        final Set<BlockState> occupied = new HashSet<>(BedrockProtocol.MAPPINGS.getBedrockToJavaBlockStates().values());
        final List<Map.Entry<BlockState, Integer>> available = BedrockProtocol.MAPPINGS.getJavaBlockStates().entrySet().stream()
                .filter(entry -> entry.getKey().namespacedIdentifier().equals("minecraft:note_block"))
                .filter(entry -> !occupied.contains(entry.getKey()))
                .sorted(Comparator.comparingInt(entry -> entry.getValue()))
                .toList();

        final List<String> textures = new ArrayList<>(storage.getTextures().serverTerrainTextures());
        textures.sort(Comparator.naturalOrder());
        final Map<String, Integer> result = new LinkedHashMap<>();
        int next = 0;
        for (String texture : textures) {
            if (next == available.size()) {
                break;
            }
            if (findImage(storage, storage.getTextures().terrainTextures().get(texture)) != null) {
                result.put(texture, available.get(next++).getValue());
            }
        }
        return result;
    }

    @Override
    public void submitTasks(final ResourcePackStorage storage, final Consumer<Supplier<Content>> submitter) {
        final Map<String, Integer> assignments = assignedStates(storage);
        if (!assignments.isEmpty()) {
            submitter.accept(() -> convert(storage, assignments));
        }
    }

    private static Content convert(final ResourcePackStorage storage, final Map<String, Integer> assignments) {
        final Content result = new InMemoryContent();
        final JsonObject variants = new JsonObject();
        final Map<Integer, String> texturesByState = new LinkedHashMap<>();
        assignments.forEach((texture, state) -> texturesByState.put(state, texture));

        for (Map.Entry<BlockState, Integer> state : BedrockProtocol.MAPPINGS.getJavaBlockStates().entrySet()) {
            if (!state.getKey().namespacedIdentifier().equals("minecraft:note_block")) {
                continue;
            }
            final String key = state.getKey().toBlockStateString();
            final String variant = key.substring(key.indexOf('[') + 1, key.length() - 1);
            final String texture = texturesByState.get(state.getValue());
            final JsonObject modelRef = new JsonObject();
            modelRef.addProperty("model", texture == null ? "minecraft:block/note_block" : "viabedrock:block/custom/slot_" + state.getValue());
            variants.add(variant, modelRef);
        }

        for (Map.Entry<String, Integer> assignment : assignments.entrySet()) {
            final int state = assignment.getValue();
            final String path = storage.getTextures().terrainTextures().get(assignment.getKey());
            final Content.LazyImage image = findImage(storage, path);
            if (image == null) {
                continue;
            }
            result.putPngImage("assets/viabedrock/textures/block/custom/slot_" + state + ".png", image);
            final JsonObject textures = new JsonObject();
            textures.addProperty("all", "viabedrock:block/custom/slot_" + state);
            final JsonObject model = new JsonObject();
            model.addProperty("parent", "minecraft:block/cube_all");
            model.add("textures", textures);
            result.putJson("assets/viabedrock/models/block/custom/slot_" + state + ".json", model);
        }

        final JsonObject blockstate = new JsonObject();
        blockstate.add("variants", variants);
        result.putJson("assets/minecraft/blockstates/note_block.json", blockstate);
        return result;
    }

    private static Content.LazyImage findImage(final ResourcePackStorage storage, final String path) {
        for (ResourcePack pack : storage.getPackStackTopToBottom()) {
            final Content.LazyImage image = pack.content().getShortnameImage(path);
            if (image != null) {
                return image;
            }
        }
        return null;
    }

}
