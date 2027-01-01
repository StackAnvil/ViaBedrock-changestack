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
package com.viaversion.viafabricplus.bedrock.settings.base;

import com.google.gson.JsonObject;
import com.viaversion.viafabricplus.api.settings.base.BooleanSetting;
import com.viaversion.viafabricplus.bedrock.render.BedrockAcceptedResources;
import java.io.IOException;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** A toggle for loaded resources. Changing it reloads them while an accepted Bedrock pack is active. */
public final class ResourceReloadingBooleanSetting implements BooleanSetting {

    private final String key;
    private final boolean defaultValue;
    private boolean value;

    public ResourceReloadingBooleanSetting(final String key, final boolean defaultValue) {
        this.key = key;
        this.defaultValue = defaultValue;
        this.value = defaultValue;
    }

    @Override
    public Component name() {
        return Component.translatable("bedrock_settings.viafabricplus." + this.key);
    }

    @Override
    public boolean isActive() {
        return this.value;
    }

    @Override
    public void setActive(final boolean active) {
        if (this.value == active) {
            return;
        }
        this.value = active;
        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null) {
            return;
        }
        try {
            if (BedrockAcceptedResources.source(minecraft.getResourceManager()) != null) {
                minecraft.reloadResourcePacks();
            }
        } catch (final IOException _) {
            // An unreadable pack index is not an accepted Bedrock pack, so there is nothing to reload.
        }
    }

    @Override
    public boolean defaultValue() {
        return this.defaultValue;
    }

    @Override
    public void write(final JsonObject object) {
        object.addProperty(this.key, this.value);
    }

    @Override
    public void read(final JsonObject object) {
        // Settings load before resources, so a stored value never needs a reload.
        final var stored = object.get(this.key);
        if (stored != null && stored.isJsonPrimitive() && stored.getAsJsonPrimitive().isBoolean()) {
            this.value = stored.getAsBoolean();
        }
    }

}
