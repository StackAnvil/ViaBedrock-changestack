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
package com.viaversion.viafabricplus.bedrock.screen.container;

import com.google.gson.JsonElement;
import net.pistonmaster.stackanvil.jsonui.NativeUiButton;
import net.pistonmaster.stackanvil.jsonui.NativeUiFocus;
import net.pistonmaster.stackanvil.jsonui.NativeUiInput;
import net.pistonmaster.stackanvil.jsonui.NativeUiInputRouter;
import net.pistonmaster.stackanvil.jsonui.NativeUiLayout;
import net.pistonmaster.stackanvil.jsonui.NativeUiPresentation;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiScene;
import net.pistonmaster.stackanvil.jsonui.NativeUiScroll;
import net.pistonmaster.stackanvil.jsonui.NativeUiToggle;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** Retains native component state while layout and controller bindings refresh the control tree. */
final class NativeContainerInput {

    private final NativeUiInputRouter<List<Identity>> router = new NativeUiInputRouter<>();
    private final NativeUiFocus.History history = new NativeUiFocus.History();
    private Consumer<NativeUiScene.Node> revealFocus;
    private Map<List<Identity>, Entry> entries = Map.of();
    private Map<List<Identity>, NativeUiScene.Node> nodes = Map.of();
    private Map<NativeUiScene.Node, Entry> indexed = Map.of();
    private Map<NativeUiScene.Node, NativeUiScene.Node> replacements = Map.of();
    private List<Frame> frames = List.of();
    private NativeUiLayout.Box root;
    private NativeUiLayout.Box geometryRoot;
    private NativeUiScene.Node focused;
    private boolean keyboardFocus;
    private float pointerX = -1;
    private float pointerY = -1;
    private float inputX = -1;
    private float inputY = -1;
    private float viewportWidth;
    private float viewportHeight;
    private boolean initialized;
    private long toggleRevision;
    /** The installed native View retires its mappings before the first controller input. */
    private NativeUiScene.Node preparedRoot;
    private Map<Entry, Long> buttonRevisions = Map.of();
    private long visualToggleRevision = -1;
    private Map<List<Identity>, Entry> visualEntries;

    // A worker can collect controls and geometry before there is a screen to reveal a focused slot.
    NativeContainerInput() {
    }

    NativeContainerInput(final Consumer<NativeUiScene.Node> revealFocus) {
        this.bindFocus(revealFocus);
    }

    void bindFocus(final Consumer<NativeUiScene.Node> revealFocus) {
        this.revealFocus = Objects.requireNonNull(revealFocus);
    }

    static int cursorDropButton(final int target) {
        if (target == NativeUiInput.symbol("button.cursor_drop_all")) {
            return 0;
        }
        if (target == NativeUiInput.symbol("button.cursor_drop_one")) {
            return 1;
        }
        return -1;
    }

    static boolean exitTarget(final int target) {
        return target == NativeUiInput.symbol("button.menu_exit") || target == NativeUiInput.symbol("button.menu_inventory_exit");
    }

    void initialize() {
        if (this.initialized) {
            return;
        }
        for (final var entry : this.entries.values()) {
            entry.input.invalidateMappings();
        }
        this.initialized = true;
    }

    void prepare(final NativeUiScene.Node root) {
        if (root == this.preparedRoot) {
            // The same scene keeps its components; only visibility and enablement can have changed.
            this.geometryRoot = null;
            this.updateComponents(root, true, true);
            return;
        }
        this.preparedRoot = root;
        final Map<List<Identity>, Entry> current = new LinkedHashMap<>();
        final Map<NativeUiScene.Node, Entry> indexed = new IdentityHashMap<>();
        final Map<NativeUiScene.Node, NativeUiScene.Node> replacements = new IdentityHashMap<>();
        final Map<List<Identity>, NativeUiScene.Node> nodes = new HashMap<>();
        this.collect(root, List.of(), 0, true, current, indexed, replacements, nodes);
        this.nodes = nodes;
        this.entries = current;
        this.indexed = indexed;
        this.geometryRoot = null;
        this.replacements = replacements;
        // Every component exists before the deferred name resolver can invoke a child callback.
        this.updateComponents(root, true, true);
        this.router.retain(current.keySet());
        if (this.focused != null) {
            this.focused = replacements.get(this.focused);
        }
    }

