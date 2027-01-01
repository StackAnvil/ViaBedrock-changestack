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
package net.raphimc.viabedrock.api.model;

import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.SharedTypes_Legacy_ActorDamageCause;

/** Player-owned pending check and update counter, independent of the current screen's lifetime. */
public final class NativeUiHurtState {

    private boolean pending;
    private int counter;

    public void accept(final NativeUiHurtEvent event) {
        final var cause = SharedTypes_Legacy_ActorDamageCause.getByValue(event.cause());
        final boolean triggersCheck = switch (cause) {
            case EntityAttack, Projectile, EntityExplosion, Magic, SonicBoom, MaceSmash -> true;
            case null, default -> false;
        };
        if (triggersCheck) {
            this.pending = true;
        }
    }

    /** Consume the pending check, then decrement a positive counter during this player update. */
    public boolean tick(final boolean closeOnPlayerHurt) {
        boolean close = false;
        if (this.pending) {
            if (this.counter < 1) {
                close = closeOnPlayerHurt;
                this.counter = 100;
            }
            this.pending = false;
        }
        if (this.counter > 0) {
            this.counter--;
        }
        return close;
    }

    public void clear() {
        this.pending = false;
        this.counter = 0;
    }

}
