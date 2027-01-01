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
package net.minecraft.world.item;

import com.viaversion.viafabricplus.bedrock.creative.BedrockCreativeCatalog;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.CreativeModeTab.TabVisibility;
import net.raphimc.viabedrock.protocol.model.CreativeCatalog;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

final class BedrockCreativeTabTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void skipsUnreadableAndEmptyEntriesWithoutLosingTheRestOfTheTab() {
        final var unreadable = mock(CreativeCatalog.Entry.class);
        final var empty = mock(CreativeCatalog.Entry.class);
        final var valid = mock(CreativeCatalog.Entry.class);
        when(unreadable.netId()).thenReturn(1);
        when(empty.netId()).thenReturn(2);
        when(valid.netId()).thenReturn(3);
        final var tab = new BedrockCreativeTab(Map.of(7, List.of(unreadable, empty, valid)));
        final var item = mock(ItemStack.class);
        final List<ItemStack> shown = new ArrayList<>();
        final CreativeModeTab.Output output = (stack, _) -> shown.add(stack);

        try (var catalog = mockStatic(BedrockCreativeCatalog.class)) {
            catalog.when(() -> BedrockCreativeCatalog.toNative(unreadable)).thenThrow(new IllegalArgumentException());
            catalog.when(() -> BedrockCreativeCatalog.toNative(empty)).thenReturn(ItemStack.EMPTY);
            catalog.when(() -> BedrockCreativeCatalog.toNative(valid)).thenReturn(item);
            tab.accept(output, 7, TabVisibility.PARENT_AND_SEARCH_TABS);
        }

        assertEquals(List.of(item), shown);
    }

    @Test
    void categoryBooksAlsoReachSearchExactlyOnce() {
        final var book = mock(CreativeCatalog.Entry.class);
        final var tab = new BedrockCreativeTab(Map.of(7, List.of(book)));
        final List<TabVisibility> shown = new ArrayList<>();
        final CreativeModeTab.Output output = (_, visibility) -> shown.add(visibility);

        try (var catalog = mockStatic(BedrockCreativeCatalog.class)) {
            catalog.when(() -> BedrockCreativeCatalog.toNative(book)).thenReturn(mock(ItemStack.class));
            tab.accept(output, 7, TabVisibility.PARENT_TAB_ONLY);
            tab.accept(output, 7, TabVisibility.PARENT_AND_SEARCH_TABS);
            tab.accept(output, 7, TabVisibility.SEARCH_TAB_ONLY);
        }

        assertEquals(List.of(TabVisibility.PARENT_TAB_ONLY, TabVisibility.SEARCH_TAB_ONLY), shown);
    }

}
