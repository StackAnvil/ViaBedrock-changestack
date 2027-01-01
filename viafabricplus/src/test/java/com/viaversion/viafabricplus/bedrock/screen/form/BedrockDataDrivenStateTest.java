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

import java.util.List;
import net.raphimc.viabedrock.api.model.DataDrivenScreenMessage;
import net.raphimc.viabedrock.api.resourcepack.ui.DataDrivenScreenUi;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

class BedrockDataDrivenStateTest {

    private static final DataDrivenScreenUi.Binding NAME = new DataDrivenScreenUi.Binding("minecraft", "form", "layout[0].text");

    private static DataDrivenScreenMessage message(final long acknowledged, final String name, final String title) {
        return new DataDrivenScreenMessage(4, acknowledged, new DataDrivenScreenUi.Form(title,
            List.of(new DataDrivenScreenUi.TextField("Name", "", NAME, name, false)), null));
    }

    @Test
    void sharedSettersKeepSeparateMenusAndHiddenMenusStayClosedWhenRestored() {
        final var binding = new DataDrivenScreenUi.Binding("minecraft", "form", "direction");
        final var first = new DataDrivenScreenUi.Dropdown("Land", "", binding, 1,
            List.of(new DataDrivenScreenUi.Option("Forest", 1)), false);
        final var second = new DataDrivenScreenUi.Dropdown("Sea", "", binding, 1,
            List.of(new DataDrivenScreenUi.Option("Docks", 1)), false);
        final var form = new DataDrivenScreenUi.Form("Travel", List.of(first, second), null);
        final var state = new BedrockDataDrivenState(new DataDrivenScreenMessage(4, 0, form));
        state.openDropdown(second);
        state.update(new DataDrivenScreenMessage(4, 0, form));
        assertEquals("Docks", state.openDropdown().options().getFirst().label());

        state.update(new DataDrivenScreenMessage(4, 1, new DataDrivenScreenUi.Form("Travel", List.of(first), null)));
        assertNull(state.openDropdown());
        state.update(new DataDrivenScreenMessage(4, 2, form));
        assertNull(state.openDropdown());
    }

    @Test
    void theOptionDescriptionTracksLocalSelectionAndServerCorrection() {
        final var direction = new DataDrivenScreenUi.Binding("minecraft", "form", "direction");
        final var dropdown = new DataDrivenScreenUi.Dropdown("Direction", "Choose a route", direction, 12,
            List.of(new DataDrivenScreenUi.Option("North", 12, "Towards the docks"),
                new DataDrivenScreenUi.Option("South", -3)), false);
        final var form = new DataDrivenScreenUi.Form("Travel", List.of(dropdown), null);
        final var state = new BedrockDataDrivenState(new DataDrivenScreenMessage(4, 0, form));
        final long edit = state.edit(direction, -3D);
        assertEquals("", state.selectedOption(dropdown).description());
        state.update(new DataDrivenScreenMessage(4, edit, form));
        assertEquals("Towards the docks", state.selectedOption(dropdown).description());
    }

    @Test
    void aServerUpdateKeepsTypingUntilItAcknowledgesThatEdit() {
        final var state = new BedrockDataDrivenState(message(0, "", "Old"));
        state.edit(NAME, "a");
        final long second = state.edit(NAME, "ab");

        // The server retitles the form after the first keystroke reached it.
        assertEquals(true, state.update(message(1, "a", "New")));
        assertEquals("New", state.form().title());
        assertEquals("ab", state.value(NAME, "a"));

        // Once the backend has applied the second keystroke, its evaluated value is shown again.
        state.update(message(second, "ab", "New"));
        assertEquals("ab", state.value(NAME, "ab"));
        // A later server overwrite of the same path wins, as in the native data store.
        state.update(message(second, "server", "New"));
        assertEquals("server", state.value(NAME, "server"));
    }

    @Test
    void reorderedOrForeignMessagesDoNotReplaceTheForm() {
        final var state = new BedrockDataDrivenState(message(3, "", "Current"));
        assertFalse(state.update(message(2, "", "Stale")));
        assertFalse(state.update(new DataDrivenScreenMessage(5, 4, message(4, "", "Other").form())));
        assertEquals("Current", state.form().title());
        assertEquals(4, state.edit(NAME, "x"));
    }

}
