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
package com.viaversion.viafabricplus.bedrock.screen.ui;

import net.pistonmaster.stackanvil.jsonui.NativeUiLayout;
import net.pistonmaster.stackanvil.jsonui.NativeUiPresentation;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.raphimc.viabedrock.api.model.NativeHudMessage;

/** One factory instance and its clock; scene replacement does not revive an expired title. */
final class NativeHudOverlayState {

    static final Set<String> LIVE_RENDERERS = Set.of(NativeUiActorPortraits.RENDERER, NativeUiActorPortraits.PLAYER_RENDERER);

    private final boolean retainExpired;
    private final Set<String> renderers;
    private NativeUiScene scene;
    private NativeUiActorPortraits portraits;
    private NativeUiAnimations animations;
    private NativeUiAnimationLifecycle lifecycle;
    private long elapsed;
    private int lifetime;
    private int pickedSlot = -1;
    private boolean pickedSlotSelected;
    private NativeUiLayout.Box layout;
    private List<NativeUiPresentation.Draw> draws;
    private NativeUiLayout.Box drawsLayout;
    private long drawsRevision;
    private NativeUiLayout.Metrics metrics;
    private int width;
    private int height;
    private long layoutRevision;
    private long imageRevision;

    NativeHudOverlayState() {
        this(false);
    }

    NativeHudOverlayState(final boolean retainExpired) {
        this(retainExpired, Set.of());
    }

    NativeHudOverlayState(final boolean retainExpired, final Set<String> renderers) {
        this.retainExpired = retainExpired;
        final var allowed = new HashSet<>(renderers);
        allowed.addAll(LIVE_RENDERERS);
        this.renderers = Set.copyOf(allowed);
    }

    boolean accept(final NativeHudMessage message) {
        if (message.scene().isEmpty()) {
            this.clear();
            return true;
        }
        if (!message.restart() && !this.active() && !this.retainExpired) {
            return false;
        }
        final var next = NativeUiScene.parse(message.scene(), this.renderers);
        if (message.restart() || this.lifecycle == null) {
            this.elapsed = 0;
            this.lifecycle = new NativeUiAnimationLifecycle(next.root());
        } else {
            this.lifecycle.replaceRoot(next.root(), this.time(0));
        }
        this.scene = next;
        if (this.portraits != null) {
            this.portraits.prepare(next.root());
        }
        this.lifetime = message.ticks();
        this.animations = this.lifecycle.animations();
        this.lifecycle.advance(this.time(0));
        this.layout = null;
        if (!this.active() && !this.retainExpired) {
            this.clear();
        }
        return true;
    }

    // A renderer is shared across HUD layers. Each scene owns its actor identities and animation contexts.
    NativeUiActorPortraits portraits() {
        if (this.portraits == null) {
            this.portraits = new NativeUiActorPortraits();
            this.portraits.prepare(this.scene.root());
        }
        return this.portraits;
    }

    void clearPortraits() {
        if (this.portraits != null) {
            this.portraits.clear();
        }
        this.portraits = null;
    }

    void setPickedSlot(final int slot) {
        this.pickedSlot = slot;
        this.pickedSlotSelected = false;
    }

    boolean selectItem(final int slot) {
        if (slot < 0 || this.pickedSlot < 0 || !this.active()) {
            return false;
        }
        // The pick can arrive before its equipment update. Retire it only after leaving that slot.
        if (slot == this.pickedSlot) {
            this.pickedSlotSelected = true;
            return true;
        }
        if (this.pickedSlotSelected) {
            this.clear();
        }
        return false;
    }

    boolean active() {
        return this.scene != null && (this.lifetime == NativeHudMessage.ANIMATION_LIFETIME ? this.lifecycle.active() : this.elapsed < this.lifetime);
    }

    NativeUiScene scene() {
        return this.scene;
    }

    NativeUiAnimations animations() {
        return this.animations;
    }

    long time(final float partialTick) {
        return (long) ((this.elapsed + partialTick) * 50_000_000D);
    }

    NativeUiLayout.Box layout(final NativeUiLayout.Metrics metrics, final int width, final int height, final long imageRevision) {
        if (this.layout == null || this.metrics != metrics || this.width != width || this.height != height
                || this.layoutRevision != this.animations.layoutRevision() || this.imageRevision != imageRevision) {
            this.layout = new NativeUiLayout(metrics, this.animations).layout(this.scene.root(), width, height, Map.of());
            this.metrics = metrics;
            this.width = width;
            this.height = height;
            this.layoutRevision = this.animations.layoutRevision();
            this.imageRevision = imageRevision;
        }
        return this.layout;
    }

    /** The painter list for a layout. It changes only with the layout or an animated opacity. */
    List<NativeUiPresentation.Draw> draws(final NativeUiLayout.Box layout, final long now) {
        final long revision = this.animations.opacityRevision();
        if (this.draws == null || this.drawsLayout != layout || this.drawsRevision != revision) {
            this.draws = NativeUiPresentation.draws(layout, _ -> false, node -> this.animations.opacityAt(node, now));
            this.drawsLayout = layout;
            // Collecting can start a first-render track, which belongs to the list it just produced.
            this.drawsRevision = this.animations.opacityRevision();
        }
        return this.draws;
    }

    void tick() {
        if (this.scene == null) {
            return;
        }
        this.elapsed++;
        this.lifecycle.advance(this.time(0));
        if (!this.active() && !this.retainExpired) {
            this.clear();
        }
    }

    void clear() {
        this.clearPortraits();
        this.setPickedSlot(-1);
        this.scene = null;
        this.animations = null;
        this.lifecycle = null;
        this.layout = null;
        this.draws = null;
        this.drawsLayout = null;
        this.metrics = null;
        this.elapsed = 0;
        this.lifetime = 0;
    }

}