    void layout(final NativeUiLayout.Box root, final List<NativeUiPresentation.Draw> draws, final float viewportWidth, final float viewportHeight) {
        this.viewportWidth = viewportWidth;
        this.viewportHeight = viewportHeight;
        this.root = root;
        if (this.geometryRoot != root) {
            this.geometry(root, List.of());
            this.geometryRoot = root;
        }
        if (!this.replacements.isEmpty()) {
            this.history.remap(this.replacements, this.targets());
            this.replacements = Map.of();
        }
        final List<Frame> frames = new ArrayList<>();
        for (final var draw : draws.reversed()) {
            final var entry = this.indexed.get(draw.box().node());
            if (entry != null) {
                frames.add(new Frame(entry, draw.enabled()));
            }
        }
        this.frames = List.copyOf(frames);
    }

    private void collect(final NativeUiScene.Node node, final List<Identity> parent, final int occurrence,
                         final boolean inheritedEnabled, final Map<List<Identity>, Entry> current,
                         final Map<NativeUiScene.Node, Entry> indexed,
                         final Map<NativeUiScene.Node, NativeUiScene.Node> replacements, final Map<List<Identity>, NativeUiScene.Node> nodes) {
        final List<Identity> path = new ArrayList<>(parent);
        path.add(identity(node, occurrence));
        final List<Identity> key = List.copyOf(path);
        nodes.put(key, node);
        final var previousNode = this.nodes.get(key);
        if (previousNode != null) {
            replacements.put(previousNode, node);
        }
        final boolean enabled = inheritedEnabled && node.flag("enabled", true);
        if (node.type().equals("button") || node.type().equals("toggle") || node.has("button_mappings")) {
            final var input = NativeUiInput.parse(node.properties());
            final var toggle = node.type().equals("toggle") ? NativeUiToggle.parse(node.properties()) : null;
            final var button = node.type().equals("button") ? NativeUiButton.parse(node.properties()) : null;
            final var previous = this.entries.get(key);
            final Entry entry;
            if (previous != null && previous.definition.equals(input) && Objects.equals(previous.toggleDefinition, toggle)
                    && Objects.equals(previous.buttonDefinition, button)) {
                entry = previous;
                replacements.put(previous.node, node);
                entry.node = node;
            } else {
                entry = new Entry(key, node, input, toggle, button, enabled, this::visible);
            }
            if (toggle != null && (previousNode != node || previous != entry)) {
                final var value = node.get("toggle_state");
                final Boolean binding = value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isBoolean() ? value.getAsBoolean() : null;
                if (binding != null && !binding.equals(entry.binding)) {
                    entry.toggle.bindChecked(binding);
                }
                entry.binding = binding;
            }
            if (toggle != null) {
                node.set("toggle_state", entry.toggle.checked());
            }
            current.put(key, entry);
            indexed.put(node, entry);
        }
        final Map<Identity, Integer> occurrences = new HashMap<>();
        for (final var child : node.children()) {
            final int next = occurrences.merge(identity(child, 0), 1, Integer::sum) - 1;
            this.collect(child, key, next, enabled, current, indexed, replacements, nodes);
        }
    }

    private void updateComponents(final NativeUiScene.Node node, final boolean inheritedEnabled, final boolean inheritedVisible) {
        final boolean enabled = inheritedEnabled && node.flag("enabled", true);
        final var entry = this.indexed.get(node);
        if (entry != null) {
            final boolean enabledChanged = entry.enabled != enabled;
            entry.enabled = enabled;
            if (entry.button != null) {
                entry.button.attach(node, enabled, entry.hovered);
                if (entry.ownEnabled != node.flag("enabled", true)) {
                    entry.button.enabled(node.flag("enabled", true));
                }
            }
            this.visibility(entry);
            if (entry.button != null && enabledChanged) {
                entry.button.general(17, enabled, entry.hovered);
            }
            entry.ownEnabled = node.flag("enabled", true);
        }
        final boolean visible = inheritedVisible && node.flag("visible", true) && !node.flag("ignored", false);
        if (entry != null) {
            if (!visible) {
                if (entry.visible) {
                    entry.input.invalidateMappings();
                }
                if (entry.hovered) {
                    entry.hovered = false;
                    if (entry.button != null) {
                        entry.button.hover(false, enabled);
                    }
                    if (entry.toggle != null) {
                        entry.toggle.hover(false);
                    }
                }
            }
            entry.visible = visible;
        }
        for (final var child : node.children()) {
            this.updateComponents(child, enabled, visible);
        }
    }

