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

import net.raphimc.viabedrock.protocol.data.generated.bedrock.CustomBlockTags;
import net.raphimc.viabedrock.api.resourcepack.ui.ContainerUi;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.exception.InformativeException;
import com.viaversion.viaversion.libs.mcstructs.text.TextComponent;
import com.viaversion.viaversion.libs.mcstructs.text.components.TranslationComponent;
import com.viaversion.viaversion.protocol.packet.PacketWrapperImpl;
import io.netty.buffer.ByteBuf;

import net.lenni0451.mcstructs_bedrock.forms.elements.*;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.api.model.CartographyState;
import net.raphimc.viabedrock.api.chunk.BedrockBlockEntity;
import net.raphimc.viabedrock.api.model.container.ChestContainer;
import net.raphimc.viabedrock.api.model.container.Container;
import net.raphimc.viabedrock.api.model.container.ContainerOpenContext;
import net.raphimc.viabedrock.api.model.container.HorseContainer;
import net.raphimc.viabedrock.api.model.NativeContainerMessage;
import net.raphimc.viabedrock.api.model.NativeContainerStatus;
import net.raphimc.viabedrock.api.model.container.VirtualContainer;
import net.raphimc.viabedrock.api.model.container.block.*;
import net.raphimc.viabedrock.api.model.container.player.InventoryContainer;
import net.raphimc.viabedrock.api.model.entity.Entity;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.api.util.TextUtil;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.*;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.ContainerInput;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.rewriter.BlockStateRewriter;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.rewriter.blockentity.ChestBlockEntityRewriter;
import net.raphimc.viabedrock.protocol.storage.*;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;

import java.nio.charset.StandardCharsets;
import java.util.logging.Level;

final class ContainerPackets {

    private ContainerPackets() {
    }

    static void handleVirtualOpen(final PacketWrapper wrapper) throws InformativeException {
        final var user = wrapper.user();
        final var items = user.get(ItemRewriter.class);
        final var resources = user.get(ResourcePackStorage.class);
        final byte id;
        final long session;
        final byte[] titleBytes;
        final int count;
        final BedrockItem[] contents;
        try {
            id = wrapper.read(Types.BYTE);
            session = wrapper.read(BedrockTypes.UNSIGNED_VAR_LONG);
            titleBytes = wrapper.read(BedrockTypes.BYTE_ARRAY);
            count = wrapper.read(BedrockTypes.UNSIGNED_VAR_INT);
            // Decode a supported window before consuming its connection-scoped session.
            if (count >= 1 && count <= 54 && items != null && resources != null) {
                contents = new BedrockItem[count];
                final var codec = items.newItemType();
                for (int slot = 0; slot < count; slot++) {
                    contents[slot] = wrapper.read(codec);
                }
                if (wrapper.read(Types.REMAINING_BYTES).length != 0) {
                    wrapper.cancel();
                    return;
                }
            } else {
                contents = null;
            }
        } catch (final InformativeException malformed) {
            wrapper.cancel();
            return;
        }
        final var inventory = user.get(InventoryTracker.class);
        if (!inventory.advanceVirtualSession(session)) {
            wrapper.cancel();
            if (session == 0 || inventory.getCurrentContainer() instanceof VirtualContainer active && active.session() == session) {
                return;
            }
            if (inventory.getPendingCloseContainer() instanceof VirtualContainer closing && closing.session() == session) {
                closing.sendClose();
            } else {
                PacketFactory.sendBedrockVirtualContainerClose(user, session, VirtualContainerCloseCause.UiCancelled);
            }
            return;
        }
        if (items == null || resources == null) {
            wrapper.cancel();
            PacketFactory.sendBedrockVirtualContainerClose(user, session, VirtualContainerCloseCause.ClientNotReady);
            return;
        }

        if (contents == null || titleBytes.length > 256
                || id < ContainerID.CONTAINER_ID_FIRST.getValue() || id >= ContainerID.CONTAINER_ID_LAST.getValue()) {
            wrapper.cancel();
            PacketFactory.sendBedrockVirtualContainerClose(user, session, VirtualContainerCloseCause.InvalidContents);
            return;
        }
        if (inventory.isVirtualContainerBusy()) {
            wrapper.cancel();
            PacketFactory.sendBedrockVirtualContainerClose(user, session, VirtualContainerCloseCause.UserBusy);
            return;
        }
        final String title = new String(titleBytes, StandardCharsets.UTF_8);
        for (final BedrockItem stack : contents) {
            if (!stack.isEmpty() && (stack.netId() == null || stack.netId() <= 0)) {
                wrapper.cancel();
                PacketFactory.sendBedrockVirtualContainerClose(user, session, VirtualContainerCloseCause.InvalidContents);
                return;
            }
        }

        final var caption = TextUtil.stringToTextComponent(resources.getTexts().translate(title));
        final var menu = new VirtualContainer(user, id, caption, count, session);
        menu.setItems(contents);
        wrapper.write(Types.VAR_INT, Byte.toUnsignedInt(id));
        wrapper.write(Types.VAR_INT, BedrockProtocol.MAPPINGS.getJavaMenuId("minecraft:generic_9x" + menu.javaSize() / 9));
        wrapper.write(Types.TAG, TextUtil.textComponentToNbt(caption));
        inventory.setCurrentContainer(menu);
        ContainerPresentation.sendNativeContainerPresentation(wrapper, ContainerUi.Kind.VIRTUAL_CONTAINER, new ContainerUi.Title(title, true));
        if (!wrapper.isCancelled()) {
            wrapper.send(BedrockProtocol.class);
            wrapper.cancel();
        }
        PacketFactory.sendJavaContainerSetContent(user, menu);
    }

