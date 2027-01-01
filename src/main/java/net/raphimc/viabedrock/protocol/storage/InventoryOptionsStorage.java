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
package net.raphimc.viabedrock.protocol.storage;

import com.viaversion.viaversion.api.connection.StorableObject;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import net.raphimc.viabedrock.api.model.NativeFurnaceOptions;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.FurnaceLayout;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.InventoryLayout;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.InventoryLeftTabIndex;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.InventoryRightTabIndex;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.FurnaceLeftTabIndex;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.SetPlayerFurnaceOptionsPacketPayload_FurnaceType;
import net.raphimc.viabedrock.protocol.model.FurnaceOptions;
import net.raphimc.viabedrock.protocol.model.InventoryOptions;

import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Connection-local native options and the separate Java recipe-book projection. */
public final class InventoryOptionsStorage implements StorableObject {

    private final Map<Integer, FurnaceOptions> options = new HashMap<>();
    private boolean receivedInventoryOptions;
    private InventoryOptions inventoryOptions = new InventoryOptions(
            InventoryLeftTabIndex.RecipeSearch.getValue(), InventoryRightTabIndex.Crafting.getValue(), false,
            InventoryLayout.None.getValue(), InventoryLayout.None.getValue());
    private final BookSettings[] javaBooks = {
        new BookSettings(true, false), new BookSettings(false, false),
        new BookSettings(false, false), new BookSettings(false, false)
    };

    public InventoryOptions inventoryOptions() {
        return this.inventoryOptions;
    }

    public void applyInventory(final InventoryOptions value, final boolean crafting) {
        this.inventoryOptions = Objects.requireNonNull(value);
        this.receivedInventoryOptions = true;
        this.projectInventory(crafting);
    }

    /** Java uses one crafting book for two independent native screen layouts. */
    public boolean projectInventory(final boolean crafting) {
        final int layout = crafting ? this.inventoryOptions.craftingLayout() : this.inventoryOptions.inventoryLayout();
        // Native construction maps zero and positive out-of-range layouts to its default.
        // Both native defaults (recipe-book and creative) show the book. Negative layouts
        // have no supported native projection, so keep the previous Java visibility.
        final boolean open = layout < 0 ? this.javaBooks[0].open() : layout != InventoryLayout.InventoryOnly.getValue();
        final var settings = new BookSettings(open, this.inventoryOptions.filtering());
        final boolean changed = !settings.equals(this.javaBooks[0]);
        this.javaBooks[0] = settings;
        return changed;
    }

    /** A local tab or filter edit reports the visible layout, unless the server supplied an automatic layout. */
    public InventoryOptions changeNativeInventoryBook(final InventoryOptions requested, final boolean crafting, final int visibleLayout) {
        final int layout = crafting ? requested.craftingLayout() : requested.inventoryLayout();
        final int selected = !this.receivedInventoryOptions && layout == InventoryLayout.None.getValue() ? visibleLayout : layout;
        this.inventoryOptions = new InventoryOptions(requested.leftTab(), requested.rightTab(), requested.filtering(),
                crafting ? this.inventoryOptions.inventoryLayout() : selected, crafting ? selected : this.inventoryOptions.craftingLayout());
        this.projectInventory(crafting);
        return this.inventoryOptions;
    }

    public InventoryOptions changeJavaInventoryBook(final boolean crafting, final boolean open, final boolean filtering) {
        final int requestedLayout = (open ? InventoryLayout.Default : InventoryLayout.InventoryOnly).getValue();
        final var previous = this.inventoryOptions;
        final int oldLayout = crafting ? previous.craftingLayout() : previous.inventoryLayout();
        // A fresh screen reports its resolved layout. A server-supplied automatic layout must survive filter edits.
        final boolean initialLayout = !this.receivedInventoryOptions && oldLayout == InventoryLayout.None.getValue();
        final int layout = initialLayout || this.javaBooks[0].open() != open ? requestedLayout : oldLayout;
        this.inventoryOptions = new InventoryOptions(previous.leftTab(), previous.rightTab(), filtering,
                crafting ? previous.inventoryLayout() : layout, crafting ? layout : previous.craftingLayout());
        this.javaBooks[0] = new BookSettings(open, filtering);
        return this.inventoryOptions;
    }