    private void visible(final NativeUiScene.Node node, final boolean visible) {
        node.set("visible", visible);
        final var entry = this.indexed.get(node);
        if (entry != null) {
            this.visibility(entry);
        }
    }

    private void visibility(final Entry entry) {
        final boolean visible = entry.node.flag("visible", true);
        final boolean ignored = entry.node.flag("ignored", false);
        if (entry.ownVisible == visible && entry.ignored == ignored) {
            return;
        }
        entry.ownVisible = visible;
        entry.ignored = ignored;
        // UIControl notifies Input before Button. Inherited visibility and registration wait for the View update.
        entry.input.invalidateMappings();
        if (entry.button != null) {
            entry.button.visibility(visible && !ignored, entry.enabled, entry.hovered);
        }
    }

    private void geometry(final NativeUiLayout.Box box, final List<NativeUiInput.Ancestor> ancestors) {
        final var node = box.node();
        final var entry = this.indexed.get(node);
        if (entry != null) {
            entry.geometry = new NativeUiInput.Geometry(bounds(box.bounds()), ancestors);
        }
        if (box.children().isEmpty()) {
            return;
        }
        final List<NativeUiInput.Ancestor> nested = new ArrayList<>();
        final var track = node.scroll() ? NativeUiScroll.descendant(box, node.string("scrollbar_track", "")) : null;
        nested.add(new NativeUiInput.Ancestor(bounds(node.scroll() ? box.scrollViewport() : box.bounds()), node.scroll() || node.flag("clips_children", false),
            node.scroll(), track == null ? null : bounds(track.bounds())));
        nested.addAll(ancestors);
        final List<NativeUiInput.Ancestor> shared = List.copyOf(nested);
        for (final var child : box.children()) {
            this.geometry(child, shared);
        }
    }

    boolean hasButtonState(final NativeUiScene.Node node) {
        final var entry = this.indexed.get(node);
        return entry != null && entry.button != null;
    }

    Map<String, Boolean> toggleBindings() {
        final Map<String, Boolean> values = new HashMap<>();
        for (final var entry : this.entries.values()) {
            final String alias = entry.node.string("toggle_view_binding_name", entry.node.name());
            if (entry.toggle != null && !alias.isEmpty()) {
                values.put(alias, entry.toggle.checked());
            }
        }
        return Map.copyOf(values);
    }

    long visualRevision() {
        long revision = this.toggleRevision;
        for (final var entry : this.entries.values()) {
            if (entry.button != null) {
                revision += entry.button.revision();
            }
        }
        return revision;
    }

    /**
     * Button nodes whose shown state control changed since the previous call, or {@code null} when another visual
     * change, such as a toggle or a new component, needs a full layout.
     */
    List<NativeUiScene.Node> takeVisualChanges() {
        boolean known = this.visualToggleRevision == this.toggleRevision && this.visualEntries == this.entries;
        final List<NativeUiScene.Node> changed = new ArrayList<>();
        final Map<Entry, Long> revisions = new IdentityHashMap<>();
        for (final var entry : this.entries.values()) {
            if (entry.button == null) {
                continue;
            }
            final long revision = entry.button.revision();
            revisions.put(entry, revision);
            final Long previous = this.buttonRevisions.get(entry);
            if (previous == null) {
                known = false;
            } else if (previous != revision) {
                changed.add(entry.node);
            }
        }
        this.buttonRevisions = revisions;
        this.visualToggleRevision = this.toggleRevision;
        this.visualEntries = this.entries;
        return known ? changed : null;
    }

