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
import com.viaversion.viafabricplus.api.settings.base.Setting;
import net.minecraft.network.chat.Component;

/** A native slider option from zero to one, shown as a percentage and edited on its own slider screen. */
public abstract class FractionSetting implements Setting {

    private final String key;
    private final float defaultValue;
    protected float value;

    protected FractionSetting(final String key, final float defaultValue) {
        this.key = key;
        this.defaultValue = defaultValue;
        this.value = defaultValue;
    }

    public float value() {
        return this.value;
    }

    public float defaultValue() {
        return this.defaultValue;
    }

    public void set(final float requested) {
        this.value = Math.clamp(requested, 0F, 1F);
    }

    public Component percentage() {
        return Component.literal((Math.round(this.value * 1000F) / 10F) + "%");
    }

    @Override
    public Component name() {
        return Component.translatable("bedrock_settings.viafabricplus." + this.key);
    }

    @Override
    public void write(final JsonObject object) {
        object.addProperty(this.key, this.value);
    }

    @Override
    public void read(final JsonObject object) {
        final var stored = object.get(this.key);
        if (stored != null && stored.isJsonPrimitive() && stored.getAsJsonPrimitive().isNumber()) {
            this.set(stored.getAsFloat());
        }
    }

}
