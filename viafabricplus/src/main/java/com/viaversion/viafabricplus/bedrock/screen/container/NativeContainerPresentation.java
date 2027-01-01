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

import com.viaversion.viafabricplus.bedrock.json.GsonTrees;
import com.viaversion.viaversion.libs.gson.JsonElement;
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonPrimitive;
import net.pistonmaster.stackanvil.jsonui.NativeUiToggle;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.raphimc.viabedrock.api.resourcepack.ui.ContainerUi;
import net.raphimc.viabedrock.api.resourcepack.ui.BundleTooltipUi;

final class NativeContainerPresentation implements NativeInventoryPresentation {

    private final ContainerUi program;
    private final ContainerUi.Kind kind;
    private final int containerSlots;
    private List<Integer> data;
    private List<String> enchantNames;
    private long revision;
    private final Map<String, Boolean> toggles = new HashMap<>();
    private TextField textField;
    private String text;
    private final NativeInventoryHelp help;

    NativeContainerPresentation(final ContainerUi program, final ContainerUi.Kind kind, final List<Integer> data) {
        this(program, kind, kind.containerSlots(), data);
    }

    NativeContainerPresentation(final ContainerUi program, final ContainerUi.Kind kind, final int containerSlots, final List<Integer> data) {
        kind.validateContainerSlots(containerSlots);
        this.program = program;
        this.kind = kind;
        this.containerSlots = containerSlots;
        this.help = kind.helpTopic() >= 0 ? new NativeInventoryHelp(program::help) : null;
        this.data(data);
    }

    ContainerUi.Kind kind() {
        return this.kind;
    }

    int containerSlots() {
        return this.containerSlots;
    }

    List<Integer> data() {
        return this.data;
    }

    List<String> enchantNames() {
        return this.enchantNames;
    }

    void enchantNames(final List<String> names) {
        if (!names.equals(this.enchantNames)) {
            this.enchantNames = List.copyOf(names);
            this.revision++;
        }
    }

    void data(final List<Integer> values) {
        this.kind.validateData(values);
        if (!values.equals(this.data)) {
            this.data = List.copyOf(values);
            this.revision++;
        }
    }

    @Override
    public long revision() {
        // The edit box text can change from a local edit or a server acknowledgement, so compare it on each check.
        if (this.textField != null && !this.textField.value().equals(this.text)) {
            this.text = this.textField.value();
            this.revision++;
        }
        return this.revision + (this.help == null ? 0 : this.help.revision());
    }

    NativeInventoryHelp help() {
        return this.help;
    }

    void openHelp() {
        if (this.help != null) {
            this.help.open(this.kind.helpTopic());
        }
    }

    @Override
    public Frame resolve(final int menuId, final String title, final List<ContainerUi.Slot> slots,
                         final Map<String, JsonElement> cursor, final Boolean showTags, final BundleTooltipUi.View tooltip) {
        if (this.help != null && this.help.active()) {
            return new Frame(this.help.resolve(), this.containerSlots, Map.of(), Map.of());
        }
        // The authored edit box draws its own label from #text_box_item_name, the binding the screen controller supplies.
        final Map<String, JsonElement> bindings = this.textField == null ? cursor : withText(cursor, this.textField.value());
        final var view = new ContainerUi.MenuView(menuId, this.kind, title, slots, bindings, this.data, this.containerSlots);
        var scene = this.program.resolve(view, tooltip, this.toggles);
        if (scene != null && this.defaults(scene.getAsJsonObject("root"))) {
            scene = this.program.resolve(view, tooltip, this.toggles);
        }
        if (scene == null) {
            throw new IllegalArgumentException("Unresolved native inventory presentation");
        }
        return new Frame(scene, this.containerSlots, Map.of(), Map.of());
    }

    private static Map<String, JsonElement> withText(final Map<String, JsonElement> cursor, final String text) {
        final Map<String, JsonElement> bindings = new HashMap<>(cursor);
        bindings.put("#text_box_item_name", new JsonPrimitive(text));
        return bindings;
    }

    private boolean defaults(final JsonObject node) {
        boolean added = false;
        // The beacon's effect toggles show the controller's selection, which the screen applies on each press.
        if (node.has("type") && node.get("type").getAsString().equals("toggle") && this.kind != ContainerUi.Kind.BEACON) {
            final String alias = node.has("toggle_view_binding_name") && !node.get("toggle_view_binding_name").getAsString().isEmpty()
                    ? node.get("toggle_view_binding_name").getAsString() : node.get("name").getAsString();
            if (!alias.isEmpty() && !this.toggles.containsKey(alias)) {
                final int index = node.has("collection_index") ? node.get("collection_index").getAsInt() : 0;
                this.toggles.put(alias, NativeUiToggle.parse(GsonTrees.toMinecraft(node).getAsJsonObject()).initialChecked(index));
                added = true;
            }
        }
        if (node.has("children")) {
            for (final var child : node.getAsJsonArray("children")) {
                added |= this.defaults(child.getAsJsonObject());
            }
        }
        return added;
    }

    boolean localControls() {
        return !this.toggles.isEmpty();
    }

    TextField textField() {
        return this.textField;
    }

    void textField(final TextField field) {
        this.textField = field;
    }

    boolean toggles(final Map<String, Boolean> values) {
        boolean changed = false;
        for (final var entry : values.entrySet()) {
            if (this.toggles.containsKey(entry.getKey()) && !this.toggles.get(entry.getKey()).equals(entry.getValue())) {
                this.toggles.put(entry.getKey(), entry.getValue());
                changed = true;
            }
        }
        if (changed) {
            this.revision++;
        }
        return changed;
    }

    /** A screen's single name editor, such as the cartography table's map name. */
    interface TextField {
        String value();

        void edit(String value);
    }

}
