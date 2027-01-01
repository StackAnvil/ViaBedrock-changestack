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
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PiglinTargetPoseMetadataTest extends MobMetadataFixture {

    PiglinTargetPoseMetadataTest() {
        super(EntityTypes26_4.PIGLIN, List.of(EntityDataFields.SHARED_FLAGS, EntityDataFields.SILENT, EntityDataFields.NO_GRAVITY,
                EntityDataFields.LIVING_ENTITY_FLAGS, EntityDataFields.MOB_FLAGS, EntityDataFields.IMMUNE_TO_ZOMBIFICATION,
                EntityDataFields.BABY, EntityDataFields.IS_DANCING, EntityDataFields.IS_CHARGING_CROSSBOW));
    }

    @Test
    void raisesTheMeleeWeaponUntilTheTargetClearsOrThePiglinSwitchesActivities() {
        final Entity piglin = this.actor("minecraft:piglin");
        final int target = ActorDataIds.TARGET.getValue();
        final int variant = ActorDataIds.VARIANT.getValue();
        final int high = ActorDataIds.RESERVED_092.getValue();
        final long admiring = 1L << (ActorFlags.ADMIRING.getValue() - 64);
        final List<EntityData> ranged = this.update(piglin, flags(ActorFlags.NOAI), new EntityData(target, EntityDataTypesBedrock.LONG, -43L));
        assertEquals((byte) 1, this.value(ranged, EntityDataFields.MOB_FLAGS));
        this.assertPose(piglin, variant, EntityDataTypesBedrock.INT, 1, 5);
        this.assertPose(piglin, high, EntityDataTypesBedrock.LONG, admiring, 1);
        this.assertPose(piglin, high, EntityDataTypesBedrock.LONG, 0L, 5);
        this.assertPose(piglin, variant, EntityDataTypesBedrock.INT, 0, 1);
        this.assertPose(piglin, variant, EntityDataTypesBedrock.INT, 1, 5);
        this.assertPose(piglin, target, EntityDataTypesBedrock.LONG, 0L, 1);
    }

    private void assertPose(final Entity piglin, final int id, final EntityDataTypesBedrock type, final Number value, final int expected) {
        final List<EntityData> data = this.update(piglin, new EntityData(id, type, value));
        assertEquals((byte) expected, this.value(data, EntityDataFields.MOB_FLAGS));
    }

}
