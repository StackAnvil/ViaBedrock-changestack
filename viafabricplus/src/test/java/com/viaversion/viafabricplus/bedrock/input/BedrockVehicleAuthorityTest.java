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
package com.viaversion.viafabricplus.bedrock.input;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.animal.camel.Camel;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.animal.equine.Donkey;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.entity.animal.happyghast.HappyGhast;
import net.minecraft.world.entity.animal.nautilus.Nautilus;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.monster.Strider;
import net.minecraft.world.entity.vehicle.boat.Boat;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

final class BedrockVehicleAuthorityTest {

    @BeforeAll
    static void initializeGame() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void clientMovesOnlyBoatsAndTamedSaddledHorses() {
        assertFalse(BedrockVehicleAuthority.serverMoves(mock(Boat.class)));
        assertFalse(BedrockVehicleAuthority.serverMoves(horse(Horse.class, true, true)));
        assertFalse(BedrockVehicleAuthority.serverMoves(horse(Donkey.class, true, true)));
    }

    @Test
    void serverMovesSaddledMountsThatNativeDoesNotPredict() {
        assertTrue(BedrockVehicleAuthority.serverMoves(mock(Pig.class)));
        assertTrue(BedrockVehicleAuthority.serverMoves(mock(Strider.class)));
        assertTrue(BedrockVehicleAuthority.serverMoves(mock(Nautilus.class)));
        assertTrue(BedrockVehicleAuthority.serverMoves(mock(HappyGhast.class)));
        assertTrue(BedrockVehicleAuthority.serverMoves(horse(Camel.class, true, true)));
    }

    @Test
    void serverMovesHorsesUntilTheyAreTamedAndSaddled() {
        assertTrue(BedrockVehicleAuthority.serverMoves(horse(Horse.class, false, true)));
        assertTrue(BedrockVehicleAuthority.serverMoves(horse(Horse.class, true, false)));
    }

    private static AbstractHorse horse(final Class<? extends AbstractHorse> type, final boolean tamed, final boolean saddled) {
        final AbstractHorse horse = mock(type);
        when(horse.isTamed()).thenReturn(tamed);
        when(horse.isSaddled()).thenReturn(saddled);
        return horse;
    }

}