    static void handleVirtualScreenStatus(final PacketWrapper wrapper) {
        final NativeContainerStatus status;
        try {
            status = wrapper.read(NativeContainerStatus.TYPE);
        } catch (final IllegalArgumentException | IndexOutOfBoundsException malformed) {
            return;
        }
        final var inventory = wrapper.user().get(InventoryTracker.class);
        final var state = wrapper.user().get(NativeContainerUiState.class);
        if (!status.accepted() && inventory != null && state != null
                && inventory.getCurrentContainer() instanceof VirtualContainer menu
                && Byte.toUnsignedInt(menu.javaContainerId()) == status.menuId()
                && state.matchesVirtualPresentation(status.menuId(), status.sequence())) {
            // The frontend has no screen to close. Keep the session until Bedrock confirms it.
            inventory.markPendingClose(menu);
            menu.sendClose(VirtualContainerCloseCause.UiCreationFailed);
        }
    }

    static void handleVirtualClose(final PacketWrapper wrapper) {
        wrapper.cancel();
        final long session;
        final VirtualContainerCloseKind kind;
        final VirtualContainerCloseCause cause;
        try {
            session = wrapper.read(BedrockTypes.UNSIGNED_VAR_LONG);
            kind = VirtualContainerCloseKind.getByValue(wrapper.read(Types.BYTE));
            cause = VirtualContainerCloseCause.getByValue(wrapper.read(Types.BYTE));
            if (session == 0 || wrapper.read(Types.REMAINING_BYTES).length != 0) {
                return;
            }
        } catch (final InformativeException malformed) {
            return;
        }
        final var inventory = wrapper.user().get(InventoryTracker.class);
        if (kind == VirtualContainerCloseKind.Request && cause == VirtualContainerCloseCause.ServerRequested) {
            // A request can arrive before Open. Retire that session without disturbing a different window.
            inventory.advanceVirtualSession(session);
            if (inventory.getCurrentContainer() instanceof VirtualContainer menu && menu.session() == session) {
                final int menuId = Byte.toUnsignedInt(menu.javaContainerId());
                final var state = wrapper.user().get(NativeContainerUiState.class);
                final long sequence = state != null ? state.virtualSequence(menuId) : 0;
                if (sequence != 0 && wrapper.user().get(ChannelStorage.class).hasChannel(NativeContainerMessage.VIRTUAL_CLOSE_CHANNEL)) {
                    // The screen returns a Java close after its authored exit, including any cursor reconciliation.
                    if (menu.requestScreenClose()) {
                        PacketFactory.requestVirtualScreenClose(wrapper.user(), menuId, sequence);
                    }
                    return;
                }
                inventory.markPendingClose(menu);
                PacketFactory.sendJavaContainerClose(wrapper.user(), menuId);
                menu.sendClose(cause);
            } else {
                PacketFactory.sendBedrockVirtualContainerClose(wrapper.user(), session, cause);
            }
        } else if (kind == VirtualContainerCloseKind.Confirmed && cause == VirtualContainerCloseCause.Unknown
                && inventory.getPendingCloseContainer() instanceof VirtualContainer pending && pending.session() == session) {
            inventory.setCurrentContainerClosed(false);
        }
    }

