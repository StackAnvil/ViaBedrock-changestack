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
package net.raphimc.viabedrock.api.model.container.block;

import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.libs.mcstructs.text.TextComponent;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.NumberTag;

import net.raphimc.viabedrock.api.chunk.BedrockBlockEntity;
import net.raphimc.viabedrock.api.model.BlockState;
import net.raphimc.viabedrock.api.model.container.Container;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerEnumName;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerType;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.TextProcessingEventOrigin;
import net.raphimc.viabedrock.protocol.data.generated.bedrock.CustomBlockTags;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.FullContainerName;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestAction;
import net.raphimc.viabedrock.protocol.model.inventory.ItemStackRequestInfo;
import net.raphimc.viabedrock.protocol.rewriter.ItemRewriter;
import net.raphimc.viabedrock.protocol.storage.ChunkTracker;
import net.raphimc.viabedrock.protocol.storage.InventoryRequestStorage;
import net.raphimc.viabedrock.protocol.storage.InventoryRequestTracker;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;

import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

public class BeaconContainer extends Container {

    private static final Set<String> BEACON_BASE = Set.of("minecraft:iron_block", "minecraft:gold_block", "minecraft:diamond_block",
            "minecraft:emerald_block", "minecraft:netherite_block");
    private static final Set<String> PAYMENTS = Set.of("minecraft:iron_ingot", "minecraft:gold_ingot",
            "minecraft:diamond", "minecraft:emerald", "minecraft:netherite_ingot");

    private int powerLevel = -1;

    public BeaconContainer(
            final UserConnection user, final byte containerId, final TextComponent title, final BlockPosition position) {
        super(user, containerId, ContainerType.BEACON, title, position, 1, CustomBlockTags.BEACON);

        final ChunkTracker chunkTracker = user.get(ChunkTracker.class);
        final BedrockBlockEntity bedrockBlockEntity = chunkTracker.getBlockEntity(position);
        this.refreshPowerLevel();
        if (bedrockBlockEntity != null) {
            this.sendProperty(1, javaEffect(bedrockBlockEntity.tag().getInt("primary", 0)));
            this.sendProperty(2, javaEffect(bedrockBlockEntity.tag().getInt("secondary", 0)));
        }
    }

    private void sendProperty(final int property, final int value) {
        final PacketWrapper packet = PacketWrapper.create(ClientboundPackets26_4.CONTAINER_SET_DATA, this.user);
        packet.write(Types.VAR_INT, (int) this.javaContainerId());
        packet.write(Types.SHORT, (short) property);
        packet.write(Types.SHORT, (short) value);
        packet.scheduleSend(BedrockProtocol.class);
    }

    // BeaconMenu uses the effect registry ID plus one, with zero for no selection.
    private static int javaEffect(final int bedrockId) {
        final var mappings = BedrockProtocol.MAPPINGS;
        final String identifier = mappings.getBedrockEffects().inverse().get(bedrockId);
        final String effect = identifier == null ? null : mappings.getBedrockToJavaEffects().get(identifier);
        return effect == null ? 0 : mappings.getJavaEffects().getOrDefault(effect, -1) + 1;
    }

    public void refreshPowerLevel() {
        final ChunkTracker chunkTracker = this.user.get(ChunkTracker.class);
        final BedrockBlockEntity blockEntity = chunkTracker.getBlockEntity(this.position());
        final int nextLevel = blockEntity != null && blockEntity.tag().get("Levels") instanceof NumberTag
                ? powerLevel(blockEntity.tag()) : pyramidLevel(this.position(), this::beaconBase);
        if (nextLevel == this.powerLevel) {
            return;
        }
        this.powerLevel = nextLevel;
        this.sendProperty(0, nextLevel);
    }

