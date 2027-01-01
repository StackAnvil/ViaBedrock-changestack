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
package com.viaversion.viafabricplus.bedrock.screen.form;

import net.pistonmaster.stackanvil.forms.FieldEdits;

import net.raphimc.viabedrock.api.model.DataDrivenScreenMessage;
import net.raphimc.viabedrock.api.resourcepack.ui.DataDrivenScreenUi;

/**
 * The shown data-driven form plus local edits that the backend has not acknowledged yet. Native OreUI writes each edit
 * into the client data store at once, so a server update to other paths never discards typing. ViaBedrock owns that
 * store here, so the frontend keeps an edit until a form arrives that was evaluated after it.
 */
final class BedrockDataDrivenState {

    private final FieldEdits<DataDrivenScreenUi.Binding, DataDrivenScreenUi.Form> state;
    private DataDrivenScreenUi.Dropdown open;

    BedrockDataDrivenState(final DataDrivenScreenMessage message) {
        this.state = new FieldEdits<>(message.screen(), message.form(), message.acknowledged());
    }

    int screen() {
        return this.state.screen();
    }

    DataDrivenScreenUi.Form form() {
        return this.state.form();
    }

    boolean update(final DataDrivenScreenMessage message) {
        final var previous = this.form();
        if (!this.state.update(message.screen(), message.form(), message.acknowledged())) {
            return false;
        }
        if (this.open != null) {
            this.open = this.refreshedDropdown(previous);
        }
        return true;
    }

    void openDropdown(final DataDrivenScreenUi.Dropdown dropdown) {
        this.open = dropdown;
    }

    DataDrivenScreenUi.Dropdown openDropdown() {
        return this.open;
    }

    // Distinct menus can share a setter. Never guess which one survived a refresh.
    private DataDrivenScreenUi.Dropdown refreshedDropdown(final DataDrivenScreenUi.Form previous) {
        final var before = previous.controls();
        final var after = this.form().controls();
        int matches = 0;
        for (int i = 0; i < before.size(); i++) {
            if (before.get(i) instanceof DataDrivenScreenUi.Dropdown dropdown && this.open.binding().equals(dropdown.binding())) {
                matches++;
                if (dropdown == this.open && i < after.size() && dropdown.equals(after.get(i))) {
                    return (DataDrivenScreenUi.Dropdown) after.get(i);
                }
            }
        }
        if (matches != 1) {
            return null;
        }
        DataDrivenScreenUi.Dropdown match = null;
        for (final var control : after) {
            if (!(control instanceof DataDrivenScreenUi.Dropdown dropdown) || !this.open.binding().equals(dropdown.binding())) {
                continue;
            }
            if (match != null) {
                return null;
            }
            match = dropdown;
        }
        return match == null || match.disabled() || match.options().isEmpty() ? null : match;
    }

    long edit(final DataDrivenScreenUi.Binding binding, final Object value) {
        return this.state.edit(binding, value);
    }

    DataDrivenScreenUi.Option selectedOption(final DataDrivenScreenUi.Dropdown dropdown) {
        final double value = this.value(dropdown.binding(), dropdown.value()) instanceof Number number ? number.doubleValue() : dropdown.value();
        for (final var option : dropdown.options()) {
            if (option.value() == value) {
                return option;
            }
        }
        return null;
    }

    Object value(final DataDrivenScreenUi.Binding binding, final Object evaluated) {
        return this.state.value(binding, evaluated);
    }

}