    public void sendJavaSettings(final UserConnection user) {
        if (user.getProtocolInfo().getClientState() != State.PLAY) {
            return;
        }
        final var packet = PacketWrapper.create(ClientboundPackets26_4.RECIPE_BOOK_SETTINGS, user);
        this.writeJavaSettings(packet);
        packet.send(BedrockProtocol.class);
    }

    public FurnaceOptions options(final int furnaceType) {
        return this.options.get(furnaceType);
    }

    public List<FurnaceOptions> snapshot() {
        return this.options.values().stream().sorted(Comparator.comparingInt(FurnaceOptions::furnaceType)).toList();
    }

    public void sendNativeSnapshot(final UserConnection user) {
        if (!canSend(user)) {
            return;
        }
        sendNativeCapability(user, true);
        for (final FurnaceOptions value : this.snapshot()) {
            sendNativeUpdate(user, value);
        }
    }

    public static void sendNativeCapability(final UserConnection user, final boolean registered) {
        if (user.getProtocolInfo().getClientState() != State.PLAY) {
            return;
        }
        final var packet = PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, user);
        packet.write(Types.STRING, registered ? "minecraft:register" : "minecraft:unregister");
        packet.write(Types.REMAINING_BYTES, NativeFurnaceOptions.CHANNEL.getBytes(StandardCharsets.UTF_8));
        packet.send(BedrockProtocol.class);
    }

    private static boolean canSend(final UserConnection user) {
        return user.getProtocolInfo().getClientState() == State.PLAY
                && user.get(ChannelStorage.class).hasChannel(NativeFurnaceOptions.CHANNEL);
    }

    public static void sendNativeUpdate(final UserConnection user, final FurnaceOptions value) {
        if (!canSend(user)) {
            return;
        }
        final var packet = PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, user);
        packet.write(Types.STRING, NativeFurnaceOptions.CHANNEL);
        packet.write(NativeFurnaceOptions.TYPE, value);
        packet.send(BedrockProtocol.class);
    }

    public boolean apply(final FurnaceOptions value) {
        final int bookType = javaBook(value.furnaceType());
        if (bookType < 0) {
            return false;
        }
        this.options.put(value.furnaceType(), value);
        final boolean open = switch (FurnaceLayout.getByValue(value.layout(), FurnaceLayout.None)) {
            case Default -> true;
            case InventoryOnly -> false;
            case None -> this.javaBooks[bookType].open();
        };
        this.javaBooks[bookType] = new BookSettings(open, value.filtering());
        return true;
    }

    /** Java can express layout and filtering, but not native tab selection. */
    public FurnaceOptions changeJavaFurnaceBook(final int bookType, final boolean open, final boolean filtering) {
        final var type = switch (bookType) {
            case 1 -> SetPlayerFurnaceOptionsPacketPayload_FurnaceType.Furnace;
            case 2 -> SetPlayerFurnaceOptionsPacketPayload_FurnaceType.BlastFurnace;
            case 3 -> SetPlayerFurnaceOptionsPacketPayload_FurnaceType.Smoker;
            default -> null;
        };
        if (type == null) {
            return null;
        }
        this.javaBooks[bookType] = new BookSettings(open, filtering);
        final FurnaceOptions previous = this.options(type.getValue());
        final FurnaceOptions value = new FurnaceOptions(type.getValue(),
                previous == null ? FurnaceLeftTabIndex.RecipeSearch.getValue() : previous.leftTab(), filtering,
                (open ? FurnaceLayout.Default : FurnaceLayout.InventoryOnly).getValue());
        this.apply(value);
        return value;
    }

    public void writeJavaSettings(final PacketWrapper packet) {
        for (final BookSettings book : this.javaBooks) {
            packet.write(Types.BOOLEAN, book.open());
            packet.write(Types.BOOLEAN, book.filtering());
        }
    }

    private static int javaBook(final int furnaceType) {
        final var type = SetPlayerFurnaceOptionsPacketPayload_FurnaceType.getByValue(furnaceType);
        if (type == null) {
            return -1;
        }
        return switch (type) {
            case Furnace -> 1;
            case BlastFurnace -> 2;
            case Smoker -> 3;
            case None -> -1;
        };
    }

    private record BookSettings(boolean open, boolean filtering) { }

}
