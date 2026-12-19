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
import net.lenni0451.mcstructs_bedrock.forms.types.CustomForm;

/**
 * The server settings form of the settings screen that the frontend has open. Like the native settings screen, one
 * request yields at most one form, and that form gets exactly one ModalFormResponse.
 */
public final class ServerSettingsFormStorage implements StorableObject {

    private boolean requested;
    private int formId;
    private CustomForm form;

    /** Starts a settings screen and returns the unanswered form of the previous one, if any. */
    public Pending open() {
        final Pending previous = this.form == null ? null : new Pending(this.formId, this.form);
        this.requested = true;
        this.form = null;
        return previous;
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

    /** Ends the settings screen after its form was answered. */
    public void close() {
        this.requested = false;
        this.form = null;
    }

    public record Pending(int formId, CustomForm form) { }

}
