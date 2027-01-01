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

import net.pistonmaster.stackanvil.jsonui.NativeUiPresentation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;

import java.lang.reflect.Field;
import java.util.List;

final class ScreenFixtures {

    private ScreenFixtures() {
    }

    @SuppressWarnings("unchecked")
    static NativeContainerPresentationController<ClientPacketListener, AbstractContainerMenu, ?> presentations() throws ReflectiveOperationException {
        return (NativeContainerPresentationController<ClientPacketListener, AbstractContainerMenu, ?>)
                field(BedrockNativeContainers.class, "PRESENTATIONS").get(null);
    }

    static void attach(final Screen screen, final Minecraft client) throws ReflectiveOperationException {
        field(Screen.class, "minecraft").set(screen, client);
    }

    static void position(final Slot slot, final int x, final int y) throws ReflectiveOperationException {
        field(Slot.class, "x").setInt(slot, x);
        field(Slot.class, "y").setInt(slot, y);
    }

    @SuppressWarnings("unchecked")
    static List<NativeUiPresentation.Draw> draws(final BedrockNativeContainerScreen screen) throws ReflectiveOperationException {
        return (List<NativeUiPresentation.Draw>) field(BedrockNativeContainerScreen.class, "draws").get(screen);
    }

    static NativeContainerInput input(final BedrockNativeContainerScreen screen) throws ReflectiveOperationException {
        return (NativeContainerInput) field(BedrockNativeContainerScreen.class, "nativeInput").get(screen);
    }

    static NativeInventorySourceState tooltipSources(final BedrockNativeContainerScreen screen) throws ReflectiveOperationException {
        return (NativeInventorySourceState) field(BedrockNativeContainerScreen.class, "tooltipSources").get(screen);
    }

    private static Field field(final Class<?> owner, final String name) throws NoSuchFieldException {
        final Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

}
