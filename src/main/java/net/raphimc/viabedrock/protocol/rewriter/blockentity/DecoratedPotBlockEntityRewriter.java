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
package net.raphimc.viabedrock.protocol.rewriter.blockentity;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.ListTag;
import com.viaversion.nbt.tag.NumberTag;
import com.viaversion.nbt.tag.StringTag;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.blockentity.BlockEntity;
import com.viaversion.viaversion.api.minecraft.blockentity.BlockEntityImpl;
import com.viaversion.viaversion.api.minecraft.item.Item;
import com.viaversion.viaversion.api.minecraft.item.StructuredItem;
import com.viaversion.viaversion.api.minecraft.item.data.PotDecorations26_3;
import net.raphimc.viabedrock.api.chunk.BedrockBlockEntity;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.data.BedrockMappingData;
import net.raphimc.viabedrock.protocol.rewriter.BlockEntityRewriter;

import java.util.Map;
import java.util.function.Function;

public class DecoratedPotBlockEntityRewriter implements BlockEntityRewriter.Rewriter {

    private static final String[] SIDES = {"back", "left", "right", "front"};

    @Override
    public BlockEntity toJava(final UserConnection user, final BedrockBlockEntity bedrockBlockEntity) {
        final CompoundTag bedrockTag = bedrockBlockEntity.tag();
        final CompoundTag javaTag = new CompoundTag();

        if (bedrockTag.get("sherds") instanceof ListTag<?> bedrockSherds) {
            final CompoundTag sherds = rewriteSherds(bedrockSherds, DecoratedPotBlockEntityRewriter::javaSherd);
            if (sherds != null) {
                javaTag.put("sherds", sherds);
            }
        }
        this.copyItem(user, bedrockTag, javaTag, "item");
        this.copy(bedrockTag, javaTag, "LootTable", StringTag.class);
        if (bedrockTag.get("LootTableSeed") instanceof NumberTag seed) {
            javaTag.putLong("LootTableSeed", seed.asLong());
        }

        return new BlockEntityImpl(bedrockBlockEntity.packedXZ(), bedrockBlockEntity.y(), -1, javaTag);
    }

    static CompoundTag rewriteSherds(final ListTag<?> bedrockSherds, final Function<String, String> itemMapping) {
        final CompoundTag javaSherds = new CompoundTag();
        for (int index = 0; index < SIDES.length; index++) {
            final String identifier = sherd(bedrockSherds, index, itemMapping);
            if (identifier != null) {
                final CompoundTag item = new CompoundTag();
                item.putString("id", identifier);
                javaSherds.put(SIDES[index], item);
            }
        }
        return javaSherds.isEmpty() ? null : javaSherds;
    }

    public static PotDecorations26_3 itemDecorations(final ListTag<?> bedrockSherds) {
        final Item[] sides = new Item[SIDES.length];
        boolean decorated = false;
        for (int index = 0; index < sides.length; index++) {
            final String identifier = sherd(bedrockSherds, index, DecoratedPotBlockEntityRewriter::javaSherd);
            if (identifier != null) {
                final Integer id = BedrockProtocol.MAPPINGS.getJavaItems().get(identifier);
                if (id != null) {
                    sides[index] = new StructuredItem(id, 1);
                    decorated = true;
                }
            }
        }
        return decorated ? new PotDecorations26_3(sides[0], sides[1], sides[2], sides[3]) : null;
    }

    private static String sherd(final ListTag<?> sherds, final int index, final Function<String, String> itemMapping) {
        // Bedrock reads each of the four positions independently. Missing sides stay plain.
        if (index >= sherds.size() || !(sherds.get(index) instanceof StringTag identifier) || identifier.getValue().isEmpty()) {
            return null;
        }
        final String mapped = itemMapping.apply(identifier.getValue());
        return "minecraft:brick".equals(mapped) ? null : mapped;
    }

    private static String javaSherd(final String identifier) {
        final Map<Integer, BedrockMappingData.JavaItemMapping> metaMappings = BedrockProtocol.MAPPINGS.getBedrockToJavaMetaItems().get(identifier);
        if (metaMappings != null) {
            final BedrockMappingData.JavaItemMapping mapping = metaMappings.get(null);
            if (mapping != null) {
                return mapping.identifier();
            }
        }
        return BedrockProtocol.MAPPINGS.getJavaItems().containsKey(identifier) ? identifier : null;
    }

}
