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

import net.pistonmaster.stackanvil.forms.FormDataStore;

import com.viaversion.viaversion.api.connection.StorableObject;
import net.raphimc.viabedrock.api.resourcepack.ui.DataDrivenScreenUi;
import net.raphimc.viabedrock.protocol.model.DataStoreAction;

/** Variable names and counters belong to the server. Screen paths select the corresponding scalar. */
public final class DataDrivenUiStorage implements StorableObject {

    private final FormDataStore variables = new FormDataStore();
    private Screen screen;
    private long sequence;

    public void apply(final DataStoreAction action) {
        switch (action) {
            case DataStoreAction.Removal removal -> this.variables.remove(removal.name());
            case DataStoreAction.Change change -> this.variables.put(change.name(), change.value(), change.updateCount());
            case DataStoreAction.Update update -> this.variables.put(update.name(), update.value(), update.updateCount());
        }
    }

    public Object get(final String dataStore, final String property, final String path) {
        return this.variables.get(dataStore, property, path);
    }

    public DataStoreAction.Update set(final String dataStore, final String property, final String path, final Object value) {
        final var update = this.variables.set(dataStore, property, path, value);
        return update == null ? null : new DataStoreAction.Update(update.name(), update.value(), update.count());
    }

    public Screen open(final String screenId, final long formId, final Long dataInstanceId) {
        final int sequence = (int) (++this.sequence & Integer.MAX_VALUE);
        return this.screen = new Screen(screenId, formId, dataInstanceId, sequence, "viabedrock:ddui/" + sequence);
    }

    public Screen screen() {
        return this.screen;
    }

    public Screen close() {
        final Screen closed = this.screen;
        this.screen = null;
        return closed;
    }

    /** The open screen and the presentation last shown for it. */
    public static final class Screen {

        private final String screenId;
        private final long formId;
        private final Long dataInstanceId;
        private final int sequence;
        private final String responseIdentifier;
        private DataDrivenScreenUi.Form presented;
        private boolean nativeFrontend;
        private long acknowledged;

        private Screen(final String screenId, final long formId, final Long dataInstanceId, final int sequence,
                       final String responseIdentifier) {
            this.screenId = screenId;
            this.formId = formId;
            this.dataInstanceId = dataInstanceId;
            this.sequence = sequence;
            this.responseIdentifier = responseIdentifier;
        }

        public int sequence() {
            return this.sequence;
        }

        /** True when a frontend draws this screen itself instead of a Java dialog. */
        public boolean nativeFrontend() {
            return this.nativeFrontend;
        }

        public void nativeFrontend(final boolean nativeFrontend) {
            this.nativeFrontend = nativeFrontend;
        }

        /** The last frontend edit applied to the data stores. */
        public long acknowledged() {
            return this.acknowledged;
        }

        /** Returns false for an edit that is not newer than the last one. */
        public boolean acknowledge(final long edit) {
            if (edit <= this.acknowledged) {
                return false;
            }
            this.acknowledged = edit;
            return true;
        }

        public String screenId() {
            return this.screenId;
        }

        public long formId() {
            return this.formId;
        }

        public Long dataInstanceId() {
            return this.dataInstanceId;
        }

        public String responseIdentifier() {
            return this.responseIdentifier;
        }

        public DataDrivenScreenUi.Form presented() {
            return this.presented;
        }

        public void present(final DataDrivenScreenUi.Form form) {
            this.presented = form;
        }

    }

}
