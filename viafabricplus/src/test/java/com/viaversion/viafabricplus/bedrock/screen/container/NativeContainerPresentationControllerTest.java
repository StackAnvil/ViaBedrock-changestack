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
package com.viaversion.viafabricplus.bedrock.screen.container;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonPrimitive;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import net.raphimc.viabedrock.api.resourcepack.ui.BundleTooltipUi;
import net.raphimc.viabedrock.api.resourcepack.ui.ContainerUi;
import net.raphimc.viabedrock.api.resourcepack.ui.JsonUiProgram;

class NativeContainerPresentationControllerTest {

    @Test
    void localTabsKeepTheirSelectionAcrossItemRefreshAndResetForTheNewMenu() {
        final String document = """
                {"namespace":"chest","small_chest_screen":{"type":"screen","controls":[
                  {"first_tab":{"type":"toggle","radio_toggle_group":true,"toggle_group_forced_index":0}},
                  {"second":{"type":"toggle","radio_toggle_group":true,"toggle_group_forced_index":1,
                    "toggle_view_binding_name":"second_tab"}},
                  {"first_panel":{"type":"panel","bindings":[{"binding_type":"view",
                    "source_control_name":"first_tab","source_property_name":"#toggle_state","target_property_name":"#visible"}]}},
                  {"second_panel":{"type":"panel","bindings":[{"binding_type":"view",
                    "source_control_name":"second_tab","source_property_name":"#toggle_state","target_property_name":"#visible"}]}}
                ]}}
                """;
        final var ui = ContainerUi.forContext(new JsonUiProgram(List.of(Map.of("ui/chest.json", document.getBytes(StandardCharsets.UTF_8)))),
                new ContainerUi.Title("Tabs", false), false);
        final var presentation = new NativeContainerPresentation(ui, ContainerUi.Kind.CHEST_3_ROWS, List.of());
        final var slots = IntStream.range(0, 63).mapToObj(index -> new ContainerUi.Slot(index,
                Map.of("#inventory_stack_count", new JsonPrimitive(0)))).toList();
        final var first = presentation.resolve(7, "Tabs", slots, Map.of(), false, BundleTooltipUi.View.inactive()).scene();
        assertTrue(panel(first, "first_panel"));
        assertFalse(panel(first, "second_panel"));
        assertTrue(presentation.toggles(Map.of("first_tab", false, "second_tab", true)));
        final var second = presentation.resolve(7, "Tabs", slots, Map.of(), false, BundleTooltipUi.View.inactive()).scene();
        assertFalse(panel(second, "first_panel"));
        assertTrue(panel(second, "second_panel"));
        assertFalse(presentation.toggles(Map.of("foreign_menu", true)));
        final var replacement = new NativeContainerPresentation(ui, ContainerUi.Kind.CHEST_3_ROWS, List.of());
        assertTrue(panel(replacement.resolve(8, "Tabs", slots, Map.of(), false, BundleTooltipUi.View.inactive()).scene(), "first_panel"));
    }

    private static boolean panel(final JsonObject scene, final String name) {
        return scene.getAsJsonObject("root").getAsJsonArray("children").asList().stream()
                .map(value -> value.getAsJsonObject()).filter(node -> node.get("name").getAsString().equals(name))
                .findFirst().orElseThrow().get("visible").getAsBoolean();
    }

    @Test
    void waitsForRealContentsThenPresentsOnceAndPreservesPendingAgainstStaleMessages() {
        final var controller = new NativeContainerPresentationController<Object, Object, Object>();
        final var connection = new Object();
        final var menu = new Object();
        final var presentation = new Object();
        controller.begin(connection);
        assertTrue(controller.claim(connection, menu, 6, 6, 1));
        assertNull(controller.offer(connection, menu, 6, 1, true, 0, presentation));
        assertFalse(controller.claim(connection, menu, 6, 6, 1));
        assertSame(presentation, controller.contents(connection, menu, 6, 1));
        assertNull(controller.contents(connection, menu, 6, 2));
        assertTrue(controller.current(connection, menu, 6));
    }

