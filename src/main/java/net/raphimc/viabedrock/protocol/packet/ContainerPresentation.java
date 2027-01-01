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
package net.raphimc.viabedrock.protocol.packet;

import net.raphimc.viabedrock.api.model.NativeContainerStatus;
import net.raphimc.viabedrock.api.model.container.NativeContainerActionBackend;
import net.raphimc.viabedrock.api.model.container.NativeContainerLegacyActions;
import net.raphimc.viabedrock.api.model.NativeContainerMessage;
import net.raphimc.viabedrock.api.model.NativeContainerData;
import net.raphimc.viabedrock.api.model.NativeContainerItems;
import net.raphimc.viabedrock.protocol.data.generated.bedrock.CustomBlockTags;
import net.raphimc.viabedrock.api.resourcepack.ui.ContainerUi;

import com.viaversion.nbt.tag.StringTag;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.libs.mcstructs.text.TextComponent;
import com.viaversion.viaversion.libs.mcstructs.text.components.TranslationComponent;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;

import net.lenni0451.mcstructs_bedrock.forms.elements.*;
import net.raphimc.viabedrock.api.chunk.BedrockBlockEntity;
import net.raphimc.viabedrock.api.model.container.NativeStorageContainers;
import net.raphimc.viabedrock.api.model.container.Container;
import net.raphimc.viabedrock.api.model.container.block.*;
import net.raphimc.viabedrock.api.model.entity.Entity;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.api.util.TextUtil;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.*;
import net.raphimc.viabedrock.protocol.storage.*;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorDataIds;
import net.raphimc.viabedrock.protocol.types.entitydata.EntityDataTypesBedrock;

import java.util.List;
import java.util.Locale;

final class ContainerPresentation {

    private ContainerPresentation() {
    }

    static ContainerTitle containerTitle(final UserConnection user, final ContainerType type, final Entity actor,
                                                final BedrockBlockEntity blockEntity, final String fallback) {
        // Native chest minecart menus use the actor's literal name like generic actor containers.
        if ((type == ContainerType.CONTAINER || type == ContainerType.MINECART_CHEST) && actor != null) {
            final String name = actorTitle(actor, "");
            if (!name.isEmpty()) {
                return new ContainerTitle(TextUtil.stringToTextComponent(user.get(ResourcePackStorage.class).getTexts().translate(name)), name, true);
            }
        }
        if (blockEntity != null && blockEntity.tag().get("CustomName") instanceof StringTag customName) {
            final String raw = customName.getValue();
            return new ContainerTitle(TextUtil.stringToTextComponent(user.get(ResourcePackStorage.class).getTexts().translate(raw)), raw, false);
        }
        // Bedrock-only keys such as container.repairAndDisenchant fall back to the pack's text on Java clients.
        final ResourcePackStorage resources = user.get(ResourcePackStorage.class);
        final String bedrockText = resources == null ? fallback : resources.getTexts().lookup().apply(fallback);
        final TranslationComponent title = new TranslationComponent(fallback);
        if (!fallback.equals(bedrockText)) {
            title.setFallback(bedrockText);
        }
        return new ContainerTitle(title, fallback, true);
    }

    /**
     * The native client sizes an actor's generic container from its bounded positive CONTAINER_SIZE metadata.
     * Standard 27/54-slot containers keep their existing families; other sizes use the variable-size presentation.
     */
    static int actorContainerSize(final Entity actor) {
        final var data = actor == null ? null : actor.entityData().get(ActorDataIds.CONTAINER_SIZE);
        if (data == null || data.dataType() != EntityDataTypesBedrock.INT || !(data.value() instanceof Integer size)
                || size < ContainerUi.Kind.MIN_LOGICAL_SLOTS || size > ContainerUi.Kind.MAX_LOGICAL_SLOTS) {
            return -1;
        }
        return size;
    }

    static String actorTitle(final Entity actor, final String fallback) {
        final String filtered = actorTitle(actor, ActorDataIds.FILTERED_NAME);
        if (!filtered.isEmpty()) {
            return filtered;
        }
        final String name = actorTitle(actor, ActorDataIds.NAME);
        return name.isEmpty() ? fallback : name;
    }

    private static String actorTitle(final Entity actor, final ActorDataIds field) {
        final var data = actor.entityData().get(field);
        return data != null && data.dataType() == EntityDataTypesBedrock.STRING && data.value() instanceof String value ? value : "";
    }

