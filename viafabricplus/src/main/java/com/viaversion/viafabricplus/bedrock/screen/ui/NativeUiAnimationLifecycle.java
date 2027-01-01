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

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Applies authored animation destruction to the resolved control tree. */
public final class NativeUiAnimationLifecycle {

    private NativeUiScene.Node root;
    private final NativeUiAnimations animations;
    private boolean exiting;
    private boolean exitComplete;
    private Map<NativeUiScene.Node, Set<Integer>> pendingExit = new IdentityHashMap<>();
    private final Map<NativeUiScene.Node, List<NativeUiScene.Node>> paths = new IdentityHashMap<>();
    private final Set<NativeUiScene.Node> destroyed = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Set<NativeUiScene.Node> retiredFactories = Collections.newSetFromMap(new IdentityHashMap<>());

    public NativeUiAnimationLifecycle(final NativeUiScene.Node root) {
        this.root = root;
        this.collect(root, List.of());
        this.animations = new NativeUiAnimations((node, name) -> {
            final var control = target(this.paths.get(node), name);
            if (control == null) {
                return false;
            }
            control.set("ignored", true);
            if (this.destroyed.add(control)) {
                this.retireFactories(control);
            }
            return true;
        }, completion -> {
            if (!this.exiting || !completion.event().equals("screen.exit_end")) {
                return;
            }
            final var tracks = this.pendingExit.get(completion.node());
            if (tracks == null) {
                return;
            }
            tracks.remove(completion.track());
            if (tracks.isEmpty()) {
                this.pendingExit.remove(completion.node());
            }
            this.exitComplete = this.pendingExit.isEmpty();
        });
    }

    public void advance(final long elapsedNanos) {
        this.animations.advance(this.root, elapsedNanos);
    }

    public NativeUiAnimations animations() {
        return this.animations;
    }

    /** Hosts retire only these completed creations, after animation traversal has finished. */
    public List<NativeUiScene.Node> drainRetiredFactories() {
        final var retired = List.copyOf(this.retiredFactories);
        this.retiredFactories.clear();
        return retired;
    }

    private void retireFactories(final NativeUiScene.Node node) {
        if (node.has("factory_instance_id")) {
            this.retiredFactories.add(node);
        }
        for (final var child : node.children()) {
            this.retireFactories(child);
        }
    }

    /** Returns whether an authored pop exit must finish before its host removes the scene. */
    public boolean requestExit(final long elapsedNanos) {
        if (this.exiting) {
            return !this.exitComplete;
        }
        this.advance(elapsedNanos);
        this.exiting = true;
        this.pendingExit = this.animations.completions(this.root, "screen.exit_pop", "screen.exit_end");
        this.exitComplete = this.pendingExit.isEmpty();
        this.animations.event(this.root, "screen.exit_pop", elapsedNanos);
        return !this.exitComplete;
    }

    public boolean exiting() {
        return this.exiting;
    }

    public boolean exitComplete() {
        return this.exitComplete;
    }

    /** Binding refreshes retain control clocks; new controls start at the refresh time. */
    public Map<NativeUiScene.Node, NativeUiScene.Node> replaceRoot(final NativeUiScene.Node root, final long elapsedNanos) {
        this.advance(elapsedNanos);
        final Map<List<Identity>, NativeUiScene.Node> previous = new HashMap<>();
        final Map<List<Identity>, NativeUiScene.Node> current = new HashMap<>();
        index(this.root, List.of(), 0, previous);
        index(root, List.of(), 0, current);
        final Map<NativeUiScene.Node, NativeUiScene.Node> replacements = new IdentityHashMap<>();
        final Set<NativeUiScene.Node> retainedDestroyed = Collections.newSetFromMap(new IdentityHashMap<>());
        for (final var control : current.entrySet()) {
            final var old = previous.get(control.getKey());
            final var node = control.getValue();
            if (old != null && this.destroyed.contains(old)
                && Objects.equals(old.get("animation_program"), node.get("animation_program"))) {
                node.set("ignored", true);
                retainedDestroyed.add(node);
            }
            // New controls have no old identity. Each replacement still needs its own clock entry.
            replacements.put(old == null ? node : old, node);
        }
        this.animations.reconcile(replacements, elapsedNanos);
        if (this.exiting) {
            final Map<NativeUiScene.Node, Set<Integer>> retainedExit = new IdentityHashMap<>();
            replacements.forEach((previousNode, currentNode) -> {
                final var pending = this.pendingExit.get(previousNode);
                if (pending != null && Objects.equals(previousNode.get("animation_program"), currentNode.get("animation_program"))) {
                    retainedExit.put(currentNode, pending);
                }
            });
            this.pendingExit = retainedExit;
            this.exitComplete = retainedExit.isEmpty();
        }
        this.destroyed.clear();
        this.destroyed.addAll(retainedDestroyed);
        this.root = root;
        this.paths.clear();
        this.collect(root, List.of());
        return replacements;
    }

    private static void index(final NativeUiScene.Node node, final List<Identity> ancestors, final int occurrence,
                              final Map<List<Identity>, NativeUiScene.Node> controls) {
        final var path = new ArrayList<>(ancestors);
        path.add(identity(node, occurrence));
        controls.put(List.copyOf(path), node);
        final Map<Identity, Integer> occurrences = new HashMap<>();
        for (final var child : node.children()) {
            final int index = occurrences.merge(identity(child, 0), 1, Integer::sum) - 1;
            index(child, path, index, controls);
        }
    }

    private static Identity identity(final NativeUiScene.Node node, final int occurrence) {
        return new Identity(node.name(), node.type(), String.valueOf(node.get("inventory_slot")),
            String.valueOf(node.get("collection")), String.valueOf(node.get("collection_index")),
            String.valueOf(node.get("factory_instance_id")), occurrence);
    }

    boolean active() {
        return active(this.root);
    }

    private static boolean active(final NativeUiScene.Node node) {
        if (node.flag("ignored", false) || !node.flag("visible", true)) {
            return false;
        }
        if (!node.string("factory_name", "").isEmpty()) {
            return node.children().stream().anyMatch(NativeUiAnimationLifecycle::visible);
        }
        return node.children().isEmpty() || node.children().stream().anyMatch(NativeUiAnimationLifecycle::active);
    }

    private static boolean visible(final NativeUiScene.Node node) {
        return !node.flag("ignored", false) && node.flag("visible", true);
    }

    private void collect(final NativeUiScene.Node node, final List<NativeUiScene.Node> ancestors) {
        final var path = new ArrayList<>(ancestors);
        path.add(node);
        this.paths.put(node, List.copyOf(path));
        for (final var child : node.children()) {
            this.collect(child, path);
        }
    }

    private static NativeUiScene.Node target(final List<NativeUiScene.Node> path, final String name) {
        for (int i = path.size() - 1; i >= 0; i--) {
            final var node = path.get(i);
            if (node.name().equals(name)) {
                return node;
            }
        }
        return null;
    }

    private record Identity(String name, String type, String slot, String collection, String index, String factoryInstance, int occurrence) {
    }

}
