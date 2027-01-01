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
package net.raphimc.viabedrock.protocol.rewriter;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.Particle;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import com.viaversion.viaversion.api.minecraft.entitydata.EntityData;
import com.viaversion.viaversion.api.minecraft.item.Item;
import com.viaversion.viaversion.api.minecraft.item.StructuredItem;
import com.viaversion.viaversion.api.type.Types;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.raphimc.viabedrock.MappingOverrides;
import net.raphimc.viabedrock.api.model.entity.Entity;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.data.BedrockMappingData;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorDataIds;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorFlags;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ParticleType;
import net.raphimc.viabedrock.protocol.data.generated.java.EntityDataFields;
import net.raphimc.viabedrock.protocol.types.entitydata.EntityDataTypesBedrock;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PotionActorMetadataTest {

    private static final UserConnection USER = (UserConnection) Proxy.newProxyInstance(UserConnection.class.getClassLoader(),
            new Class<?>[]{UserConnection.class}, (_, method, args) -> null);

    @BeforeAll
    static void initializeStructuredDataKeys() throws Exception {
        Class.forName("com.viaversion.viaversion.api.minecraft.data.StructuredDataKey");
    }

    @Test
    void restoresProjectileDamageAndLingeringAppearanceThroughTheOrdinaryItemPath() {
        final Entity entity = new Entity(USER, 1, 1, "minecraft:splash_potion", 1, null, EntityTypes26_4.SPLASH_POTION);
        final Item result = new StructuredItem(1, 1);
        final List<CompoundTag> snapshots = new ArrayList<>();
        final Function<CompoundTag, Item> convert = stack -> {
            snapshots.add(stack.copy());
            return result;
        };
        entity.entityData().put(ActorDataIds.AUX_VALUE_DATA, new EntityData(36, EntityDataTypesBedrock.SHORT, (short) 31));
        assertSame(result, EntityMetadataRewriter.potionDisplayItem(entity, convert));
        entity.entityData().put(ActorDataIds.RESERVED_0, new EntityData(0, EntityDataTypesBedrock.LONG, 1L << ActorFlags.LINGERING.getValue()));
        assertSame(result, EntityMetadataRewriter.potionDisplayItem(entity, convert));
        assertEquals("minecraft:splash_potion", snapshots.getFirst().getString("Name"));
        assertEquals("minecraft:lingering_potion", snapshots.getLast().getString("Name"));
        for (final CompoundTag snapshot : snapshots) {
            assertEquals(31, snapshot.getShort("Damage"));
            assertEquals(1, snapshot.getByte("Count"));
        }
        entity.entityData().put(ActorDataIds.AUX_VALUE_DATA, new EntityData(36, EntityDataTypesBedrock.SHORT, (short) 0));
        EntityMetadataRewriter.potionDisplayItem(entity, convert);
        assertEquals(0, snapshots.getLast().getShort("Damage"));
    }

    @Test
    void mapsSulfurCubeVariantsToTheSharedCubeSizeField() throws Exception {
        try (var mappings = new MappingOverrides()) {
            mappings.set("javaEntityDataFields", Map.of(EntityTypes26_4.SULFUR_CUBE, List.of(EntityDataFields.SIZE)));
            final Entity entity = new Entity(USER, 1, 1, "minecraft:sulfur_cube", 1, null, EntityTypes26_4.SULFUR_CUBE);
            for (final int size : new int[]{1, 2}) {
                final List<EntityData> output = new ArrayList<>();
                EntityMetadataRewriter.rewrite(USER, entity, ActorDataIds.VARIANT,
                        new EntityData(2, EntityDataTypesBedrock.INT, size), output);
                assertEquals(size, output.getFirst().getValue());
                assertEquals(0, output.getFirst().id());
            }
        }
    }

    @Test
    void startsTheSulfurCubeFuseOnceAndAllowsAnotherCountdownAfterDisarming() throws Exception {
        try (var mappings = new MappingOverrides()) {
            mappings.set("bedrockEntityDataTypes", Map.of());
            mappings.set("javaEntityDataFields", Map.of(EntityTypes26_4.SULFUR_CUBE, List.of(EntityDataFields.MAX_FUSE)));
            final Entity cube = new Entity(USER, 1, 1, "minecraft:sulfur_cube", 1, null, EntityTypes26_4.SULFUR_CUBE);
            final List<EntityData> output = new ArrayList<>();
            for (int ticks : new int[]{119, 118, 117, 0, -1, 37}) {
                final EntityData fuse = new EntityData(ActorDataIds.FUSE_TIME.getValue(), EntityDataTypesBedrock.INT, ticks);
                cube.updateEntityData(new EntityData[]{fuse}, output);
            }
            assertEquals(List.of(120, -1, 38), output.stream().map(EntityData::getValue).toList());
        }
    }

    @Test
    void appliesLateCloudColorsAndPreservesCachedParticleTemplates() throws Exception {
        final var mappings = BedrockProtocol.MAPPINGS.getClass().getDeclaredField("bedrockToJavaLevelEventParticles");
        mappings.setAccessible(true);
        final Object previous = mappings.get(BedrockProtocol.MAPPINGS);
        final Particle template = new Particle(17);
        try {
            mappings.set(BedrockProtocol.MAPPINGS, Map.of(ParticleType.MobSpell,
                    new BedrockMappingData.JavaParticle(template, 0, 0, 0, 0, 0)));
            final Entity cloud = new Entity(USER, 1, 1, "minecraft:area_effect_cloud", 1, null, EntityTypes26_4.AREA_EFFECT_CLOUD);
            assertNull(EntityMetadataRewriter.cloudParticle(cloud));
            cloud.entityData().put(ActorDataIds.DATA_PARTICLE, new EntityData(61, EntityDataTypesBedrock.INT, ParticleType.MobSpell.getValue()));
            for (final int color : new int[]{0x123456, 0xABCDEF, 0}) {
                cloud.entityData().put(ActorDataIds.EFFECT_COLOR, new EntityData(8, EntityDataTypesBedrock.INT, color));
                final Particle particle = EntityMetadataRewriter.cloudParticle(cloud);
                assertEquals(0xFF000000 | color, particle.getArguments().get(0).getValue());
                assertEquals(Types.INT, particle.getArguments().get(0).getType());
                assertTrue(template.getArguments().isEmpty());
            }
        } finally {
            mappings.set(BedrockProtocol.MAPPINGS, previous);
        }
    }

    @Test
    void skipsCloudParticlesThatNeedLevelEventData() throws Exception {
        final var mappings = BedrockProtocol.MAPPINGS.getClass().getDeclaredField("bedrockToJavaLevelEventParticles");
        mappings.setAccessible(true);
        final Object previous = mappings.get(BedrockProtocol.MAPPINGS);
        try {
            // Terrain maps to minecraft:block, which needs a block state that only level events carry.
            mappings.set(BedrockProtocol.MAPPINGS, Map.of(ParticleType.Terrain,
                    new BedrockMappingData.JavaParticle(new Particle(1), 0, 0, 0, 0, 0)));
            // Minehut's Geyser lobby sends area effect clouds with the Terrain particle and no block.
            final Entity cloud = new Entity(USER, 1, 1, "minecraft:area_effect_cloud", 1, null, EntityTypes26_4.AREA_EFFECT_CLOUD);
            cloud.entityData().put(ActorDataIds.DATA_PARTICLE, new EntityData(63, EntityDataTypesBedrock.INT, ParticleType.Terrain.getValue()));
            assertNull(EntityMetadataRewriter.cloudParticle(cloud));
        } finally {
            mappings.set(BedrockProtocol.MAPPINGS, previous);
        }
    }

}
