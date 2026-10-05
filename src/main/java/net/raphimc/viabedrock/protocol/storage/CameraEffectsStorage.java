/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.protocol.storage;

import com.viaversion.viaversion.api.connection.StoredObject;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocols.v26_2to26_3.packet.ClientboundPackets26_3;
import net.raphimc.viabedrock.api.model.CameraFadeState;
import net.raphimc.viabedrock.api.model.CameraFadeTimeline;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.model.CameraInstruction;

public final class CameraEffectsStorage extends StoredObject {

    private final CameraFadeTimeline fade = new CameraFadeTimeline();
    private long updatedAt;
    private boolean joined;
    private CameraInstruction lastInstruction;

    public CameraEffectsStorage(final UserConnection user) {
        super(user);
    }

    public CameraInstruction lastInstruction() {
        return this.lastInstruction;
    }

    public void apply(final CameraInstruction instruction) {
        this.lastInstruction = instruction;
        if (instruction.fade() != null) {
            final long now = System.nanoTime();
            this.fade.apply(instruction.fade(), this.elapsed(now));
            this.updatedAt = now;
            this.sendSnapshot();
        }
    }

    public void markJoined() {
        this.joined = true;
    }

    public void sendSnapshot() {
        if (!this.joined || this.user().getProtocolInfo().getServerState() != State.PLAY
                || !this.user().get(ChannelStorage.class).hasChannel(CameraFadeState.CHANNEL)) {
            return;
        }
        final PacketWrapper packet = PacketWrapper.create(ClientboundPackets26_3.CUSTOM_PAYLOAD, this.user());
        packet.write(Types.STRING, CameraFadeState.CHANNEL);
        packet.write(CameraFadeState.TYPE, this.fade.snapshot(this.elapsed(System.nanoTime())));
        packet.send(BedrockProtocol.class);
    }

    private float elapsed(final long now) {
        return this.updatedAt == 0 ? 0 : Math.max(0, (now - this.updatedAt) / 1_000_000_000F);
    }

}
