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
import com.viaversion.viaversion.api.minecraft.Holder;
import com.viaversion.viaversion.api.minecraft.SoundEvent;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import com.viaversion.viaversion.api.protocol.packet.State;
import com.viaversion.viaversion.api.type.Types;
import com.viaversion.viaversion.protocols.v26_3to26_4.packet.ClientboundPackets26_4;
import net.raphimc.viabedrock.api.model.CustomMusic;
import net.raphimc.viabedrock.api.model.SoundPlaybackMessage;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.data.enums.java.generated.SoundSource;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** Stock clients have no mixer callbacks. Advance only tracks with a known pack sample duration. */
public final class StockMusic implements StorableObject {

    private final CustomMusic.Queue queue = new CustomMusic.Queue();
    private long deadline;
    private boolean pending;

    public void accept(final UserConnection user, final CustomMusic.Command command, final long now) {
        if (command.action() == CustomMusic.Action.QUEUE && this.queue.size() >= 1024) {
            return;
        }
        // Java can stop a channel, but cannot change a playing instance's gain without restarting it.
        if (command.action() == CustomMusic.Action.SET_VOLUME && command.volume() == 0F) {
            if (this.queue.active()) {
                stop(user);
                this.clear();
            }
            return;
        }
        this.apply(user, this.queue.accept(command, this.queue.active()), now);
    }

    public void tick(final UserConnection user, final long now) {
        if (!this.queue.active()) {
            return;
        }
        if (user.get(ChannelStorage.class).hasChannel(SoundPlaybackMessage.CHANNEL)) {
            this.clear();
            stop(user);
            return;
        }
        if (this.deadline == 0 || now - this.deadline < 0 || user.getProtocolInfo().getServerState() != State.PLAY) {
            return;
        }
        this.deadline = 0;
        if (this.pending) {
            this.start(user, this.queue.current(), now);
        } else {
            this.apply(user, this.queue.finished(), now);
        }
    }

    public void stopSound(final UserConnection user, final String name, final boolean all, final boolean music) {
        if (all || music || this.queue.active() && this.queue.current().name().equals(name)) {
            this.clear();
        }
        // A single Java stop with both filters would only stop the named event in the music category.
        if (music && !all) {
            stop(user);
        }
    }

    private void clear() {
        this.deadline = 0;
        this.pending = false;
        this.queue.clear();
    }

    private void apply(final UserConnection user, final List<CustomMusic.Effect> effects, final long now) {
        for (final var effect : effects) {
            if (effect instanceof CustomMusic.FadeOut) {
                this.deadline = 0;
                this.pending = false;
                stop(user);
            } else if (effect instanceof CustomMusic.Start start) {
                if (start.delaySeconds() > 0) {
                    this.pending = true;
                    this.deadline = now + (long) (Math.min(start.delaySeconds(), 10F) * 1_000_000_000D);
                } else {
                    this.start(user, start.track(), now);
                }
            }
        }
    }

    private void start(final UserConnection user, final CustomMusic.Track track, final long now) {
        this.pending = false;
        final var packs = user.get(ResourcePackStorage.class);
        final var player = user.get(EntityTracker.class).getClientPlayer();
        if (player == null || packs == null || !packs.getPresentation().usesStockBedrock()) {
            this.clear();
            return;
        }
        final var sounds = packs.stockSounds();
        final String event = packs.isLoadedOnJavaClient() ? sounds.event(track.name()) : null;
        final Holder<SoundEvent> sound;
        if (event != null) {
            sound = Holder.of(new SoundEvent(event, null));
            final long duration = sounds.durationNanos(track.name());
            this.deadline = duration > 0 ? now + duration : 0;
        } else {
            final var mapped = BedrockProtocol.MAPPINGS.getBedrockToJavaSounds().get(track.name());
            if (mapped == null) {
                this.clear();
                return;
            }
            sound = Holder.of(mapped.id());
        }
        // Attach the music to the listener so movement cannot leave it behind.
        final PacketWrapper packet = PacketWrapper.create(ClientboundPackets26_4.SOUND_ENTITY, user);
        packet.write(Types.SOUND_EVENT, sound);
        packet.write(Types.VAR_INT, SoundSource.MUSIC.ordinal());
        packet.write(Types.VAR_INT, player.javaId());
        packet.write(Types.FLOAT, track.volume());
        packet.write(Types.FLOAT, 1F);
        packet.write(Types.LONG, ThreadLocalRandom.current().nextLong());
        packet.send(BedrockProtocol.class);
    }

    private static void stop(final UserConnection user) {
        final PacketWrapper packet = PacketWrapper.create(ClientboundPackets26_4.STOP_SOUND, user);
        packet.write(Types.BYTE, (byte) 1);
        packet.write(Types.VAR_INT, SoundSource.MUSIC.ordinal());
        packet.send(BedrockProtocol.class);
    }

}
