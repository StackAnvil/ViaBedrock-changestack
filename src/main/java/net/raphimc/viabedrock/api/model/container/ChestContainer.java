/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2023-2026 RK_01/RaphiMC and contributors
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
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package net.raphimc.viabedrock.api.model.container;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.libs.mcstructs.text.TextComponent;

import java.util.Arrays;

import net.raphimc.viabedrock.api.resourcepack.ui.ContainerUi;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerEnumName;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerType;
import net.raphimc.viabedrock.protocol.data.generated.bedrock.CustomBlockTags;
import net.raphimc.viabedrock.protocol.model.FullContainerName;
import net.raphimc.viabedrock.protocol.rewriter.BlockStateRewriter;
import net.raphimc.viabedrock.protocol.storage.ChunkTracker;

public class ChestContainer extends Container {

    /** The largest Java chest menu. A larger logical container shows its first slots there. */
    public static final int JAVA_WINDOW_SLOTS = 54;

    private ContainerEnumName requestName;
    private final int javaSlots;

    public ChestContainer(
            final UserConnection user,
            final byte containerId,
            final TextComponent title,
            final BlockPosition position,
            final int size) {
        this(user, containerId, ContainerType.CONTAINER, title, position, size);
    }

    public ChestContainer(
            final UserConnection user,
            final byte containerId,
            final ContainerType type,
            final TextComponent title,
            final BlockPosition position,
            final int size) {
        this(user, containerId, type, title, position, size, size);
    }

    private ChestContainer(
            final UserConnection user,
            final byte containerId,
            final ContainerType type,
            final TextComponent title,
            final BlockPosition position,
            final int size,
            final int javaSlots) {
        super(
                user,
                containerId,
                type,
                title,
                position,
                size,
                CustomBlockTags.CHEST,
                CustomBlockTags.TRAPPED_CHEST,
                CustomBlockTags.BARREL,
                CustomBlockTags.SHULKER_BOX,
                CustomBlockTags.ENDER_CHEST);
        this.javaSlots = javaSlots;
        final String tag = position == null
                ? null
                : user.get(BlockStateRewriter.class)
                        .tag(user.get(ChunkTracker.class).getBlockState(position));
        this.requestName = requestName(tag);
    }

    /**
     * Creates a logical container for an actor whose metadata size exceeds every Java chest menu. Its Java menu holds
     * the first {@value #JAVA_WINDOW_SLOTS} slots, so a client without the native presentation keeps ordinary chest
     * controls for them. The model keeps every slot.
     */
    public static ChestContainer logical(
            final UserConnection user,
            final byte containerId,
            final TextComponent title,
            final int size) {
        ContainerUi.Kind.LOGICAL_CHEST.validateContainerSlots(size);
        return new ChestContainer(user, containerId, ContainerType.CONTAINER, title, null, size, JAVA_WINDOW_SLOTS);
    }

    @Override
    public void resolveBlockBinding() {
        final boolean wasBlockBound = this.isBlockBound();
        super.resolveBlockBinding();
        if (!wasBlockBound && this.isBlockBound()) {
            this.requestName = requestName(this.user.get(BlockStateRewriter.class)
                    .tag(this.user.get(ChunkTracker.class).getBlockState(this.position)));
        }
    }

    @Override
    public FullContainerName getFullContainerName(final int slot) {
        return new FullContainerName(this.requestName, null);
    }

    /** True when the container has more slots than its Java menu. */
    public boolean logical() {
        return this.javaSlots != this.size();
    }

    @Override
    public int javaSize() {
        return this.javaSlots;
    }

    @Override
    public int javaSlot(final int slot) {
        return slot >= 0 && slot < this.javaSlots ? slot : -1;
    }

    @Override
    protected BedrockItem[] itemsInJavaOrder(final BedrockItem[] items) {
        return this.logical() ? Arrays.copyOf(items, this.javaSlots) : items;
    }

    /**
     * Item stack requests and responses carry a container slot as one byte, as the native client sends it: logical
     * slot 487 becomes 231. A byte that names one logical slot resolves here. A byte shared by several slots returns
     * -1; only the request that used it can say which slot it meant.
     */
    @Override
    public int slotFromRequest(final int slot) {
        if (!this.logical()) {
            return super.slotFromRequest(slot);
        }
        final int[] aliases = this.requestSlotAliases(slot);
        return aliases.length == 1 ? aliases[0] : -1;
    }

    @Override
    public boolean ownsBedrockSlot(final FullContainerName name, final int slot) {
        if (!this.logical()) {
            return super.ownsBedrockSlot(name, slot);
        }
        // An ambiguous byte still names this container; InventoryRequestStorage selects its slot.
        return name.equals(this.getFullContainerName(0)) && this.requestSlotAliases(slot).length > 0;
    }

    /** Every logical slot whose request byte equals {@code requestSlot}. */
    public int[] requestSlotAliases(final int requestSlot) {
        if (requestSlot < 0 || requestSlot > 255) {
            return new int[0];
        }
        final int count = requestSlot < this.size() ? (this.size() - 1 - requestSlot) / 256 + 1 : 0;
        final int[] aliases = new int[count];
        for (int index = 0; index < count; index++) {
            aliases[index] = requestSlot + index * 256;
        }
        return aliases;
    }

    private static ContainerEnumName requestName(final String tag) {
        return CustomBlockTags.BARREL.equals(tag)
                ? ContainerEnumName.BarrelContainer
                : CustomBlockTags.SHULKER_BOX.equals(tag)
                        ? ContainerEnumName.ShulkerBoxContainer
                        : ContainerEnumName.LevelEntityContainer;
    }

}
