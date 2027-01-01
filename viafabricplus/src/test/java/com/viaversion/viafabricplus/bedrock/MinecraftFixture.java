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
package com.viaversion.viafabricplus.bedrock;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import org.mockito.MockedStatic;

import java.lang.reflect.Field;

import static org.mockito.Mockito.mockStatic;

public final class MinecraftFixture {

    private MinecraftFixture() {
    }

    public static void attachGui(final Minecraft client, final Gui gui) throws ReflectiveOperationException {
        final Field field = Minecraft.class.getDeclaredField("gui");
        field.setAccessible(true);
        field.set(client, gui);
    }

    public static MockedStatic<Minecraft> use(final Minecraft client) {
        final var singleton = mockStatic(Minecraft.class);
        try {
            singleton.when(Minecraft::getInstance).thenReturn(client);
            return singleton;
        } catch (RuntimeException | Error failure) {
            singleton.close();
            throw failure;
        }
    }

}
