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

import com.viaversion.viaversion.api.connection.StorableObject;
import net.lenni0451.mcstructs_bedrock.forms.types.CustomForm;

/**
 * The server settings form of the settings screen that the frontend has open. Like the native settings screen, a
 * settings request can supply a preview before the player opens the Server page.
 */
public final class ServerSettingsFormStorage implements StorableObject {

    private boolean requested;
    private int formId;
    private CustomForm form;

    /** The Server page starts a fresh request without answering the Options preview. */
    public void open() {
        this.requested = true;
        this.form = null;
    }

    /** Accepts the first form for the open settings screen. */
    public boolean receive(final int formId, final CustomForm form) {
        if (!this.requested || this.form != null) {
            return false;
        }
        this.formId = formId;
        this.form = form;
        return true;
    }

    public CustomForm form(final int formId) {
        return this.form != null && this.formId == formId ? this.form : null;
    }

    /** Discards any current form and stops accepting replies. */
    public void close() {
        this.requested = false;
        this.form = null;
    }

}