    static ContainerUi.Kind nativeContainerKind(final ContainerType type, final String blockTag, final int size) {
        return switch (type) {
            case CONTAINER -> {
                if (size == 54) {
                    yield ContainerUi.Kind.CHEST_6_ROWS;
                }
                if (size != 27) {
                    yield null;
                }
                yield CustomBlockTags.BARREL.equals(blockTag) ? ContainerUi.Kind.BARREL
                        : CustomBlockTags.SHULKER_BOX.equals(blockTag) ? ContainerUi.Kind.SHULKER_BOX
                        : CustomBlockTags.ENDER_CHEST.equals(blockTag) ? ContainerUi.Kind.ENDER_CHEST
                        : ContainerUi.Kind.CHEST_3_ROWS;
            }
            case MINECART_CHEST, CHEST_BOAT -> size == 27 ? ContainerUi.Kind.CHEST_3_ROWS : null;
            case HOPPER, MINECART_HOPPER -> size == 5 ? ContainerUi.Kind.HOPPER : null;
            case DISPENSER -> size == 9 ? ContainerUi.Kind.DISPENSER : null;
            case DROPPER -> size == 9 ? ContainerUi.Kind.DROPPER : null;
            case BREWING_STAND -> size == 5 ? ContainerUi.Kind.BREWING_STAND : null;
            case GRINDSTONE -> size == 3 ? ContainerUi.Kind.GRINDSTONE : null;
            case CARTOGRAPHY -> size == 3 ? ContainerUi.Kind.CARTOGRAPHY : null;
            case SMITHING_TABLE -> size == 4 ? ContainerUi.Kind.SMITHING_TABLE : null;
            case CRAFTER -> size == 9 ? ContainerUi.Kind.CRAFTER : null;
            case STONECUTTER -> size == 2 ? ContainerUi.Kind.STONECUTTER : null;
            case LOOM -> size == 4 ? ContainerUi.Kind.LOOM : null;
            case ENCHANTMENT -> size == 2 ? ContainerUi.Kind.ENCHANTING : null;
            case ANVIL -> size == 3 ? ContainerUi.Kind.ANVIL : null;
            case BEACON -> size == 1 ? ContainerUi.Kind.BEACON : null;
            default -> null;
        };
    }

    private static boolean workstationContainer(final ContainerUi.Kind kind, final Container container) {
        return switch (kind) {
            case BREWING_STAND -> container instanceof BrewingStandContainer;
            case GRINDSTONE -> container instanceof GrindstoneContainer;
            case CARTOGRAPHY -> container instanceof CartographyContainer;
            case SMITHING_TABLE -> container instanceof SmithingContainer;
            case CRAFTER -> container instanceof CrafterContainer;
            case STONECUTTER -> container instanceof StonecutterContainer;
            case LOOM -> container instanceof LoomContainer;
            case ENCHANTING -> container instanceof EnchantmentContainer;
            case ANVIL -> container instanceof AnvilContainer;
            case BEACON -> container instanceof BeaconContainer;
            default -> false;
        };
    }

