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

import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import com.viaversion.viaversion.api.minecraft.entitydata.EntityData;
import net.raphimc.viabedrock.api.model.entity.Entity;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorDataIds;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorFlags;
import net.raphimc.viabedrock.protocol.data.generated.java.EntityDataFields;
import net.raphimc.viabedrock.protocol.types.entitydata.EntityDataTypesBedrock;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AngryMobMetadataTest {

    @Nested
    class Vindicators extends MobMetadataFixture {

        Vindicators() {
            super(EntityTypes26_4.VINDICATOR, List.of(EntityDataFields.SHARED_FLAGS, EntityDataFields.SILENT, EntityDataFields.NO_GRAVITY,
                    EntityDataFields.LIVING_ENTITY_FLAGS, EntityDataFields.MOB_FLAGS, EntityDataFields.IS_CELEBRATING));
        }

        @Test
        void vindicatorsUnfoldTheirArmsForAngerAndYieldToTheCelebrationPose() {
            final Entity mob = this.actor("minecraft:vindicator");
            assertEquals((byte) 5, this.value(this.update(mob, flags(ActorFlags.NOAI, ActorFlags.ANGRY)), EntityDataFields.MOB_FLAGS));
            final long celebrating = 1L << (ActorFlags.CELEBRATING.getValue() - 64);
            final int high = ActorDataIds.RESERVED_092.getValue();
            final List<EntityData> cheers = this.update(mob, new EntityData(high, EntityDataTypesBedrock.LONG, celebrating));
            assertEquals(true, this.value(cheers, EntityDataFields.IS_CELEBRATING));
            assertEquals((byte) 1, this.value(cheers, EntityDataFields.MOB_FLAGS));
            assertEquals((byte) 5, this.value(this.update(mob, new EntityData(high, EntityDataTypesBedrock.LONG, 0L)), EntityDataFields.MOB_FLAGS));
            assertEquals((byte) 1, this.value(this.update(mob, flags(ActorFlags.NOAI)), EntityDataFields.MOB_FLAGS));
        }

    }

    @Nested
    class Wolves extends MobMetadataFixture {

        Wolves() {
            super(EntityTypes26_4.WOLF, List.of(EntityDataFields.SHARED_FLAGS, EntityDataFields.SILENT, EntityDataFields.NO_GRAVITY,
                    EntityDataFields.LIVING_ENTITY_FLAGS, EntityDataFields.MOB_FLAGS, EntityDataFields.BABY, EntityDataFields.FLAGS,
                    EntityDataFields.INTERESTED, EntityDataFields.ANGER_END_TIME));
        }

        @Test
        void calmedWolvesKeepTheirHeadTilt() {
            final Entity wolf = this.actor("minecraft:wolf");
            final List<EntityData> angry = this.update(wolf, flags(ActorFlags.ANGRY, ActorFlags.INTERESTED));
            assertEquals(Long.MAX_VALUE, this.value(angry, EntityDataFields.ANGER_END_TIME));

            final List<EntityData> calm = this.update(wolf, flags(ActorFlags.INTERESTED));
            assertEquals(0L, this.value(calm, EntityDataFields.ANGER_END_TIME));
            assertEquals(true, this.value(calm, EntityDataFields.INTERESTED));
        }

    }

    @Nested
    class Endermen extends MobMetadataFixture {

        Endermen() {
            super(EntityTypes26_4.ENDERMAN, List.of(EntityDataFields.SHARED_FLAGS, EntityDataFields.SILENT, EntityDataFields.NO_GRAVITY,
                    EntityDataFields.LIVING_ENTITY_FLAGS, EntityDataFields.MOB_FLAGS, EntityDataFields.CREEPY));
        }

        @Test
        void showsTheScaryFaceWhileAngryWithoutTargetMetadata() {
            final Entity enderman = this.actor("minecraft:enderman");
            assertEquals(true, this.value(this.update(enderman, flags(ActorFlags.ANGRY)), EntityDataFields.CREEPY));
            assertEquals(false, this.value(this.update(enderman, flags()), EntityDataFields.CREEPY));
        }

    }

}
