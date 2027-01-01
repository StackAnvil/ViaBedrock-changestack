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

import com.viaversion.viaversion.libs.gson.JsonObject;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.function.Predicate;
import net.raphimc.viabedrock.api.resourcepack.ui.BundleTooltipLayout;
import net.raphimc.viabedrock.api.resourcepack.ui.BundleTooltipUi;
import net.raphimc.viabedrock.api.resourcepack.ui.UiFactoryInstances;
import net.raphimc.viabedrock.api.model.NativeBundleAction;
import net.pistonmaster.stackanvil.jsonui.NativeUiInput;

/** Retained native source contexts, separate from recipe hover and Java menu item ordinals. */
final class NativeInventorySourceState {

    static final Source NONE = new Source("", -1);
    static final Source CURSOR = new Source("cursor_items", 0);
    static final Set<String> NAVIGATION_TARGETS = Set.of("button.scroll_up", "button.scroll_down",
            "button.scroll_left", "button.scroll_right", "button.inventory_left", "button.inventory_right");

    private Source primary = NONE;
    private Source pending = NONE;
    private Source secondary = NONE;
    private boolean secondarySelected;
    private Source hover = NONE;
    private Source bundle = NONE;
    private int mode;
    private int inputMode = 1;
    private boolean hidden;
    private boolean persistentHoverText;
    private long persistentHoverStarted;
    private Integer selectedCell;
    private long revision;
    private final UiFactoryInstances details = new UiFactoryInstances();

    long revision() {
        return this.revision;
    }

    Source primary() {
        return this.primary;
    }

    Source bundle() {
        return this.bundle;
    }

    Source hover() {
        return this.hover;
    }

    int mode() {
        return this.mode;
    }

    static boolean navigation(final int target) {
        return NAVIGATION_TARGETS.stream().anyMatch(name -> NativeUiInput.symbol(name) == target);
    }

    /** Native directional callbacks stop at row edges; sequential callbacks wrap over real cells. */
    boolean navigate(final int target, final boolean selectedSourceEmpty, final BundleTooltipLayout layout) {
        if (!navigation(target)) {
            return false;
        }
        final boolean previous = target == NativeUiInput.symbol("button.inventory_left");
        final boolean next = target == NativeUiInput.symbol("button.inventory_right");
        final boolean sequential = previous || next;
        if (sequential && (this.inputMode == 3 || !selectedSourceEmpty)) {
            return false;
        }
        if (this.mode != 2) {
            return sequential;
        }
        if (layout == null) {
            return false;
        }
        final int columns = layout.columns();
        final int first = (columns - 1) * (layout.visibleCells() + layout.hiddenEntries()) % columns;
        final int last = first + layout.visibleCells() - 1;
        final int cell;
        if (this.selectedCell == null) {
            cell = next || target == NativeUiInput.symbol("button.scroll_right") ? first : last;
        } else if (sequential) {
            final int candidate = this.selectedCell + (previous ? -1 : 1);
            cell = candidate < first || candidate > last ? previous ? last : first : candidate;
        } else {
            final int current = this.selectedCell;
            if (target == NativeUiInput.symbol("button.scroll_up")) {
                cell = current - columns >= first ? current - columns : current;
            } else if (target == NativeUiInput.symbol("button.scroll_down")) {
                cell = current + columns <= last ? current + columns : current;
            } else if (target == NativeUiInput.symbol("button.scroll_left")) {
                cell = current > first && Math.floorDiv(current - 1, columns) == Math.floorDiv(current, columns) ? current - 1 : current;
            } else {
                cell = current < last && Math.floorDiv(current + 1, columns) == Math.floorDiv(current, columns) ? current + 1 : current;
            }
        }
        if (!Objects.equals(this.selectedCell, cell)) {
            this.selectedCell = cell;
            this.revision++;
        }
        return true;
    }

    int selectedCell(final Source source) {
        return this.mode == 2 && this.bundle.equivalent(source) && this.selectedCell != null ? this.selectedCell : -1;
    }