    static void handleOpen(final PacketWrapper wrapper) throws InformativeException {
        final ChunkTracker chunkTracker = wrapper.user().get(ChunkTracker.class);
        final ByteBuf input = ((PacketWrapperImpl) wrapper).getInputBuffer();
        final int packetStart = input.readerIndex();
        final byte containerId = wrapper.read(Types.BYTE); // container id
        final byte rawType = wrapper.read(Types.BYTE); // type
        final ContainerType type = ContainerType.getByValue(rawType);
        if (type == null) {
            ViaBedrock.getPlatform()
                    .getLogger()
                    .log(Level.WARNING, "Unknown ContainerType: " + rawType);
            wrapper.cancel();
            return;
        }
        final BlockPosition position =
                wrapper.read(BedrockTypes.BLOCK_POSITION); // position
        final long entityUniqueId =
                wrapper.read(BedrockTypes.VAR_LONG); // entity unique id
        final var section = chunkTracker.getChunkSection(position);
        if (section != null && section.hasPendingBlockUpdates()) {
            final byte[] packet = new byte[input.writerIndex() - packetStart];
            input.getBytes(packetStart, packet);
            chunkTracker.deferContainerOpen(position, packet);
            wrapper.cancel();
            return;
        }
        final ContainerOpenContext openContext = new ContainerOpenContext(rawType, position, entityUniqueId);
        openContainer(wrapper, containerId, type, openContext, chunkTracker);
    }

