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
package net.raphimc.viabedrock.api.resourcepack.ui;

import com.viaversion.viaversion.libs.gson.JsonElement;
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonPrimitive;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class UiBindingScopeTest {

    @Test
    void bindingNameBuiltFromVariablesReadsTheNamedProperty() {
        final var binding = new JsonObject();
        binding.addProperty("binding_name", "('#' + $dropdown_name)");
        assertEquals("#custom_dropdown", NativeUiExpressions.BINDINGS.bindingSource(binding,
                Map.of("$dropdown_name", new JsonPrimitive("custom_dropdown"))));
        binding.addProperty("binding_name", "(#count + 1)");
        assertEquals("(#count + 1)", NativeUiExpressions.BINDINGS.bindingSource(binding, Map.of()));
        binding.addProperty("binding_name", "($button_text - $button_to_show)");
        assertEquals("($button_text - $button_to_show)", NativeUiExpressions.BINDINGS.bindingSource(binding,
                Map.of("$button_text", new JsonPrimitive("#form_button_text"), "$button_to_show", new JsonPrimitive("big_button"))));
        binding.addProperty("source_control_name", "($dropdown_name)");
        assertEquals("custom_dropdown", NativeUiExpressions.BINDINGS.bindingName(binding, "source_control_name",
                Map.of("$dropdown_name", new JsonPrimitive("custom_dropdown"))));
    }

    @Test
    void sourceBindingKeepsItsSnapshotWhileChildrenInheritLaterDecoration() {
        final var program = new JsonUiProgram(Map.of("ui/scope.json", """
                {"namespace":"scope","root":{"type":"panel","controls":[
                  {"source":{"type":"label","text":"#caption","controls":[
                    {"child":{"type":"label","text":"#caption"}}]}},
                  {"reader":{"type":"label","text":"#text","bindings":[{
                    "binding_type":"view","source_control_name":"source",
                    "source_property_name":"#caption","target_property_name":"#text"}]}}
                ]}}
                """.getBytes(StandardCharsets.UTF_8)), List.of());
        final var bindings = new HudFactoryUi("", "", Map.of()) {
            @Override
            public Map<String, JsonElement> globals() {
                return Map.of("#caption", new JsonPrimitive("initial"));
            }

            @Override
            public void decorate(final JsonObject node, final JsonObject control, final Map<String, JsonElement> resolved, final Scope scope) {
                if (node.get("name").getAsString().equals("source")) {
                    resolved.put("#caption", new JsonPrimitive("changed"));
                }
            }
        };
        final var children = program.resolve("scope.root", bindings).root().getAsJsonArray("children");
        final var source = children.get(0).getAsJsonObject();
        assertEquals("initial", source.get("text").getAsString());
        assertEquals("changed", source.getAsJsonArray("children").get(0).getAsJsonObject().get("text").getAsString());
        assertEquals("initial", children.get(1).getAsJsonObject().get("text").getAsString());
    }

}
