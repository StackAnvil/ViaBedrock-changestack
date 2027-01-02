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

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.api.type.types.version.VersionedTypes;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import net.raphimc.viabedrock.api.model.container.Container;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.ComplexInventoryTransaction_Type;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerEnumName;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.Enchant_Type;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.ContainerID;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.InventorySourceFlags;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.InventorySourceType;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.GameMode;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import net.raphimc.viabedrock.protocol.model.ItemRegistry;
import net.raphimc.viabedrock.protocol.model.ItemShooterProperties;
import net.raphimc.viabedrock.protocol.model.inventory.BedrockInventoryTransaction;
import net.raphimc.viabedrock.protocol.model.inventory.InventoryActionData;
import net.raphimc.viabedrock.protocol.model.inventory.InventorySource;
import net.raphimc.viabedrock.protocol.model.inventory.InventoryTransactionData;
import net.raphimc.viabedrock.protocol.model.inventory.LegacySetItemSlotData;
import net.raphimc.viabedrock.protocol.storage.InventoryTracker;

import java.util.ArrayList;
import java.util.List;

record ShooterRelease(BedrockInventoryTransaction transaction, BedrockItem offhandRemaining) {

    private static final ItemShooterProperties BOW = new ItemShooterProperties(false,
            List.of(new ItemShooterProperties.Ammunition("minecraft:arrow", true, true, true)));

    static ShooterRelease plain(final InventoryTransactionData.ReleaseItemTransactionData release) {
        return new ShooterRelease(new BedrockInventoryTransaction(0, null, null, ComplexInventoryTransaction_Type.ItemReleaseTransaction, release), null);
    }

    void commit(final UserConnection user, final InventoryTracker inventory) {
        if (this.transaction.actions() != null) {
            for (final var action : this.transaction.actions()) {
                final var container = inventory.getInventoryContainer();
                final BedrockItem remaining = action.toItem().copy();
                remaining.setNetId(container.getItem(action.slot()).netId());
                publish(user, container, action.slot(), remaining);
            }
        }
        if (this.offhandRemaining != null) {
            publish(user, inventory.getOffhandContainer(), 0, this.offhandRemaining);
        }
    }

    private static void publish(final UserConnection user, final Container container, final int slot, final BedrockItem item) {
        container.setItem(slot, item.isEmpty() ? BedrockItem.empty() : item);
        final var packet = PacketWrapper.create(ClientboundPackets26_4.CONTAINER_SET_SLOT, user);
        packet.write(Types.VAR_INT, (int) container.javaContainerId());
        packet.write(Types.VAR_INT, 0);
        packet.write(Types.SHORT, (short) container.javaSlot(slot));
        packet.write(VersionedTypes.V26_4.item, container.getJavaItem(slot));
        packet.send(BedrockProtocol.class);
    }

    static ShooterRelease predict(final ItemRegistry registry, final InventoryTracker inventory,
                                  final InventoryTransactionData.ReleaseItemTransactionData release, final GameMode mode) {
        final boolean creative = mode == GameMode.CREATIVE;
        if (!creative && mode != GameMode.SURVIVAL && mode != GameMode.ADVENTURE) {
            return null;
        }
        final BedrockItem weapon = release.itemInHand();
        final boolean bow = "minecraft:bow".equals(registry.identifier(weapon));
        final ItemShooterProperties shooter = bow ? BOW : registry.airUseProperties(weapon).shooter();
        if (shooter == null || creative && !shooter.chargeOnDraw() || weapon.tag() != null && weapon.tag().get("chargedItem") != null) {
            return null;
        }
        final int held = inventory.getInventoryContainer().getSelectedHotbarSlot();
        final boolean infinity = bow && weapon.enchantmentLevel(Enchant_Type.Infinity) > 0;
        for (final var ammo : shooter.ammunition()) {
            BedrockItem offhandArrow = null;
            if (ammo.offhand()) {
                final BedrockItem stack = inventory.getOffhandContainer().getItem(0);
                if (!stack.isEmpty() && ammo.identifier().equals(registry.identifier(stack))) {
                    if (!infinity) {
                        return predictStack(inventory, release, shooter, creative, held, stack, ammo.identifier(), 0, true);
                    }
                    // Infinity can use an offhand arrow, but only inventory arrows contribute a debit.
                    offhandArrow = stack;
                }
            }
            if (ammo.inventory()) {
                final var container = inventory.getInventoryContainer();
                for (int slot = 0; slot < container.size(); slot++) {
                    if (slot == held) {
                        continue;
                    }
                    final BedrockItem stack = container.getItem(slot);
                    if (!stack.isEmpty() && ammo.identifier().equals(registry.identifier(stack))) {
                        return predictStack(inventory, release, shooter, creative, held, stack, ammo.identifier(), slot, false);
                    }
                }
            }
            if (offhandArrow != null) {
                return predictStack(inventory, release, shooter, creative, held, offhandArrow, ammo.identifier(), 0, true);
            }
        }
        if (creative) {
            // With no eligible ammunition the client still stores an empty projectile.
            for (final var ammo : shooter.ammunition()) {
                if (ammo.creative() && registry.definition(ammo.identifier()) != null) {
                    return creativeCharge(inventory, release, held, BedrockItem.empty(), ammo.identifier());
                }
            }
            return creativeCharge(inventory, release, held, BedrockItem.empty(), "");
        }
        return null;
    }