    private static void openContainer(final PacketWrapper wrapper, final byte containerId, final ContainerType type,
                                      final ContainerOpenContext openContext, final ChunkTracker chunkTracker) throws InformativeException {
        final BlockPosition position = openContext.position();
        final long entityUniqueId = openContext.actorUniqueId();
        final BlockStateRewriter blockStateRewriter =
                wrapper.user().get(BlockStateRewriter.class);
        final InventoryTracker inventoryTracker =
                wrapper.user().get(InventoryTracker.class);
        final Entity containerEntity =
                wrapper.user()
                        .get(EntityTracker.class)
                        .getEntityByUid(entityUniqueId);
        final ContainerType screenType =
                vehicleScreenType(type, containerEntity);
        final BlockPosition containerPosition =
                screenType != type || entityUniqueId != -1 ? null : position;

        if (screenType == ContainerType.HORSE) {
            openHorseContainer(wrapper, containerId, containerEntity, null, openContext);
            return;
        }

        if (screenType == ContainerType.TRADE) {
            // Offers and the merchant window arrive together in UPDATE_TRADE.
            wrapper.cancel();
            return;
        }
        if (screenType == ContainerType.CONTAINER && containerPosition != null
                && !ChestContainer.opensAt(wrapper.user(), containerPosition)) {
            // Native returns before any screen check and sends no reply.
            wrapper.cancel();
            return;
        }
        if (inventoryTracker.isAnyScreenOpen()) {
            final Container current = inventoryTracker.getCurrentContainer();
            if (current != null && current.type() == type && !inventoryTracker.isNonInventoryScreenOpen()) {
                if (current.containerId() == containerId) {
                    wrapper.cancel();
                    return;
                }
                // Reuse only the same backing block or actor. Player inventory has a fixed protocol ID.
                if (!(current instanceof InventoryContainer) && openContext.equals(inventoryTracker.currentContainerOpenContext())) {
                    current.rebindBedrockId(containerId);
                    wrapper.cancel();
                    return;
                }
            }
            ViaBedrock.getPlatform()
                    .getLogger()
                    .log(
                            Level.WARNING,
                            "Server tried to open container while another container is"
                                + " open");
            PacketFactory.sendBedrockContainerClose(
                    wrapper.user(), (byte) -1, ContainerType.NONE);
            wrapper.cancel();
            return;
        }
        final BedrockBlockEntity blockEntity = containerPosition == null
                ? null : chunkTracker.getBlockEntity(containerPosition);
        final String blockTag = containerPosition == null ? null
                : blockStateRewriter.tag(chunkTracker.getBlockState(containerPosition));
        int size = 27;
        if (blockEntity != null
                && blockEntity.tag() != null
                && (CustomBlockTags.CHEST.equals(blockTag) || CustomBlockTags.TRAPPED_CHEST.equals(blockTag))
                && ChestBlockEntityRewriter.isPaired(chunkTracker, blockEntity)) {
            size = 54;
        }
        final int actorSize = screenType == ContainerType.CONTAINER ? ContainerPresentation.actorContainerSize(containerEntity) : -1;
        if (actorSize > 0) {
            size = actorSize;
        }
        final int logicalSize = actorSize > 0 && actorSize != 27 && actorSize != 54 ? actorSize : -1;
        final String defaultTitle = ContainerPresentation.defaultContainerTitle(screenType, blockTag, size);
        final ContainerPresentation.ContainerTitle openingTitle = ContainerPresentation.containerTitle(wrapper.user(), screenType, containerEntity, blockEntity, defaultTitle);
        final TextComponent title = openingTitle.caption();
        final Container container;
        switch (screenType) {
            case INVENTORY -> {
                final InventoryContainer playerInventory = new InventoryContainer(
                        wrapper.user(), containerId, position,
                        inventoryTracker.getInventoryContainer());
                inventoryTracker.setCurrentContainer(playerInventory, openContext);
                final var screens = wrapper.user().get(PlayerInventoryScreenTracker.class);
                if (screens != null) {
                    screens.opened();
                }
                wrapper.user().get(InventoryRequestTracker.class).handleInventoryOpen(playerInventory);
                wrapper.cancel();
                return;
            }
            case CONTAINER -> container = logicalSize > 0
                            ? ChestContainer.logical(wrapper.user(), containerId, title, logicalSize)
                            : new ChestContainer(
                                    wrapper.user(), containerId, type, title,
                                    containerPosition, size);
            case MINECART_CHEST, CHEST_BOAT -> container = new ChestContainer(wrapper.user(), containerId, type, title, null, 27);
            case HOPPER -> container = new HopperContainer(wrapper.user(), containerId, type, title,
                                    containerPosition);
            case MINECART_HOPPER -> container = new HopperContainer(wrapper.user(), containerId, type,
                                    new TranslationComponent("container.hopper"), null);
            case FURNACE -> container = new FurnaceContainer(wrapper.user(), containerId, title, containerPosition);
            case BLAST_FURNACE -> container = new BlastFurnaceContainer(wrapper.user(), containerId, title, containerPosition);
            case SMOKER -> container = new SmokerContainer(wrapper.user(), containerId, title, containerPosition);
            case BREWING_STAND -> container = new BrewingStandContainer(wrapper.user(), containerId, title, containerPosition);
            case BEACON -> container = new BeaconContainer(wrapper.user(), containerId, title, containerPosition);
            case ENCHANTMENT -> container = new EnchantmentContainer(wrapper.user(), containerId, title, containerPosition);
            case ANVIL -> container = new AnvilContainer(wrapper.user(), containerId, title, containerPosition);
            case SMITHING_TABLE -> container = new SmithingContainer(wrapper.user(), containerId, title, containerPosition);
            case CARTOGRAPHY -> container = new CartographyContainer(wrapper.user(), containerId, title, containerPosition);
            case LOOM -> container = new LoomContainer(wrapper.user(), containerId, title, containerPosition);
            case STONECUTTER -> container = new StonecutterContainer(wrapper.user(), containerId, title, containerPosition);
            case COMMAND_BLOCK -> {
                wrapper.cancel();
                if (!WorldPackets.openNativeCommandBlock(wrapper.user(), containerId, blockEntity)) {
                    PacketFactory.sendBedrockContainerClose(wrapper.user(), containerId, ContainerType.NONE);
                }
                return;
            }
            case STRUCTURE_EDITOR, JIGSAW_EDITOR -> {
                StructureBlockPackets.handleEditorOpen(wrapper, containerId, screenType, blockEntity);
                return;
            }
            case LECTERN -> container = new LecternContainer(wrapper.user(), containerId, title, containerPosition,
                                    blockEntity != null ? blockEntity.tag() : null);
            case DISPENSER, DROPPER -> container = new Generic3x3Container(wrapper.user(), containerId, type, title, containerPosition);
            case WORKBENCH -> container = new CraftingTableContainer(wrapper.user(), containerId, title, containerPosition);
            case GRINDSTONE -> container = new GrindstoneContainer(wrapper.user(), containerId, title, containerPosition);
            case CRAFTER -> container = new CrafterContainer(wrapper.user(), containerId, title, containerPosition);
            case COMPOUND_CREATOR, ELEMENT_CONSTRUCTOR, MATERIAL_REDUCER, LAB_TABLE -> {
                PacketFactory.sendBedrockContainerClose(
                        wrapper.user(), containerId, ContainerType.NONE);
                wrapper.cancel();
                return;
            }
            case NONE,
                    CAULDRON,
                    JUKEBOX,
                    ARMOR,
                    HAND,
                    HUD,
                    DECORATED_POT -> { // Bedrock client can't open these containers
                wrapper.cancel();
                return;
            }
            default -> {
                // throw new IllegalStateException("Unhandled ContainerType: " + type);
                wrapper.cancel();
                ViaBedrock.getPlatform()
                        .getLogger()
                        .log(
                                Level.WARNING,
                                "Tried to open unimplemented container: " + screenType);
                PacketFactory.sendBedrockContainerClose(
                        wrapper.user(), containerId, ContainerType.NONE);
                return;
            }
        }
        container.resolveBlockBinding();
        inventoryTracker.setCurrentContainer(container, openContext);
        if (container instanceof StonecutterContainer stonecutter) {
            stonecutter.reportOpened();
        }
        if (container instanceof CartographyContainer cartography) {
            cartography.sendState();
            if (!wrapper.user().get(ChannelStorage.class).hasChannel(CartographyState.CHANNEL)) {
                PacketFactory.sendJavaSystemChat(wrapper.user(), TextUtil.textComponentToNbt(
                        TextUtil.stringToTextComponent("Shift-right-click the cartography output slot to edit the map name.")));
            }
        }

        wrapper.write(Types.VAR_INT, (int) containerId); // container id
        final int javaMenuId = screenType == ContainerType.CONTAINER && container.javaSize() != 27
                        ? BedrockProtocol.MAPPINGS.getJavaMenuId(
                                "minecraft:generic_9x" + container.javaSize() / 9)
                        : BedrockProtocol.MAPPINGS
                                .getBedrockToJavaContainers()
                                .get(screenType);
        wrapper.write(Types.VAR_INT, javaMenuId); // type
        wrapper.write(Types.TAG, TextUtil.textComponentToNbt(container.title())); // title
        if (container instanceof LecternContainer lectern) {
            lectern.sendInitialState();
        }
        if (container instanceof FurnaceContainer && NativeCookingUiState.enabled(wrapper.user())) {
            wrapper.send(BedrockProtocol.class);
            wrapper.cancel();
            NativeCookingUiState.sendOpening(wrapper.user(), openingTitle.presentation());
        } else {
            ContainerPresentation.sendNativeContainerPresentation(wrapper, container instanceof ChestContainer chest && chest.logical()
                    ? ContainerUi.Kind.LOGICAL_CHEST
                    : ContainerPresentation.nativeContainerKind(screenType, blockTag, container.size()), openingTitle.presentation());
        }
        if (container instanceof FurnaceContainer || container instanceof BrewingStandContainer) {
            // Send progress after the Java menu, including when a native presentation already sent it.
            if (!wrapper.isCancelled()) {
                wrapper.send(BedrockProtocol.class);
                wrapper.cancel();
            }
            InventoryPackets.sendOpeningProgress(wrapper.user(), container);
        }
    }

