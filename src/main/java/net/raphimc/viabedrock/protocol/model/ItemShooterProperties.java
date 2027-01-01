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
package net.raphimc.viabedrock.protocol.model;

import com.viaversion.nbt.tag.CompoundTag;

import java.util.ArrayList;
import java.util.List;

public record ItemShooterProperties(boolean chargeOnDraw, List<Ammunition> ammunition) {

    static ItemShooterProperties read(final CompoundTag shooter) {
        if (shooter == null) {
            return null;
        }
        final var entries = shooter.getListTag("ammunition", CompoundTag.class);
        if (entries == null) {
            return null;
        }
        final List<Ammunition> ammunition = new ArrayList<>();
        for (final CompoundTag entry : entries) {
            final CompoundTag item = entry.getCompoundTag("item");
            if (item == null) {
                continue;
            }
            final String name = item.getString("name", "");
            if (!name.isEmpty()) {
                ammunition.add(new Ammunition(name, entry.getBoolean("use_offhand"), entry.getBoolean("search_inventory"), entry.getBoolean("use_in_creative")));
            }
        }
        return ammunition.isEmpty() ? null : new ItemShooterProperties(shooter.getBoolean("charge_on_draw"), List.copyOf(ammunition));
    }

    public record Ammunition(String identifier, boolean offhand, boolean inventory, boolean creative) {
    }

}
