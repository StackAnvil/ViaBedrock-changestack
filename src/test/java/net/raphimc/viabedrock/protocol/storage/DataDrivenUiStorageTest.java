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

import net.raphimc.viabedrock.protocol.model.DataStoreAction;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DataDrivenUiStorageTest {

    @Test
    void editsUseTheServerNameAndLatestCountAndRemovalLeavesSiblingsAlone() {
        final var storage = new DataDrivenUiStorage();
        storage.apply(new DataStoreAction.Change("$.minecraft.form.title", 10, "Unrelated"));
        assertNull(storage.get("minecraft", "form", "title"));
        storage.apply(new DataStoreAction.Change("minecraft.form.title", 4, "Old"));
        storage.apply(new DataStoreAction.Update("minecraft.form.title", "New", 6));
        storage.apply(new DataStoreAction.Change("minecraft.form.enabled", 8, true));
        assertEquals("New", storage.get("minecraft", "form", "title"));
        assertEquals(new DataStoreAction.Update("minecraft.form.title", "Edited", 7),
                storage.set("minecraft", "form", "title", "Edited"));
        storage.apply(new DataStoreAction.Removal("minecraft.form.title"));
        assertNull(storage.set("minecraft", "form", "title", "Ignored"));
        assertEquals(true, storage.get("minecraft", "form", "enabled"));
    }

}
