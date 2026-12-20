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
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.Map;
import net.raphimc.viabedrock.api.resourcepack.ui.DataDrivenScreenUi;
import net.raphimc.viabedrock.protocol.model.DataStoreAction;

/** Variable names and counters belong to the server. Screen paths select the corresponding scalar. */
public final class DataDrivenUiStorage implements StorableObject {

    private final NavigableMap<String, Variable> variables = new TreeMap<>();
    private Screen screen;
    private long sequence;

    public void apply(final DataStoreAction action) {
        switch (action) {
            case DataStoreAction.Removal removal -> this.variables.remove(removal.name());
            case DataStoreAction.Change change -> this.variables.put(change.name(), new Variable(change.value(), change.updateCount()));
            case DataStoreAction.Update update -> this.variables.put(update.name(), new Variable(update.value(), update.updateCount()));
        }
    }

    private String name(final String dataStore, final String property, final String path) {
        final String key = dataStore + "." + property + (path.isEmpty() ? "" : "." + path);
        return this.variables.containsKey("$." + key) || this.variables.containsKey("$." + key + ".length") ? "$." + key : key;
    }

    public Object get(final String dataStore, final String property, final String path) {
        final String name = this.name(dataStore, property, path);
        final Variable variable = this.variables.get(name);
        if (variable != null) {
            return variable.value();
        }

        // Collection bindings read the length and indexed children. Keep each child's own counter.
        final Variable length = this.variables.get(name + ".length");
        if (length == null || !(length.value() instanceof Number)) {
            return null;
        }
        final Map<String, Map<String, Object>> children = new HashMap<>();
        final String prefix = name + "[";
        for (final var entry : this.variables.tailMap(prefix).entrySet()) {
            final String key = entry.getKey();
            if (!key.startsWith(prefix)) {
                break;
            }
            final int end = key.indexOf("].", prefix.length());
            if (end < 0) {
                continue;
            }
            final String index = key.substring(prefix.length(), end);
            children.computeIfAbsent(index, ignored -> new HashMap<>()).put(key.substring(end + 2), entry.getValue().value());
        }
        final Map<String, Object> entries = new HashMap<>(children);
        entries.put("length", length.value());
        return entries;
    }

    public DataStoreAction.Update set(final String dataStore, final String property, final String path, final Object value) {
        final String name = this.name(dataStore, property, path);
        final Variable current = this.variables.get(name);
        if (current == null || value instanceof String text && text.getBytes(StandardCharsets.UTF_8).length > 5000) {
            return null;
        }
        final long next = current.count() == 0xFFFFFFFEL ? 0 : current.count() + 1;
        final var update = new DataStoreAction.Update(name, value, next);
        this.apply(update);
        return update;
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

    private record Variable(Object value, long count) {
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
