/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package net.raphimc.viabedrock.protocol.storage;

import com.viaversion.viaversion.api.connection.StorableObject;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import net.raphimc.viabedrock.api.model.BlockState;
import net.raphimc.viabedrock.protocol.model.Position3f;

import java.util.ArrayDeque;
import java.util.Iterator;
import java.util.function.LongSupplier;

/** Tracks block interaction sounds already played by the Java client's prediction. */
public final class BlockInteractionSoundTracker implements StorableObject {

    private static final long MAX_AGE_NANOS = 2_000_000_000L;
    private static final int MAX_PENDING = 8;

    private final ArrayDeque<PendingSound> pending = new ArrayDeque<>();
    private final LongSupplier clock;

    public BlockInteractionSoundTracker() {
        this(System::nanoTime);
    }

    BlockInteractionSoundTracker(final LongSupplier clock) {
        this.clock = clock;
    }

    public void recordInteraction(final BlockPosition position, final BlockState state) {
        if (state == null) {
            return;
        }
        final String identifier = state.identifier();
        final String event;
        if (identifier.endsWith("_trapdoor") && !identifier.endsWith(":iron_trapdoor") && !identifier.equals("iron_trapdoor")) {
            event = toggledEvent("trapdoor.", state);
        } else if (identifier.endsWith("_door") && !identifier.endsWith(":iron_door") && !identifier.equals("iron_door")) {
            event = toggledEvent("door.", state);
        } else if (identifier.endsWith("_fence_gate")) {
            event = toggledEvent("fence_gate.", state);
        } else if (identifier.endsWith("_button") && state.hasProperty("powered", "false")) {
            event = "button.click_on";
        } else {
            return;
        }
        if (event == null) {
            return;
        }

        final int lowerY = state.hasProperty("half", "upper") ? position.y() - 1 : position.y();
        this.record(new BlockPosition(position.x(), lowerY, position.z()), null, event);
    }

    public void recordPlacement(final BlockPosition clickedPosition, final BlockPosition placedPosition) {
        this.record(placedPosition, clickedPosition.equals(placedPosition) ? null : clickedPosition, "place");
    }

    private void record(final BlockPosition position, final BlockPosition alternatePosition, final String event) {
        final long now = this.clock.getAsLong();
        this.removeExpired(now);
        if (this.pending.size() == MAX_PENDING) {
            this.pending.removeFirst();
        }
        this.pending.addLast(new PendingSound(position, alternatePosition, event, now));
    }

    private static String toggledEvent(final String prefix, final BlockState state) {
        if (!state.properties().containsKey("open")) {
            return null;
        }
        return prefix + (state.hasProperty("open", "true") ? "close" : "open");
    }

    public boolean consumeLocallyPlayed(final String event, final Position3f position) {
        if (position == null || !Float.isFinite(position.x()) || !Float.isFinite(position.y()) || !Float.isFinite(position.z())) {
            return false;
        }
        this.removeExpired(this.clock.getAsLong());
        for (final Iterator<PendingSound> iterator = this.pending.iterator(); iterator.hasNext(); ) {
            final PendingSound sound = iterator.next();
            if (sound.event().equals(event) && (matches(position, sound.position())
                    || sound.alternatePosition() != null && matches(position, sound.alternatePosition()))) {
                iterator.remove();
                return true;
            }
        }
        return false;
    }

    private static boolean matches(final Position3f soundPosition, final BlockPosition blockPosition) {
        return Math.abs(soundPosition.x() - (blockPosition.x() + 0.5F)) <= 0.75F
                && Math.abs(soundPosition.y() - (blockPosition.y() + 0.5F)) <= 1.25F
                && Math.abs(soundPosition.z() - (blockPosition.z() + 0.5F)) <= 0.75F;
    }

    private void removeExpired(final long now) {
        while (!this.pending.isEmpty() && now - this.pending.peekFirst().createdAt() > MAX_AGE_NANOS) {
            this.pending.removeFirst();
        }
    }

    private record PendingSound(BlockPosition position, BlockPosition alternatePosition, String event, long createdAt) {
    }

}
