/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package net.raphimc.viabedrock.protocol.rewriter;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.ListTag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class CustomBlockModelSelectionTest {

    @Test
    void selectsOpaqueFullCubeTexture() {
        assertEquals("ruby", BlockStateRewriter.fullCubeTexture(block("minecraft:geometry.full_block", "ruby")));

        final CompoundTag currentProtocol = block("minecraft:geometry.full_block", "ruby");
        final CompoundTag components = currentProtocol.getCompoundTag("components");
        final CompoundTag materials = components.getCompoundTag("minecraft:material_instances");
        final CompoundTag instances = new CompoundTag();
        instances.put("materials", materials);
        instances.put("mappings", new CompoundTag());
        components.put("minecraft:material_instances", instances);
        assertEquals("ruby", BlockStateRewriter.fullCubeTexture(currentProtocol));
    }

    @Test
    void avoidsAssigningOneModelToPermutedOrNonCubeBlocks() {
        final CompoundTag permuted = block("minecraft:geometry.full_block", "ruby");
        final ListTag<CompoundTag> permutations = new ListTag<>(CompoundTag.class);
        permutations.add(new CompoundTag());
        permuted.put("permutations", permutations);
        assertNull(BlockStateRewriter.fullCubeTexture(permuted));

        final CompoundTag shaped = block("geometry.ruby_column", "ruby");
        assertNull(BlockStateRewriter.fullCubeTexture(shaped));

        final CompoundTag blended = block("minecraft:geometry.full_block", "ruby");
        ((CompoundTag) ((CompoundTag) blended.get("components")).get("minecraft:material_instances"))
                .getCompoundTag("*").putString("render_method", "blend");
        assertNull(BlockStateRewriter.fullCubeTexture(blended));

        final CompoundTag multipleFaces = block("minecraft:geometry.full_block", "ruby");
        final CompoundTag top = new CompoundTag();
        top.putString("texture", "gold");
        ((CompoundTag) ((CompoundTag) multipleFaces.get("components")).get("minecraft:material_instances"))
                .put("up", top);
        assertNull(BlockStateRewriter.fullCubeTexture(multipleFaces));

        final CompoundTag mappedFaces = block("minecraft:geometry.full_block", "ruby");
        final CompoundTag components = mappedFaces.getCompoundTag("components");
        final CompoundTag instances = new CompoundTag();
        instances.put("materials", components.getCompoundTag("minecraft:material_instances"));
        final CompoundTag mappings = new CompoundTag();
        mappings.putString("up", "gold");
        instances.put("mappings", mappings);
        components.put("minecraft:material_instances", instances);
        assertNull(BlockStateRewriter.fullCubeTexture(mappedFaces));
    }

    private static CompoundTag block(final String geometryName, final String textureName) {
        final CompoundTag material = new CompoundTag();
        material.putString("texture", textureName);
        final CompoundTag materials = new CompoundTag();
        materials.put("*", material);
        final CompoundTag geometry = new CompoundTag();
        geometry.putString("identifier", geometryName);
        final CompoundTag components = new CompoundTag();
        components.put("minecraft:geometry", geometry);
        components.put("minecraft:material_instances", materials);
        final CompoundTag properties = new CompoundTag();
        properties.put("components", components);
        return properties;
    }

}