    /** Restore model-bound toggles after the controller declines their queued changes. */
    void restoreToggleBindings() {
        for (final var entry : this.entries.values()) {
            if (entry.toggle == null || entry.binding == null || entry.toggle.checked() == entry.binding) {
                continue;
            }
            entry.toggle.bindChecked(entry.binding);
            entry.node.set("toggle_state", entry.binding);
            this.toggleRevision++;
        }
    }

    private static Identity identity(final NativeUiScene.Node node, final int occurrence) {
        return new Identity(node.name(), node.type(), String.valueOf(node.get("inventory_slot")),
            String.valueOf(node.get("collection")), String.valueOf(node.get("collection_index")),
            String.valueOf(node.get("factory_instance_id")), occurrence);
    }

    private static NativeUiInput.Bounds bounds(final NativeUiLayout.Rect rect) {
        return new NativeUiInput.Bounds(rect.x(), rect.y(), rect.width(), rect.height());
    }

    void copyPointerFrom(final NativeContainerInput previous) {
        this.inputX = previous.inputX;
        this.inputY = previous.inputY;
        this.pointerX = previous.pointerX;
        this.pointerY = previous.pointerY;
    }

    Result pointer(final double x, final double y, final int mode, final long nanos, final boolean enabled) {
        final boolean moved = this.inputX != (float) x || this.inputY != (float) y;
        this.inputX = (float) x;
        this.inputY = (float) y;
        if (moved) {
            this.keyboardFocus(false);
        }
        return this.hover(x, y, mode, nanos, enabled);
    }

    // Component hover and View focus have separate owners.
    void focusHovered() {
        for (final var frame : this.frames) {
            if (!frame.enabled || !frame.entry.hovered || !frame.entry.node.flag("focus_enabled", false)) {
                continue;
            }
            if (frame.entry.node != this.focused) {
                final var target = this.targets().stream().filter(candidate -> candidate.box().node() == frame.entry.node).findFirst().orElse(null);
                if (target != null) {
                    this.focus(target, false);
                }
            }
            break;
        }
    }

    private Result hover(final double x, final double y, final int mode, final long nanos, final boolean enabled) {
        this.pointerX = (float) x;
        this.pointerY = (float) y;
        return this.hoverAt((float) x, (float) y, mode, nanos, enabled);
    }

    private Result hoverAt(final float x, final float y, final int mode, final long nanos, final boolean enabled) {
        final List<Event> events = new ArrayList<>();
        boolean consumed = false;
        for (final var frame : this.frames) {
            final var entry = frame.entry;
            final boolean inside = entry.geometry.bounds().contains(x, y) && entry.geometry.insideClip(x, y);
            final boolean active = frame.enabled && enabled;
            final int mask = entry.buttonDefinition == null ? 0 : entry.buttonDefinition.handlerMask(active);
            final var result = entry.input.pointer(entry.hovered, inside, consumed || !active, mask);
            entry.hovered = result.hover().hovered();
            if (entry.button != null && result.hover().changed()) {
                entry.button.hover(this.visualHovered(entry), active);
            }
            if (entry.toggle != null) {
                this.change(entry, entry.toggle.hover(entry.hovered), events);
            }
            for (final var button : result.hover().events()) {
                events.add(new Event(entry.node, button, null));
            }
            consumed |= active && result.result() == 1;
        }
        return this.deliver(consumed, events, mode, nanos, enabled);
    }

    Result button(final String source, final boolean pressed, final int mode, final long nanos, final boolean active) {
        if (source.isEmpty()) {
            return new Result(false, List.of());
        }
        if (active && pressed) {
            if (source.equals("button.menu_ok")) {
                this.keyboardFocus(true);
            } else if (source.equals("button.menu_select") || source.equals("button.menu_secondary_select")) {
                this.keyboardFocus(false);
            }
        }
        return this.button(NativeUiInput.symbol(source), pressed ? 1 : 0, mode, nanos, active);
    }

