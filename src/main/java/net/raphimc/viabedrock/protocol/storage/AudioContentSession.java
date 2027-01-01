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
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.protocol.packet.PacketWrapper;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.raphimc.viabedrock.platform.ViaBedrockPlatform.MusicPlaybackRestrictions;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.ServerboundBedrockPackets;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.AudioContentPlaybackType;
import net.raphimc.viabedrock.protocol.data.enums.bedrock.generated.MusicPlaybackState;
import net.raphimc.viabedrock.protocol.model.PlaySound;
import net.raphimc.viabedrock.protocol.provider.AudioContentProvider;
import net.raphimc.viabedrock.protocol.types.BedrockTypes;

/** Connection-thread state for a single authorized playback service. */
public final class AudioContentSession implements StorableObject {

    private final UserConnection user;
    private final AuthData account;
    private final AudioContentProvider.Service service;
    private final Map<UUID, Registration> queued = new LinkedHashMap<>();
    private final Map<Integer, Selection> requests = new HashMap<>();
    private int counter;
    private boolean closed;

    private AudioContentSession(final UserConnection user, final AudioContentProvider.Service service, final int counter) {
        this.user = user;
        this.account = user.get(AuthData.class);
        this.service = service;
        this.counter = counter;
    }

    public static void start(final UserConnection user, final AudioContentProvider provider) {
        final AudioContentSession previous = user.get(AudioContentSession.class);
        if (previous != null) {
            previous.onRemove();
        }
        if (provider == null || !user.getChannel().isActive() || user.isPendingDisconnect()) {
            return;
        }
        try {
            final AudioContentProvider.Service service = provider.open(user);
            if (service != null) {
                final AudioContentSession session = new AudioContentSession(user, service, previous == null ? 0 : previous.counter);
                user.put(session);
                if (session.active()) {
                    service.ready(session);
                    session.flush();
                }
            }
        } catch (final RuntimeException ignored) {
            // A service error must not expose signed fields or interrupt login.
            final AudioContentSession session = user.get(AudioContentSession.class);
            if (session != null) {
                session.onRemove();
            }
        }
    }

    public MusicPlaybackRestrictions restrictions() {
        if (this.active()) {
            try {
                return this.service.restrictions();
            } catch (final RuntimeException ignored) {
                this.onRemove();
            }
        }
        return null;
    }

    private boolean online() {
        final MusicPlaybackRestrictions limits = this.restrictions();
        return limits != null && !limits.offline() && !limits.onlineAudioDisabled() && !limits.cellularDataDisabled();
    }

    private boolean active() {
        if (this.closed) {
            return false;
        }
        try {
            if (this.user.get(AudioContentSession.class) == this && this.user.get(AuthData.class) == this.account
                    && this.user.getChannel().isActive() && !this.user.isPendingDisconnect() && this.service.authorized()) {
                return !this.closed;
            }
        } catch (final RuntimeException ignored) {
            // Losing access invalidates outstanding grants.
        }
        this.onRemove();
        return false;
    }

    @Override
    public void onRemove() {
        if (this.closed) {
            return;
        }
        this.closed = true;
        this.queued.clear();
        this.requests.clear();
        try {
            this.service.close();
        } catch (final RuntimeException ignored) {
            // The session has already been detached.
        }
    }

    /** Coalesce updates by content ID until the platform finishes its current registration batch. */
    public boolean register(final UUID id, final String metadata, final String server, final String playback) {
        if (id == null || id.equals(new UUID(0, 0)) || !signedField(metadata) || !signedField(server)
                || !signedField(playback) || !this.online()) {
            return false;
        }
        this.queued.put(id, new Registration(id, metadata, server, playback));
        return true;
    }

    public void flush() {
        while (!this.queued.isEmpty()) {
            if (!this.online()) {
                this.queued.clear();
                return;
            }
            final List<Registration> batch = this.queued.values().stream().limit(64).toList();
            final PacketWrapper packet = PacketWrapper.create(ServerboundBedrockPackets.REGISTER_AUDIO_CONTENT, this.user);
            packet.write(BedrockTypes.UNSIGNED_VAR_INT, batch.size());
            for (final Registration entry : batch) {
                packet.write(BedrockTypes.STRING, entry.id.toString());
                packet.write(BedrockTypes.STRING, entry.metadata);
                packet.write(BedrockTypes.STRING, entry.server);
                packet.write(BedrockTypes.STRING, entry.playback);
                this.queued.remove(entry.id);
            }
            packet.sendToServer(BedrockProtocol.class);
        }
    }