    static void handleClick(final PacketWrapper wrapper) throws InformativeException {
        wrapper.cancel();
        final int containerId = wrapper.read(Types.VAR_INT); // container id
        final int revision = wrapper.read(Types.VAR_INT); // revision
        final short slot = wrapper.read(Types.SHORT); // slot
        final byte button = wrapper.read(Types.BYTE); // button
        final ContainerInput action =
                ContainerInput.values()[wrapper.read(Types.VAR_INT)]; // action

        final InventoryTracker inventoryTracker =
                wrapper.user().get(InventoryTracker.class);
        wrapper.user().get(InventoryRequestTracker.class).keepPlayerInventoryOpen();
        final var screens = wrapper.user().get(PlayerInventoryScreenTracker.class);
        if (containerId == 0 && screens != null && screens.ownsClose() && !screens.acceptsClicks()) {
            PacketFactory.sendJavaContainerSetContent(wrapper.user(), inventoryTracker.getInventoryContainer());
            return;
        }
        if (inventoryTracker.getPendingCloseContainer() != null) {
            wrapper.cancel();
            return;
        }
        final Container container =
                inventoryTracker.getContainerServerbound((byte) containerId);
        if (wrapper.user().get(InventoryRequestTracker.class).isWaitingForClose()) {
            return;
        }
        final InventoryRequestTracker requestTracker =
                wrapper.user().get(InventoryRequestTracker.class);
        final var nativeContainer = wrapper.user().get(NativeContainerUiState.class);
        if (nativeContainer != null && nativeContainer.blocksVanillaClicks()) {
            if (container != null) {
                PacketFactory.sendJavaContainerSetContent(wrapper.user(), container);
            }
            return;
        }
        if (requestTracker.isRecoveringLegacyOffhand()) {
            return;
        }
        if (container == null) {
            if (containerId == ContainerID.CONTAINER_ID_INVENTORY.getValue()) {
                final boolean requestOpen = !requestTracker.isWaitingForInventoryOpen();
                if (!requestTracker.queueInventoryOpenClick(
                        revision, slot, button, action)) {
                    PacketFactory.sendJavaContainerSetContent(
                            wrapper.user(), inventoryTracker.getInventoryContainer());
                    return;
                }
                if (requestOpen) {
                    final PacketWrapper interact = PacketWrapper.create(
                            ServerboundBedrockPackets.INTERACT, wrapper.user());
                    interact.write(Types.UNSIGNED_BYTE,
                            (short) InteractPacketPayload_Action.OpenInventory.getValue());
                    interact.write(BedrockTypes.UNSIGNED_VAR_LONG,
                            wrapper.user().get(EntityTracker.class).getClientPlayer().runtimeId());
                    interact.write(BedrockTypes.OPTIONAL_POSITION_3F, null);
                    interact.sendToServer(BedrockProtocol.class);
                }
            }

            wrapper.cancel();
            return;
        }
        if (requestTracker.hasPending() || requestTracker.isWaitingForLegacyOffhand()) {
            if (!requestTracker.queueClick(container, revision, slot, button, action)) {
                PacketFactory.sendJavaContainerSetContent(wrapper.user(), container);
            }
            return;
        }
        if (OffhandPackets.handleLegacyOffhandClick(wrapper.user(), container, slot, button, action)) {
            return;
        }
        if (!container.handleClick(revision, slot, button, action)) {
            if (container.type() != ContainerType.INVENTORY) {
                PacketFactory.sendJavaContainerSetContent(
                        wrapper.user(), inventoryTracker.getInventoryContainer());
            }
            PacketFactory.sendJavaContainerSetContent(wrapper.user(), container);
        }
    }

