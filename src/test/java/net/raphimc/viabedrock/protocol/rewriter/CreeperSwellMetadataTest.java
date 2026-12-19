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
package net.raphimc.viabedrock.protocol.rewriter;

import com.viaversion.viaversion.api.minecraft.entities.EntityTypes26_4;
import com.viaversion.viaversion.api.minecraft.entitydata.EntityData;
import net.raphimc.viabedrock.api.model.entity.Entity;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorFlags;
import net.raphimc.viabedrock.protocol.data.generated.java.EntityDataFields;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CreeperSwellMetadataTest extends MobMetadataFixture {

    CreeperSwellMetadataTest() {
        super(EntityTypes26_4.CREEPER, List.of(EntityDataFields.SHARED_FLAGS, EntityDataFields.SILENT, EntityDataFields.NO_GRAVITY,
                EntityDataFields.LIVING_ENTITY_FLAGS, EntityDataFields.MOB_FLAGS, EntityDataFields.SWELL_DIR,
                EntityDataFields.IS_POWERED, EntityDataFields.IS_IGNITED));
    }

    @Test
    void swellsWhileIgnitedAndShrinksAfterBedrockClearsTheFlag() {
        final Entity creeper = this.actor("minecraft:creeper");

        final List<EntityData> ignited = this.update(creeper, flags(ActorFlags.IGNITED));
        assertEquals(1, this.value(ignited, EntityDataFields.SWELL_DIR));
        // Java's ignition latch would keep the creeper swelling after the native fuse goes out.
        assertEquals(false, this.value(ignited, EntityDataFields.IS_IGNITED));

        final List<EntityData> calmed = this.update(creeper, flags());
        assertEquals(-1, this.value(calmed, EntityDataFields.SWELL_DIR));
        assertEquals(false, this.value(calmed, EntityDataFields.IS_IGNITED));
    }

}