    private Result button(final int source, final int phase, final int mode, final long nanos, final boolean active) {
        final List<NativeUiInputRouter.Control<List<Identity>>> controls = new ArrayList<>();
        final List<Event> events = new ArrayList<>();
        final var registered = new HashSet<Entry>();
        for (final var frame : this.frames) {
            final var entry = frame.entry;
            registered.add(entry);
            controls.add(this.control(entry, frame.enabled && active, mode, nanos, events, true));
        }
        // Native captures own weak control references independently of normal input registration.
        for (final var entry : this.entries.values()) {
            if (!registered.contains(entry)) {
                controls.add(this.control(entry, entry.enabled && active, mode, nanos, events, false));
            }
        }
        final var result = this.router.dispatch(source, phase, controls);
        return this.deliver(result.consumed(), events, mode, nanos, active);
    }

    private NativeUiInputRouter.Control<List<Identity>> control(final Entry entry, final boolean enabled, final int mode,
                                                               final long nanos, final List<Event> events, final boolean registered) {
        return new NativeUiInputRouter.Control<>(entry.key, entry.input, () -> this.context(entry, enabled, mode, nanos),
            event -> this.button(entry, event, enabled, events), registered);
    }

    private NativeUiInput.Context context(final Entry entry, final boolean enabled, final int mode, final long nanos) {
        // FocusManager ownership does not set the edit-box selection flag.
        final int flags = (enabled ? 0x60 : 0) | (entry.ownVisible ? 4 : 0) | (entry.ignored ? 0 : 8)
            | (entry.visible ? 0x10 : 0) | (entry.hovered ? 2 : 0);
        final int mask = entry.buttonDefinition == null ? 0 : entry.buttonDefinition.handlerMask(enabled);
        return new NativeUiInput.Context(flags, mode, this.inputX, this.inputY,
            entry.geometry.bounds().contains(this.inputX, this.inputY), entry.geometry.insideClip(this.inputX, this.inputY),
            entry.geometry.insideAlternate(flags, this.inputX, this.inputY), false, nanos, mask);
    }

    private void button(final Entry entry, final NativeUiInput.ButtonEvent button, final boolean enabled, final List<Event> events) {
        // Native component callbacks enqueue changes before ScreenView applies the button's scope.
        if (entry.button != null) {
            entry.button.button(button, enabled, this.visualHovered(entry));
        }
        if (entry.toggle != null) {
            this.change(entry, entry.toggle.button(button, enabled), events);
        }
        events.add(new Event(entry.node, button, null));
    }

    private void change(final Entry entry, final NativeUiToggle.Change change, final List<Event> events) {
        if (change == null) {
            return;
        }
        this.toggleRevision++;
        for (final var sibling : this.entries.values()) {
            if (sibling.toggle == null) {
                continue;
            }
            sibling.toggle.sibling(change);
            sibling.node.set("toggle_state", sibling.toggle.checked());
        }
        events.add(new Event(entry.node, null, change));
    }

    private Result deliver(final boolean consumed, final List<Event> queued, final int mode, final long nanos, final boolean active) {
        final List<Event> nested = new ArrayList<>();
        final List<Event> forwarded = new ArrayList<>();
        for (final var event : queued) {
            if (event.button != null) {
                if (event.button.scope() == NativeUiInput.Scope.GLOBAL) {
                    nested.addAll(this.button(event.button.target(), event.button.previous(), mode, nanos, active).events());
                } else if (event.button.scope() == NativeUiInput.Scope.VIEW) {
                    final var direction = direction(event.button.target());
                    if (active && event.button.transition() && direction != null) {
                        nested.addAll(this.navigate(direction, mode, nanos));
                    }
                    final var right = tabDirection(event.button.target());
                    if (active && event.button.transition() && right != null) {
                        nested.addAll(this.navigateTab(right, mode, nanos));
                    }
                    continue;
                }
            }
            forwarded.add(event);
        }
        // ScreenView applies VIEW actions before delivering its queued controller events.
        // Focus changes recursively deliver hover events before that outer queue.
        nested.addAll(forwarded);
        return new Result(consumed, List.copyOf(nested));
    }

    private List<Event> navigate(final NativeUiFocus.Direction direction, final int mode, final long nanos) {
        final var target = NativeUiFocus.next(this.targets(), this.focused, direction, this.viewportWidth, this.viewportHeight, this.history);
        if (target == null) {
            return List.of();
        }
        this.keyboardFocus(true);
        if (target.box().node() == this.focused) {
            return List.of();
        }
        final var revealed = this.focus(target, true);
        if (revealed == null) {
            return List.of();
        }
        final var bounds = revealed.box().bounds();
        return this.hover(bounds.x() + bounds.width() * .5F, bounds.y() + bounds.height() * .5F, mode, nanos, true).events();
    }

