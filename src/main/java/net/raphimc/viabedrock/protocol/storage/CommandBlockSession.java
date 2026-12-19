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
package net.raphimc.viabedrock.protocol.storage;

import com.viaversion.viaversion.api.connection.StorableObject;
import com.viaversion.viaversion.api.minecraft.BlockPosition;

public final class CommandBlockSession implements StorableObject {

    private final byte containerId;
    private final BlockPosition position;
    private boolean closing;

    public CommandBlockSession(final byte containerId, final BlockPosition position) {
        this.containerId = containerId;
        this.position = position;
    }

    public byte containerId() {
        return this.containerId;
    }

    public boolean matches(final byte containerId) {
        return this.containerId == containerId;
    }

    public boolean canEdit(final BlockPosition position) {
        return !this.closing && this.position.equals(position);
    }

    public void beginClose() {
        this.closing = true;
    }

}
