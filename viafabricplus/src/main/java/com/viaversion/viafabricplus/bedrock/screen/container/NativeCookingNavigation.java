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

import net.pistonmaster.stackanvil.jsonui.NativeUiInput;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiScene;
import java.util.Set;
import net.pistonmaster.stackanvil.cooking.CookingNavigation;
import net.raphimc.viabedrock.api.resourcepack.ui.CookingUi;
import net.raphimc.viabedrock.protocol.model.FurnaceOptions;

/** Admits cooking hosts and resolves native tab and layout callbacks. */
final class NativeCookingNavigation {

    static final Set<String> TARGETS = Set.of("button.left_panel_tab_decrement", "button.left_panel_tab_increment",
            "button.layout_decrement", "button.layout_increment");
    // Bedrock 1.26.60.5 maps these names in cooking scenes without registering controller callbacks.
    static final Set<String> UNREGISTERED_TARGETS = Set.of("button.clear_hotbar_or_drop", "button.clear_hotbar_or_remove_one",
            "button.clear_selected_recipe", "button.destroy_selection", "button.menu_clear", "button.shift_pane_focus");
    private static final Set<Integer> UNREGISTERED_SYMBOLS = Set.copyOf(UNREGISTERED_TARGETS.stream().map(NativeUiInput::symbol).toList());

    private NativeCookingNavigation() {
    }

    static boolean unregistered(final int target) {
        return UNREGISTERED_SYMBOLS.contains(target);
    }

    static boolean supports(final int target) {
        return target == NativeUiInput.symbol("button.left_panel_tab_decrement")
            || target == NativeUiInput.symbol("button.left_panel_tab_increment")
            || target == NativeUiInput.symbol("button.layout_decrement")
            || target == NativeUiInput.symbol("button.layout_increment");
    }

    static boolean mapped(final NativeUiScene.Node node) {
        final var mappings = NativeUiInput.parse(node.properties()).mappings();
        if (mappings.stream().anyMatch(mapping -> supports(mapping.target()) && !mapping.consume())) {
            throw new IllegalArgumentException("Unsupported mixed native navigation and inventory dispatch");
        }
        if (mappings.stream().anyMatch(mapping -> (unregistered(mapping.target()) || NativeCookingReset.target(mapping.target()) || NativeCookingSourceInput.controlTarget(mapping.target())) && !mapping.consume())) {
            throw new IllegalArgumentException("Unsupported nonconsuming native cooking controller mapping");
        }
        return mappings.stream().anyMatch(mapping -> supports(mapping.target()));
    }

    // The 1.26.70 furnace screen maps the nine hotbar keys globally. The menu handles these keys directly.
    private static boolean hotbarKey(final NativeUiInput.Mapping mapping) {
        if (mapping.kind() != NativeUiInput.Kind.GLOBAL || mapping.scope() != NativeUiInput.Scope.DEFAULT) {
            return false;
        }
        for (int slot = 1; slot <= 9; slot++) {
            if (mapping.source() == NativeUiInput.symbol("button.slot" + slot)) {
                return mapping.target() == NativeUiInput.symbol("button.slot_" + slot);
            }
        }
        return false;
    }

    static boolean host(final NativeUiScene.Node node) {
        if (!node.scroll() && !Set.of("input_panel", "screen").contains(node.type())) {
            return false;
        }
        final var input = NativeUiInput.parse(node.properties());
        return !input.options().wildcard() && input.hoverBindings().isEmpty() && !input.mappings().isEmpty()
            && input.mappings().stream().allMatch(mapping -> node.scroll()
                ? mapping.scope() == NativeUiInput.Scope.DEFAULT && mapping.consume()
                    && mapping.target() == NativeUiInput.symbol("button.scrollbar_touch")
                : mapping.scope() == NativeUiInput.Scope.VIEW
                ? NativeContainerInput.supportsViewTarget(mapping.target())
                : (node.type().equals("screen") && hotbarKey(mapping))
                    || supports(mapping.target()) || NativeCookingSourceInput.controlTarget(mapping.target()) || NativeCookingReset.target(mapping.target()) || NativeCookingHold.returnTarget(mapping.target()) || unregistered(mapping.target()) || NativeInventorySourceState.navigation(mapping.target()) || mapping.target() == NativeUiInput.symbol("button.help") || NativeContainerInput.cursorDropButton(mapping.target()) >= 0
                    || NativeContainerInput.exitTarget(mapping.target()));
    }

    static Transition transition(final FurnaceOptions current, final CookingUi.Book book, final NativeUiInput.ButtonEvent event) {
        if (!supports(event.target())) {
            throw new IllegalArgumentException("Unknown native cooking navigation action");
        }
        if (!event.transition()) {
            return new Transition(current, false);
        }
        if (event.target() == NativeUiInput.symbol("button.layout_increment") || event.target() == NativeUiInput.symbol("button.layout_decrement")) {
            final var direction = event.target() == NativeUiInput.symbol("button.layout_increment")
                    ? CookingNavigation.Direction.NEXT : CookingNavigation.Direction.PREVIOUS;
            final int layout = CookingNavigation.layout(book.forcedRecipeBookLayout(), current.layout(), direction);
            return new Transition(new FurnaceOptions(current.furnaceType(), current.leftTab(), current.filtering(), layout), !book.forcedRecipeBookLayout());
        }
        final int delta = event.target() == NativeUiInput.symbol("button.left_panel_tab_decrement") ? -1 : 1;
        final var next = CookingNavigation.moveTab(book.forcedRecipeBookLayout(), current.layout(), book.foodCount(),
            book.itemCount(), book.blockCount(), current.leftTab(), delta);
        return new Transition(next.refresh() ? new FurnaceOptions(current.furnaceType(), next.tab(), current.filtering(), current.layout()) : current,
            next.refresh());
    }

    record Transition(FurnaceOptions options, boolean refresh) {
    }

}
