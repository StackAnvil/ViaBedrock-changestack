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

import com.viaversion.viafabricplus.bedrock.screen.container.NativeInventorySourceState.Source;
import net.pistonmaster.stackanvil.jsonui.NativeUiInput;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.raphimc.viabedrock.api.model.NativeCookingSourceAction;
import net.raphimc.viabedrock.api.model.NativeCookingSourceResult;
import net.raphimc.viabedrock.api.resourcepack.ui.CookingUi;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

final class NativeCookingSourceInputTest {

    private static final Source SOURCE = new Source("furnace_ingredient_items", 0);
    private static final Source FIRST = new Source("hotbar_items", 6);
    private static final Source SECOND = new Source("hotbar_items", 7);
    private static final Source THIRD = new Source("hotbar_items", 8);

    @BeforeAll
    static void bootstrap() throws Exception {
        NativeCookingPresentationTest.bootstrap();
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2})
    void sourceSelectionLeavesItemsInPlaceAndDrawingStartsWithTheTwoRetainedDestinations(final int previous) throws Exception {
        final var fixture = new Fixture();
        fixture.select();
        assertEquals(SOURCE, fixture.sources.primary());
        assertTrue(fixture.commands.isEmpty());
        fixture.shape(FIRST);
        assertTrue(fixture.commands.isEmpty(), "The first destination only establishes drawing history");
        fixture.shape(SECOND);
        fixture.shape(THIRD);
        fixture.shape(SECOND);
        final var start = fixture.commands.getFirst();
        assertEquals(NativeCookingSourceAction.Kind.DRAW, start.kind());
        assertEquals(0, start.sourceSlot());
        assertEquals(4, start.destinationSlot());
        assertEquals(9, start.quantity());
        assertEquals(List.of(new Click(5, 1), new Click(6, 1), new Click(5, 1)), fixture.clicks);
        assertTrue(fixture.presentation.sourcePending());
        assertFalse(fixture.presentation.source(0, 6, 1, NativeCookingSourceAction.Kind.TAP,
                _ -> fail("Drawing must keep its action owner while admission waits")));
        assertTrue(fixture.input.event(button("container_take_half_place_one", previous, 0), THIRD, true));
        assertEquals(List.of(new Click(5, 1), new Click(6, 1), new Click(5, 1), new Click(-999, 2)), fixture.clicks);
        assertEquals(NativeInventorySourceState.NONE, fixture.sources.primary());
        assertTrue(fixture.presentation.sourcePending(), "Physical completion must still wait for its original command reply");
        assertTrue(fixture.presentation.result(new NativeCookingSourceResult(start, true, true)));
        assertTrue(fixture.presentation.idle());
        assertFalse(fixture.input.finish(), "A second release cannot send another completion");
    }

    @Test
    void arrowHoldPreservesTheLatestDestinationAndOnlyItsMatchingReleaseUnblocksEntry() throws Exception {
        final var fixture = new Fixture();
        fixture.select();
        fixture.input.control(button("arrow_key", 2, 1));
        fixture.shape(FIRST);
        fixture.input.control(button("arrow_key", 2, 0));
        fixture.shape(SECOND);
        assertTrue(fixture.commands.isEmpty());
        fixture.input.control(button("arrow_key", 1, 0));
        fixture.shape(THIRD);
        assertEquals(5, fixture.commands.getFirst().destinationSlot());
        assertEquals(List.of(new Click(6, 1)), fixture.clicks);
        fixture.input.control(button("arrow_key", 0, 1));
        fixture.shape(FIRST);
        assertEquals(List.of(new Click(6, 1), new Click(4, 1)), fixture.clicks,
                "Arrow input blocks entry, not visits in an already admitted drawing operation");
    }

    @Test
    void scrollbarAndCursorDropShareOneShapeBlockerAndAnOrdinaryPrePressClearsIt() throws Exception {
        final var fixture = new Fixture();
        fixture.input.control(button("scrollbar_touch", 0, 1));
        fixture.shape(SOURCE);
        fixture.input.event(button("container_take_all_place_all", 1, 0), SOURCE, true);
        assertEquals(NativeInventorySourceState.NONE, fixture.sources.primary());
        fixture.input.control(button("cursor_drop_all", 0, 1));
        fixture.input.control(button("scrollbar_touch", 1, 0));
        fixture.shape(SOURCE);
        fixture.input.event(button("container_take_all_place_all", 1, 0), SOURCE, true);
        assertEquals(SOURCE, fixture.sources.primary(), "Either registered up callback clears the shared native flag");
        fixture.input.finish();
        fixture.input.control(button("scrollbar_touch", 0, 1));
        fixture.select();
        assertEquals(SOURCE, fixture.sources.primary(), "A valid ordinary press resets the blocker before source selection");
    }

    @Test
    void selectedSourceTapsUseTheSameSnapshotOwnerAndDoNotMoveAnythingOnPress() throws Exception {
        for (final boolean one : new boolean[]{false, true}) {
            final var fixture = new Fixture();
            fixture.select();
            final String target = one ? "container_take_half_place_one" : "container_take_all_place_all";
            assertTrue(fixture.input.event(button(target, 2, 1), FIRST, true));
            assertTrue(fixture.commands.isEmpty());
            assertTrue(fixture.input.event(button(target, 1, 0), FIRST, true));
            final var tap = fixture.commands.getFirst();
            assertEquals(NativeCookingSourceAction.Kind.TAP, tap.kind());
            assertEquals(one ? 1 : 9, tap.quantity());
            assertEquals(NativeInventorySourceState.NONE, fixture.sources.primary());
            assertTrue(fixture.clicks.isEmpty(), "A tap uses the typed transfer owner without cursor quick-craft input");
            fixture.shape(SECOND);
            assertEquals(1, fixture.commands.size(), "A pending tap must not admit another source operation");
        }
    }

    @Test
    void tappingTheOriginalSourceClearsSelectionWithoutAnInventoryCommand() throws Exception {
        final var fixture = new Fixture();
        fixture.select();
        fixture.input.event(button("container_take_all_place_all", 0, 1), SOURCE, true);
        fixture.input.event(button("container_take_all_place_all", 1, 0), SOURCE, true);
        assertEquals(NativeInventorySourceState.NONE, fixture.sources.primary());
        assertTrue(fixture.commands.isEmpty());
        assertTrue(fixture.clicks.isEmpty());
    }

    @Test
    void rejectedDrawingCannotConsumeNewVisitsOrReviveItsSelectedSource() throws Exception {
        final var fixture = new Fixture();
        fixture.select();
        fixture.shape(FIRST);
        fixture.shape(SECOND);
        assertTrue(fixture.presentation.result(new NativeCookingSourceResult(fixture.commands.getFirst(), false, true)));
        fixture.input.frame();
        assertEquals(NativeInventorySourceState.NONE, fixture.sources.primary());
        fixture.shape(THIRD);
        assertEquals(1, fixture.commands.size());
        assertEquals(List.of(new Click(5, 1)), fixture.clicks);
    }

    @Test
    void sourceSelectionUsesTheReleasedCellEvenWhenItIsEmptyAndCanThenSelectAnotherSource() throws Exception {
        final var fixture = new Fixture();
        assertTrue(fixture.input.event(button("container_take_all_place_all", 2, 1), SOURCE, true));
        assertTrue(fixture.input.event(button("container_take_all_place_all", 1, 0), FIRST, true));
        assertEquals(FIRST, fixture.sources.primary());
        assertTrue(fixture.commands.isEmpty());
        fixture.select();
        assertEquals(SOURCE, fixture.sources.primary());
    }

    @Test
    void initialSecondaryInputPicksUpHalfOnlyOnReleaseUnlessShapeAlreadyAdmittedSelection() throws Exception {
        for (final boolean shape : new boolean[]{false, true}) {
            final var fixture = new Fixture();
            if (shape) {
                fixture.shape(SOURCE);
            }
            assertTrue(fixture.input.event(button("container_take_half_place_one", 2, 1), SOURCE, true));
            assertTrue(fixture.pickups.isEmpty());
            assertTrue(fixture.commands.isEmpty());
            assertTrue(fixture.input.event(button("container_take_half_place_one", 1, 0), SOURCE, true));
            assertEquals(shape ? List.of() : List.of(new Click(0, 1)), fixture.pickups);
            assertEquals(shape ? SOURCE : NativeInventorySourceState.NONE, fixture.sources.primary());
            assertTrue(fixture.commands.isEmpty());
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void touchQuantityReleaseRetainsThePointerSelectedBudgetForTheNextTransfer(final boolean drawing) throws Exception {
        final var fixture = new Fixture();
        fixture.shape(SOURCE);
        fixture.input.event(button("container_take_all_place_all", 2, 1), SOURCE, true);
        fixture.input.frame(0, 100, 100, 1, true);
        fixture.input.frame(525_000_000L, 100, 100, 1, true);
        assertEquals(NativeInventorySourceState.NONE, fixture.sources.primary(), "Entry is strictly after the native option threshold");
        fixture.input.frame(526_000_000L, 100, 100, 1, true);
        fixture.input.frame(600_000_000L, 84, 100, 1, true);
        assertTrue(fixture.input.event(button("container_take_all_place_all", 1, 0), SOURCE, true));
        fixture.input.frame(700_000_000L, 132, 100, 1, false);
        assertEquals(SOURCE, fixture.sources.primary());
        assertTrue(fixture.commands.isEmpty(), "Quantity selection and release leave the real items in their source");
        assertTrue(fixture.pickups.isEmpty());
        if (drawing) {
            fixture.shape(FIRST);
            fixture.shape(SECOND);
        } else {
            fixture.input.event(button("container_take_all_place_all", 2, 1), FIRST, true);
            fixture.input.event(button("container_take_all_place_all", 1, 0), FIRST, true);
        }
        final var action = fixture.commands.getFirst();
        assertEquals(drawing ? NativeCookingSourceAction.Kind.DRAW : NativeCookingSourceAction.Kind.TAP, action.kind());
        assertEquals(2, action.quantity(), "Native single-precision sine and truncation select two of nine at minus sixteen pixels");
        assertEquals(0, action.sourceSlot());
        assertEquals(4, action.destinationSlot());
        assertTrue(fixture.presentation.sourcePending());
    }

    @Test
    void closingRetiresTouchQuantityWithoutMovingItemsOrReusingItsBudget() throws Exception {
        final var fixture = new Fixture();
        fixture.select();
        fixture.input.event(button("container_take_all_place_all", 2, 1), SOURCE, true);
        fixture.input.frame(0, 200, 200, 2, true);
        fixture.input.frame(526_000_000L, 200, 200, 2, true);
        fixture.input.frame(600_000_000L, 232, 200, 2, true);
        fixture.input.event(button("container_take_all_place_all", 1, 0), SOURCE, true);
        assertTrue(fixture.input.finish());
        assertTrue(fixture.commands.isEmpty());
        assertTrue(fixture.pickups.isEmpty());
        fixture.select();
        fixture.input.event(button("container_take_all_place_all", 2, 1), FIRST, true);
        fixture.input.event(button("container_take_all_place_all", 1, 0), FIRST, true);
        assertEquals(9, fixture.commands.getFirst().quantity(), "A later opening or completed operation cannot inherit a partial budget");
    }

    private static NativeUiInput.ButtonEvent button(final String target, final int previous, final int phase) {
        return new NativeUiInput.ButtonEvent(0, NativeUiInput.symbol("button." + target), previous, phase, false, 2,
                NativeUiInput.Scope.VIEW, false, false);
    }

    private record Click(int slot, int button) {
    }

    private static final class Fixture {
        final NativeInventorySourceState sources = new NativeInventorySourceState();
        final NativeCookingPresentation presentation;
        final List<NativeCookingSourceAction> commands = new ArrayList<>();
        final List<Click> clicks = new ArrayList<>();
        final List<Click> pickups = new ArrayList<>();
        final Map<Source, NativeCookingSourceInput.Cell> cells = Map.of(SOURCE, new NativeCookingSourceInput.Cell(0, 9, true),
                FIRST, new NativeCookingSourceInput.Cell(4, 0, false), SECOND, new NativeCookingSourceInput.Cell(5, 0, false),
                THIRD, new NativeCookingSourceInput.Cell(6, 0, false));
        final NativeCookingSourceInput input;

        Fixture() throws Exception {
            final var message = NativeCookingPresentationTest.message(CookingUi.Family.FURNACE, 1);
            this.presentation = new NativeCookingPresentation(message, Map.of(7, new ItemStack(Items.IRON_INGOT)), () -> 0);
            this.sources.inputMode(2);
            this.presentation.sourceCapability(true);
            this.input = new NativeCookingSourceInput(this.sources, this.cells::get, new NativeCookingSourceInput.Transport() {
                @Override
                public boolean available() {
                    return Fixture.this.presentation.idle() && Fixture.this.presentation.sourcesAvailable();
                }

                @Override
                public boolean drawing() {
                    return Fixture.this.presentation.sourceDrawing();
                }

                @Override
                public boolean start(final int source, final int destination, final int quantity, final NativeCookingSourceAction.Kind kind) {
                    return Fixture.this.presentation.source(source, destination, quantity, kind, Fixture.this.commands::add);
                }

                @Override
                public void visit(final int slot) {
                    Fixture.this.clicks.add(new Click(slot, 1));
                }

                @Override
                public void pickup(final int slot, final int button) {
                    Fixture.this.pickups.add(new Click(slot, button));
                }

                @Override
                public void finish() {
                    Fixture.this.clicks.add(new Click(-999, 2));
                    Fixture.this.presentation.finishSourceDrawing();
                }
            });
        }

        void select() {
            assertTrue(this.input.event(button("container_take_all_place_all", 2, 1), SOURCE, true));
            assertTrue(this.input.event(button("container_take_all_place_all", 1, 0), SOURCE, true));
        }

        void shape(final Source source) {
            assertTrue(this.input.event(button("shape_drawing", 2, 1), source, true));
        }
    }

}
