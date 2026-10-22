/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.model.container;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.libs.gson.JsonElement;
import com.viaversion.viaversion.libs.gson.JsonParser;
import com.viaversion.viaversion.libs.gson.JsonPrimitive;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import net.raphimc.viabedrock.api.model.NativeContainerMessage;
import net.raphimc.viabedrock.api.model.NativeItemHoverText;
import net.raphimc.viabedrock.api.resourcepack.ui.ContainerUi;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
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
        final var program = ContainerUi.fromProgram(JsonParser.parseString(message.program()).getAsJsonObject());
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
                || !matches(menu, message.kind())
                || menu.size() != message.kind().containerSlots()) {
            return null;
        }
        return new NativeContainerActionBackend(user,
                new NativeContainerAutoPlacement.Binding(menu, tracker.currentContainerGeneration(), message.sequence()), message);
    }

    private static boolean matches(final Container menu, final ContainerUi.Kind kind) {
        return switch (kind) {
            case CHEST_3_ROWS, CHEST_6_ROWS, ENDER_CHEST, SHULKER_BOX, BARREL -> menu.getClass() == ChestContainer.class;
            case HOPPER -> menu.type() == net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerType.HOPPER
                    || menu.type() == net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerType.MINECART_HOPPER;
            case DISPENSER -> menu.type() == net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerType.DISPENSER;
            case BREWING_STAND -> false;
            case DROPPER -> menu.type() == net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerType.DROPPER;
        };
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
        final var slots = new ArrayList<ContainerUi.Slot>();
        final Container menu = binding.menu();
        for (int index = 0; index < menu.size(); index++) {
            slots.add(new ContainerUi.Slot(index, presentation(menu.getItem(index))));
        }
        final var inventory = tracker.getInventoryContainer();
        for (int index = 0; index < 36; index++) {
            final int bedrockSlot = index < 27 ? index + 9 : index - 27;
            slots.add(
                    new ContainerUi.Slot(
                            menu.size() + index, presentation(inventory.getItem(bedrockSlot))));
        }
        final var scene =
                program.resolve(
                        new ContainerUi.MenuView(
                                menuId,
                                kind,
                                title,
                                slots,
                                presentation(tracker.getHudContainer().getItem(0)), kind.initialData()));
        if (scene == null || !scene.getAsJsonArray("missing_templates").isEmpty()) {
            return Set.of();
        }
        final var scope = ContainerUi.actionScope(scene, menu.size());
        for (final int slot : scope.referencedSlots()) {
            final var item = menu.getItem(slot);
            if (NativeItemHoverText.custom(item.isEmpty(), item.tag()) == null) {
                return Set.of();
            }
        }
        return scope.subset() ? scope.slots() : Set.of();
    }

    private static Map<String, JsonElement> presentation(final BedrockItem item) {
        final Map<String, JsonElement> values = new HashMap<>();
        values.put("#inventory_stack_count", new JsonPrimitive(item.isEmpty() ? 0 : item.amount()));
        final String hover = NativeItemHoverText.custom(item.isEmpty(), item.tag());
        if (hover != null) {
            values.put("#hover_text", new JsonPrimitive(hover));
        }
        return values;
    }

}
