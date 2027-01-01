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

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;

/** Which ridden entities a native Bedrock client moves itself. */
public final class BedrockVehicleAuthority {

    private BedrockVehicleAuthority() {
    }

    /**
     * Native Bedrock predicts boats and tamed, saddled horse-flag mounts. The server moves every other mount,
     * including saddled pigs, striders, camels, nautili and happy ghasts, and the client only interpolates it.
     */
    public static boolean serverMoves(final Entity vehicle) {
        return !(vehicle instanceof AbstractBoat || vehicle instanceof AbstractHorse horse
                && BedrockHorseMovement.isNativeHorse(horse) && horse.isTamed() && horse.isSaddled());
    }

}
