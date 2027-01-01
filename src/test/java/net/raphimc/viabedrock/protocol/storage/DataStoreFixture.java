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
package net.raphimc.viabedrock.protocol.storage;

import java.util.List;
import java.util.Map;
import net.raphimc.viabedrock.protocol.model.DataStoreAction;

public final class DataStoreFixture {

    private DataStoreFixture() {
    }

    public static void populate(final DataDrivenUiStorage storage, final String name, final Object value) {
        if (value instanceof Map<?, ?> map) {
            map.forEach((key, child) -> populate(storage, name + (map.containsKey("length") && !"length".equals(key)
                    ? "[" + key + "]" : "." + key), child));
        } else if (value instanceof List<?> list) {
            populate(storage, name + ".length", (double) list.size());
            for (int i = 0; i < list.size(); i++) {
                populate(storage, name + "[" + i + "]", list.get(i));
            }
        } else {
            storage.apply(new DataStoreAction.Change(name, 0, value instanceof Number number ? number.doubleValue() : value));
        }
    }

}