    public void play(final String metadata, final String playback, final AudioContentPlaybackType mode, final PlaySound sound) {
        if (this.active() && !this.resolve(metadata, playback, mode, sound)) {
            this.failed(sound.name());
        }
    }

    private boolean resolve(final String metadata, final String playback, final AudioContentPlaybackType mode, final PlaySound sound) {
        try {
            if (!metadata.isEmpty() || !playback.isEmpty()) {
                return this.online() && this.service.playSigned(metadata, playback, mode, sound);
            }
            final String event = sound.name();
            if (!event.endsWith(":music")) {
                return false;
            }
            final String prefix = event.substring(0, event.length() - 6);
            final UUID id = prefix.length() == 32 ? new UUID(Long.parseUnsignedLong(prefix, 0, 16, 16),
                    Long.parseUnsignedLong(prefix, 16, 32, 16)) : UUID.fromString(prefix);
            final String canonical = id.toString();
            return !id.equals(new UUID(0, 0)) && (prefix.equals(canonical) || prefix.equals(canonical.replace("-", "")))
                    && this.service.playLocal(id, mode, sound);
        } catch (final RuntimeException ignored) {
            return false;
        }
    }

    private void failed(final String event) {
        if (this.active()) {
            try {
                this.service.failed(event);
            } catch (final RuntimeException ignored) {
                this.onRemove();
            }
        }
    }

    /** Select a disc in an independent queue. A new selection supersedes its earlier request. */
    public boolean select(final long queue, final List<Disc> discs, final int index) {
        if (index < 0 || index >= discs.size() || !this.active()) {
            return false;
        }
        for (final Disc disc : discs) {
            if (disc == null || disc.item == null || disc.item.isBlank() || disc.event == null || disc.event.isBlank()
                    || disc.event.getBytes(StandardCharsets.UTF_8).length > 256) {
                return false;
            }
        }
        this.cancel(queue);
        return this.advance(new Selection(queue, List.copyOf(discs), index));
    }

    public void cancel(final long queue) {
        this.requests.values().removeIf(selection -> selection.queue == queue);
    }

    private boolean advance(final Selection selection) {
        while (selection.attempts < selection.discs.size() && this.active()) {
            final Disc disc = selection.current();
            if ("minecraft:track_disc".equals(disc.item)) {
                do {
                    this.counter++;
                } while (this.requests.containsKey(this.counter));
                this.requests.put(this.counter, selection);
                final PacketWrapper packet = PacketWrapper.create(ServerboundBedrockPackets.REQUEST_ONLINE_MUSIC_PLAYBACK, this.user);
                packet.write(BedrockTypes.INT_LE, this.counter);
                packet.write(BedrockTypes.STRING, disc.event);
                packet.sendToServer(BedrockProtocol.class);
                return true;
            }
            if (this.local(disc.event)) {
                return true;
            }
            this.failed(disc.event);
            selection.next();
        }
        return false;
    }

    private boolean local(final String event) {
        try {
            return this.service.playDisc(event);
        } catch (final RuntimeException ignored) {
            return false;
        }
    }

    public void respond(final int id, final MusicPlaybackState state, final String metadata, final String playback) {
        final Selection selection = this.requests.remove(id);
        if (selection == null || !this.active()) {
            return;
        }
        final String event = selection.current().event;
        final boolean started = switch (state) {
            case Local -> this.local(event);
            case Online -> this.online() && this.resolve(metadata, playback, AudioContentPlaybackType.ConcurrentMusic,
                    new PlaySound(event, new BlockPosition(0, 0, 0), 1F, 1F, 0, true, null, null, null, null));
            case NotFound, Pending -> false;
        };
        if (!started) {
            if (state != MusicPlaybackState.Pending) {
                this.failed(event);
            }
            selection.next();
            this.advance(selection);
        }
    }

    private static boolean signedField(final String field) {
        return field != null && !field.isBlank() && field.length() <= 32768 && field.chars().allMatch(c -> c > 32 && c < 127);
    }

    public record Disc(String item, String event) {
    }

    private record Registration(UUID id, String metadata, String server, String playback) {

        @Override
        public String toString() {
            return this.id.toString();
        }

    }

    private static final class Selection {

        private final long queue;
        private final List<Disc> discs;
        private int index;
        private int attempts;

        private Selection(final long queue, final List<Disc> discs, final int index) {
            this.queue = queue;
            this.discs = discs;
            this.index = index;
        }

        private Disc current() {
            return this.discs.get(this.index);
        }

        private void next() {
            this.index = (this.index + 1) % this.discs.size();
            this.attempts++;
        }

    }

}
