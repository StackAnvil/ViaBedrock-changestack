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

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.component.DataComponentMap;
import net.pistonmaster.stackanvil.jsonui.NativeUiHold;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Item;
import net.raphimc.viabedrock.api.model.NativeCookingHoldAction;
import net.raphimc.viabedrock.api.model.NativeCookingHoldResult;
import net.raphimc.viabedrock.api.resourcepack.ui.CookingUi;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class NativeCookingHoldTest {

    @BeforeAll
    static void bootstrap() throws Exception {
        NativeCookingPresentationTest.bootstrap();
        for (final var item : new Item[]{Items.COBBLESTONE, Items.DIAMOND}) {
            if (!item.builtInRegistryHolder().areComponentsBound()) {
                item.builtInRegistryHolder().bindComponents(DataComponentMap.EMPTY);
            }
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void completionPreservesTheLastDisplayedQuantityAndItsSourceAcrossReplies(final boolean reset) {
        final var f = new Fixture();
        f.pickup();
        f.update(2);
        f.frame(300_000_000L, f.item);
        assertTrue(f.sent.isEmpty());
        f.frame(301_000_000L, f.item);
        assertEquals(new CookingUi.QuantitySelection(9, 1), f.hold.quantity());
        final var start = f.sent.getFirst();
        assertEquals(NativeCookingHoldAction.Phase.START, start.phase());
        assertTrue(f.presentation.result(new NativeCookingHoldResult(start, true)));
        f.update(3);
        f.frame(601_000_000L, ItemStack.EMPTY);
        assertEquals(new CookingUi.QuantitySelection(9, 3), f.hold.quantity());
        if (reset) {
            f.hold.reset();
        } else {
            f.hold.pointer(100, 100, false);
        }
        f.hold.flush(f.presentation, ItemStack.EMPTY, f.sent::add);
        assertEquals(2, f.sent.size());
        final var complete = f.sent.getLast();
        assertEquals(NativeCookingHoldAction.Phase.COMPLETE, complete.phase());
        assertEquals(3, complete.quantity());
        assertEquals(start.source(), complete.source());
        assertEquals(6, f.hold.preview(30, ItemStack.EMPTY).getCount());
        assertEquals(3, f.hold.cursor(ItemStack.EMPTY).getCount());
        assertTrue(f.hold.release(0, true));
        f.hold.flush(f.presentation, ItemStack.EMPTY, f.sent::add);
        assertEquals(2, f.sent.size());
        assertTrue(f.presentation.result(new NativeCookingHoldResult(complete, true)));
        f.update(4);
        f.frame(901_000_000L, f.item.copyWithCount(3));
        assertFalse(f.hold.busy());
        assertFalse(f.hold.previewsCursor());
    }

    @Test
    void aLatePickupFrameQueuesBothHoldPhasesWithoutRestartingTheQuantityClock() {
        final var f = new Fixture();
        f.pickup();
        f.frame(301_000_000L, f.item);
        f.frame(601_000_000L, f.item);
        assertTrue(f.sent.isEmpty());
        f.clock.set(901_000_000L);
        assertTrue(f.hold.release(0, true));
        f.update(2);
        f.hold.flush(f.presentation, f.item, f.sent::add);
        assertEquals(2, f.sent.size());
        assertEquals(3, f.sent.getLast().quantity());
        assertEquals(f.sent.getFirst().source(), f.sent.getLast().source());
        assertTrue(f.presentation.result(new NativeCookingHoldResult(f.sent.getFirst(), false)));
        assertTrue(f.presentation.result(new NativeCookingHoldResult(f.sent.getLast(), false)));
        f.frame(902_000_000L, f.item);
        assertFalse(f.hold.busy());
        assertSame(f.item, f.hold.cursor(f.item));
    }

    @Test
    void shortPickupAndWithdrawnCapabilityNeverStartTheReturnRequest() {
        final var f = new Fixture();
        f.pickup();
        f.frame(100_000_000L, f.item);
        assertTrue(f.hold.release(0, true));
        assertFalse(f.hold.busy());
        assertTrue(f.sent.isEmpty());
        f.pickup();
        f.presentation.holdCapability(false);
        f.frame(500_000_000L, f.item);
        assertFalse(f.hold.busy());
        assertTrue(f.sent.isEmpty());
    }

    @Test
    void aCorrectedInitialPickupCannotHideTheAuthoritativeCursorBehindThePreview() {
        final var f = new Fixture();
        f.pickup();
        f.frame(301_000_000L, f.item);
        f.update(2);
        final var corrected = new ItemStack(Items.DIAMOND, 2);
        f.frame(302_000_000L, corrected);
        assertFalse(f.hold.busy());
        assertSame(corrected, f.hold.cursor(corrected));
        assertTrue(f.sent.isEmpty());
    }

    @Test
    void nativeCountdownUsesFrameTimeStrictExpiryAndAxisDisplacement() {
        final var view = new NativeUiHold(0);
        view.result(2, 10, 20);
        assertNull(view.frame(300_000_000L, 10, 20));
        assertFalse(view.frame(301_000_000L, 15, 15).moved());
        assertTrue(view.frame(302_000_000L, 15.00001F, 20).moved());
        view.result(2 | 4, 10, 20);
        assertNull(view.frame(700_000_000L, 10, 20));
        view.result(2 | 8, 10, 20);
        assertNull(view.frame(1_100_000_000L, 10, 20));
    }

    private static final class Fixture {
        final AtomicLong clock = new AtomicLong();
        final ItemStack item = new ItemStack(Items.COBBLESTONE, 9);
        final ArrayList<NativeCookingHoldAction> sent = new ArrayList<>();
        final NativeCookingHold hold = new NativeCookingHold(0);
        final NativeCookingPresentation presentation;

        Fixture() {
            final var first = NativeCookingPresentationTest.message(CookingUi.Family.FURNACE, 1);
            this.presentation = new NativeCookingPresentation(first, recipes(first.recipeItems().keySet()), this.clock::get);
            this.presentation.holdCapability(true);
        }

        private static Map<Integer, ItemStack> recipes(final Set<Integer> ids) {
            return ids.stream().collect(Collectors.toMap(id -> id, _ -> new ItemStack(Items.IRON_INGOT)));
        }

        void pickup() {
            this.hold.pickup(0, 30, this.item, this.presentation.message().updateSequence(), this.clock.get(), 10, 20);
        }

        void frame(final long now, final ItemStack cursor) {
            this.clock.set(now);
            this.hold.frame(now, true, cursor, this.presentation, this.sent::add);
        }

        void update(final long update) {
            final var next = NativeCookingPresentationTest.message(CookingUi.Family.FURNACE, update);
            assertTrue(this.presentation.update(next, recipes(next.recipeItems().keySet())));
        }
    }

}
