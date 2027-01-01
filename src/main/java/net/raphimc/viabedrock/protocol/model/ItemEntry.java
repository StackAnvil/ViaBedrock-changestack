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
package net.raphimc.viabedrock.protocol.model;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.StringTag;
import net.pistonmaster.cubeconverter.resource.ClientItem;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ItemVersion;

import java.util.HashMap;
import java.util.Map;

public record ItemEntry(String identifier, int id, boolean componentBased, int versionId, CompoundTag componentData) {

    public ItemEntry {
        componentData = componentData == null ? null : componentData.copy();
    }

    public ItemEntry(final String identifier, final int id, final boolean componentBased, final ItemVersion version, final CompoundTag componentData) {
        this(identifier, id, componentBased, version.getValue(), componentData);
    }

    /** Existing definition consumers use None for unrecognized versions. The wire value remains available through versionId(). */
    public ItemVersion version() {
        return ItemVersion.getByValue(this.versionId, ItemVersion.None);
    }

    @Override
    public CompoundTag componentData() {
        return this.componentData == null ? null : this.componentData.copy();
    }

    public ClientItem clientItem() {
        if (this.componentData == null || !(this.componentData.get("components") instanceof CompoundTag components)) {
            return new ClientItem(this.identifier, Map.of(), null, false, null, null);
        }
        final CompoundTag properties = components.get("item_properties") instanceof CompoundTag tag ? tag : components;
        Map<String, String> icons = icons(properties);
        if (icons.isEmpty() && properties != components) {
            icons = icons(components);
        }
        final String displayName = components.get("minecraft:display_name") instanceof CompoundTag name
                && name.get("value") instanceof StringTag value ? value.getValue() : null;
        final ItemCooldown cooldown = ItemCooldown.fromNetworkComponents(components);
        final ItemUseModifiers modifiers = ItemUseModifiers.fromNetworkComponents(components);
        return new ClientItem(this.identifier, icons, displayName, properties.getBoolean("hand_equipped"),
                cooldown == null ? null : new ClientItem.Cooldown(cooldown.category(), cooldown.seconds()),
                new ClientItem.UseModifiers(modifiers.movementModifier(), modifiers.emitVibrations(), null));
    }

    private static Map<String, String> icons(final CompoundTag components) {
        final var value = components.get("minecraft:icon");
        if (value instanceof StringTag name) {
            return Map.of("default", name.getValue());
        }
        if (value instanceof CompoundTag icon) {
            if (icon.get("textures") instanceof CompoundTag textures) {
                final Map<String, String> variants = new HashMap<>();
                for (String key : textures.keySet()) {
                    if (textures.get(key) instanceof StringTag name) {
                        variants.put(key, name.getValue());
                    }
                }
                if (!variants.isEmpty()) {
                    return variants;
                }
            }
            if (icon.get("texture") instanceof StringTag name) {
                return Map.of("default", name.getValue());
            }
        }
        return Map.of();
    }

}
