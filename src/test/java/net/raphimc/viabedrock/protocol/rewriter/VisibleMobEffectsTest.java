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

import com.google.common.collect.ImmutableBiMap;
import com.viaversion.viaversion.api.minecraft.Particle;
import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import com.viaversion.viaversion.api.minecraft.entitydata.EntityData;
import net.raphimc.viabedrock.MappingOverrides;
import net.raphimc.viabedrock.api.model.entity.Entity;
import net.raphimc.viabedrock.protocol.data.BedrockMappingData;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorDataIds;
import net.raphimc.viabedrock.protocol.data.generated.java.EntityDataFields;
import net.raphimc.viabedrock.protocol.model.BaseGameVersion;
import net.raphimc.viabedrock.protocol.types.entitydata.EntityDataTypesBedrock;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VisibleMobEffectsTest extends MobMetadataFixture {

    private final MappingOverrides effects = new MappingOverrides();

    VisibleMobEffectsTest() {
        super(EntityTypes26_4.COW, List.of(EntityDataFields.EFFECT_PARTICLES, EntityDataFields.EFFECT_AMBIENCE));
    }

    @BeforeEach
    void installEffects() throws ReflectiveOperationException {
        this.effects.set("bedrockEffects", ImmutableBiMap.of("minecraft:speed", 1, "minecraft:regeneration", 10,
                "minecraft:absorption", 22, "minecraft:trial_omen", 31));
        this.effects.set("javaParticles", ImmutableBiMap.of("minecraft:entity_effect", 10));
        this.effects.set("bedrockToJavaParticles", Map.of("minecraft:trial_omen_ambient",
                new BedrockMappingData.JavaParticle(new Particle(32), 0, 0, 0, 0, 1)));
    }

    @AfterEach
    void restoreEffects() throws IllegalAccessException {
        this.effects.close();
    }

    @Test
    void replacesVisibleParticlesWithoutAnEffectPacketAndClearsAmbientState() {
        final Entity cow = this.actor("minecraft:cow");
        final List<EntityData> both = this.update(cow, visible(0x1614));
        final Particle[] colors = (Particle[]) this.value(both, EntityDataFields.EFFECT_PARTICLES);
        assertEquals(2, colors.length);
        assertEquals(0xFFCD5CAB, colors[0].getArguments().get(0).getValue());
        assertEquals(0xFF2552A5, colors[1].getArguments().get(0).getValue());
        assertEquals(false, this.value(both, EntityDataFields.EFFECT_AMBIENCE));

        final List<EntityData> ambient = this.update(cow, visible(63));
        final Particle[] omen = (Particle[]) this.value(ambient, EntityDataFields.EFFECT_PARTICLES);
        assertEquals(1, omen.length);
        assertEquals(32, omen[0].id());
        assertEquals(true, this.value(ambient, EntityDataFields.EFFECT_AMBIENCE));

        final List<EntityData> removed = this.update(cow, visible(0));
        assertEquals(0, ((Particle[]) this.value(removed, EntityDataFields.EFFECT_PARTICLES)).length);
        assertEquals(false, this.value(removed, EntityDataFields.EFFECT_AMBIENCE));
    }

    @Test
    void keepsTheEighthEntryAndSkipsUnknownIdsAndTheReservedByte() {
        final long packed = 2L << 56 | 45L << 49 | 127L << 7 | 2;
        final VisibleMobEffects result = VisibleMobEffects.decode(packed, BaseGameVersion.parse("1.19.80"));
        assertEquals(2, result.particles().length);
        assertEquals(0xFF7CAFC6, result.particles()[0].getArguments().get(0).getValue());
        assertEquals(0xFF2552A5, result.particles()[1].getArguments().get(0).getValue());
        assertEquals(false, result.ambient());
        assertEquals(0xFF33EBFF, VisibleMobEffects.decode(2, BaseGameVersion.parse("1.20.0")).particles()[0].getArguments().get(0).getValue());
    }

    @Test
    void skipsLivingMetadataOnDisplayEntities() {
        final Entity display = this.actor("example:sign", EntityTypes26_4.ITEM_DISPLAY);
        assertTrue(this.update(display, visible(44)).isEmpty());
    }

    private static EntityData visible(final long value) {
        return new EntityData(ActorDataIds.VISIBLE_MOB_EFFECTS.getValue(), EntityDataTypesBedrock.LONG, value);
    }

}
