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
package net.raphimc.viabedrock.api.resourcepack.definition;

import net.pistonmaster.cubeconverter.resource.AttachableIndex;
import com.viaversion.viaversion.util.Key;
import net.pistonmaster.cubeconverter.data.bedrock.BedrockAttachableData;
import net.pistonmaster.cubeconverter.parser.bedrock.data.impl.BedrockAttachableParser;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Predicate;
import java.util.logging.Level;

// https://wiki.bedrock.dev/items/attachables.html
public class AttachableDefinitions {

    private final Map<String, AttachableDefinition> attachables = new LinkedHashMap<>();
    /** Definitions that bind each item, in definition order. Renderers select attachables for every held item each frame. */
    private final AttachableIndex<AttachableDefinition> bindings;

    public AttachableDefinitions(final ResourcePackStorage resourcePackStorage) {
        for (ResourcePack pack : resourcePackStorage.getPackStackBottomToTop()) {
            for (String attachablePath : pack.content().getFilesDeep("attachables/", ".json")) {
                try {
                    final BedrockAttachableData attachableData = BedrockAttachableParser.parse(pack.content().getString(attachablePath));
                    final String identifier = Key.namespaced(attachableData.identifier());
                    final Map<String, String> items = new LinkedHashMap<>();
                    attachableData.options().itemBindings().forEach((item, condition) ->
                            items.put(Key.namespaced(item), condition));
                    this.attachables.remove(identifier);
                    this.attachables.put(identifier, new AttachableDefinition(identifier, attachableData, items));
                } catch (final Throwable e) {
                    ViaBedrock.getPlatform().getLogger().log(Level.WARNING, "Failed to parse attachable definition " + attachablePath + " in pack " + pack.key(), e);
                }
            }
        }
        this.bindings = new AttachableIndex<>(this.attachables, AttachableDefinition::itemBindings);
    }

    public Map<String, AttachableDefinition> attachables() {
        return Collections.unmodifiableMap(this.attachables);
    }

    /** Explicit item bindings take precedence over the legacy item-identifier definition. */
    public AttachableDefinition selectItem(final String item, final Predicate<String> condition) {
        return this.bindings.select(Key.namespaced(item), condition);
    }

    public record AttachableDefinition(String identifier, BedrockAttachableData attachableData, Map<String, String> itemBindings) {
        public AttachableDefinition {
            itemBindings = Map.copyOf(itemBindings);
        }

        public String itemCondition(final String item) {
            return this.itemBindings.get(Key.namespaced(item));
        }
    }

}