    static void handleUpdateEquip(final PacketWrapper wrapper) throws InformativeException {
        final byte containerId = wrapper.read(Types.BYTE);
        final ContainerType type = ContainerType.getByValue(wrapper.read(Types.BYTE));
        wrapper.read(BedrockTypes.VAR_INT); // Actor metadata supplies the supported inventory layout
        final long uniqueId = wrapper.read(BedrockTypes.VAR_LONG);
        final var tag = wrapper.read(BedrockTypes.NETWORK_TAG);
        if (type != ContainerType.HORSE || !(tag instanceof CompoundTag equipment)) {
            wrapper.cancel();
            return;
        }
        final Entity entity = wrapper.user().get(EntityTracker.class).getEntityByUid(uniqueId);
        openHorseContainer(wrapper, containerId, entity, equipment, null);
    }

    private static void openHorseContainer(final PacketWrapper wrapper, final byte containerId,
                                          final Entity entity, final CompoundTag equipment,
                                          final ContainerOpenContext openContext) {
        final InventoryTracker tracker = wrapper.user().get(InventoryTracker.class);
        if (tracker.getCurrentContainer() instanceof HorseContainer horse
                && entity != null && horse.containerId() == containerId && horse.entityUniqueId() == entity.uniqueId()) {
            if (equipment != null) {
                horse.updateEquipment(equipment);
            }
            if (openContext != null) {
                tracker.retainCurrentContainerOpenContext(horse, openContext);
            }
            wrapper.cancel();
            return;
        }
        final HorseContainer horse = HorseContainer.create(wrapper.user(), containerId, entity);
        if (horse == null || tracker.isAnyScreenOpen()) {
            PacketFactory.sendBedrockContainerClose(wrapper.user(), containerId, ContainerType.NONE);
            wrapper.cancel();
            return;
        }
        if (equipment != null) {
            horse.updateEquipment(equipment);
        }
        tracker.setCurrentContainer(horse, openContext);
        horse.writeJavaOpen(wrapper);
    }

    static ContainerType vehicleScreenType(final ContainerType type, final Entity entity) {
        if (entity == null || (type != ContainerType.CONTAINER && type != ContainerType.HOPPER)) {
            return type;
        }
        return switch (entity.type()) {
            case "minecraft:chest_boat" -> ContainerType.CHEST_BOAT;
            case "minecraft:chest_minecart" -> ContainerType.MINECART_CHEST;
            case "minecraft:hopper_minecart" -> ContainerType.MINECART_HOPPER;
            default -> type;
        };
    }

}
