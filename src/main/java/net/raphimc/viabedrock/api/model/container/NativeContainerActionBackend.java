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
package net.raphimc.viabedrock.api.model.container;

import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import com.viaversion.viaversion.api.connection.UserConnection;
import java.util.Set;
import net.raphimc.viabedrock.api.model.NativeContainerMessage;
import net.raphimc.viabedrock.api.resourcepack.ui.ContainerUi;
import net.raphimc.viabedrock.protocol.storage.GameSessionStorage;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;
import net.raphimc.viabedrock.protocol.storage.NativeContainerUiState;

/** Server-authoritative request adapter for the negotiated count-one manual presentation. */
public final class NativeContainerActionBackend implements NativeContainerUiState.Actions {

    private final UserConnection user;
    private final NativeContainerAutoPlacement.Binding binding;
    private final int menuId;
    private final NativeContainerActionSession actions;

    private NativeContainerActionBackend(final UserConnection user, final NativeContainerAutoPlacement.Binding binding,
                                         final NativeContainerMessage message) {
        this.user = user;
        this.binding = binding;
        this.menuId = message.menuId();
        final var program = message.ui(user.get(ResourcePackStorage.class).getJsonUiProgram());
        this.actions = new NativeContainerActionSession(binding, this.menuId,
                () -> allowedSlots(user, binding, this.menuId, message.kind(), message.conditionTitle(), program));
    }

    public static NativeContainerActionBackend create(final UserConnection user, final NativeContainerMessage message) {
        final var tracker = user.get(InventoryTracker.class);
        final Container menu = tracker.getCurrentContainer();
        if (!user.get(GameSessionStorage.class).isInventoryServerAuthoritative()
                || menu == null || tracker.currentContainerGeneration() <= 0
                || !NativeContainerAutoPlacement.supported(menu)
                || Byte.toUnsignedInt(menu.javaContainerId()) != message.menuId()
                || !NativeStorageContainers.matches(menu, message.kind())
                || menu.size() != message.containerSlots()) {
            return null;
        }
        return new NativeContainerActionBackend(user,
                new NativeContainerAutoPlacement.Binding(menu, tracker.currentContainerGeneration(), message.sequence()), message);
    }

    @Override
    public boolean current() {
        final var tracker = this.user.get(InventoryTracker.class);
        return this.user.get(GameSessionStorage.class).isInventoryServerAuthoritative()
                && this.binding.current(tracker.getCurrentContainer(), tracker.currentContainerGeneration(), this.binding.presentationSequence());
    }

    @Override
    public boolean hasActions() {
        return this.current() && this.actions.hasActions();
    }

    @Override
    public boolean autoPlaceOne(final int revision, final int sourceSlot) {
        return this.current() && this.actions.autoPlaceOne(this.user, this.menuId,
                this.binding.presentationSequence(), revision, sourceSlot);
    }

    private static Set<Integer> allowedSlots(
            final UserConnection user,
            final NativeContainerAutoPlacement.Binding binding,
            final int menuId,
            final ContainerUi.Kind kind,
            final String title,
            final ContainerUi program) {
        final var tracker = user.get(InventoryTracker.class);
        if (!binding.current(
                tracker.getCurrentContainer(),
                tracker.currentContainerGeneration(),
                binding.presentationSequence())) {
            return Set.of();
        }
        return NativeContainerActionSlots.resolve(user, binding.menu(), menuId, kind, title, program);
    }

}