    boolean focus(final NativeUiScene.Node node) {
        final var target = this.targets().stream().filter(candidate -> candidate.box().node() == node).findFirst().orElse(null);
        if (target == null) {
            return false;
        }
        return this.focus(target, true) != null;
    }

    private NativeUiFocus.Target focus(final NativeUiFocus.Target target, final boolean keyboard) {
        if (target.box().node() == this.focused) {
            this.keyboardFocus(keyboard);
            return target;
        }
        final var previous = this.indexed.get(this.focused);
        this.focused = target.box().node();
        this.keyboardFocus(keyboard);
        if (previous != null && previous.button != null) {
            previous.button.hover(previous.hovered, previous.enabled);
        }
        final var selected = this.indexed.get(this.focused);
        if (selected != null && selected.button != null) {
            selected.button.hover(this.visualHovered(selected), selected.enabled);
        }
        this.history.select(target);
        // A visible pointer target does not need a scroll or another layout callback.
        if (!keyboard) {
            return target;
        }
        this.revealFocus.accept(this.focused);
        // Revealing a descendant can relayout the tree and replace its geometry.
        return this.targets().stream().filter(candidate -> candidate.box().node() == this.focused).findFirst().orElse(null);
    }

    private boolean visualHovered(final Entry entry) {
        return entry.hovered || this.keyboardFocus && entry.node == this.focused;
    }

    private void keyboardFocus(final boolean active) {
        if (this.keyboardFocus == active) {
            return;
        }
        this.keyboardFocus = active;
        for (final var entry : this.entries.values()) {
            if (entry.button != null) {
                entry.button.hover(this.visualHovered(entry), entry.enabled);
            }
        }
    }

    NativeUiScene.Node focusedForDrawing() {
        return this.keyboardFocus ? this.focused : null;
    }

    static boolean supportsViewTarget(final int target) {
        return target == NativeUiInput.symbol("button.menu_select") || direction(target) != null || tabDirection(target) != null;
    }

    private static Boolean tabDirection(final int target) {
        if (target == NativeUiInput.symbol("button.menu_tab_left")) {
            return false;
        }
        if (target == NativeUiInput.symbol("button.menu_tab_right")) {
            return true;
        }
        return null;
    }

    private List<Entry> navigationTabs() {
        final Map<NativeUiScene.Node, Entry> indexed = new IdentityHashMap<>();
        for (final var entry : this.entries.values()) {
            indexed.put(entry.node, entry);
        }
        final List<Entry> tabs = new ArrayList<>();
        if (this.root != null) {
            navigationTabs(this.root, indexed, tabs);
        }
        return tabs;
    }

    private static void navigationTabs(final NativeUiLayout.Box box, final Map<NativeUiScene.Node, Entry> indexed, final List<Entry> tabs) {
        final var node = box.node();
        if (!node.flag("visible", true) || node.flag("ignored", false) || !node.flag("enabled", true)) {
            return;
        }
        final var entry = indexed.get(node);
        if (entry != null && entry.toggle != null && entry.toggleDefinition.group() == NativeUiInput.symbol("navigation_tab")) {
            tabs.add(entry);
        }
        for (final var child : box.children()) {
            navigationTabs(child, indexed, tabs);
        }
    }

