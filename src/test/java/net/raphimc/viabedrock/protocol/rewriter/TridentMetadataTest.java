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
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorFlags;
import net.raphimc.viabedrock.protocol.data.generated.java.EntityDataFields;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TridentMetadataTest extends MobMetadataFixture {

    TridentMetadataTest() {
        super(EntityTypes26_4.TRIDENT, List.of(EntityDataFields.SHARED_FLAGS, EntityDataFields.SILENT,
                EntityDataFields.NO_GRAVITY, EntityDataFields.FLAGS, EntityDataFields.FOIL));
    }

    @Test
    void clearingTheTridentGlintKeepsTheCriticalTrail() {
        final Entity trident = this.actor("minecraft:thrown_trident");
        final List<EntityData> enchanted = this.update(trident, flags(ActorFlags.ENCHANTED, ActorFlags.CRITICAL));
        assertEquals(true, this.value(enchanted, EntityDataFields.FOIL));
        assertEquals((byte) 1, this.value(enchanted, EntityDataFields.FLAGS));

        final List<EntityData> plain = this.update(trident, flags(ActorFlags.CRITICAL));
        assertEquals(false, this.value(plain, EntityDataFields.FOIL));
        assertEquals((byte) 1, this.value(plain, EntityDataFields.FLAGS));
    }

}
