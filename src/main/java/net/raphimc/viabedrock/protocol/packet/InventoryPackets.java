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

import java.nio.charset.StandardCharsets;

import net.raphimc.viabedrock.api.model.NativeFormMessage;
import net.raphimc.viabedrock.api.model.NativeHudInputs;
import net.raphimc.viabedrock.api.model.NativeContainerMessage;
import net.raphimc.viabedrock.api.model.NativeContainerData;
import net.raphimc.viabedrock.api.model.NativeEnchantNames;
import net.raphimc.viabedrock.api.resourcepack.ui.ContainerUi;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.Tag;
import com.viaversion.nbt.tag.ListTag;
import com.viaversion.nbt.tag.StringTag;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.minecraft.Holder;
import com.viaversion.viaversion.api.minecraft.item.Item;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.remapper.PacketHandlers;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.api.type.types.version.VersionedTypes;
import com.viaversion.viaversion.exception.InformativeException;
import com.viaversion.viaversion.libs.mcstructs.converter.impl.v1_21_5.NbtConverter_v1_21_5;
import com.viaversion.viaversion.libs.mcstructs.dialog.Dialog;
import com.viaversion.viaversion.libs.mcstructs.dialog.serializer.DialogSerializer;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ServerboundPackets26_3;

import io.netty.buffer.ByteBufUtil;
import net.lenni0451.mcstructs_bedrock.forms.Form;
import net.lenni0451.mcstructs_bedrock.forms.types.ActionForm;
import net.lenni0451.mcstructs_bedrock.forms.types.CustomForm;
import net.lenni0451.mcstructs_bedrock.forms.types.ModalForm;
import net.raphimc.viabedrock.ViaBedrock;
import net.raphimc.viabedrock.protocol.storage.CommandBlockSession;
import net.raphimc.viabedrock.api.model.CommandBlockOpen;
import net.raphimc.viabedrock.api.model.container.Container;
import net.raphimc.viabedrock.api.model.container.dynamic.BundleContainer;
import net.raphimc.viabedrock.api.model.container.block.*;
import net.raphimc.viabedrock.api.model.container.player.InventoryContainer;
import net.raphimc.viabedrock.api.model.entity.ClientPlayerEntity;
import net.raphimc.viabedrock.api.model.entity.Entity;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.api.util.TextUtil;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ClientboundBedrockPackets;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.*;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.EquipmentSlot;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.FurnaceOptions;
import net.raphimc.viabedrock.protocol.model.ItemCooldown;
import net.raphimc.viabedrock.protocol.model.CreativeCatalog;
import net.raphimc.viabedrock.protocol.model.FullContainerName;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackResponseInfo;
import net.raphimc.viabedrock.protocol.model.recipe.EnchantData;
import net.raphimc.viabedrock.protocol.rewriter.GameTypeRewriter;
import net.raphimc.viabedrock.protocol.rewriter.ItemDataRewriter;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.storage.*;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;
import net.raphimc.viabedrock.protocol.types.InventoryTypes;
import net.raphimc.viabedrock.protocol.types.recipe.CraftingDataReader;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Level;
import java.util.random.RandomGenerator;

public final class InventoryPackets {

    public static final String BOOK_MOVES_CHANNEL = "viabedrock:book_moves_v2";
    private static final int MAX_BOOK_EDIT_STRING_BYTES = 768;

    public static void handleContainerClose(final UserConnection user, final Container container) {
        if (!user.get(InventoryRequestTracker.class).deferClose(container, () -> closeContainer(user, container))) {
            closeContainer(user, container);
        }
    }

    private static void closeContainer(final UserConnection user, final Container container) {
        final var inventory = user.get(InventoryTracker.class);
        if (container instanceof LecternContainer lectern) {
            lectern.sendPageUpdate();
            inventory.setCurrentContainerClosed(false);
        } else {
            container.beginClose();
        }
    }

    static boolean supportsDragChannel(final UserConnection user, final String channel) {
        final var game = user.get(GameSessionStorage.class);
        final var channels = user.get(ChannelStorage.class);
        return user.getProtocolInfo().getClientState() == State.PLAY
                && game != null && game.isInventoryServerAuthoritative()
                && channels != null && channels.hasChannel(channel);
    }

    static void sendIncrementalDragCapability(final UserConnection user) {
        if (supportsDragChannel(user, Container.INCREMENTAL_DRAG_CHANNEL)) {
            registerDragChannel(user, Container.INCREMENTAL_DRAG_CHANNEL);
        }
        if (supportsDragChannel(user, Container.CURSOR_PRESS_CHANNEL)) {
            registerDragChannel(user, Container.CURSOR_PRESS_CHANNEL);
        }
    }