    private List<Event> navigateTab(final boolean right, final int mode, final long nanos) {
        final var tabs = this.navigationTabs();
        if (tabs.isEmpty()) {
            return List.of();
        }
        int current = 0;
        int minimum = Integer.MAX_VALUE;
        int maximum = Integer.MIN_VALUE;
        for (final var entry : tabs) {
            if (entry.toggle.checked()) {
                current = entry.toggleDefinition.index(0);
            }
        }
        int selected = right ? Integer.MAX_VALUE : Integer.MIN_VALUE;
        boolean found = false;
        for (final var entry : tabs) {
            final int index = entry.toggleDefinition.index(0);
            minimum = Math.min(minimum, index);
            maximum = Math.max(maximum, index);
            if (right ? current < index && index < selected : selected < index && index < current) {
                selected = index;
                found = true;
            }
        }
        if (!found) {
            if ((right ? maximum : minimum) != current) {
                return List.of();
            }
            selected = right ? minimum : maximum;
        }
        if (selected == -1) {
            return List.of();
        }
        this.toggleRevision++;
        Entry previous = null;
        Entry target = null;
        for (final var entry : tabs) {
            final boolean checked = entry.toggleDefinition.index(0) == selected;
            if (checked) {
                target = entry;
            } else if (entry.toggle.checked()) {
                previous = entry;
            }
            entry.toggle.bindChecked(checked);
            entry.node.set("toggle_state", checked);
        }
        if (target == null) {
            return List.of();
        }
        final List<Event> events = new ArrayList<>();
        final var selectedTarget = target;
        final var focus = this.targets().stream().filter(candidate -> candidate.box().node() == selectedTarget.node).findFirst().orElse(null);
        if (focus != null) {
            final var revealed = this.focus(focus, true);
            if (revealed != null) {
                final var bounds = revealed.box().bounds();
                // A forced tab focus refresh delivers the whole hover queue before its group change,
                // using the revealed center without replacing either stored View pointer.
                events.addAll(this.hoverAt(bounds.x() + bounds.width() * .5F, bounds.y() + bounds.height() * .5F, mode, nanos, true).events());
            }
            events.add(new Event(target.node, null, new NativeUiToggle.Change(target.toggleDefinition.group(), selected, true, false, false)));
            return List.copyOf(events);
        }
        events.add(new Event(target.node, null, new NativeUiToggle.Change(target.toggleDefinition.group(), selected, true, false, false)));
        final List<Event> hover = new ArrayList<>();
        if (previous != null) {
            this.tabHover(previous, true, hover);
        }
        this.tabHover(target, false, hover);
        // View delivers the group change before the old/new tab hover queue.
        // These control-local pointer calls do not replace the View's logical or physical pointer.
        events.addAll(this.deliver(false, hover, mode, nanos, true).events());
        return List.copyOf(events);
    }

    private void tabHover(final Entry entry, final boolean forcedOut, final List<Event> events) {
        final var bounds = entry.geometry.bounds();
        final float x = bounds.x() + bounds.width() * .5F;
        final float y = bounds.y() + bounds.height() * .5F;
        final boolean enabled = this.frames.stream().filter(frame -> frame.entry == entry).allMatch(Frame::enabled);
        final var result = entry.input.pointer(entry.hovered, bounds.contains(x, y) && entry.geometry.insideClip(x, y), forcedOut || !enabled, 0);
        entry.hovered = result.hover().hovered();
        this.change(entry, entry.toggle.hover(entry.hovered), events);
        for (final var button : result.hover().events()) {
            events.add(new Event(entry.node, button, null));
        }
    }

    private static NativeUiFocus.Direction direction(final int target) {
        if (target == NativeUiInput.symbol("button.menu_up")) {
            return NativeUiFocus.Direction.UP;
        }
        if (target == NativeUiInput.symbol("button.menu_down")) {
            return NativeUiFocus.Direction.DOWN;
        }
        if (target == NativeUiInput.symbol("button.menu_left")) {
            return NativeUiFocus.Direction.LEFT;
        }
        if (target == NativeUiInput.symbol("button.menu_right")) {
            return NativeUiFocus.Direction.RIGHT;
        }
        return null;
    }

    private List<NativeUiFocus.Target> targets() {
        return this.root == null ? List.of() : NativeUiFocus.targets(this.root, _ -> true);
    }

    boolean hovered(final NativeUiScene.Node node, final int target) {
        final var entry = this.indexed.get(node);
        return entry != null && entry.hovered && entry.definition.hoverBindings().stream().anyMatch(binding -> binding.target() == target);
    }

    NativeUiInput.Bounds bounds(final NativeUiScene.Node node) {
        final var entry = this.indexed.get(node);
        return entry == null ? null : entry.geometry.bounds();
    }