    private static ShooterRelease creativeCharge(final InventoryTracker inventory, final InventoryTransactionData.ReleaseItemTransactionData release,
                                                  final int held, final BedrockItem stack, final String identifier) {
        final var slot = new LegacySetItemSlotData(ContainerEnumName.InventoryContainer, new byte[]{(byte) held});
        final var action = load(release, held, stack, identifier);
        return new ShooterRelease(new BedrockInventoryTransaction(inventory.nextLegacyRequestId(), List.of(slot), List.of(action),
                ComplexInventoryTransaction_Type.ItemReleaseTransaction, release), null);
    }

    private static ShooterRelease predictStack(final InventoryTracker inventory, final InventoryTransactionData.ReleaseItemTransactionData release,
                                                final ItemShooterProperties shooter, final boolean creative, final int held, final BedrockItem stack,
                                                final String identifier, final int slot, final boolean offhand) {
        if (creative) {
            return creativeCharge(inventory, release, held, stack, identifier);
        }
        final List<InventoryActionData> actions = new ArrayList<>();
        final List<LegacySetItemSlotData> slots = new ArrayList<>();
        final BedrockItem weapon = release.itemInHand();
        final boolean bow = shooter == BOW;
        final boolean consume = !bow || weapon.enchantmentLevel(Enchant_Type.Infinity) == 0 || !offhand && stack.data() != 0;
        final boolean remains = consume && stack.amount() > 1;
        BedrockItem offhandRemaining = null;
        if (consume) {
            final BedrockItem after = stack.copy();
            after.setAmount(stack.amount() - 1);
            if (offhand) {
                offhandRemaining = after;
                if (remains) {
                    slots.add(new LegacySetItemSlotData(ContainerEnumName.OffhandContainer, new byte[]{1}));
                }
            } else {
                final BedrockItem before = stack.copy();
                before.setNetId(null);
                after.setNetId(null);
                actions.add(new InventoryActionData(source(), slot, before, remains ? after : BedrockItem.empty()));
            }
        }

        final InventoryActionData change = shooter.chargeOnDraw() ? load(release, held, stack, identifier)
                : bow ? wearBow(weapon, held) : null;
        if (change != null) {
            actions.add(change);
        }
        // Only nonempty destinations receive new stack IDs, even if both actions emptied their slots.
        final boolean updateWeapon = change != null && !change.toItem().isEmpty();
        if (updateWeapon || !offhand && remains) {
            final byte[] indices = !offhand && remains
                    ? updateWeapon ? new byte[]{(byte) slot, (byte) held} : new byte[]{(byte) slot}
                    : new byte[]{(byte) held};
            slots.add(new LegacySetItemSlotData(ContainerEnumName.InventoryContainer, indices));
        }
        return new ShooterRelease(new BedrockInventoryTransaction(slots.isEmpty() ? 0 : inventory.nextLegacyRequestId(), slots, actions,
                ComplexInventoryTransaction_Type.ItemReleaseTransaction, release), offhandRemaining);
    }

    private static InventoryActionData wearBow(final BedrockItem weapon, final int held) {
        // Leave random Unbreaking wear to the server correction.
        if (weapon.enchantmentLevel(Enchant_Type.Unbreaking) > 0 || weapon.tag() != null && weapon.tag().getByte("Unbreakable") != 0) {
            return null;
        }
        final BedrockItem before = weapon.copy();
        before.setNetId(null);
        final int damage = before.tag() == null ? 0 : before.tag().getInt("Damage");
        if (damage >= 384) {
            return new InventoryActionData(source(), held, before, BedrockItem.empty());
        }
        final BedrockItem after = before.copy();
        final CompoundTag tag = new CompoundTag();
        tag.putInt("Damage", damage + 1);
        if (before.tag() != null) {
            for (final var entry : after.tag()) {
                if (!entry.getKey().equals("Damage")) {
                    tag.put(entry.getKey(), entry.getValue());
                }
            }
        }
        after.setTag(tag);
        return new InventoryActionData(source(), held, before, after);
    }

    private static InventoryActionData load(final InventoryTransactionData.ReleaseItemTransactionData release, final int held,
                                            final BedrockItem stack, final String identifier) {
        final CompoundTag projectile = new CompoundTag();
        projectile.putByte("Count", (byte) (identifier.isEmpty() ? 0 : 1));
        projectile.putShort("Damage", stack.data());
        projectile.putString("Name", identifier);
        projectile.putBoolean("WasPickedUp", stack.wasPickedUp());
        if (stack.tag() != null && !stack.tag().isEmpty()) {
            projectile.put("tag", stack.tag().copy());
        }
        final BedrockItem weapon = release.itemInHand().copy();
        weapon.setNetId(null);
        final BedrockItem loaded = weapon.copy();
        if (loaded.tag() == null) {
            loaded.setTag(new CompoundTag());
        }
        loaded.tag().put("chargedItem", projectile);
        return new InventoryActionData(source(), held, weapon, loaded);
    }

    private static InventorySource source() {
        return new InventorySource(InventorySourceType.Container_Inventory,
                ContainerID.CONTAINER_ID_INVENTORY.getValue(), InventorySourceFlags.No_Flag);
    }

}
