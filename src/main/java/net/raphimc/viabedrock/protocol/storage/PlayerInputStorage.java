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

import com.viaversion.viaversion.api.connection.StoredObject;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import net.raphimc.viabedrock.api.model.PlayerInput;
import net.raphimc.viabedrock.api.model.ItemUsePrediction;
import net.raphimc.viabedrock.api.model.PlayerBlockUse;
import net.raphimc.viabedrock.api.model.HoveredActor;
import net.raphimc.viabedrock.api.model.BlockUsePrediction;
import net.raphimc.viabedrock.api.model.PlayerPrediction;
import net.raphimc.viabedrock.api.model.VehiclePrediction;
import net.raphimc.viabedrock.api.model.VehiclePredictionContext;
import net.raphimc.viabedrock.api.model.PlayerInputPermissions;
import net.raphimc.viabedrock.api.model.PlayerMiningInput;
import net.raphimc.viabedrock.api.util.EnumUtil;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.PlayerAuthInputData;
import net.raphimc.viabedrock.protocol.data.enums.java.InputFlag;

import java.nio.charset.StandardCharsets;
import java.util.EnumSet;
import java.util.Set;

public final class PlayerInputStorage extends StoredObject {

    private PlayerInputPermissions permissions = PlayerInputPermissions.NONE;
    private boolean joined;
    private boolean separateRawInput;
    private PlayerInput standardInput = PlayerInput.NONE;
    private PlayerInput rawInput = PlayerInput.NONE;
    private int pressed;
    private int released;
    private int reported;
    private ItemUsePrediction itemUsePrediction;

    public PlayerInputStorage(final UserConnection user) {
        super(user);
    }

    public void recordItemUsePrediction(final ItemUsePrediction prediction) {
        this.itemUsePrediction = prediction;
    }

    public ItemUsePrediction takeItemUsePrediction(final int sequence) {
        final ItemUsePrediction prediction = this.itemUsePrediction;
        this.itemUsePrediction = null;
        return prediction != null && prediction.sequence() == sequence ? prediction : null;
    }

    public void clearItemUsePrediction() {
        this.itemUsePrediction = null;
    }

    public PlayerInputPermissions permissions() {
        return this.permissions;
    }

    public void setPermissions(final PlayerInputPermissions permissions) {
        this.permissions = permissions;
    }

    public PlayerInput rawInput() {
        return this.rawInput;
    }

    /** Reapply permission changes to the last Java controls, even when held keys produce no new input packet. */
    public Set<InputFlag> standardInputFlags() {
        return EnumUtil.getEnumSetFromBitmask(InputFlag.class, this.standardInput.flags(), InputFlag::ordinal);
    }

    public void recordStandardInput(final PlayerInput input) {
        this.standardInput = input;
        if (!this.separateRawInput) {
            this.updateRawInput(input);
        }
    }

    public void recordRawInput(final PlayerInput input) {
        this.separateRawInput = true;
        this.updateRawInput(input);
    }

    public void withdrawRawInput() {
        if (this.separateRawInput) {
            this.separateRawInput = false;
            this.rawInput = this.standardInput;
            this.pressed = 0;
            this.released = 0;
        }
    }

    private void updateRawInput(final PlayerInput input) {
        this.pressed |= input.flags() & ~this.rawInput.flags();
        this.released |= this.rawInput.flags() & ~input.flags();
        this.rawInput = input;
    }

    public Set<PlayerAuthInputData> takeButtonEvents() {
        final Set<PlayerAuthInputData> events = EnumSet.noneOf(PlayerAuthInputData.class);
        if (this.rawInput.jumping()) {
            events.add(PlayerAuthInputData.JumpCurrentRaw);
        }
        if (this.rawInput.sneaking()) {
            events.add(PlayerAuthInputData.SneakCurrentRaw);
        }
        if ((this.pressed & 16) != 0) {
            events.add(PlayerAuthInputData.JumpPressedRaw);
        }
        if ((this.released & 16) != 0) {
            events.add(PlayerAuthInputData.JumpReleasedRaw);
        }
        if ((this.pressed & 32) != 0) {
            events.add(PlayerAuthInputData.SneakPressedRaw);
        }
        if ((this.released & 32) != 0) {
            events.add(PlayerAuthInputData.SneakReleasedRaw);
        }
        this.pressed = 0;
        this.released = 0;
        this.reported = this.rawInput.flags();
        return events;
    }

    /**
     * Keeps a tick's button edges for the next sent input as the net change since the last sent input. Native
     * 1.26.60.5 sends no input while dead, and its first input after respawn reports the release of a button that the
     * death screen took from the player.
     */
    public void deferButtonEvents() {
        final int current = this.rawInput.flags();
        this.pressed &= current & ~this.reported;
        this.released &= this.reported & ~current;
    }

    public void markJoined() {
        this.joined = true;
    }

    public void sendSnapshot() {
        if (!this.joined || !this.user().get(ChannelStorage.class).hasChannel(PlayerInputPermissions.CHANNEL)) {
            return;
        }
        final PacketWrapper register = PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, this.user());
        register.write(Types.STRING, "minecraft:register");
        final String vehicleChannel = this.user().get(ChannelStorage.class).hasChannel(VehiclePredictionContext.CHANNEL)
                ? "\0" + VehiclePrediction.CHANNEL : "";
        final GameSessionStorage session = this.user().get(GameSessionStorage.class);
        final String miningChannel = session != null && session.isBlockBreakingServerAuthoritative()
                ? "\0" + PlayerMiningInput.CHANNEL + "\0" + PlayerMiningInput.Progress.CHANNEL : "";
        register.write(Types.REMAINING_BYTES, (PlayerInput.CHANNEL + "\0" + PlayerPrediction.CHANNEL + "\0" + PlayerBlockUse.CHANNEL + "\0" + HoveredActor.CHANNEL + "\0" + BlockUsePrediction.CHANNEL + "\0" + BlockUsePrediction.AIR_CHANNEL + "\0" + ItemUsePrediction.CHANNEL + vehicleChannel + miningChannel).getBytes(StandardCharsets.UTF_8));
        register.send(BedrockProtocol.class);
        final PacketWrapper packet = PacketWrapper.create(ClientboundPackets26_4.CUSTOM_PAYLOAD, this.user());
        packet.write(Types.STRING, PlayerInputPermissions.CHANNEL);
        packet.write(PlayerInputPermissions.TYPE, this.permissions);
        packet.send(BedrockProtocol.class);
        final VehiclePredictionStorage vehicles = this.user().get(VehiclePredictionStorage.class);
        if (vehicles != null) {
            vehicles.sendSnapshot();
        }
    }

}