    NativeUiScene.Node focused() {
        return this.focused;
    }

    boolean enabled(final NativeUiScene.Node node) {
        return this.frames.stream().anyMatch(frame -> frame.entry.node == node && frame.enabled);
    }

    boolean captures(final String source) {
        return this.router.captures(NativeUiInput.symbol(source));
    }

    record Event(NativeUiScene.Node node, NativeUiInput.ButtonEvent button, NativeUiToggle.Change change) {
        String collection() {
            final var value = this.property("#collection_name");
            return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString() ? value.getAsString() : "";
        }

        int collectionIndex() {
            final var value = this.property("#collection_index");
            if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
                return -1;
            }
            final String encoded = value.getAsString();
            if (encoded.indexOf('.') >= 0 || encoded.indexOf('e') >= 0 || encoded.indexOf('E') >= 0) {
                return -1;
            }
            try {
                final var integer = new BigInteger(encoded);
                return integer.bitLength() <= (integer.signum() < 0 ? 63 : 64) ? integer.intValue() : -1;
            } catch (final NumberFormatException _) {
                return -1;
            }
        }

        private JsonElement property(final String name) {
            final var bag = this.node.get("property_bag");
            return bag != null && bag.isJsonObject() ? bag.getAsJsonObject().get(name) : null;
        }
    }

    record Result(boolean consumed, List<Event> events) {
    }

    private record Identity(String name, String type, String slot, String collection, String index, String factoryInstance, int occurrence) {
    }

    private record Frame(Entry entry, boolean enabled) {
    }

    private static final class Entry {
        private final List<Identity> key;
        private NativeUiScene.Node node;
        private final NativeUiInput definition;
        private final NativeUiToggle toggleDefinition;
        private final NativeUiButton buttonDefinition;
        private final NativeUiInput.State input;
        private final NativeUiToggle.State toggle;
        private final NativeUiButton.State button;
        private boolean ownEnabled;
        private boolean ownVisible;
        private boolean ignored;
        private boolean visible = true;
        private boolean enabled;
        private NativeUiInput.Geometry geometry;
        private boolean hovered;
        private Boolean binding;

        private Entry(final List<Identity> key, final NativeUiScene.Node node, final NativeUiInput input, final NativeUiToggle toggle,
                      final NativeUiButton button, final boolean enabled, final BiConsumer<NativeUiScene.Node, Boolean> visibility) {
            this.key = key;
            this.node = node;
            this.definition = input;
            this.toggleDefinition = toggle;
            this.buttonDefinition = button;
            this.ownEnabled = node.flag("enabled", true);
            this.ownVisible = node.flag("visible", true);
            this.ignored = node.flag("ignored", false);
            this.enabled = enabled;
            final var options = input.options();
            if (options.wildcard() && options.wildcardScope() == NativeUiInput.Scope.GLOBAL) {
                throw new IllegalArgumentException("Unsupported recursive native global wildcard");
            }
            if (options.wildcard() && options.wildcardScope() == NativeUiInput.Scope.VIEW
                    || input.mappings().stream().anyMatch(mapping -> mapping.scope() == NativeUiInput.Scope.VIEW
                        && !supportsViewTarget(mapping.target()))
                    || input.hoverBindings().stream().anyMatch(mapping -> mapping.scope() == NativeUiInput.Scope.VIEW
                        && !supportsViewTarget(mapping.target()))) {
                throw new IllegalArgumentException("Unsupported native view-owned input");
            }
            if (options.modal() || options.inlineModal() || options.alwaysHandleControllerDirection() && !NativeStructurePreview.tracks(node)
                    || options.preventTouchInput() || options.gamepadDeflectionMode()) {
                throw new IllegalArgumentException("Unsupported native input screen dispatch");
            }
            this.input = new NativeUiInput.State(input);
            if (toggle != null && toggle.forcedIndex() < 0 && !node.string("toggle_grid_collection_name", "").isEmpty()) {
                throw new IllegalArgumentException("Unsupported native toggle collection index");
            }
            this.toggle = toggle == null ? null : new NativeUiToggle.State(toggle, 0);
            this.button = button == null ? null : new NativeUiButton.State(button, visibility);
        }
    }

}
