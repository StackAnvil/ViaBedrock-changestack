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
package net.raphimc.viabedrock.protocol.packet;

import com.viaversion.viaversion.libs.gson.JsonArray;
import com.viaversion.viaversion.libs.gson.JsonElement;
import com.viaversion.viaversion.libs.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import net.lenni0451.mcstructs_bedrock.forms.Form;
import net.lenni0451.mcstructs_bedrock.forms.serializer.FormSerializer;
import net.lenni0451.mcstructs_bedrock.forms.types.CustomForm;

/** Project each multiselect into a label and independent checkboxes for the forms library. */
final class MultiselectForm extends CustomForm {

    private final List<Group> groups;
    private final String nativeInputs;

    private MultiselectForm(final CustomForm projected, final List<Group> groups, final String nativeInputs) {
        super(projected.getTitle(), projected.getElements());
        this.groups = groups;
        this.nativeInputs = nativeInputs;
    }

    static String nativeInputs(final Form form) {
        return form instanceof MultiselectForm multi ? multi.nativeInputs : FormSerializer.serialize(form);
    }

    static Form parse(final JsonObject document) {
        if (!"custom_form".equals(document.get("type").getAsString())) {
            return FormSerializer.deserialize(document.toString());
        }
        final JsonArray content = new JsonArray();
        final List<Group> groups = new ArrayList<>();
        for (final JsonElement item : document.getAsJsonArray("content")) {
            final JsonObject field = item.getAsJsonObject();
            if (!"multiselect".equals(field.get("type").getAsString())) {
                content.add(field);
                continue;
            }
            final JsonArray options = field.getAsJsonArray("options");
            final int labelIndex = content.size();
            final JsonObject label = new JsonObject();
            label.addProperty("type", "label");
            label.add("text", field.get("text"));
            content.add(label);

            final boolean[] selected = new boolean[options.size()];
            // The 1.26.70.3 content builder reads singular default, despite the schema spelling.
            final JsonArray initial = field.has("default") ? field.getAsJsonArray("default") : new JsonArray();
            for (final JsonElement entry : initial) {
                if (!entry.isJsonPrimitive() || !entry.getAsJsonPrimitive().isNumber()) {
                    throw new IllegalArgumentException("Invalid multiselect index");
                }
                final int index = entry.getAsBigDecimal().intValueExact();
                if (index < 0 || index >= selected.length) {
                    throw new IllegalArgumentException("Multiselect index outside options");
                }
                selected[index] = true;
            }
            groups.add(new Group(labelIndex, selected, initial.deepCopy()));
            for (int i = 0; i < options.size(); i++) {
                if (!options.get(i).isJsonPrimitive() || !options.get(i).getAsJsonPrimitive().isString()) {
                    throw new IllegalArgumentException("Invalid multiselect option");
                }
                final JsonObject toggle = new JsonObject();
                toggle.addProperty("type", "toggle");
                toggle.add("text", options.get(i));
                toggle.addProperty("default", selected[i]);
                content.add(toggle);
            }
        }
        if (groups.isEmpty()) {
            return FormSerializer.deserialize(document.toString());
        }
        // The add-on resolves the original control with its own checkbox collection.
        final String nativeInputs = document.toString();
        document.add("content", content);
        return new MultiselectForm((CustomForm) FormSerializer.deserialize(document.toString()), groups, nativeInputs);
    }

    JsonArray combine(final JsonArray values) {
        final JsonArray response = new JsonArray();
        int index = 0;
        for (final Group group : this.groups) {
            while (index < group.label()) {
                response.add(values.get(index++));
            }
            index++;
            final JsonArray selected = new JsonArray();
            boolean changed = false;
            for (int option = 0; option < group.checked().length; option++) {
                final boolean checked = values.get(index++).getAsBoolean();
                changed |= checked != group.checked()[option];
                if (checked) {
                    selected.add(option);
                }
            }
            // The content builder retains the original ordering until the selection changes.
            response.add(changed ? selected : group.initial());
        }
        while (index < values.size()) {
            response.add(values.get(index++));
        }
        return response;
    }

    private record Group(int label, boolean[] checked, JsonArray initial) {
    }

}
