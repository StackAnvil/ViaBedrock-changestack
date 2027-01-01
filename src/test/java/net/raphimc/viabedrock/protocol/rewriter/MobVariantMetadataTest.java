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
import net.raphimc.viabedrock.protocol.data.generated.java.EntityDataFields;
import net.raphimc.viabedrock.protocol.types.entitydata.EntityDataTypesBedrock;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MobVariantMetadataTest {

    private static EntityData variant(final int value) {
        return new EntityData(ActorDataIds.VARIANT.getValue(), EntityDataTypesBedrock.INT, value);
    }

    @Nested
    class Pandas extends MobMetadataFixture {

        Pandas() {
            super(EntityTypes26_4.PANDA, List.of(EntityDataFields.MAIN_GENE, EntityDataFields.HIDDEN_GENE));
        }

        @Test
        void showsRecessiveCoatsAndClearsBothGenesForUnknownPackVariants() {
            final Entity panda = this.actor("minecraft:panda");
            final List<EntityData> brown = this.update(panda, variant(4));
            assertEquals((byte) 4, this.value(brown, EntityDataFields.MAIN_GENE));
            assertEquals((byte) 4, this.value(brown, EntityDataFields.HIDDEN_GENE));

            final List<EntityData> unknown = this.update(panda, variant(260));
            assertEquals((byte) 0, this.value(unknown, EntityDataFields.MAIN_GENE));
            assertEquals((byte) 0, this.value(unknown, EntityDataFields.HIDDEN_GENE));
        }

    }

    @Nested
    class Goats extends MobMetadataFixture {

        Goats() {
            super(EntityTypes26_4.GOAT, List.of(EntityDataFields.IS_SCREAMING_GOAT));
        }

        @Test
        void followsScreamingAndOrdinaryGoatVariants() {
            final Entity goat = this.actor("minecraft:goat");
            assertEquals(true, this.value(this.update(goat, variant(1)), EntityDataFields.IS_SCREAMING_GOAT));
            assertEquals(false, this.value(this.update(goat, variant(0)), EntityDataFields.IS_SCREAMING_GOAT));
        }

    }

}
