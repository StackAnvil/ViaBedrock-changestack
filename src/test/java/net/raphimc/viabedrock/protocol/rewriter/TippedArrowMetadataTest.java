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
import net.raphimc.viabedrock.protocol.model.BaseGameVersion;
import net.raphimc.viabedrock.protocol.types.entitydata.EntityDataTypesBedrock;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TippedArrowMetadataTest extends MobMetadataFixture {

    TippedArrowMetadataTest() {
        super(EntityTypes26_4.ARROW, List.of(EntityDataFields.EFFECT_COLOR));
    }

    @Test
    void changesTheArrowTrailAndClearsItWhenThePotionIsRemoved() {
        final Entity arrow = this.actor("minecraft:arrow");
        assertEquals(0xFF87A363, this.trail(arrow, 26));
        assertEquals(0xFFF82423, this.trail(arrow, 22));
        assertEquals(0xFF9FFFFF, this.trail(arrow, 49));
        assertEquals(-1, this.trail(arrow, 0));
    }

    @Test
    void unrelatedDisplayFieldsAndUnknownArrowValuesDoNotApplyPotionColors() {
        final Entity arrow = this.actor("minecraft:arrow");
        assertTrue(this.update(arrow, new EntityData(ActorDataIds.DISPLAY_TILE_RUNTIME_ID.getValue(), EntityDataTypesBedrock.INT, 22)).isEmpty());
        assertEquals(-1, this.trail(arrow, 100));
    }

    @Test
    void turtleMasterTrailsUseTheEffectLevelsAndWorldPalette() {
        final Entity arrow = this.actor("minecraft:arrow");
        assertEquals(0xFF8D82E6, this.trail(arrow, 38));
        assertEquals(0xFF8D85E6, this.trail(arrow, 40));
        assertEquals(0xFF755B62, VisibleMobEffects.arrowColor(39, BaseGameVersion.parse("1.19.80")));
    }

    private int trail(final Entity arrow, final int value) {
        final EntityData potion = new EntityData(ActorDataIds.CUSTOM_DISPLAY.getValue(), EntityDataTypesBedrock.BYTE, (byte) value);
        return (int) this.value(this.update(arrow, potion), EntityDataFields.EFFECT_COLOR);
    }

}