    private static void registerDragChannel(final UserConnection user, final String channel) {
        final var packet = PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, user);
        packet.write(Types.STRING, "minecraft:register");
        packet.write(Types.REMAINING_BYTES, channel.getBytes(StandardCharsets.UTF_8));
        packet.send(BedrockProtocol.class);
    }

    static void handleStonecutterSelection(final PacketWrapper wrapper) {
        wrapper.cancel();
        final long playerId = wrapper.read(BedrockTypes.VAR_LONG);
        final byte containerId = wrapper.read(Types.UNSIGNED_BYTE).byteValue();
        final int recipeIndex = wrapper.read(BedrockTypes.VAR_INT);
        final InventoryTracker inventory = wrapper.user().get(InventoryTracker.class);
        final var player = wrapper.user().get(EntityTracker.class).getClientPlayer();
        if (playerId == player.uniqueId() && inventory.getCurrentContainer() instanceof StonecutterContainer stonecutter
                && stonecutter.containerId() == containerId) {
            stonecutter.applyServerSelection(recipeIndex);
        }
    }

    static void sendOpeningProgress(final UserConnection user, final Container container) {
        if (container instanceof FurnaceContainer furnace) {
            PacketFactory.sendJavaContainerProperties(user, container, (short) 3, (short) furnace.cookingFamily().cookingDuration());
        } else if (container instanceof BrewingStandContainer) {
            // Java 26.3 requires both totals. Bedrock supplies the fuel capacity when it opens the stand.
            PacketFactory.sendJavaContainerProperties(user, container, (short) 2, (short) 400);
            if (container.getData(2) == null) {
                PacketFactory.sendJavaContainerProperties(user, container, (short) 3, (short) 20);
            }
        }
        for (int id = 0; id < 3; id++) {
            final Integer value = container.getData(id);
            if (value != null) {
                PacketFactory.sendJavaContainerProperties(user, container, container.translateContainerData(id), value.shortValue());
            }
        }
    }

    static void handleContainerData(final PacketWrapper wrapper) {
        final byte containerId = wrapper.read(Types.BYTE);
        final int id = wrapper.read(BedrockTypes.VAR_INT);
        final int value = wrapper.read(BedrockTypes.VAR_INT);
        final InventoryTracker inventory = wrapper.user().get(InventoryTracker.class);
        final Container container = inventory.getContainerClientbound(containerId, null, null);
        if (container == null) {
            inventory.recordOpeningProperty(containerId, id, value);
            wrapper.cancel();
            return;
        }
        // Preserve the native int32 values before the Java compatibility projection.
        // Progress updates must not change the item revision used for request recovery.
        container.setData(id, value);
        if (container instanceof BrewingStandContainer && inventory.getCurrentContainer() == container) {
            final var channels = wrapper.user().get(ChannelStorage.class);
            if (channels.hasChannel(NativeContainerMessage.WORKSTATIONS_CHANNEL) && channels.hasChannel(NativeContainerData.CHANNEL)) {
                final var update = wrapper.user().get(NativeContainerUiState.class).updateData(
                        Byte.toUnsignedInt(container.javaContainerId()), ContainerUi.Kind.BREWING_STAND, ContainerPresentation.nativeContainerData(container));
                if (update != null) {
                    final var data = PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, wrapper.user());
                    data.write(Types.STRING, NativeContainerData.CHANNEL);
                    data.write(NativeContainerData.TYPE, update);
                    data.send(BedrockProtocol.class);
                }
            }
        }
        final short javaId = container.translateContainerData(id);
        if (javaId < 0) {
            wrapper.cancel();
            NativeCookingUiState.after(wrapper);
            return;
        }
        wrapper.write(Types.VAR_INT, Byte.toUnsignedInt(container.javaContainerId()));
        wrapper.write(Types.SHORT, javaId);
        wrapper.write(Types.SHORT, (short) value);
        NativeCookingUiState.after(wrapper);
    }

    static void handleFurnaceOptions(final PacketWrapper wrapper) {
        final var options = wrapper.read(BedrockTypes.FURNACE_OPTIONS);
        final var preferences = wrapper.user().get(InventoryOptionsStorage.class);
        if (!preferences.apply(options)) {
            wrapper.cancel();
            return;
        }
        preferences.writeJavaSettings(wrapper);
        InventoryOptionsStorage.sendNativeUpdate(wrapper.user(), options);
        NativeCookingUiState.after(wrapper);
    }

    static void handleInventoryOptions(final PacketWrapper wrapper) {
        final var preferences = wrapper.user().get(InventoryOptionsStorage.class);
        preferences.applyInventory(wrapper.read(BedrockTypes.INVENTORY_OPTIONS), craftingInventory(wrapper.user()));
        preferences.writeJavaSettings(wrapper);
    }

    private static boolean craftingInventory(final UserConnection user) {
        final var container = user.get(InventoryTracker.class).getCurrentContainer();
        return container != null && container.type() == ContainerType.WORKBENCH;
    }

    static void handleJavaRecipeBookSettings(final PacketWrapper wrapper) {
        final int bookType = wrapper.read(Types.VAR_INT);
        final boolean open = wrapper.read(Types.BOOLEAN);
        final boolean filtering = wrapper.read(Types.BOOLEAN);
        if (bookType == 0) {
            wrapper.setPacketType(ServerboundBedrockPackets.SET_PLAYER_INVENTORY_OPTIONS);
            wrapper.write(BedrockTypes.INVENTORY_OPTIONS, wrapper.user().get(InventoryOptionsStorage.class)
                    .changeJavaInventoryBook(craftingInventory(wrapper.user()), open, filtering));
            return;
        }
        final var options = wrapper.user().get(InventoryOptionsStorage.class)
                .changeJavaFurnaceBook(bookType, open, filtering);
        if (options == null) {
            wrapper.cancel();
        } else {
            wrapper.write(BedrockTypes.FURNACE_OPTIONS, options);
            InventoryOptionsStorage.sendNativeUpdate(wrapper.user(), options);
            NativeCookingUiState.sendUpdate(wrapper.user());
        }
    }

    static void handleNativeFurnaceOptions(final UserConnection user, final FurnaceOptions options) {
        final var preferences = user.get(InventoryOptionsStorage.class);
        if (!preferences.apply(options)) {
            return;
        }
        final var packet = PacketWrapper.create(ServerboundBedrockPackets.SET_PLAYER_FURNACE_OPTIONS, user);
        packet.write(BedrockTypes.FURNACE_OPTIONS, options);
        packet.sendToServer(BedrockProtocol.class);
        preferences.sendJavaSettings(user);
        InventoryOptionsStorage.sendNativeUpdate(user, options);
        NativeCookingUiState.sendUpdate(user);
    }

    static void handleContainerClose(final PacketWrapper wrapper) {
        final ContainerType containerType =
                ContainerType.getByValue(
                        wrapper.read(Types.BYTE)); // type
        final boolean serverInitiated =
                wrapper.read(Types.BOOLEAN); // server initiated

        final byte containerId = (byte) (int) wrapper.get(Types.VAR_INT, 0);
        final CommandBlockSession command = wrapper.user().get(CommandBlockSession.class);
        if (command != null && command.matches(containerId)) {
            WorldPackets.sendNativeCommandScreen(wrapper.user(), new CommandBlockOpen(false, command.containerId(), null));
            wrapper.user().remove(CommandBlockSession.class);
            wrapper.cancel();
            return;
        }

        final InventoryTracker inventoryTracker =
                wrapper.user().get(InventoryTracker.class);
        // A server close can cross the client's close in flight. Once Java has dismissed the menu,
        // either matching close retires the pending container without closing another Java screen.
        final Container current = inventoryTracker.getCurrentContainer();
        final boolean closeCurrent = serverInitiated && current != null;
        final Container container = closeCurrent ? current : inventoryTracker.getPendingCloseContainer();
        // A reopened menu may keep its Java window while Bedrock assigns a new ID.
        if (container == null || container.type() == ContainerType.VIRTUAL_CONTAINER || container.containerId() != containerId) {
            wrapper.cancel();
            return;
        }

        if (serverInitiated && containerType != container.type()) {
            ViaBedrock.getPlatform()
                    .getLogger()
                    .log(
                            Level.WARNING,
                            "Server tried to close container, but"
                                + " container type was not correct");
            wrapper.cancel();
            return;
        }
        final var screens = wrapper.user().get(PlayerInventoryScreenTracker.class);
        final boolean correlatedClose = container instanceof InventoryContainer && screens != null && screens.ownsClose();
        if (container instanceof CartographyContainer cartography) {
            cartography.closeNameDialog();
        }
        inventoryTracker.setCurrentContainerClosed(closeCurrent);
        if (correlatedClose || !closeCurrent) {
            wrapper.cancel();
        } else if (container.containerId() != container.javaContainerId()) {
            wrapper.set(Types.VAR_INT, 0, Byte.toUnsignedInt(container.javaContainerId()));
        }
    }

    static void handlePlayerArmorDamage(final PacketWrapper wrapper) {
        final UserConnection user = wrapper.user();
        if (!user.get(GameSessionStorage.class).isInventoryServerAuthoritative()) {
            wrapper.cancel();
            return;
        }
        final int size = wrapper.read(BedrockTypes.UNSIGNED_VAR_INT);
        if (size <= 0 || size > 5) { // PlayerArmorDamagePacketPayload allows at most five pairs.
            wrapper.cancel();
            return;
        }

        // Decode the entire update before changing equipment. A rejected packet must not leave a partial prediction.
        final Container armor = user.get(InventoryTracker.class).getArmorContainer();
        final var updates = new LinkedHashMap<SharedTypes_Legacy_ArmorSlot, BedrockItem>();
        for (int i = 0; i < size; i++) {
            final int slot = wrapper.read(BedrockTypes.VAR_INT);
            final SharedTypes_Legacy_ArmorSlot armorSlot = SharedTypes_Legacy_ArmorSlot.getByValue(slot);
            if (armorSlot == null) {
                ViaBedrock.getPlatform().getLogger().warning("Unknown SharedTypes_Legacy_ArmorSlot: " + slot);
                wrapper.cancel();
                return;
            }
            final short damage = wrapper.read(BedrockTypes.SHORT_LE);
            final BedrockItem current = slot < armor.size() ? armor.getItem(slot) : BedrockItem.empty();
            updates.put(armorSlot, current.isEmpty() ? current : damagedArmor(current, damage));
        }
        applyArmorChanges(wrapper, armor, updates);
    }

    static void handleHurtArmor(final PacketWrapper wrapper, final RandomGenerator random) {
        final UserConnection user = wrapper.user();
        final GameSessionStorage game = user.get(GameSessionStorage.class);
        if (game.isInventoryServerAuthoritative()) {
            wrapper.cancel();
            return;
        }

        final var cause = SharedTypes_Legacy_ActorDamageCause.getByValue(wrapper.read(BedrockTypes.VAR_INT));
        final int damage = wrapper.read(BedrockTypes.VAR_INT);
        // The 2259 client consumes this field but sends every armor slot to the wear calculation.
        wrapper.read(BedrockTypes.UNSIGNED_VAR_LONG);
        final var player = user.get(EntityTracker.class).getClientPlayer();
        if (cause == null || !damagesArmor(cause) || player.gameType() == GameType.Spectator
                || GameTypeRewriter.isCreativeMode(player.gameType(), game.getLevelGameType())) {
            wrapper.cancel();
            return;
        }

        final boolean fire = switch (cause) {
            case Fire, FireTick, Lava, Magma -> true;
            default -> false;
        };
        final int wear = Math.max(1, damage / 4);
        final var items = user.get(ItemRewriter.class);
        final var armor = user.get(InventoryTracker.class).getArmorContainer();
        final var updates = new LinkedHashMap<SharedTypes_Legacy_ArmorSlot, BedrockItem>();
        for (int slot = 0; slot < armor.size(); slot++) {
            final BedrockItem current = armor.getItem(slot);
            if (current.isEmpty() || current.tag() != null && current.tag().getByte("Unbreakable") != 0) {
                continue;
            }

            final var properties = items.armorData(current);
            if (properties.maxDurability() == 0 || fire && properties.fireResistant()) {
                continue;
            }
            // One damage roll per piece and hit, regardless of how many durability points the hit costs.
            final int level = current.enchantmentLevel(Enchant_Type.Unbreaking);
            if (level > 0 && random.nextInt(100) >= 60 + 40 / (level + 1)) {
                continue;
            }

            final int previous = current.tag() != null ? current.tag().getInt("Damage") : 0;
            final int next = previous + wear;
            final var armorSlot = SharedTypes_Legacy_ArmorSlot.getByValue(slot);
            updates.put(armorSlot, next > properties.maxDurability() ? BedrockItem.empty() : damagedArmor(current, next));
        }
        applyArmorChanges(wrapper, armor, updates);
    }

    private static boolean damagesArmor(final SharedTypes_Legacy_ActorDamageCause cause) {
        return switch (cause) {
            case Override, Suffocation, Fall, FireTick, Drowning, Void, SelfDestruct, Magic, Wither, Starve,
                    FlyIntoWall, Freezing, Stalagmite, SonicBoom -> false;
            default -> true;
        };
    }

    private static BedrockItem damagedArmor(final BedrockItem current, final int damage) {
        final BedrockItem copy = current.copy();
        if (copy.tag() == null) {
            copy.setTag(new CompoundTag());
        }
        copy.tag().putInt("Damage", damage);
        return copy;
    }

    private static void applyArmorChanges(final PacketWrapper wrapper, final Container armor,
                                          final Map<SharedTypes_Legacy_ArmorSlot, BedrockItem> updates) {
        if (updates.isEmpty()) {
            wrapper.cancel();
            return;
        }

        final UserConnection user = wrapper.user();
        wrapper.write(Types.VAR_INT, user.get(EntityTracker.class).getClientPlayer().javaId());
        int remaining = updates.size();
        for (final var update : updates.entrySet()) {
            final int index = update.getKey().getValue();
            final BedrockItem item = update.getValue();
            if (index < armor.size() && !armor.getItem(index).isEmpty()) {
                // A failed click can restore the rest of the armor snapshot. This slot now belongs to the server.
                armor.setServerItem(index, item);
            }

            final EquipmentSlot slot = switch (update.getKey()) {
                case Head -> EquipmentSlot.HEAD;
                case Torso -> EquipmentSlot.CHEST;
                case Legs -> EquipmentSlot.LEGS;
                case Feet -> EquipmentSlot.FEET;
                case Body -> EquipmentSlot.BODY;
            };
            wrapper.write(Types.BYTE, (byte) (slot.ordinal() | (--remaining > 0 ? 0x80 : 0)));
            wrapper.write(VersionedTypes.V26_4.item, user.get(ItemRewriter.class).javaItem(item));
        }
    }

    public static void register(final BedrockProtocol protocol) {
        protocol.registerClientbound(ClientboundBedrockPackets.STONECUTTER_SET_RECIPE, null,
                InventoryPackets::handleStonecutterSelection);
        protocol.registerClientbound(ClientboundBedrockPackets.PLAYER_START_ITEM_COOLDOWN,
                ClientboundPackets26_4.COOLDOWN, wrapper -> {
                    final String category;
                    final int ticks;
                    try {
                        category = wrapper.read(BedrockTypes.STRING);
                        ticks = wrapper.read(BedrockTypes.VAR_INT);
                        if (wrapper.read(Types.REMAINING_BYTES).length != 0) {
                            wrapper.cancel();
                            return;
                        }
                    } catch (final InformativeException malformed) {
                        wrapper.cancel();
                        return;
                    }
                    wrapper.write(Types.STRING, ItemCooldown.javaGroup(category));
                    wrapper.write(Types.VAR_INT, Math.max(0, ticks));
                });
        protocol.registerClientbound(ClientboundBedrockPackets.CREATIVE_CONTENT, null, wrapper -> {
            wrapper.cancel();
            final ItemRewriter itemRewriter = wrapper.user().get(ItemRewriter.class);
            final List<CreativeCatalog.Group> creativeGroups = new ArrayList<>();
            final List<CreativeCatalog.Entry> creativeEntries = new ArrayList<>();
            try {
                final int groups = wrapper.read(BedrockTypes.UNSIGNED_VAR_INT);
                if (groups < 0) {
                    return;
                }
                for (int i = 0; i < groups; i++) {
                    final int category = wrapper.read(Types.UNSIGNED_BYTE);
                    final String name = wrapper.read(BedrockTypes.STRING);
                    final BedrockItem icon = CreativeInventoryPackets.readCreativeItem(wrapper, itemRewriter);
                    creativeGroups.add(new CreativeCatalog.Group(category, name, icon, itemRewriter.javaItem(icon)));
                }

                final int entries = wrapper.read(BedrockTypes.UNSIGNED_VAR_INT);
                if (entries < 0) {
                    return;
                }
                for (int i = 0; i < entries; i++) {
                    final int netId = wrapper.read(BedrockTypes.UNSIGNED_VAR_INT);
                    final BedrockItem item = CreativeInventoryPackets.readCreativeItem(wrapper, itemRewriter);
                    final int groupIndex = wrapper.read(BedrockTypes.UNSIGNED_VAR_INT);
                    if (!item.isEmpty()) {
                        final Item javaItem = itemRewriter.javaItem(item);
                        if (javaItem.isEmpty()) {
                            continue;
                        }
                        final String bedrockName = itemRewriter.itemIdentifier(item);
                        final String javaName = BedrockProtocol.MAPPINGS.getJavaItems().inverse().get(javaItem.identifier());
                        final boolean canonical = Objects.equals(bedrockName, javaName);
                        creativeEntries.add(new CreativeCatalog.Entry(netId, groupIndex, item, javaItem,
                                !canonical, canonical));
                    }
                }
                if (wrapper.read(Types.REMAINING_BYTES).length != 0) {
                    return;
                }
            } catch (final InformativeException | IndexOutOfBoundsException | IllegalArgumentException malformed) {
                // Keep the last complete catalog so open creative slots retain their network IDs.
                return;
            }
            itemRewriter.setCreativeCatalog(creativeGroups, creativeEntries);
        });
        protocol.registerClientbound(ClientboundBedrockPackets.VIRTUAL_CONTAINER_OPEN,
                ClientboundPackets26_4.OPEN_SCREEN, ContainerPackets::handleVirtualOpen);
        protocol.registerClientbound(ClientboundBedrockPackets.VIRTUAL_CONTAINER_CLOSE, null, ContainerPackets::handleVirtualClose);
        protocol.registerClientbound(
                ClientboundBedrockPackets.CONTAINER_OPEN,
                ClientboundPackets26_4.OPEN_SCREEN,
                ContainerPackets::handleOpen);
        protocol.registerClientbound(
                ClientboundBedrockPackets.CONTAINER_CLOSE,
                ClientboundPackets26_4.CONTAINER_CLOSE,
                new PacketHandlers() {
                    @Override
                    protected void register() {
                        map(Types.BYTE, Types.VAR_INT); // container id
                        handler(InventoryPackets::handleContainerClose);
                    }
                });
        protocol.registerClientbound(ClientboundBedrockPackets.UPDATE_EQUIP,
                ClientboundPackets26_4.MOUNT_SCREEN_OPEN, ContainerPackets::handleUpdateEquip);
        protocol.registerClientbound(
                ClientboundBedrockPackets.INVENTORY_CONTENT,
                ClientboundPackets26_4.CONTAINER_SET_CONTENT,
                wrapper -> {
                    final ItemRewriter itemRewriter = wrapper.user().get(ItemRewriter.class);
                    final int containerId;
                    final BedrockItem[] items;
                    final FullContainerName containerName;
                    final BedrockItem storageItem;
                    try {
                        containerId = wrapper.read(BedrockTypes.UNSIGNED_VAR_INT); // container id
                        items = wrapper.read(itemRewriter.newItemArrayType()); // items
                        containerName = wrapper.read(BedrockTypes.FULL_CONTAINER_NAME); // container name
                        storageItem = wrapper.read(itemRewriter.newItemType()); // storage item
                        if (wrapper.read(Types.REMAINING_BYTES).length != 0) {
                            wrapper.cancel();
                            return;
                        }
                    } catch (final InformativeException malformed) {
                        wrapper.cancel();
                        return;
                    }
                    final InventoryTracker inventoryTracker =
                            wrapper.user().get(InventoryTracker.class);
                    final Container container =
                            inventoryTracker.getContainerClientbound(
                                    (byte) containerId, containerName, storageItem);
                    if (container != null) {
                        container.retainStackIdentities(items);
                    }
                    if (container != null && container.setItems(items)) {
                        if (container == inventoryTracker.getInventoryContainer()) {
                            for (BedrockItem item : items) {
                                itemRewriter.requestUninitializedMap(item);
                            }
                        }
                        container.markServerUpdate();
                        if (container == inventoryTracker.getHudContainer()
                                && inventoryTracker.getCurrentContainer() instanceof CartographyContainer cartography
                                && items.length > 13) {
                            cartography.setItems(new BedrockItem[]{items[12], items[13], BedrockItem.empty()});
                            cartography.markServerUpdate();
                            PacketFactory.sendJavaContainerSetContent(wrapper.user(), cartography);
                        }
                        wrapper.user().get(InventoryRequestTracker.class)
                                .handleAuthoritativeContent(container);
                        wrapper.user().get(InventoryRequestTracker.class)
                                .handleLegacyOffhandUpdate(container);
                        wrapper.user().get(InventoryRequestTracker.class)
                                .handleLegacyCursorPlacementUpdate(container);
                        if (container.type() == ContainerType.HUD) {
                            inventoryTracker.getInventoryContainer().updateCraftingOutput();
                        }
                        if (container instanceof StonecutterContainer stonecutter) {
                            stonecutter.refreshInput();
                            wrapper.cancel();
                            return;
                        }
                        PacketFactory.writeJavaContainerSetContent(wrapper, container);
                        PacketFactory.sendJavaCursorForHudUpdate(wrapper.user(), container);
                        NativeCookingUiState.after(wrapper);
                    } else {
                        wrapper.cancel();
                    }
                });
        protocol.registerClientbound(
                ClientboundBedrockPackets.INVENTORY_SLOT,
                ClientboundPackets26_4.CONTAINER_SET_SLOT,
                wrapper -> {
                    final ItemRewriter itemRewriter = wrapper.user().get(ItemRewriter.class);
                    final int containerId;
                    final int slot;
                    final FullContainerName containerName;
                    final BedrockItem storageItem;
                    final BedrockItem item;
                    try {
                        containerId = wrapper.read(BedrockTypes.UNSIGNED_VAR_INT); // container id
                        slot = wrapper.read(BedrockTypes.UNSIGNED_VAR_INT); // slot
                        containerName = wrapper.read(BedrockTypes.OPTIONAL_FULL_CONTAINER_NAME); // container name
                        storageItem = wrapper.read(itemRewriter.optionalNewItemType()); // storage item
                        item = wrapper.read(itemRewriter.newItemType()); // item
                        // InventorySlot carries a compressed uint8. Validate it before narrowing.
                        if (containerId < 0 || containerId > 255 || wrapper.read(Types.REMAINING_BYTES).length != 0) {
                            wrapper.cancel();
                            return;
                        }
                    } catch (final InformativeException malformed) {
                        wrapper.cancel();
                        return;
                    }
                    final InventoryTracker inventoryTracker =
                            wrapper.user().get(InventoryTracker.class);
                    final Container container =
                            inventoryTracker.getContainerClientboundSlot(
                                    (byte) containerId, slot, containerName, storageItem);
                    if (container != null) {
                        container.retainStackIdentity(slot, item);
                    }
                    if (container != null && container.setServerItem(slot, item)) {
                        if (container == inventoryTracker.getInventoryContainer()) {
                            itemRewriter.requestUninitializedMap(item);
                        }
                        wrapper.user().get(InventoryRequestTracker.class)
                                .handleAuthoritativeSlot(container, slot);
                        if (wrapper.user().get(InventoryRequestTracker.class)
                                .handleLegacyOffhandUpdate(container)) {
                            wrapper.setPacketType(ClientboundPackets26_4.CONTAINER_SET_CONTENT);
                            PacketFactory.writeJavaContainerSetContent(
                                    wrapper, inventoryTracker.getInventoryContainer());
                            return;
                        }
                        if (wrapper.user().get(InventoryRequestTracker.class)
                                .handleLegacyCursorPlacementUpdate(container)) {
                            wrapper.setPacketType(ClientboundPackets26_4.CONTAINER_SET_CONTENT);
                            PacketFactory.writeJavaContainerSetContent(
                                    wrapper, inventoryTracker.getInventoryContainer());
                            return;
                        }
                        if (container instanceof CraftingTableContainer table && slot >= 32 && slot <= 40) {
                            table.refreshOutput();
                            wrapper.cancel();
                            return;
                        }
                        if (container.type() == ContainerType.HUD
                                && ((slot >= 28 && slot <= 31) || slot == 50)) {
                            inventoryTracker.getInventoryContainer().refreshCraftingOutput();
                            wrapper.cancel();
                            return;
                        }
                        if (container instanceof StonecutterContainer stonecutter && slot == 3) {
                            stonecutter.refreshInput();
                            wrapper.cancel();
                            return;
                        }
                        final boolean bundleOnCursor = container instanceof BundleContainer bundle
                                && bundle.javaHoldingContainer() == inventoryTracker.getHudContainer()
                                && bundle.javaSlot(slot) == 0;
                        if ((container.type() == ContainerType.HUD && slot == 0) || bundleOnCursor) { // cursor item
                            wrapper.setPacketType(ClientboundPackets26_4.SET_CURSOR_ITEM);
                        } else {
                            PacketFactory.sendNativeContainerItems(wrapper.user(), container);
                            if (container.javaSlot(slot) < 0) {
                                wrapper.cancel();
                                return;
                            }
                            wrapper.write(
                                    Types.VAR_INT,
                                    (int) container.javaContainerId()); // container id
                            wrapper.write(Types.VAR_INT, 0); // revision
                            wrapper.write(Types.SHORT, (short) container.javaSlot(slot)); // slot
                        }
                        wrapper.write(
                                VersionedTypes.V26_4.item, container.getJavaItem(slot)); // item
                        NativeCookingUiState.after(wrapper);
                    } else {
                        wrapper.cancel();
                    }
                });
        protocol.registerClientbound(
                ClientboundBedrockPackets.MODAL_FORM_REQUEST,
                ClientboundPackets26_4.SHOW_DIALOG,
                FormPackets::handleModalFormRequest);
        protocol.registerClientbound(ClientboundBedrockPackets.SERVER_SETTINGS_RESPONSE, ClientboundPackets26_4.CUSTOM_PAYLOAD,
                FormPackets::handleServerSettingsResponse);
        protocol.registerClientbound(
                ClientboundBedrockPackets.CLOSE_FORM,
                ClientboundPackets26_4.CLEAR_DIALOG,
                wrapper -> {
                    if (wrapper.read(Types.REMAINING_BYTES).length != 0) {
                        wrapper.cancel();
                        return;
                    }
                    final InventoryTracker inventoryTracker =
                            wrapper.user().get(InventoryTracker.class);
                    if (inventoryTracker.getCurrentForm() == null) {
                        // CLEAR_DIALOG would also dismiss an unrelated Java dialog, including the server settings editor.
                        wrapper.cancel();
                        return;
                    }
                    if (inventoryTracker.hasNativeForm() && ResourcePackStorage.nativeUiContext(wrapper.user(), NativeFormMessage.CLOSE_CHANNEL) != 0) {
                        wrapper.setPacketType(ClientboundPackets26_4.CUSTOM_PAYLOAD);
                        wrapper.write(Types.STRING, NativeFormMessage.CLOSE_CHANNEL);
                        wrapper.write(Types.INT, inventoryTracker.beginFormExit());
                        return;
                    }
                    // A repeated close still targets the exiting screen, even if a replacement is queued.
                    if (inventoryTracker.awaitingFormExit()) {
                        wrapper.cancel();
                        return;
                    }
                    inventoryTracker.closeCurrentForm();
                });
        protocol.registerClientbound(
                ClientboundBedrockPackets.PLAYER_HOTBAR,
                ClientboundPackets26_4.SET_HELD_SLOT,
                wrapper -> {
                    final int slot;
                    final byte containerId;
                    final boolean select;
                    try {
                        slot = wrapper.read(BedrockTypes.UNSIGNED_VAR_INT);
                        containerId = wrapper.read(Types.BYTE);
                        select = wrapper.read(Types.BOOLEAN);
                        if (wrapper.read(Types.REMAINING_BYTES).length != 0) {
                            wrapper.cancel();
                            return;
                        }
                    } catch (final InformativeException malformed) {
                        wrapper.cancel();
                        return;
                    }

                    final InventoryContainer inventory = wrapper.user().get(InventoryTracker.class).getInventoryContainer();
                    if (select && containerId == inventory.containerId() && inventory.setSelectedHotbarSlot(slot)) {
                        wrapper.write(Types.VAR_INT, slot);
                    } else {
                        wrapper.cancel();
                    }
                });
        protocol.registerClientbound(
                ClientboundBedrockPackets.CONTAINER_REGISTRY_CLEANUP,
                null,
                wrapper -> {
                    wrapper.cancel();
                    final InventoryTracker inventoryTracker =
                            wrapper.user().get(InventoryTracker.class);
                    final FullContainerName[] removedContainers;
                    try {
                        removedContainers = wrapper.read(BedrockTypes.FULL_CONTAINER_NAME_ARRAY);
                        if (removedContainers.length > 1000 || wrapper.read(Types.REMAINING_BYTES).length != 0) {
                            return;
                        }
                    } catch (final InformativeException malformed) {
                        return;
                    }
                    // A held bundle still receives slot deltas without a storage item after cleanup.
                    for (final FullContainerName containerName : removedContainers) {
                        final BundleContainer bundle = inventoryTracker.getDynamicContainer(containerName);
                        if (bundle != null && bundle.javaHoldingContainer() == null) {
                            inventoryTracker.removeDynamicContainer(containerName);
                        }
                    }
                });
        protocol.registerClientbound(
                ClientboundBedrockPackets.SET_PLAYER_FURNACE_OPTIONS,
                ClientboundPackets26_4.RECIPE_BOOK_SETTINGS,
                InventoryPackets::handleFurnaceOptions);
        protocol.registerClientbound(
                ClientboundBedrockPackets.SET_PLAYER_INVENTORY_OPTIONS,
                ClientboundPackets26_4.RECIPE_BOOK_SETTINGS,
                InventoryPackets::handleInventoryOptions);
        protocol.registerClientbound(
                ClientboundBedrockPackets.CRAFTING_DATA,
                null,
                wrapper -> {
                    wrapper.cancel();
                    final CraftingDataTracker tracker =
                            wrapper.user().get(CraftingDataTracker.class);
                    final CraftingDataReader.Data data = CraftingDataReader.read(wrapper);
                    tracker.updateCraftingDataList(data.recipes(), data.clearRecipes());
                    tracker.updateBrewingReagents(data.brewingReagents(), data.clearRecipes());
                    final InventoryTracker inventory = wrapper.user().get(InventoryTracker.class);
                    inventory.getInventoryContainer().refreshCraftingOutput();
                    final Container current = inventory.getCurrentContainer();
                    if (current instanceof CraftingTableContainer table) {
                        table.refreshOutput();
                    } else if (current instanceof StonecutterContainer stonecutter) {
                        stonecutter.refreshInput();
                    } else if (current instanceof SmithingContainer smithing) {
                        smithing.refreshOutput();
                    }
                    tracker.sendJavaUpdateRecipes(wrapper.user());
                    NativeCookingUiState.sendUpdate(wrapper.user());
                    if (wrapper.user().get(InventoryTracker.class).getCurrentContainer() instanceof CartographyContainer cartography) {
                        cartography.refresh();
                    }
                });
        protocol.registerClientbound(
                ClientboundBedrockPackets.UNLOCKED_RECIPES,
                null,
                wrapper -> {
                    wrapper.cancel();
                    final int type = wrapper.read(BedrockTypes.INT_LE);
                    if (type < 1 || type > 4) {
                        return;
                    }
                    final int count = wrapper.read(BedrockTypes.UNSIGNED_VAR_INT);
                    if (count < 0) {
                        return;
                    }
                    final List<String> ids = new ArrayList<>();
                    for (int i = 0; i < count; i++) {
                        ids.add(wrapper.read(BedrockTypes.STRING));
                    }
                    final CraftingDataTracker tracker =
                            wrapper.user().get(CraftingDataTracker.class);
                    final ClientPlayerEntity player = wrapper.user().get(EntityTracker.class).getClientPlayer();
                    final GameRulesStorage rules = wrapper.user().get(GameRulesStorage.class);
                    final Map<CraftingDataStorage, BedrockItem> toasts = player == null ? Map.of() : tracker.recipeToasts(type, ids,
                            GameTypeRewriter.isCreativeMode(player.gameType(), wrapper.user().get(GameSessionStorage.class).getLevelGameType()),
                            Boolean.TRUE.equals(rules.getGameRule("recipesUnlock")), Boolean.TRUE.equals(rules.getGameRule("showRecipeMessages")));
                    tracker.updateUnlockedRecipes(type, ids);
                    if (!toasts.isEmpty() && ResourcePackStorage.nativeUiContext(wrapper.user(), HudPackets.hudChannel(wrapper.user(), NativeHudInputs.Kind.TOAST)) != 0) {
                        // A native UI frontend shows the native recipe toast instead of Java's.
                        final var items = tracker.recipeToastItems(toasts);
                        if (!items.isEmpty()) {
                            HudPackets.presentToast(wrapper.user(), wrapper.user().get(NativeToastQueue.class)
                                    .add(new NativeToastQueue.RecipeUnlock(items)));
                        }
                        tracker.sendJavaUpdateRecipes(wrapper.user());
                    } else {
                        tracker.sendJavaUpdateRecipes(wrapper.user(), toasts.keySet());
                    }
                    NativeCookingUiState.sendUpdate(wrapper.user());
                });
        protocol.registerClientbound(
                ClientboundBedrockPackets.CONTAINER_SET_DATA,
                ClientboundPackets26_4.CONTAINER_SET_DATA,
                InventoryPackets::handleContainerData);
        protocol.registerClientbound(
                ClientboundBedrockPackets.PLAYER_ENCHANT_OPTIONS,
                null,
                wrapper -> {
                    wrapper.cancel();
                    final int size = wrapper.read(BedrockTypes.UNSIGNED_VAR_INT);
                    if (size < 0 || size > ContainerUi.Kind.ENCHANT_OPTIONS) {
                        throw new IllegalArgumentException("Invalid enchanting option count " + size);
                    }
                    final List<String> names = new ArrayList<>(size);
                    final List<EnchantData> options = new ArrayList<>(size);
                    for (int i = 0; i < size; i++) {
                        final int cost = Byte.toUnsignedInt(wrapper.read(Types.BYTE));
                        // ItemEnchants.Slot describes the item. The row and recipe ID select the offer.
                        wrapper.read(BedrockTypes.INT_LE);
                        final List<EnchantData.Enchantment> enchantments = new ArrayList<>();
                        for (int group = 0; group < 3; group++) {
                            final int count = wrapper.read(BedrockTypes.UNSIGNED_VAR_INT);
                            if (count < 0) {
                                throw new IllegalArgumentException("Invalid enchantment count " + Integer.toUnsignedString(count));
                            }
                            for (int j = 0; j < count; j++) {
                                final int enchant = wrapper.read(BedrockTypes.UNSIGNED_VAR_INT);
                                final int enchantLevel =
                                        Byte.toUnsignedInt(wrapper.read(Types.BYTE));
                                enchantments.add(new EnchantData.Enchantment(enchant, enchantLevel));
                            }
                        }
                        final String name = wrapper.read(BedrockTypes.STRING);
                        if (name.length() > 256) {
                            throw new IllegalArgumentException("Enchanting option name exceeds 256 characters");
                        }
                        names.add(name);
                        final int netId = wrapper.read(BedrockTypes.UNSIGNED_VAR_INT);
                        options.add(new EnchantData(cost, enchantments, netId));
                    }
                    if (wrapper.user().get(InventoryTracker.class).getCurrentContainer()
                            instanceof EnchantmentContainer enchantment) {
                        enchantment.setEnchantData(options);
                        if (wrapper.user().get(ChannelStorage.class).hasChannel(NativeEnchantNames.CHANNEL)) {
                            final var update = wrapper.user().get(NativeContainerUiState.class)
                                    .enchantNames(Byte.toUnsignedInt(enchantment.javaContainerId()), names);
                            if (update != null) {
                                final var packet = PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, wrapper.user());
                                packet.write(Types.STRING, NativeEnchantNames.CHANNEL);
                                packet.write(NativeEnchantNames.TYPE, update);
                                packet.send(BedrockProtocol.class);
                            }
                        }
                    }
                });
        protocol.registerClientbound(
                ClientboundBedrockPackets.ITEM_STACK_RESPONSE,
                null,
                wrapper -> {
                    wrapper.cancel();
                    final ItemStackResponseInfo[] responses;
                    try {
                        responses = wrapper.read(InventoryTypes.ITEM_STACK_RESPONSES);
                        if (wrapper.read(Types.REMAINING_BYTES).length != 0) {
                            return;
                        }
                    } catch (final InformativeException malformed) {
                        return;
                    }
                    // Do not settle earlier requests if a later result is unknown.
                    for (final var response : responses) {
                        if (response.result() == null) {
                            return;
                        }
                    }
                    final InventoryRequestTracker tracker = wrapper.user().get(InventoryRequestTracker.class);
                    for (final var response : responses) {
                        tracker.handleResponse(response);
                    }
                });
        protocol.registerClientbound(
                ClientboundBedrockPackets.HURT_ARMOR,
                ClientboundPackets26_4.SET_EQUIPMENT,
                wrapper -> handleHurtArmor(wrapper, ThreadLocalRandom.current()));
        protocol.registerClientbound(
                ClientboundBedrockPackets.PLAYER_ARMOR_DAMAGE,
                ClientboundPackets26_4.SET_EQUIPMENT,
                InventoryPackets::handlePlayerArmorDamage);

        protocol.registerServerbound(
                ServerboundPackets26_3.BUNDLE_ITEM_SELECTED,
                null,
                wrapper -> {
                    wrapper.cancel();
                    final int slot = wrapper.read(Types.VAR_INT);
                    final int selectedItem = wrapper.read(Types.VAR_INT);
                    final InventoryTracker inventory = wrapper.user().get(InventoryTracker.class);
                    final Container screen = inventory.getCurrentContainer() != null
                            ? inventory.getCurrentContainer() : inventory.getInventoryContainer();
                    if (inventory.getPendingCloseContainer() != null
                            || slot < 0 || slot > Short.MAX_VALUE || selectedItem < -1) {
                        return;
                    }
                    final InventoryRequestTracker requests = wrapper.user().get(InventoryRequestTracker.class);
                    if (requests.hasPending()) {
                        if (!requests.queueBundleSelection(screen, (short) slot, selectedItem)) {
                            PacketFactory.sendJavaContainerSetContent(wrapper.user(), screen);
                        }
                    } else {
                        screen.selectBundleItem((short) slot, selectedItem);
                    }
                });
        protocol.registerServerbound(
                ServerboundPackets26_3.CONTAINER_CLICK,
                null,
                ContainerPackets::handleClick);
        protocol.registerServerbound(
                ServerboundPackets26_3.RECIPE_BOOK_CHANGE_SETTINGS,
                ServerboundBedrockPackets.SET_PLAYER_FURNACE_OPTIONS,
                InventoryPackets::handleJavaRecipeBookSettings);
        protocol.registerServerbound(
                ServerboundPackets26_3.PLACE_RECIPE,
                null,
                wrapper -> {
                    wrapper.cancel();
                    final int containerId = wrapper.read(Types.VAR_INT);
                    final int displayId = wrapper.read(Types.VAR_INT);
                    final boolean maxItems = wrapper.read(Types.BOOLEAN);
                    final InventoryTracker inventory = wrapper.user().get(InventoryTracker.class);
                    final Container container = inventory.getContainerServerbound((byte) containerId);
                    if (container instanceof CraftingTableContainer
                            || container instanceof InventoryContainer || container instanceof FurnaceContainer) {
                        final CraftingDataTracker recipes =
                                wrapper.user().get(CraftingDataTracker.class);
                        final CraftingDataStorage recipe = recipes.getDisplayedRecipe(displayId);
                        final boolean compatible = recipe != null && (container instanceof FurnaceContainer furnace
                                ? furnace.acceptsRecipe(recipe) : "crafting_table".equals(recipe.recipe().getRecipeTag()));
                        final boolean placed = compatible && switch (container) {
                            case CraftingTableContainer table -> table.handleRecipePlacement(recipe, maxItems);
                            case FurnaceContainer furnace -> furnace.handleRecipePlacement(recipe, maxItems);
                            case InventoryContainer player -> player.handleRecipePlacement(recipe, maxItems);
                            default -> false;
                        };
                        if (placed) {
                            return;
                        }
                        PacketFactory.sendJavaContainerSetContent(wrapper.user(), container);
                        if (container != inventory.getInventoryContainer()) {
                            PacketFactory.sendJavaContainerSetContent(
                                    wrapper.user(), inventory.getInventoryContainer());
                        }
                        if (compatible) {
                            recipes.sendJavaGhostRecipe(wrapper.user(), containerId, displayId);
                        }
                    }
                });
        protocol.registerServerbound(
                ServerboundPackets26_3.CONTAINER_BUTTON_CLICK,
                null,
                wrapper -> {
                    wrapper.cancel();
                    final int containerId = wrapper.read(Types.VAR_INT);
                    final int button = wrapper.read(Types.VAR_INT);
                    final InventoryTracker tracker = wrapper.user().get(InventoryTracker.class);
                    if (tracker.getPendingCloseContainer() != null) {
                        return;
                    }
                    final Container container = tracker.getContainerServerbound((byte) containerId);
                    if (container == null) {
                        return;
                    }
                    final InventoryRequestTracker requestTracker = wrapper.user().get(InventoryRequestTracker.class);
                    if (requestTracker.isRecoveringLegacyOffhand()) {
                        return;
                    }
                    if (requestTracker.hasPending() || requestTracker.isWaitingForLegacyOffhand()) {
                        if (!requestTracker.queueButtonClick(container, button)) {
                            PacketFactory.sendJavaContainerSetContent(wrapper.user(), container);
                        }
                        return;
                    }
                    if (!container.handleButtonClick(button)) {
                        PacketFactory.sendJavaContainerSetContent(wrapper.user(), container);
                    }
                });
        protocol.registerServerbound(
                ServerboundPackets26_3.SET_BEACON,
                null,
                wrapper -> {
                    wrapper.cancel();
                    final int primary =
                            wrapper.read(Types.BOOLEAN) ? wrapper.read(Types.VAR_INT) : -1;
                    final int secondary =
                            wrapper.read(Types.BOOLEAN) ? wrapper.read(Types.VAR_INT) : -1;
                    if (wrapper.user().get(InventoryTracker.class).getCurrentContainer()
                            instanceof BeaconContainer beacon) {
                        beacon.updateEffects(primary, secondary);
                    }
                });
        protocol.registerServerbound(
                ServerboundPackets26_3.RENAME_ITEM,
                null,
                wrapper -> {
                    wrapper.cancel();
                    final String name = wrapper.read(Types.STRING);
                    if (wrapper.user().get(InventoryTracker.class).getCurrentContainer()
                            instanceof AnvilContainer anvil) {
                        anvil.setRenameText(name);
                    } else if (wrapper.user().get(InventoryTracker.class).getCurrentContainer()
                            instanceof CartographyContainer cartography) {
                        cartography.setRenameText(name);
                    }
                });
        protocol.registerServerbound(
                ServerboundPackets26_3.CONTAINER_SLOT_STATE_CHANGED,
                ServerboundBedrockPackets.TOGGLE_CRAFTER_SLOT_REQUEST,
                wrapper -> {
                    final int slot = wrapper.read(Types.VAR_INT);
                    final int windowId = wrapper.read(Types.VAR_INT);
                    final boolean enabled = wrapper.read(Types.BOOLEAN);
                    if (windowId < 0 || windowId > 255 || slot < 0 || slot >= 9) {
                        wrapper.cancel();
                        return;
                    }
                    final Container container = wrapper.user().get(InventoryTracker.class).getContainerServerbound((byte) windowId);
                    if (!(container instanceof CrafterContainer) || container.position() == null || !container.getItem(slot).isEmpty()) {
                        wrapper.cancel();
                        return;
                    }
                    wrapper.write(BedrockTypes.INT_LE, container.position().x());
                    wrapper.write(BedrockTypes.INT_LE, container.position().y());
                    wrapper.write(BedrockTypes.INT_LE, container.position().z());
                    wrapper.write(Types.UNSIGNED_BYTE, (short) slot);
                    wrapper.write(Types.BOOLEAN, !enabled);
                });
        protocol.registerServerbound(
                ServerboundPackets26_3.SET_CREATIVE_MODE_SLOT,
                null,
                CreativeInventoryPackets::handleCreativeSlotPacket);
        protocol.registerServerbound(
                ServerboundPackets26_3.CUSTOM_CLICK_ACTION,
                ServerboundBedrockPackets.MODAL_FORM_RESPONSE,
                wrapper -> {
                    final String id = wrapper.read(Types.STRING); // id
                    final Tag data = wrapper.read(Types.CUSTOM_CLICK_ACTION_TAG);
                    if (data != null && !(data instanceof CompoundTag)) {
                        wrapper.cancel();
                        return;
                    }
                    final CompoundTag payload = (CompoundTag) data;
                    if (id.startsWith(CartographyContainer.NAME_RESPONSE_PREFIX)) {
                        wrapper.cancel();
                        if (wrapper.user().get(InventoryTracker.class).getCurrentContainer() instanceof CartographyContainer cartography) {
                            cartography.handleNameResponse(id, payload);
                        }
                        return;
                    }
                    if (NpcDialoguePackets.handleResponse(wrapper, id, payload)) {
                        return;
                    }
                    if (DataDrivenUiPackets.handleResponse(wrapper, id, payload)) {
                        return;
                    }
                    if (FormPackets.handleServerSettingsClick(wrapper, id, payload)) {
                        return;
                    }
                    final InventoryTracker inventoryTracker =
                            wrapper.user().get(InventoryTracker.class);
                    if (id.startsWith(NativeFormMessage.CLOSE_PREFIX)) {
                        wrapper.cancel();
                        if (payload != null && payload.isEmpty()) {
                            inventoryTracker.finishFormExit(id.substring(NativeFormMessage.CLOSE_PREFIX.length()));
                        }
                        return;
                    }
                    if (inventoryTracker.awaitingFormExit() || inventoryTracker.getCurrentForm() == null) {
                        wrapper.cancel();
                        return;
                    }

                    final Form form = inventoryTracker.getCurrentForm().right();
                    final int formId = inventoryTracker.getCurrentForm().leftInt();
                    if (!id.equals("viabedrock:form/" + formId)) {
                        wrapper.cancel();
                        return;
                    }

                    if (payload != null && (form instanceof CustomForm || form instanceof ActionForm || form instanceof ModalForm) && payload.getBoolean("fallback", false)) {
                        inventoryTracker.setNativeForm(false);
                        inventoryTracker.setCurrentFormTextLimits(List.of());
                        wrapper.cancel();
                        final Dialog dialog = FormPackets.createFormDialog(wrapper.user(), formId, form, null);
                        final PacketWrapper fallback = PacketWrapper.create(ClientboundPackets26_4.SHOW_DIALOG, wrapper.user());
                        fallback.write(Types.TRUSTED_COMPOUND_TAG_HOLDER, Holder.of((CompoundTag) DialogSerializer.V1_21_6
                                .getDirectCodec().serialize(NbtConverter_v1_21_5.INSTANCE, dialog).get()));
                        fallback.send(BedrockProtocol.class);
                        return;
                    }
                    final List<Integer> textLimits = inventoryTracker.getCurrentFormTextLimits();
                    inventoryTracker.setCurrentForm(null);
                    final String response = FormPackets.modalResponse(form, payload, textLimits);
                    wrapper.write(BedrockTypes.UNSIGNED_VAR_INT, formId); // id
                    wrapper.write(Types.BOOLEAN, response != null); // has response
                    if (response != null) {
                        wrapper.write(BedrockTypes.STRING, response + '\n'); // response
                    }
                    wrapper.write(Types.BOOLEAN, response == null); // has cancel reason
                    if (response == null) {
                        wrapper.write(Types.BYTE, (byte) ModalFormCancelReason.UserClosed.getValue()); // cancel reason
                    }
                });
        protocol.registerServerbound(
                ServerboundPackets26_3.CONTAINER_CLOSE,
                ServerboundBedrockPackets.CONTAINER_CLOSE,
                new PacketHandlers() {
                    @Override
                    protected void register() {
                        map(Types.VAR_INT, Types.BYTE); // container id
                        create(Types.BYTE, (byte) ContainerType.NONE.getValue()); // type
                        create(Types.BOOLEAN, false); // server initiated
                        handler(
                                wrapper -> {
                                    final InventoryTracker inventoryTracker =
                                            wrapper.user().get(InventoryTracker.class);
                                    final byte containerId = wrapper.get(Types.BYTE, 0);
                                    final var screens = wrapper.user().get(PlayerInventoryScreenTracker.class);
                                    if (containerId == 0 && screens != null && screens.ownsClose()) {
                                        wrapper.cancel();
                                        return;
                                    }
                                    final CommandBlockSession command = wrapper.user().get(CommandBlockSession.class);
                                    if (command != null && command.matches(containerId)) {
                                        command.beginClose();
                                        return;
                                    }
                                    final Container container =
                                            inventoryTracker.getContainerServerbound(containerId);
                                    if (container == null) {
                                        if (containerId == ContainerID.CONTAINER_ID_INVENTORY.getValue()) {
                                            wrapper.user().get(InventoryRequestTracker.class)
                                                    .clearQueuedScreenInteractions();
                                        }
                                        wrapper.cancel();
                                        return;
                                    }

                                    wrapper.cancel();
                                    handleContainerClose(wrapper.user(), container);
                                });
                    }
                });
        protocol.registerServerbound(
                ServerboundPackets26_3.EDIT_BOOK,
                null,
                wrapper -> {
                    wrapper.cancel();
                    handleBookEdit(wrapper, -1, new byte[0]);
                });
        protocol.registerServerbound(
                ServerboundPackets26_3.SET_CARRIED_ITEM,
                ServerboundBedrockPackets.MOB_EQUIPMENT,
                wrapper -> {
                    final short slot = wrapper.read(Types.SHORT); // slot
                    wrapper.user()
                            .get(InventoryTracker.class)
                            .getInventoryContainer()
                            .setSelectedHotbarSlot(slot, wrapper); // slot
                });
        protocol.registerServerbound(
                ServerboundPackets26_3.PICK_ITEM_FROM_BLOCK,
                ServerboundBedrockPackets.BLOCK_PICK_REQUEST,
                wrapper -> {
                    wrapper.passthroughAndMap(
                            Types.BLOCK_POSITION1_14, BedrockTypes.BLOCK_POSITION); // position
                    wrapper.passthrough(Types.BOOLEAN); // include data
                    wrapper.write(
                            Types.UNSIGNED_BYTE,
                            (short)
                                    9); // number of empty hotbar slots (vanilla client always sends
                    // 9)
                });
        protocol.registerServerbound(
                ServerboundPackets26_3.PICK_ITEM_FROM_ENTITY,
                ServerboundBedrockPackets.ENTITY_PICK_REQUEST,
                wrapper -> {
                    final int entityId = wrapper.read(Types.VAR_INT); // entity id
                    final boolean includeData = wrapper.read(Types.BOOLEAN); // include data

                    final Entity entity =
                            wrapper.user().get(EntityTracker.class).getEntityByJid(entityId);
                    if (entity == null) {
                        wrapper.cancel();
                        return;
                    }

                    wrapper.write(BedrockTypes.LONG_LE, entity.uniqueId()); // entity unique id
                    wrapper.write(
                            Types.UNSIGNED_BYTE,
                            (short)
                                    9); // number of empty hotbar slots (vanilla client always sends
                    // 9)
                    wrapper.write(Types.BOOLEAN, includeData); // include data
                });
    }

    // The add-on sends explicit adjacent moves and the Java save in one message.
    // Text alone cannot distinguish a moved photo from an edited caption.
    static void handleBookMoves(final PacketWrapper wrapper) {
        final int originalCount = wrapper.read(Types.VAR_INT);
        final int count = wrapper.read(Types.VAR_INT);
        if (originalCount < 1 || originalCount > ItemDataRewriter.MAX_BOOK_PAGES || count < 1 || count > 4096) {
            return;
        }
        final byte[] moves = new byte[count];
        for (int i = 0; i < count; i++) {
            moves[i] = wrapper.read(Types.BYTE);
            if (moves[i] < 0 || moves[i] + 1 >= ItemDataRewriter.MAX_BOOK_PAGES) {
                return;
            }
        }
        handleBookEdit(wrapper, originalCount, moves);
    }

    private static void handleBookEdit(final PacketWrapper wrapper, final int originalCount, final byte[] moves) {
        final int slot = wrapper.read(Types.VAR_INT);
        final int pageCount = wrapper.read(Types.VAR_INT);
        if (pageCount < 0 || pageCount > ItemDataRewriter.MAX_BOOK_PAGES) {
            return;
        }
        final List<String> pages = new ArrayList<>(pageCount);
        for (int index = 0; index < pageCount; index++) {
            final String page = wrapper.read(Types.STRING);
            if (page.length() > ItemDataRewriter.MAX_WRITABLE_PAGE_LENGTH) {
                return;
            }
            pages.add(page);
        }
        final String title = wrapper.read(Types.BOOLEAN) ? wrapper.read(Types.STRING) : null;
        if (title != null && title.length() > ItemDataRewriter.MAX_BOOK_TITLE_LENGTH) {
            return;
        }

        if (wrapper.read(Types.REMAINING_BYTES).length != 0) {
            return;
        }
        final InventoryContainer inventory = wrapper.user().get(InventoryTracker.class).getInventoryContainer();
        if (slot != inventory.getSelectedHotbarSlot()) {
            return;
        }
        final BedrockItem book = inventory.getItem(slot);
        final Integer bookId = wrapper.user().get(ItemRewriter.class).getItems().get("minecraft:writable_book");
        if (bookId == null || book.identifier() != bookId) {
            return;
        }
        if (!trySendBookEdits(wrapper.user(), slot, book, pages, title, originalCount, moves)) {
            PacketFactory.sendJavaContainerSetContent(wrapper.user(), inventory);
        }
    }

    private static boolean trySendBookEdits(final UserConnection user, final int slot, final BedrockItem book,
            final List<String> pages, final String title, final int originalCount, final byte[] moves) {
        final CompoundTag tag = book.tag() == null ? new CompoundTag() : book.tag().copy();
        final List<Tag> original = new ArrayList<>();
        if (tag.get("pages") instanceof ListTag<?> stored) {
            original.addAll(stored.getValue());
        }
        final int visibleCount = Math.min(original.size(), ItemDataRewriter.MAX_BOOK_PAGES);
        // The Java editor gives an empty book one working page.
        if (originalCount != -1 && originalCount != Math.max(1, visibleCount)) {
            return false;
        }
        // Move whole tags on the private copy, then validate all edits before sending the first swap.
        final List<PacketWrapper> edits = new ArrayList<>();
        int available = visibleCount;
        for (final int left : moves) {
            if (left + 1 >= Math.max(visibleCount, pages.size())) {
                return false;
            }
            // The server can only swap pages it already has. Append missing pages before
            // their first move and apply their final captions after all moves.
            while (available <= left + 1) {
                original.add(new CompoundTag());
                edits.add(bookPageEdit(user, slot, available++, false, "", ""));
            }
            Collections.swap(original, left, left + 1);
            final PacketWrapper swap = PacketWrapper.create(ServerboundBedrockPackets.BOOK_EDIT, user);
            swap.write(BedrockTypes.VAR_INT, slot);
            swap.write(Types.UNSIGNED_BYTE, (short) 3); // swap pages
            swap.write(BedrockTypes.VAR_INT, left);
            swap.write(BedrockTypes.VAR_INT, left + 1);
            edits.add(swap);
        }
        final var translator = user.get(ResourcePackStorage.class).getTexts().lookup();
        final ClientSettingsStorage settings = user.get(ClientSettingsStorage.class);
        final boolean filtered = settings != null && settings.textFiltering();
        // Java removes trailing empty strings before saving. Keep the positions of photos
        // and filtered pages the editor could not show, even when their captions were cleared.
        int pageCount = pages.size();
        for (int index = available - 1; index >= pages.size(); index--) {
            if (!(original.get(index) instanceof CompoundTag page)) {
                continue;
            }
            final var content = ItemDataRewriter.bookPage(page, translator);
            final String text = filtered ? content.get() : content.raw();
            // The editor also trims a cleared page whose invisible suffix still belongs to the book.
            final boolean hiddenText = text.length() > ItemDataRewriter.MAX_WRITABLE_PAGE_LENGTH
                    || text.isEmpty() && (!page.getString("text", "").isEmpty() || !page.getString("filteredText", "").isEmpty());
            if (hiddenText || !page.getString("photoname", "").isEmpty() || !page.getString("filteredPhotoname", "").isEmpty()) {
                pageCount = index + 1;
                break;
            }
        }
        final ListTag<CompoundTag> updated = new ListTag<>(CompoundTag.class);
        for (int index = 0; index < pageCount; index++) {
            final String submitted = index < pages.size() ? pages.get(index) : "";
            final boolean replace = index < available;
            final Tag existing = replace ? original.get(index) : null;
            final CompoundTag page = existing instanceof CompoundTag content ? content : new CompoundTag();
            updated.add(page);
            final var content = ItemDataRewriter.bookPage(page, translator);
            final String text = filtered ? content.get() : content.raw();
            final String visible = ItemDataRewriter.writablePageText(text);
            if (replace && submitted.equals(visible)) {
                continue;
            }

            // The Java editor only returns the visible prefix. Preserve the rest of the page and its photo.
            final String edited = submitted + text.substring(visible.length());
            final String photo = page.getString("photoname", "");
            if (ByteBufUtil.utf8Bytes(edited) > MAX_BOOK_EDIT_STRING_BYTES || ByteBufUtil.utf8Bytes(photo) > MAX_BOOK_EDIT_STRING_BYTES) {
                PacketFactory.sendJavaSystemChat(user, TextUtil.stringToNbt("Book not saved. Page " + (index + 1)
                        + " exceeds the Bedrock limit of " + MAX_BOOK_EDIT_STRING_BYTES + " bytes."));
                return false;
            }
            page.put("text", new StringTag(edited));
            page.remove("filteredText"); // The previous filter result belongs to the old text.
            page.put("photoname", new StringTag(photo));
            edits.add(bookPageEdit(user, slot, index, replace, edited, photo));
        }
        for (final PacketWrapper edit : edits) {
            edit.sendToServer(BedrockProtocol.class);
        }
        // Pages outside Java's page limit were never available to edit or delete.
        for (int index = available; index < original.size(); index++) {
            if (original.get(index) instanceof CompoundTag page) {
                updated.add(page);
            }
        }
        for (int index = available - 1; index >= pageCount; index--) {
            final PacketWrapper edit = PacketWrapper.create(ServerboundBedrockPackets.BOOK_EDIT, user);
            edit.write(BedrockTypes.VAR_INT, slot);
            edit.write(Types.UNSIGNED_BYTE, (short) 2); // delete page
            edit.write(BedrockTypes.VAR_INT, index);
            edit.sendToServer(BedrockProtocol.class);
        }
        if (title != null) {
            final PacketWrapper finish = PacketWrapper.create(ServerboundBedrockPackets.BOOK_EDIT, user);
            finish.write(BedrockTypes.VAR_INT, slot);
            finish.write(Types.UNSIGNED_BYTE, (short) 4); // finalize
            finish.write(BedrockTypes.STRING, title);
            finish.write(BedrockTypes.STRING, user.getProtocolInfo().getUsername());
            finish.write(BedrockTypes.STRING, user.get(AuthData.class).getXuid());
            finish.sendToServer(BedrockProtocol.class);
        }
        tag.put("pages", updated);
        book.setTag(tag);
        return true;
    }

    private static PacketWrapper bookPageEdit(final UserConnection user, final int slot, final int index, final boolean replace,
                                              final String edited, final String photo) {
        final PacketWrapper edit = PacketWrapper.create(ServerboundBedrockPackets.BOOK_EDIT, user);
        edit.write(BedrockTypes.VAR_INT, slot);
        edit.write(Types.UNSIGNED_BYTE, (short) (replace ? 0 : 1));
        edit.write(BedrockTypes.VAR_INT, index);
        edit.write(BedrockTypes.STRING, edited);
        edit.write(BedrockTypes.STRING, photo);
        return edit;
    }

    private InventoryPackets() { }

}
