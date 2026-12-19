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
package net.raphimc.viabedrock.protocol.model;

import com.viaversion.nbt.tag.CompoundTag;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ItemVersion;

import java.util.Set;

/** Native item predicates that retain air-only input after an admitted use. */
public record ItemAirUseProperties(boolean throwableItem, boolean useableItem, boolean releaseOnStop) {

    public static final ItemAirUseProperties NONE = new ItemAirUseProperties(false, false);
    private static final Set<String> LEGACY_THROWABLES = Set.of(
            "minecraft:egg", "minecraft:ender_pearl", "minecraft:ender_eye", "minecraft:experience_bottle",
            "minecraft:trident", "minecraft:splash_potion", "minecraft:lingering_potion");

    public ItemAirUseProperties(final boolean throwableItem, final boolean useableItem) {
        this(throwableItem, useableItem, false);
    }

    public static ItemAirUseProperties legacyConstructor(final String identifier) {
        return LEGACY_THROWABLES.contains(identifier) ? new ItemAirUseProperties(true, false) : NONE;
    }

    /** Some built-in ComponentItem subclasses install components in their constructors. */
    public static ItemAirUseProperties builtinConstructor(final String identifier) {
        return "minecraft:snowball".equals(identifier) ? new ItemAirUseProperties(true, false) : legacyConstructor(identifier);
    }

    public static ItemAirUseProperties fromRegistration(final ItemEntry entry) {
        final boolean component = entry.version() == ItemVersion.DataDriven
                || entry.version() == ItemVersion.None && entry.componentBased();
        final CompoundTag data = entry.componentData();
        final CompoundTag components = data != null && data.get("components") instanceof CompoundTag value ? value : new CompoundTag();
        final ItemAirUseProperties initial = entry.version() == ItemVersion.None ? builtinConstructor(entry.identifier())
                : component ? NONE : legacyConstructor(entry.identifier());
        return initial.withComponentData(components, component);
    }

    public ItemAirUseProperties withComponentData(final CompoundTag components, final boolean component) {
        if (!component) {
            return this;
        }
        return new ItemAirUseProperties(this.throwableItem || components.get("minecraft:throwable") instanceof CompoundTag,
                this.useableItem || components.get("minecraft:legacy_trigger_on_use") instanceof CompoundTag,
                this.releaseOnStop || components.get("minecraft:shooter") instanceof CompoundTag);
    }

    public boolean retainsAirUse() {
        return this.throwableItem || this.useableItem;
    }

}
