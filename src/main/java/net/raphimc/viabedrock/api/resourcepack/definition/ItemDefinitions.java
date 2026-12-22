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

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.StringTag;
import com.viaversion.viaversion.util.Key;
import net.pistonmaster.cubeconverter.resource.ClientItem;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.protocol.model.ItemCooldown;
import net.raphimc.viabedrock.protocol.model.ItemUseModifiers;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;

import java.util.HashMap;
import java.util.Map;
import java.util.logging.Level;

// https://wiki.bedrock.dev/items/item-components.html
public class ItemDefinitions {

    private final Map<String, ItemDefinition> items = new HashMap<>();

    public ItemDefinitions(final ResourcePackStorage resourcePackStorage) {
        for (ResourcePack pack : resourcePackStorage.getPackStackBottomToTop()) {
            for (String itemPath : pack.content().getFilesDeep("items/", ".json")) {
                try {
                    final ClientItem item = ClientItem.DECODER.decode(pack.content().getJson(itemPath), itemPath);
                    final String identifier = Key.namespaced(item.identifier());
                    final ItemDefinition itemDefinition = new ItemDefinition(identifier);
                    if (item.useModifiers() != null) {
                        itemDefinition.useModifiers = new ItemUseModifiers(item.useModifiers().movementModifier(), item.useModifiers().emitVibrations());
                    }
                    if (item.cooldown() != null) {
                        itemDefinition.cooldown = new ItemCooldown(item.cooldown().category(), item.cooldown().duration());
                    }
                    itemDefinition.handEquipped = item.handEquipped();
                    itemDefinition.iconComponent = item.icon();
                    itemDefinition.displayNameComponent = item.displayName();
                    this.items.put(identifier, itemDefinition);
                } catch (final Throwable e) {
                    ViaBedrock.getPlatform()
                            .getLogger()
                            .log(
                                    Level.WARNING,
                                    "Failed to parse item definition "
                                            + itemPath
                                            + " in pack "
                                            + pack.key(),
                                    e);
                }
            }
        }
    }

    public void addFromNetworkTag(final String identifier, final CompoundTag tag) {
        final ItemDefinition itemDefinition = new ItemDefinition(identifier);
        if (tag.get("components") instanceof CompoundTag components) {
            itemDefinition.cooldown = ItemCooldown.fromNetworkComponents(components);
            itemDefinition.useModifiers = ItemUseModifiers.fromNetworkComponents(components);
            if (components.get("item_properties") instanceof CompoundTag itemProperties) {
                itemDefinition.handEquipped = itemProperties.getBoolean("hand_equipped");
                itemDefinition.iconComponent = networkIcon(itemProperties);
            }
            if (itemDefinition.iconComponent == null) {
                itemDefinition.iconComponent = networkIcon(components);
            }
        }
        this.items.put(identifier, itemDefinition);
    }

    private static String networkIcon(final CompoundTag components) {
        final var value = components.get("minecraft:icon");
        if (value instanceof StringTag name) {
            return name.getValue();
        }
        if (value instanceof CompoundTag icon) {
            if (icon.get("textures") instanceof CompoundTag textures && textures.get("default") instanceof StringTag name) {
                return name.getValue();
            }
            if (icon.get("texture") instanceof StringTag name) {
                return name.getValue();
            }
        }
        return null;
    }

    public ItemDefinition get(final String identifier) {
        return this.items.get(identifier);
    }

    public void remove(final String identifier) {
        this.items.remove(identifier);
    }

    public static class ItemDefinition {

        private final String identifier;
        private String iconComponent;
        private boolean handEquipped;
        private String displayNameComponent;
        private ItemCooldown cooldown;
        private ItemUseModifiers useModifiers;

        public ItemDefinition(final String identifier) {
            this.identifier = identifier;
        }

        public String identifier() {
            return this.identifier;
        }

        public boolean handEquipped() {
            return this.handEquipped;
        }

        public String iconComponent() {
            return this.iconComponent;
        }

        public String displayNameComponent() {
            // ComponentItem's native description getter ignores an empty override.
            return this.displayNameComponent == null || this.displayNameComponent.isEmpty() ? null : this.displayNameComponent;
        }

        public ItemUseModifiers useModifiers() {
            return this.useModifiers;
        }

        public ItemCooldown cooldown() {
            return this.cooldown;
        }

    }

}
