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

import net.pistonmaster.stackanvil.containers.NativeContainerSession;

import com.viaversion.viaversion.api.minecraft.item.Item;
import java.util.HashMap;
import java.util.EnumMap;
import net.raphimc.viabedrock.api.resourcepack.ui.CookingUi;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.LongSupplier;
import net.minecraft.world.item.ItemStack;
import net.raphimc.viabedrock.api.model.NativeCookingAction;
import net.raphimc.viabedrock.api.model.NativeCookingActionResult;
import net.raphimc.viabedrock.api.model.NativeCookingMessage;
import net.raphimc.viabedrock.api.model.NativeCookingProgress;

/** Never retains a presentation for a menu that has not opened or has already closed. */
final class NativeCookingPresentationController<C, M> {

    private final NativeContainerSession<C, M> session = new NativeContainerSession<>();
    private final LongSupplier clock;
    private C owner;
    private NativeCookingPresentation presentation;
    private boolean capabilityAvailable;
    private final Map<CookingUi.Family, String> queries = new EnumMap<>(CookingUi.Family.class);

    NativeCookingPresentationController() {
        this(System::nanoTime);
    }

    NativeCookingPresentationController(final LongSupplier clock) {
        this.clock = Objects.requireNonNull(clock);
    }

    void begin(final C owner) {
        if (owner == null) {
            throw new IllegalArgumentException("Cooking play session is required");
        }
        if (this.owner == owner) {
            return;
        }
        this.retirePresentation();
        this.session.clear();
        this.owner = owner;
        this.queries.clear();
        this.capabilityAvailable = false;
    }

    boolean accept(final C owner, final M menu, final int currentMenuId,
                   final NativeCookingMessage message, final Function<Item, ItemStack> decode) {
        if (owner == null || this.owner != owner || menu == null || currentMenuId != message.menuId()) {
            return false;
        }
        final boolean update = this.current(owner, menu, currentMenuId) != null
                && this.session.sequence() == message.sequence();
        if (update) {
            final var previous = this.presentation.message();
            if (message.updateSequence() <= previous.updateSequence()
                    || message.view().family() != this.presentation.view().family()) {
                return false;
            }
        } else if (message.sequence() <= this.session.sequence()) {
            return false;
        }
        try {
            final Map<Integer, ItemStack> items = new HashMap<>();
            message.recipeItems().forEach((id, item) -> items.put(id, decode.apply(item.copy())));
            final var ingredient = message.missingRecipe() == null ? ItemStack.EMPTY : decode.apply(message.missingRecipe().ingredient());
            if (update) {
                if (!this.presentation.update(message, items, ingredient)) {
                    return false;
                }
                this.restoreQuery(this.presentation);
                return true;
            }
            final var next = new NativeCookingPresentation(message, items, ingredient, this.clock);
            this.restoreQuery(next);
            if (!this.session.accept(owner, menu, currentMenuId, message.menuId(), message.sequence())) {
                return false;
            }
            if (this.presentation != null) {
                this.presentation.retire();
            }
            this.presentation = next;
            return true;
        } catch (final RuntimeException unsupported) {
            // An invalid newer frame cannot leave the older item authority actionable.
            if (update || this.session.accept(owner, menu, currentMenuId, message.menuId(), message.sequence())) {
                this.retirePresentation();
            }
            throw unsupported;
        }
    }

    private void restoreQuery(final NativeCookingPresentation presentation) {
        final String retained = this.queries.get(presentation.view().family());
        if (retained != null) {
            presentation.restoreQuery(retained);
        }
    }

    boolean query(final C owner, final M menu, final int menuId, final String text) {
        final var current = this.current(owner, menu, menuId);
        if (current == null || !current.query(text)) {
            return false;
        }
        this.queries.put(current.view().family(), text);
        return true;
    }

    boolean progress(final C owner, final M menu, final int menuId, final NativeCookingProgress progress) {
        final var current = this.current(owner, menu, menuId);
        return current != null && current.update(progress);
    }

    NativeCookingPresentation current(final C owner, final M menu, final int menuId) {
        return this.owner == owner && this.session.current(owner, menu, menuId) ? this.presentation : null;
    }

    boolean action(final C owner, final M menu, final int menuId, final int recipe, final NativeCookingAction.Mode mode,
                   final int controllerMode, final int phase, final Consumer<NativeCookingAction> sender) {
        final var current = this.current(owner, menu, menuId);
        return current != null && current.action(recipe, mode, controllerMode, phase, sender);
    }

    boolean result(final C owner, final M menu, final int menuId, final NativeCookingActionResult result) {
        final var current = this.current(owner, menu, menuId);
        return current != null && current.result(result);
    }

    void retire(final C owner, final M menu, final int menuId) {
        if (this.current(owner, menu, menuId) != null) {
            this.retirePresentation();
        }
    }

    void capability(final C owner, final boolean available) {
        if (this.owner != owner) {
            return;
        }
        if (this.capabilityAvailable && !available) {
            this.retirePresentation();
        }
        this.capabilityAvailable = available;
    }

    void tick(final C owner, final M menu, final int menuId) {
        if (this.owner == owner && (this.current(owner, menu, menuId) == null || this.presentation.expired())) {
            this.retirePresentation();
        }
    }

    void clear(final C owner) {
        if (this.owner != owner) {
            return;
        }
        this.retirePresentation();
        this.session.clear();
        this.owner = null;
        this.queries.clear();
        this.capabilityAvailable = false;
    }

    private void retirePresentation() {
        if (this.presentation != null) {
            this.presentation.retire();
        }
        this.presentation = null;
        this.session.close();
    }

}
