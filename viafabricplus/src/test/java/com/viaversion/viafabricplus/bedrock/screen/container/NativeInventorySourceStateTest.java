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
import java.util.List;
import net.pistonmaster.stackanvil.jsonui.NativeUiInput;
import java.util.stream.IntStream;
import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.raphimc.viabedrock.api.model.NativeBundleTooltipData;
import net.raphimc.viabedrock.api.model.NativeItemStorageData;
import net.raphimc.viabedrock.api.resourcepack.ui.BundleTooltipLayout;
import net.raphimc.viabedrock.api.resourcepack.ui.BundleTooltipUi;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

final class NativeInventorySourceStateTest {

    private static final Source INVENTORY = new Source("inventory_items", 4);
    private static final Source HOTBAR = new Source("hotbar_items", 2);

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        if (!Items.IRON_INGOT.builtInRegistryHolder().areComponentsBound()) {
            Items.IRON_INGOT.builtInRegistryHolder().bindComponents(DataComponentMap.EMPTY);
        }
    }

    @Test
    void restoresThePendingSourceWithoutReplacingItWithTheCarriedItemOrSecondaryContext() {
        final var state = new NativeInventorySourceState();
        assertEquals(NativeInventorySourceState.CURSOR, state.selected(true));
        state.primary(INVENTORY);
        state.savePrimary();
        state.primary(HOTBAR);
        state.secondary(new Source("container_items", 7), true);
        assertEquals(HOTBAR, state.selected(true));
        assertEquals(new Source("container_items", 7), state.selected(false));
        state.restorePrimary();
        assertEquals(INVENTORY, state.selected(true));
        state.secondary(new Source("container_items", 7), false);
        assertEquals(NativeInventorySourceState.CURSOR, state.selected(false));
        state.primary(new Source("inventory_items", -1));
        assertEquals(NativeInventorySourceState.CURSOR, state.selected(true));
        // The native getter uses -1 as its sentinel, not a signed nonnegative test.
        state.primary(new Source("inventory_items", -2));
        assertEquals(new Source("inventory_items", -2), state.selected(true));
    }

    @Test
    void refreshesTheHoveredBundleAndClearsItOnlyWhenItsEquivalentSourceLeaves() {
        final var state = new NativeInventorySourceState();
        state.hover(INVENTORY, true);
        assertEquals("Inventory bundle", view(state).contents().primaryName());
        state.leave(HOTBAR);
        assertEquals(2, view(state).mode());
        state.leave(new Source("combined_hotbar_and_inventory_items", 13));
        assertEquals(0, view(state).mode());
        assertEquals(NativeInventorySourceState.NONE, state.hover());
        assertEquals(NativeInventorySourceState.CURSOR, state.selected(true));
        state.hover(new Source("combined_hotbar_and_inventory_items", 13), true);
        state.leave(INVENTORY);
        assertEquals(0, view(state).mode());

        state.hover(HOTBAR, true);
        state.leave(new Source("combined_hotbar_and_inventory_items", 9));
        assertEquals(2, view(state).mode());
        state.leave(new Source("combined_hotbar_and_inventory_items", 2));
        assertEquals(0, view(state).mode());
        state.hover(new Source("hotbar_items", 9), true);
        state.leave(new Source("combined_hotbar_and_inventory_items", 9));
        assertEquals(2, view(state).mode());
        state.hover(INVENTORY, true);
        assertThrows(IllegalArgumentException.class, () -> state.view(_ -> null, false));
        assertEquals(INVENTORY, state.bundle());
        assertEquals("Replacement bundle", state.view(_ -> snapshot("Replacement bundle", 5), false).contents().primaryName());
        state.hover(new Source("recipe_items", 0), false);
        assertEquals(0, view(state).mode());
        final long revision = state.revision();
        state.hover(new Source("recipe_items", 1), false);
        assertEquals(revision, state.revision(), "Inactive hover must not rebuild the bundle scene");
    }

    @Test
    void desktopUpdatesRestoreStationarySourcesWithoutDiscardingTheIndependentPrimary() {
        for (final int mode : new int[]{1, 3}) {
            final var state = new NativeInventorySourceState();
            state.inputMode(mode);
            state.primary(HOTBAR);
            state.hover(INVENTORY, true);
            final long stable = state.revision();
            assertFalse(state.refresh(INVENTORY::equals));
            assertEquals(stable, state.revision(), "Unchanged hover must not rebuild each frame");
            assertTrue(state.refresh(_ -> false));
            assertEquals(0, state.mode());
            assertEquals(NativeInventorySourceState.NONE, state.bundle());
            assertEquals(INVENTORY, state.hover());
            assertEquals(HOTBAR, state.selected(true));
            assertFalse(state.refresh(_ -> false));
            assertTrue(state.refresh(INVENTORY::equals));
            assertEquals(2, state.mode());
            assertEquals(INVENTORY, state.bundle());
            assertEquals(HOTBAR, state.selected(true));
            final long restored = state.revision();
            assertFalse(state.refresh(INVENTORY::equals));
            assertEquals(restored, state.revision());
            state.leave(INVENTORY);
            assertFalse(state.refresh(INVENTORY::equals));
            assertEquals(0, state.mode(), "A real pointer leave must prevent later restoration");
        }
    }

    @Test
    void layoutChangePreventsTheStaleHoverFromRestoringTheBundleAndKeepsTheSelectedSource() {
        final var state = new NativeInventorySourceState();
        state.primary(HOTBAR);
        state.hover(INVENTORY, true);
        assertEquals("Inventory bundle", view(state).contents().primaryName());
        assertTrue(state.refresh(_ -> false));
        assertEquals(0, view(state).mode());
        assertTrue(state.clearHover());
        assertFalse(state.refresh(INVENTORY::equals));
        assertEquals(0, view(state).mode(), "A layout reset must prevent stationary hover restoration");
        assertEquals(HOTBAR, state.selected(true));
        assertFalse(state.clearHover());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void ordinaryHoverExitControlsWhetherTheLaterItemUpdateCanOpenItsBundle(final boolean matchingExit) {
        final var state = new NativeInventorySourceState();
        state.primary(HOTBAR);
        state.hover(INVENTORY, false);
        state.leave(matchingExit ? INVENTORY : new Source("inventory_items", 5));

        assertEquals(!matchingExit, state.refresh(INVENTORY::equals));
        assertEquals(matchingExit ? 0 : 2, view(state).mode(),
                "An item update cannot restore a tooltip after its ordinary slot hover ended");
        assertEquals(HOTBAR, state.selected(true));
    }

    @Test
    void touchUpdatesClearMissingRetainedBundlesWithoutOpeningOneFromTheHoverSource() {
        final var state = new NativeInventorySourceState();
        state.inputMode(2);
        state.hover(INVENTORY, true);
        state.bundleOpened(HOTBAR);
        state.primary(INVENTORY);
        assertTrue(state.refresh(INVENTORY::equals));
        assertEquals(0, state.mode());
        assertEquals(INVENTORY, state.hover());
        assertEquals(INVENTORY, state.selected(true));
        assertFalse(state.refresh(_ -> true));
        assertEquals(0, state.mode());
    }

    @Test
    void matchingPrimaryHoverAndTouchHoverRetainTheExistingBundleSource() {
        final var state = new NativeInventorySourceState();
        state.bundleOpened(INVENTORY);
        state.primary(HOTBAR);
        state.hover(HOTBAR, true);
        assertEquals(INVENTORY, state.bundle());
        assertEquals(NativeInventorySourceState.NONE, state.hover());
        state.inputMode(2);
        state.hover(new Source("container_items", 7), true);
        assertEquals(new Source("container_items", 7), state.hover());
        assertEquals("Inventory bundle", view(state).contents().primaryName());
        state.leave(new Source("container_items", 7));
        assertEquals(1, view(state).mode());
        assertEquals(NativeInventorySourceState.NONE, state.hover());
        assertEquals(HOTBAR, state.primary());
        assertTrue(state.hide());
        assertTrue(view(state).hidden());
        state.inputMode(1);
        assertFalse(state.hide());
        assertTrue(view(state).hidden());
    }

    @Test
    void directionalBundleInputStopsAtRowEdgesWhileSequentialInputWrapsAcrossThem() {
        final var state = new NativeInventorySourceState();
        final var contents = snapshot("Inventory bundle", 10);
        final var layout = BundleTooltipLayout.resolve(contents.contents());
        state.hover(INVENTORY, true);
        for (final var step : List.of(new Object[]{"scroll_right", 2}, new Object[]{"scroll_left", 2},
                new Object[]{"scroll_down", 6}, new Object[]{"scroll_left", 5}, new Object[]{"scroll_left", 4},
                new Object[]{"scroll_left", 4}, new Object[]{"inventory_left", 3}, new Object[]{"scroll_right", 3},
                new Object[]{"inventory_left", 2}, new Object[]{"inventory_left", 11}, new Object[]{"scroll_down", 11},
                new Object[]{"scroll_up", 7}, new Object[]{"inventory_right", 8}, new Object[]{"scroll_right", 9})) {
            assertTrue(state.navigate(NativeUiInput.symbol("button." + step[0]), true, layout));
            assertEquals(step[1], state.view(_ -> contents, false).selectedCell(), step[0].toString());
        }
        assertEquals(9, state.selectedCell(INVENTORY));
        assertEquals(9, state.selectedCell(new Source("combined_hotbar_and_inventory_items", 13)));
        assertEquals(-1, state.selectedCell(HOTBAR), "Another source cannot use this bundle's selected cell");
        state.leave(INVENTORY);
        assertEquals(-1, state.selectedCell(INVENTORY));
    }

    @Test
    void sequentialInputRequiresAnEmptySelectedSourceAndExcludesTheHiddenItemsLabel() {
        final var state = new NativeInventorySourceState();
        final var contents = snapshot("Inventory bundle", 13);
        final var layout = BundleTooltipLayout.resolve(contents.contents());
        assertTrue(state.navigate(NativeUiInput.symbol("button.inventory_right"), true, null),
                "An inactive desktop bundle callback still consumes sequential input");
        assertFalse(state.navigate(NativeUiInput.symbol("button.scroll_right"), true, null));
        state.hover(INVENTORY, true);
        assertFalse(state.navigate(NativeUiInput.symbol("button.inventory_left"), false, layout));
        assertNull(state.view(_ -> contents, false).selectedCell());
        assertTrue(state.navigate(NativeUiInput.symbol("button.inventory_right"), true, layout));
        assertEquals(3, state.selectedCell(INVENTORY));
        assertEquals(12, layout.sourceSlots().get(state.selectedCell(INVENTORY)));
        assertTrue(state.navigate(NativeUiInput.symbol("button.inventory_left"), true, layout));
        assertEquals(10, state.selectedCell(INVENTORY));
        assertEquals(5, layout.sourceSlots().get(state.selectedCell(INVENTORY)));
        state.inputMode(3);
        assertFalse(state.navigate(NativeUiInput.symbol("button.inventory_right"), true, layout));
        assertEquals(10, state.selectedCell(INVENTORY));
        assertTrue(state.navigate(NativeUiInput.symbol("button.scroll_up"), false, layout));
        assertEquals(6, state.selectedCell(INVENTORY), "Directional callbacks have a separate input-mode gate");
        state.inputMode(1);
        assertTrue(state.navigate(NativeUiInput.symbol("button.inventory_left"), true, layout));
        assertEquals(5, state.selectedCell(INVENTORY));
        state.hover(HOTBAR, true);
        assertEquals(-1, state.selectedCell(INVENTORY));
        assertEquals(-1, state.selectedCell(HOTBAR));
    }

    @Test
    void selectingThePhysicalCellHidesTheTooltipAndRepeatedSelectionClearsItWithoutMovingItems() {
        final var state = new NativeInventorySourceState();
        state.bundleOpened(INVENTORY);
        final var contents = snapshot("Inventory bundle", 5);
        final var layout = BundleTooltipLayout.resolve(contents.contents());
        assertEquals(4, state.selectCell(3, layout, slot -> "Native child " + slot));
        final var selected = state.view(_ -> contents, false);
        assertEquals(3, selected.selectedCell());
        assertTrue(selected.hidden());
        assertEquals("child 4", selected.items().get(4).primaryName());
        assertEquals(1, contents.item(4).getCount());
        assertEquals(-1, state.selectCell(3, layout, slot -> "Native child " + slot));
        assertNull(state.view(_ -> contents, false).selectedCell());
        assertEquals(1, contents.item(4).getCount());

        state.selectCell(1, layout, slot -> "Native child " + slot);
        assertEquals(1, state.view(_ -> contents, false).selectedCell());
        assertEquals(-1, layout.sourceSlots().get(1));
        assertEquals(-1, state.selectCell(200, layout, slot -> "Native child " + slot));
        assertEquals(200, state.view(_ -> contents, false).selectedCell());
        final var overflowing = snapshot("Inventory bundle", 13);
        assertEquals(-1, state.selectCell(11, BundleTooltipLayout.resolve(overflowing.contents()), _ -> fail("Overflow has no child details")));
        assertEquals(11, state.view(_ -> overflowing, false).selectedCell());

        state.hover(HOTBAR, true);
        assertEquals(-1, state.selectCell(3, layout, slot -> "Native child " + slot));
        assertEquals(2, view(state).mode());
        assertFalse(view(state).hidden());
        assertNull(view(state).selectedCell());
    }

    @Test
    void cellSelectionCreatesExclusiveDetailsWithoutClearingThemOnDeselectionOrRetiringTheReplacementLate() {
        final var state = new NativeInventorySourceState();
        final var contents = snapshot("Inventory bundle", 5);
        final var layout = BundleTooltipLayout.resolve(contents.contents());
        state.bundleOpened(INVENTORY);
        state.selectCell(3, layout, slot -> "§bNative child " + slot + "\n§7Description");
        final var first = view(state).details().getFirst();
        assertEquals("popup_tip_text", first.name());
        assertEquals("§bNative child 4\n§7Description", first.properties().get("#selected_hover_text").getAsString());
        state.selectCell(3, layout, _ -> fail("Deselection must not format a child"));
        state.selectCell(1, layout, _ -> fail("Padding has no child"));
        assertEquals(List.of(first), view(state).details());
        state.selectCell(4, layout, slot -> "Other native child " + slot);
        final var second = view(state).details().getFirst();
        assertNotEquals(first.id(), second.id());
        assertEquals("Other native child 3", second.properties().get("#selected_hover_text").getAsString());
        final long revision = state.revision();
        assertFalse(state.retireDetails(first.id()));
        assertEquals(revision, state.revision());
        state.hover(HOTBAR, true);
        state.leave(HOTBAR);
        assertEquals(0, view(state).mode());
        assertEquals(List.of(second), view(state).details(), "Source lifetime does not cancel an independently fading popup");
        assertTrue(state.retireDetails(second.id()));
        assertTrue(view(state).details().isEmpty());
    }

    @Test
    void touchArrowHoverExpiresAtSixSecondsAndRepeatedPressedPhasesDoNotRestartIt() {
        final var state = new NativeInventorySourceState();
        state.inputMode(2);
        state.arrowInput(arrow(2, 1, false), 10_000_000_000L);
        assertTrue(view(state).persistentHoverText(), "Raw down reaches the callback even without activation");
        final long shown = state.revision();
        state.arrowInput(arrow(1, 1, true), 15_000_000_000L);
        state.arrowInput(arrow(1, 0, true), 15_100_000_000L);
        state.frame(15_999_999_900L);
        assertTrue(view(state).persistentHoverText());
        assertEquals(shown, state.revision(), "An unchanged frame must not rebuild the scene");
        state.frame(16_000_000_000L);
        assertFalse(view(state).persistentHoverText());
        final long expired = state.revision();
        state.frame(16_000_000_100L);
        assertEquals(expired, state.revision());
        state.arrowInput(arrow(0, 1, true), 17_000_000_000L);
        state.frame(22_999_999_900L);
        assertTrue(view(state).persistentHoverText(), "A new down starts its own lifetime");
        state.frame(23_000_000_000L);
        assertFalse(view(state).persistentHoverText());
    }

    @Test
    void inputModeChangesClearPersistentHoverAndDesktopArrowInputCannotRestoreIt() {
        final var state = new NativeInventorySourceState();
        for (final int mode : new int[]{1, 3}) {
            state.inputMode(2);
            state.arrowInput(arrow(0, 2, true), 0);
            state.arrowInput(arrow(1, 0, true), 0);
            assertFalse(view(state).persistentHoverText());
            state.arrowInput(arrow(0, 1, true), 1);
            state.inputMode(2);
            assertTrue(view(state).persistentHoverText(), "An unchanged mode must preserve the native flag");
            state.inputMode(mode);
            assertFalse(view(state).persistentHoverText());
            state.arrowInput(arrow(0, 1, true), 2);
            state.frame(3);
            assertFalse(view(state).persistentHoverText());
        }
    }

    @Test
    void sourcePrePressRetiresPersistentTextButAbsentContextsPreserveItsLifetime() {
        final var state = new NativeInventorySourceState();
        state.inputMode(2);
        state.arrowInput(arrow(0, 1, true), 10);
        final long shown = state.revision();
        state.prePress(new Source("", 4));
        state.prePress(new Source("inventory_items", -1));
        assertTrue(view(state).persistentHoverText());
        assertEquals(shown, state.revision());
        state.prePress(INVENTORY);
        assertFalse(view(state).persistentHoverText());
        final long reset = state.revision();
        state.prePress(INVENTORY);
        state.frame(6_000_000_010L);
        assertEquals(reset, state.revision());
    }

    private static NativeUiInput.ButtonEvent arrow(final int previous, final int phase, final boolean transition) {
        return new NativeUiInput.ButtonEvent(0, NativeUiInput.symbol("button.arrow_key"), previous, phase, transition, 0,
                NativeUiInput.Scope.VIEW, false, false);
    }

    private static BundleTooltipUi.View view(final NativeInventorySourceState state) {
        return state.view(source -> snapshot(source.equals(INVENTORY) ? "Inventory bundle" : "Hotbar bundle", 5), false);
    }

    private static NativeInventoryItemPresentation.BundleTooltip snapshot(final String name, final int size) {
        final List<Integer> counts = IntStream.range(0, size).mapToObj(_ -> 1).toList();
        final var contents = new NativeBundleTooltipData(42, 12, counts, name, "Empty");
        return new NativeInventoryItemPresentation.BundleTooltip(contents, new NativeItemStorageData(4, size, 64),
            IntStream.range(0, size).mapToObj(slot -> "child " + slot).toList(),
            IntStream.range(0, size).mapToObj(_ -> new ItemStack(Items.IRON_INGOT)).toList());
    }

}