    @Test
    void theOrdinaryMenuStaysHiddenOnlyWhileItsPresentationBrieflyAwaitsContents() {
        final var controller = new NativeContainerPresentationController<Object, Object, Object>();
        final var connection = new Object();
        final var menu = new Object();
        controller.begin(connection);
        assertFalse(controller.awaiting(connection, menu, 6, 0, 10));
        assertTrue(controller.claim(connection, menu, 6, 6, 1));
        assertNull(controller.offer(connection, menu, 6, 1, true, 5, new Object()));
        assertTrue(controller.awaiting(connection, menu, 6, 14, 10));
        assertFalse(controller.awaiting(connection, new Object(), 6, 14, 10));
        // A server that never sends contents must not hide the ordinary menu for the full presentation timeout.
        assertFalse(controller.awaiting(connection, menu, 6, 15, 10));
        assertNotNull(controller.contents(connection, menu, 6, 14));
        assertFalse(controller.awaiting(connection, menu, 6, 14, 10));
    }

    @Test
    void closeReuseDisconnectAndExpiryNeverAdoptContentsForAnotherMenu() {
        final var connection = new Object();
        final var menu = new Object();
        final var replacement = new Object();
        for (final int failure : new int[] {0, 1, 2}) {
            final var controller =
                    new NativeContainerPresentationController<Object, Object, Object>();
            controller.begin(connection);
            assertTrue(controller.claim(connection, menu, 6, 6, 1));
            assertNull(controller.offer(connection, menu, 6, 1, true, 0, new Object()));
            if (failure == 0) {
                controller.tick(connection, replacement, 6, 1);
            }
            if (failure == 1) {
                controller.clear();
            }
            if (failure == 2) {
                controller.tick(connection, menu, 6, 100);
            }
            assertNull(controller.contents(connection, replacement, 6, 101));
            assertNull(controller.contents(connection, menu, 6, 102));
        }
    }

    @Test
    void contentsBeforePresentationAndLegacyImmediatePresentationKeepTheirOrder() {
        final var controller = new NativeContainerPresentationController<Object, Object, Object>();
        final var connection = new Object();
        final var menu = new Object();
        final var presentation = new Object();
        controller.begin(connection);
        assertNull(controller.contents(connection, menu, 6, 0));
        assertTrue(controller.claim(connection, menu, 6, 6, 1));
        assertSame(presentation, controller.offer(connection, menu, 6, 1, true, 1, presentation));
        final var replacement = new Object();
        assertTrue(controller.claim(connection, replacement, 7, 7, 2));
        assertSame(
                presentation,
                controller.offer(connection, replacement, 7, 2, false, 2, presentation));
    }

    @Test
    void reconfigurationRejectsOldCallbacksAndDisconnectWithoutConsumingNewPendingContents() {
        final var controller = new NativeContainerPresentationController<Object, Object, Object>();
        final var oldSession = new Object();
        final var newSession = new Object();
        final var menu = new Object();
        final var presentation = new Object();
        controller.begin(oldSession);
        assertTrue(controller.claim(oldSession, menu, 6, 6, 19));
        assertNull(controller.offer(oldSession, menu, 6, 19, true, 0, new Object()));
        controller.begin(newSession);
        assertFalse(controller.current(oldSession, menu, 6));
        assertTrue(controller.claim(newSession, menu, 6, 6, 1));
        assertNull(controller.offer(newSession, menu, 6, 1, true, 1, presentation));
        assertFalse(controller.claim(oldSession, menu, 6, 6, 20));
        assertNull(controller.offer(oldSession, menu, 6, 20, false, 2, new Object()));
        assertNull(controller.contents(oldSession, menu, 6, 2));
        controller.tick(oldSession, menu, 6, 200);
        controller.clear(oldSession);
        controller.begin(newSession);
        assertTrue(controller.current(newSession, menu, 6));
        assertSame(presentation, controller.contents(newSession, menu, 6, 3));
        controller.clear(newSession);
        assertFalse(controller.claim(newSession, menu, 6, 6, 2));
        assertFalse(controller.current(newSession, menu, 6));
    }

}