    /**
     * The pyramid level below a beacon: each layer {@code n} below it must be a full (2n + 1) square of beacon base
     * blocks. A 1.26.66.1 dedicated server sends beacon block entity data without Levels, and the native 1.26.60.5
     * client still unlocks the effects of a four-layer pyramid, so the client measures the pyramid itself.
     */
    static int pyramidLevel(final BlockPosition beacon, final Predicate<BlockPosition> base) {
        for (int level = 1; level <= 4; level++) {
            for (int x = -level; x <= level; x++) {
                for (int z = -level; z <= level; z++) {
                    if (!base.test(new BlockPosition(beacon.x() + x, beacon.y() - level, beacon.z() + z))) {
                        return level - 1;
                    }
                }
            }
        }
        return 4;
    }

    private boolean beaconBase(final BlockPosition position) {
        final BlockState state = BedrockProtocol.MAPPINGS.getJavaBlockStates().inverse()
                .get(this.user.get(ChunkTracker.class).getJavaBlockState(position));
        return state != null && BEACON_BASE.contains(state.namespacedIdentifier());
    }

    static int powerLevel(final CompoundTag tag) {
        if (tag != null && tag.get("Levels") instanceof NumberTag level) {
            return Math.max(0, Math.min(4, level.asInt()));
        }
        return 0;
    }

    @Override
    public FullContainerName getFullContainerName(final int slot) {
        if (slot != 27) {
            throw new IllegalArgumentException("Invalid slot for Beacon Container: " + slot);
        }
        return new FullContainerName(ContainerEnumName.BeaconPaymentContainer, null);
    }

    @Override
    public int javaSlot(final int slot) {
        if (slot == 27) {
            return 0;
        } else {
            return super.javaSlot(slot);
        }
    }

    @Override
    public int bedrockSlot(final int slot) {
        if (slot == 0) {
            return 27;
        } else {
            return super.bedrockSlot(slot);
        }
    }

    @Override
    protected int itemIndex(final int slot) {
        return slot - 27;
    }

    @Override
    protected int maxStackSize(final int slot, final BedrockItem item) {
        return 1;
    }

    @Override
    public boolean canPlaceItem(final int slot, final BedrockItem item, final int amount) {
        if (!super.canPlaceItem(slot, item, amount)) {
            return false;
        }
        if (item.isEmpty()) {
            return true;
        }
        final String identifier = this.user.get(ItemRewriter.class).itemIdentifier(item);
        return amount == 1 && identifier != null && PAYMENTS.contains(identifier);
    }

    private static int bedrockEffect(final int javaId) {
        final var mappings = BedrockProtocol.MAPPINGS;
        final String identifier = mappings.getJavaEffects().inverse().get(javaId);
        if (identifier != null) {
            for (final var mapping : mappings.getBedrockToJavaEffects().entrySet()) {
                if (identifier.equals(mapping.getValue())) {
                    return mappings.getBedrockEffects().getOrDefault(mapping.getKey(), 0);
                }
            }
        }
        return 0;
    }

    public void updateEffects(final int primaryEffect, final int secondaryEffect) {
        final BedrockItem paymentItem = this.getItem(27);
        if (!this.canDiscardItem(27, 1) || paymentItem.netId() == null || paymentItem.netId() == 0) {
            return;
        }

        final int primary = bedrockEffect(primaryEffect);
        if (primary == 0) {
            return;
        }
        final InventoryRequestTracker requests = this.user.get(InventoryRequestTracker.class);
        final InventoryTracker inventory = this.user.get(InventoryTracker.class);
        final ItemStackRequestInfo request = new ItemStackRequestInfo(
                requests.nextRequestId(),
                List.of(new ItemStackRequestAction.BeaconPaymentAction(primary, bedrockEffect(secondaryEffect)),
                        new ItemStackRequestAction.DestroyAction(1, this.requestSlotInfo(27, paymentItem.netId()))),
                List.of(),
                TextProcessingEventOrigin.unknown);

        final var previous = this.copy();
        this.setItem(27, this.itemAfterRemovingAmount(paymentItem, 1));
        requests.addRequest(new InventoryRequestStorage(request, 0, inventory.getHudContainer().copy(), List.of(previous)));
        PacketFactory.sendBedrockInventoryRequest(this.user, new ItemStackRequestInfo[] {request});
    }

}
