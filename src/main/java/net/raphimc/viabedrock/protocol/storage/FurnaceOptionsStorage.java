/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.protocol.storage;

import com.viaversion.viaversion.api.connection.StorableObject;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.FurnaceLayout;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.FurnaceLeftTabIndex;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.SetPlayerFurnaceOptionsPacketPayload_FurnaceType;
import net.raphimc.viabedrock.protocol.model.FurnaceOptions;

import java.util.HashMap;
import java.util.Map;

/** Connection-local native options and the separate Java recipe-book projection. */
public final class FurnaceOptionsStorage implements StorableObject {

    private final Map<Integer, FurnaceOptions> options = new HashMap<>();
    private final BookSettings[] javaBooks = {
        new BookSettings(false, false), new BookSettings(false, false),
        new BookSettings(false, false), new BookSettings(false, false)
    };

    public FurnaceOptions options(final int furnaceType) {
        return this.options.get(furnaceType);
    }

    public boolean apply(final FurnaceOptions value) {
        this.options.put(value.furnaceType(), value);
        final int bookType = javaBook(value.furnaceType());
        if (bookType < 0) {
            return false;
        }
        final boolean open = switch (FurnaceLayout.getByValue(value.layout(), FurnaceLayout.None)) {
            case Default -> true;
            case InventoryOnly -> false;
            case None -> this.javaBooks[bookType].open();
        };
        this.javaBooks[bookType] = new BookSettings(open, value.filtering());
        return true;
    }

    /** Java can express layout and filtering, but not native tab selection. */
    public FurnaceOptions changeJavaBook(final int bookType, final boolean open, final boolean filtering) {
        if (bookType < 0 || bookType >= this.javaBooks.length) {
            return null;
        }
        this.javaBooks[bookType] = new BookSettings(open, filtering);
        final var type = switch (bookType) {
            case 1 -> SetPlayerFurnaceOptionsPacketPayload_FurnaceType.Furnace;
            case 2 -> SetPlayerFurnaceOptionsPacketPayload_FurnaceType.BlastFurnace;
            case 3 -> SetPlayerFurnaceOptionsPacketPayload_FurnaceType.Smoker;
            default -> null;
        };
        if (type == null) {
            return null;
        }
        final FurnaceOptions previous = this.options(type.getValue());
        final FurnaceOptions value = new FurnaceOptions(type.getValue(),
                previous == null ? FurnaceLeftTabIndex.None.getValue() : previous.leftTab(), filtering,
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