    /** Desktop state1 activation with no retained primary or secondary source. */
    NativeBundleAction.Kind desktopBundleInput(final NativeContainerInput.Event event, final boolean heldStorage,
                                               final boolean heldEmpty, final boolean clickedStorage, final boolean clickedEmpty) {
        final var button = event.button();
        if (button == null || !button.transition() || button.mode() != 1 && button.mode() != 3
                || this.primary.present() || this.secondarySelected || this.mode == 1
                || event.collectionIndex() < 0 || event.collectionIndex() > 255 || event.collection().isEmpty()) {
            return null;
        }
        if (button.target() == NativeUiInput.symbol("button.container_take_all_place_all")
                && (heldStorage && !clickedEmpty || !heldEmpty && clickedStorage)) {
            return NativeBundleAction.Kind.PRIMARY;
        }
        if (button.target() == NativeUiInput.symbol("button.container_take_half_place_one")
                && (heldStorage && clickedEmpty || heldEmpty && clickedStorage && this.mode == 2)) {
            return NativeBundleAction.Kind.SECONDARY;
        }
        return null;
    }

    void inputMode(final int mode) {
        if (this.inputMode != mode) {
            this.inputMode = mode;
            this.persistentHoverText = false;
            this.revision++;
        }
    }

    /** The registered arrow callback uses raw pressed edges, independently of activation. */
    void arrowInput(final NativeUiInput.ButtonEvent input, final long nanos) {
        if (input.target() == NativeUiInput.symbol("button.arrow_key") && input.phase() == 1 && input.previous() != 1
                && this.inputMode == 2) {
            this.persistentHoverText = true;
            this.persistentHoverStarted = nanos;
            this.revision++;
        }
    }

    void frame(final long nanos) {
        if (this.inputMode == 2 && this.persistentHoverText && nanos - this.persistentHoverStarted >= 6_000_000_000L) {
            this.persistentHoverText = false;
            this.revision++;
        }
    }

    /** Native pre-press resets the text before checking item validity or permissions. */
    void prePress(final Source source) {
        if (source.present() && this.inputMode == 2 && this.persistentHoverText) {
            this.persistentHoverText = false;
            this.revision++;
        }
    }

    /** Called after controller-specific primary-source admission. */
    void primary(final Source source) {
        if (!this.primary.equals(Objects.requireNonNull(source))) {
            this.primary = source;
            this.revision++;
        }
    }

    void emptySource() {
        this.hover(NONE, false);
    }

    /** Native gesture finalization preserves hover and only clears admitted storage details. */
    void finishOperation(final boolean storage) {
        if (this.primary.present() && storage) {
            this.clearBundle();
        }
        this.primary = this.secondary = NONE;
        this.secondarySelected = false;
        this.revision++;
    }

    void savePrimary() {
        this.pending = this.primary;
    }

    void restorePrimary() {
        this.primary = this.pending;
    }

    /** Supplies the held-source context and flag used by the native selected-context getter. */
    void secondary(final Source source, final boolean selected) {
        this.secondary = Objects.requireNonNull(source);
        this.secondarySelected = selected;
    }

    /** Source-pointer portion of the native getter; the action backend owns transfer quantity. */
    Source selected(final boolean cursorEmpty) {
        if (this.primary.present() && cursorEmpty) {
            return this.primary;
        }
        return this.secondarySelected ? this.secondary : CURSOR;
    }

    boolean hover(final Source source, final boolean admitted) {
        if (this.primary.equals(source)) {
            return admitted;
        }
        this.hover = Objects.requireNonNull(source);
        if (this.inputMode != 2) {
            if (this.mode == 2) {
                this.clear();
                this.revision++;
            }
            if (admitted) {
                this.bundle = source;
                this.mode = 2;
                this.hidden = false;
                this.selectedCell = null;
                this.revision++;
            }
        }
        return admitted;
    }

    boolean clearHover() {
        if (this.hover.equals(NONE)) {
            return false;
        }
        this.hover = NONE;
        this.revision++;
        return true;
    }

    void leave(final Source source) {
        if (this.mode == 2 && this.hover.equivalent(source)) {
            this.hover = NONE;
            this.clear();
            this.revision++;
        } else if (this.hover.equals(source)) {
            // Native also retires exact hover outside the desktop bundle-tooltip callback.
            this.hover = NONE;
        }
    }