    static void sendNativeContainerPresentation(final PacketWrapper wrapper, final ContainerUi.Kind kind, final ContainerUi.Title title) {
        final var channels = wrapper.user().get(ChannelStorage.class);
        final boolean workstations = kind != null && kind.workstation();
        final boolean allFamilies = channels.hasChannel(NativeContainerMessage.FAMILIES_CHANNEL);
        final boolean oversized = !allFamilies && kind == ContainerUi.Kind.LOGICAL_CHEST
                && channels.hasChannel(NativeContainerMessage.OVERSIZED_CHANNEL)
                && NativeContainerMessage.exceedsJavaMenu(kind, wrapper.user().get(InventoryTracker.class).getCurrentContainer().size());
        final boolean families = allFamilies || oversized;
        final boolean virtual = kind == ContainerUi.Kind.VIRTUAL_CONTAINER;
        if (virtual && !channels.hasChannel(NativeContainerMessage.VIRTUAL_CHANNEL)) {
            return;
        }
        if (kind == null || workstations && (!channels.hasChannel(NativeContainerMessage.WORKSTATIONS_CHANNEL)
                || !channels.hasChannel(NativeContainerData.CHANNEL)) || !workstations && !families && !kind.legacy()) {
            return;
        }
        final boolean nativeActions = !workstations && (oversized || channels.hasChannel(NativeContainerMessage.CURRENT_CHANNEL))
                && channels.hasChannel(NativeContainerStatus.CHANNEL)
                && NativeStorageContainers.matches(wrapper.user().get(InventoryTracker.class).getCurrentContainer(), kind);
        // A logical container presents its high slots only through the item channel and count-one actions.
        if (kind == ContainerUi.Kind.LOGICAL_CHEST && (!families || !nativeActions || !channels.hasChannel(NativeContainerItems.CHANNEL)
                || !wrapper.user().get(GameSessionStorage.class).isInventoryServerAuthoritative())) {
            return;
        }
        if (!workstations && !families && !nativeActions && !channels.hasChannel(NativeContainerMessage.CHANNEL)) {
            return;
        }
        final var resources = wrapper.user().get(ResourcePackStorage.class);
        // Every container channel version requires a confirmed frontend program; otherwise the vanilla menu remains.
        final int context = resources.getUiContextGeneration();
        if (context == 0) {
            return;
        }
        final var state = wrapper.user().get(NativeContainerUiState.class);
        final var ui = resources.getContainerUi();
        final Container container = workstations ? wrapper.user().get(InventoryTracker.class).getCurrentContainer() : null;
        if (workstations && (!workstationContainer(kind, container)
                || Byte.toUnsignedInt(container.javaContainerId()) != wrapper.get(Types.VAR_INT, 0))) {
            return;
        }
        final int containerSlots = kind.logical() ? wrapper.user().get(InventoryTracker.class).getCurrentContainer().size()
                : kind.containerSlots();
        final var message = nativeActions ? state.prepareActions(context, wrapper.get(Types.VAR_INT, 0), kind, containerSlots, title, ui,
                value -> wrapper.user().get(GameSessionStorage.class).isInventoryServerAuthoritative()
                        ? NativeContainerActionBackend.create(wrapper.user(), value)
                        : NativeContainerLegacyActions.create(wrapper.user(), value))
                : virtual ? state.prepareVirtual(context, wrapper.get(Types.VAR_INT, 0), containerSlots, title, ui)
                : state.prepare(context, wrapper.get(Types.VAR_INT, 0), kind, title, ui,
                        kind == ContainerUi.Kind.BREWING_STAND ? nativeContainerData(container) : kind.initialData());
        if (message == null) {
            return;
        }
        wrapper.send(BedrockProtocol.class);
        wrapper.cancel();
        final PacketWrapper presentation = PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, wrapper.user());
        presentation.write(Types.STRING, virtual ? NativeContainerMessage.VIRTUAL_CHANNEL
                : workstations ? NativeContainerMessage.WORKSTATIONS_CHANNEL
                : oversized ? NativeContainerMessage.OVERSIZED_CHANNEL : families ? NativeContainerMessage.FAMILIES_CHANNEL
                : nativeActions ? NativeContainerMessage.CURRENT_CHANNEL : NativeContainerMessage.CHANNEL);
        presentation.write(workstations ? NativeContainerMessage.WORKSTATIONS_TYPE : families ? NativeContainerMessage.FAMILIES_TYPE
                : nativeActions ? NativeContainerMessage.CURRENT_TYPE : NativeContainerMessage.TYPE, message);
        presentation.send(BedrockProtocol.class);
        if (kind == ContainerUi.Kind.LOGICAL_CHEST) {
            PacketFactory.sendNativeContainerItems(wrapper.user(), wrapper.user().get(InventoryTracker.class).getCurrentContainer());
        }
    }

    static List<Integer> nativeContainerData(final Container container) {
        return List.of(container.getData().getOrDefault(0, 0), container.getData().getOrDefault(1, 0), container.getData().getOrDefault(2, 0));
    }

    /**
     * The native screen title when the container has no custom name. The vanilla anvil and grindstone screens author
     * container.repair and container.repairAndDisenchant. The enchanting table, blast furnace and smoker have no
     * container text in Bedrock, and their native screens show the block's name.
     */
    static String defaultContainerTitle(final ContainerType type, final String blockTag, final int size) {
        return switch (type) {
            case ANVIL -> "container.repair";
            case GRINDSTONE -> "container.repairAndDisenchant";
            case ENCHANTMENT -> "tile.enchanting_table.name";
            case BLAST_FURNACE -> "tile.blast_furnace.name";
            case SMOKER -> "tile.smoker.name";
            case CONTAINER -> CustomBlockTags.BARREL.equals(blockTag) ? "container.barrel"
                    : CustomBlockTags.SHULKER_BOX.equals(blockTag) ? "container.shulkerbox"
                    : CustomBlockTags.ENDER_CHEST.equals(blockTag) ? "container.enderchest"
                    : size == 54 ? "container.chestDouble" : "container.chest";
            case CHEST_BOAT -> "container.chest";
            case MINECART_CHEST -> "container.minecart";
            case MINECART_HOPPER, HOPPER -> "container.hopper";
            case WORKBENCH -> "container.crafting";
            case FURNACE -> "container.furnace";
            case BREWING_STAND -> "container.brewing";
            case SMITHING_TABLE -> "container.upgrade";
            case CARTOGRAPHY -> "container.cartography_table";
            default -> "container." + type.name().toLowerCase(Locale.ROOT);
        };
    }

    record ContainerTitle(TextComponent caption, String source, boolean localize) {

        ContainerUi.Title presentation() {
            final String raw = this.source == null ? this.caption.asLegacyFormatString() : this.source;
            return raw.length() <= 8192 ? new ContainerUi.Title(raw, this.localize) : null;
        }
    }

}
