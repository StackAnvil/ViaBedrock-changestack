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
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import net.raphimc.viabedrock.MappingOverrides;
import net.raphimc.viabedrock.api.chunk.BedrockBlockEntity;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class MobSpawnerBlockEntityRewriterTest {

    @Test
    void spawnerScaleFollowsTheDisplayEntityAcrossUpdates() throws Exception {
        try (var mappings = new MappingOverrides()) {
            mappings.set("bedrockToJavaEntities", Map.of("minecraft:creeper", EntityTypes26_4.CREEPER));
            final var tag = new CompoundTag();
            tag.putString("EntityIdentifier", "minecraft:creeper");
            final var source = new BedrockBlockEntity(new BlockPosition(0, 64, 0), tag);
            final var rewriter = new MobSpawnerBlockEntityRewriter();
            for (float scale : new float[]{0.4F, 1.4F, Float.NaN, Float.POSITIVE_INFINITY, -1F}) {
                tag.putFloat("DisplayEntityScale", scale);
                final var entity = rewriter.toJava(null, source).tag().getCompoundTag("SpawnData").getCompoundTag("entity");
                assertEquals(Float.isFinite(scale) && scale > 0 ? scale : 1F, entity.getFloat("viabedrock:display_scale", 1F));
            }
        }
    }

}