    /** The native controller update rechecks retained sources without synthesizing pointer events. */
    boolean refresh(final Predicate<Source> admitted) {
        boolean changed = false;
        if ((this.inputMode == 2 ? this.mode == 1 : this.mode == 2) && !admitted.test(this.bundle)) {
            this.clearBundle();
            changed = true;
        }
        if (this.inputMode != 2) {
            if (this.mode == 2 && !admitted.test(this.hover)) {
                this.clear();
                changed = true;
            }
            if (this.mode != 2 && admitted.test(this.hover) && admitted.test(this.hover)) {
                this.bundle = this.hover;
                this.mode = 2;
                this.hidden = false;
                this.selectedCell = null;
                changed = true;
            }
        }
        if (changed) {
            this.revision++;
        }
        return changed;
    }

    /** Retains the bundle-context portion of an admitted native controller state-49 entry. */
    void bundleOpened(final Source source) {
        this.bundle = Objects.requireNonNull(source);
        this.mode = 1;
        this.hidden = false;
        this.selectedCell = null;
        this.revision++;
    }

    boolean hide() {
        if (this.inputMode != 2) {
            return false;
        }
        this.hidden = true;
        this.revision++;
        return true;
    }

    /** State 52 only selects a cell and requests details; it does not move inventory items. */
    int selectCell(final int cell, final BundleTooltipLayout layout, final IntFunction<String> hoverText) {
        if (this.mode != 1) {
            return -1;
        }
        this.selectedCell = Objects.equals(this.selectedCell, cell) ? null : cell;
        this.hidden = true;
        this.revision++;
        final int slot = this.selectedCell == null || cell < 0 || cell >= layout.sourceSlots().size() ? -1 : layout.sourceSlots().get(cell);
        if (slot >= 0) {
            final var properties = new JsonObject();
            properties.addProperty("name", "popup_tip_text");
            properties.addProperty("#selected_hover_text", Objects.requireNonNull(hoverText.apply(slot)));
            properties.addProperty("exclusive", true);
            this.details.create(properties);
        }
        return slot;
    }

    boolean retireDetails(final long creation) {
        if (!this.details.retire(creation)) {
            return false;
        }
        this.revision++;
        return true;
    }

    BundleTooltipUi.View view(final Function<Source, NativeInventoryItemPresentation.BundleTooltip> contents,
                              final Boolean showTags) {
        if (this.mode == 0) {
            return new BundleTooltipUi.View(0, this.inputMode, this.hidden, this.selectedCell, null, null, List.of(), this.details.instances()).withPersistentHoverText(this.persistentHoverText);
        }
        final var snapshot = contents.apply(this.bundle);
        if (snapshot == null) {
            throw new IllegalArgumentException("Retained native bundle source is unavailable");
        }
        return snapshot.view(this.mode, this.inputMode, this.hidden, this.selectedCell, showTags).withDetails(this.details.instances()).withPersistentHoverText(this.persistentHoverText);
    }

    private void clear() {
        this.primary = NONE;
        this.clearBundle();
    }

    private void clearBundle() {
        this.bundle = NONE;
        this.mode = 0;
        this.hidden = false;
        this.selectedCell = null;
    }

    record Source(String collection, int index) {
        Source {
            Objects.requireNonNull(collection);
        }

        boolean present() {
            return !this.collection.isEmpty() && this.index != -1;
        }

        boolean equivalent(final Source other) {
            if (this.equals(other)) {
                return true;
            }
            if (this.collection.equals("hotbar_items") && other.collection.equals("combined_hotbar_and_inventory_items")
                    || this.collection.equals("combined_hotbar_and_inventory_items") && other.collection.equals("hotbar_items")) {
                return Integer.compareUnsigned(this.index, 9) < 0 && this.index == other.index;
            }
            if (this.collection.equals("inventory_items") && other.collection.equals("combined_hotbar_and_inventory_items")) {
                return this.index == other.index - 9;
            }
            return this.collection.equals("combined_hotbar_and_inventory_items") && other.collection.equals("inventory_items")
                && this.index - 9 == other.index;
        }
    }

}
