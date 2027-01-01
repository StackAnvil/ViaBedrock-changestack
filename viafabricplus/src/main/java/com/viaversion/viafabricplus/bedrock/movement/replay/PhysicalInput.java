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
package com.viaversion.viafabricplus.bedrock.movement.replay;

import net.minecraft.client.player.ClientInput;
import net.minecraft.world.entity.player.Input;

/** Raw input polling is recorded separately from posture, item-use scaling, and automatic jumping. */
public record PhysicalInput(Input keys, float strafe, float forward) {

    public static PhysicalInput capture(final ClientInput input) {
        return new PhysicalInput(input.keyPresses, input.getMoveVector().x, input.getMoveVector().y);
    }

    public void restore(final ClientInput input) {
        ((PhysicalStateAccess.Input) input).restorePhysicalInput(this);
    }

}
