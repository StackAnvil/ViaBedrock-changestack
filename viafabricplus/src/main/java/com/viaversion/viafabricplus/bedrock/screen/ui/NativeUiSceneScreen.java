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

import net.pistonmaster.stackanvil.jsonui.NativeUiController;
import net.pistonmaster.stackanvil.jsonui.NativeUiFocus;
import net.pistonmaster.stackanvil.jsonui.NativeUiLayout;
import net.pistonmaster.stackanvil.jsonui.NativeUiPresentation;
import net.pistonmaster.stackanvil.jsonui.NativeUiScroll;
import net.pistonmaster.stackanvil.jsonui.NativeUiSlider;

import net.minecraft.client.gui.narration.NarrationTrigger;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;
import net.minecraft.client.gui.ComponentPath;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.navigation.FocusNavigationEvent;
import net.minecraft.client.gui.navigation.ScreenDirection;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.PreeditEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Draws authored scenes with native directional focus geometry and Java input, narration and domain responses. */
public final class NativeUiSceneScreen extends Screen implements NativeUiScreen, NativeUiHudPolicy {

    private final NativeUiController controller;
    private NativeUiScene.Node scene;
    private final NativeUiImages images = new NativeUiImages();
    private final NativeUiAnimationLifecycle lifecycle;
    private final NativeUiAnimations animations;
    private final LongSupplier clock;
    private final long animationStarted;
    private final Map<NativeUiScene.Node, Float> scroll = new IdentityHashMap<>();
    private final NativeUiFocus.History focusHistory = new NativeUiFocus.History();
    private final Map<NativeUiScene.Node, Action> actions = new IdentityHashMap<>();
    private final Map<NativeUiScene.Node, NativeInput> inputs = new IdentityHashMap<>();
    private final Set<NativeUiScene.Node> eligibleInputs = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Map<NativeUiScene.Node, NativeUiLayout.Box> geometry = new IdentityHashMap<>();
    private final Map<String, Action> actionWidgets = new HashMap<>();
    private final Map<String, NativeInput> inputWidgets = new HashMap<>();
    private boolean refreshPending;
    private NativeUiRenderer renderer;
    private NativeUiLayout.Box root;
    private NativeUiLayout.Box wheelTarget;
    private double wheelX;
    private double wheelY;
    private boolean wheelMoved;
    private NativeUiLayout.ScrollOrigin wheelOrigin;
    private Drag drag;
    private InputDrag inputDrag;
    private NativeUiScene.Node panoramaPanel;
    private double panoramaX;
    private long imageRevision;
    private double pointerX = -1;
    private double pointerY = -1;
    private Runnable onDialogRemoved;
    private boolean initialFocus;
    private boolean pointerMoved;
    private long layoutRevision = -1;

    public NativeUiSceneScreen(final NativeUiController controller) {
        this(controller, System::nanoTime);
    }

    NativeUiSceneScreen(final NativeUiController controller, final LongSupplier clock) {
        super(NativeUiText.component(controller.title()));
        this.controller = controller;
        this.scene = controller.root();
        this.clock = clock;
        this.lifecycle = new NativeUiAnimationLifecycle(this.scene);
        this.animations = this.lifecycle.animations();
        this.animationStarted = clock.getAsLong();
        this.animations.event(this.scene, "screen.entrance_push", 0);
    }

    private long animationTime() {
        return this.clock.getAsLong() - this.animationStarted;
    }

    private void scrollAnimation(final NativeUiScene.Node target, final boolean released) {
        final long now = this.animationTime();
        this.animations.event(target, "scrollbar.active", now);
        if (released) {
            this.animations.event(target, "scrollbar.released", now);
        }
    }

    @Override
    public boolean renderHud() {
        return this.controller.renderHud();
    }

    public boolean controlledBy(final NativeUiController controller) {
        return this.controller == controller;
    }

    @Override
    public void extractBackground(final GuiGraphicsExtractor graphics) {
        // The resource-pack scene owns its background, including any world overlay.
    }

    @Override
    protected void init() {
        this.panoramaPanel = null;
        this.drag = null;
        this.inputDrag = null;
        this.setDragging(false);
        this.layout();
        this.reconcileWidgets();
    }

    private void reconcileWidgets() {
        this.actions.clear();
        this.inputs.clear();
        final List<ControlBox> boxes = new ArrayList<>();
        controls(this.root, "", 0, boxes);
        Collections.reverse(boxes);
        boxes.sort(Comparator.comparingDouble((ControlBox control) -> control.box.layer()).reversed());
        final Map<GuiEventListener, Integer> order = new IdentityHashMap<>();
        final Set<String> retainedActions = new HashSet<>();
        final Set<String> retainedInputs = new HashSet<>();
        for (final var control : boxes) {
            final var box = control.box;
            if (!box.node().interactive()) {
                continue;
            }
            if (this.controller.inputs() != null && box.node().type().equals("edit_box") && box.node().has("input")) {
                final NativeInput input = this.inputWidgets.computeIfAbsent(control.key,
                    _ -> box.node().flag("enabled_newline", false) ? new MultilineInput(box) : new SingleLineInput(box));
                input.place(box);
                if (!this.children().contains(input.widget())) {
                    this.addWidget(input.widget());
                }
                order.put(input.widget(), order.size());
                this.inputs.put(box.node(), input);
                retainedInputs.add(control.key);
            } else {
                final Action action = this.actionWidgets.computeIfAbsent(control.key, _ -> new Action(box));
                action.place(box);
                if (!this.children().contains(action)) {
                    this.addWidget(action);
                }
                order.put(action, order.size());
                this.actions.put(box.node(), action);
                retainedActions.add(control.key);
            }
        }
        this.inputWidgets.entrySet().removeIf(entry -> {
            if (retainedInputs.contains(entry.getKey())) {
                return false;
            }
            this.removeWidget(entry.getValue().widget());
            return true;
        });
        this.actionWidgets.entrySet().removeIf(entry -> {
            if (retainedActions.contains(entry.getKey())) {
                return false;
            }
            this.removeWidget(entry.getValue());
            return true;
        });
        // A refresh can move retained controls behind a new overlay without replacing their widgets.
        this.children().sort(Comparator.comparingInt(widget -> order.getOrDefault(widget, Integer.MAX_VALUE)));
        this.synchronize(this.draws(-1, -1));
        this.controller.validateResponseControls(this.actions.values().stream()
            .filter(action -> action.isVisible() && action.eligible).map(action -> action.node).toList());
    }

    private static void controls(final NativeUiLayout.Box box, final String parent, final int occurrence,
                                 final List<ControlBox> result) {
        // Collection templates repeat authored names. Retain each instance separately across scene refreshes.
        final String path = controlPath(box.node(), parent, occurrence);
        result.add(new ControlBox(box, path + ":" + box.node().type() + ":" + box.node().action()
            + ":" + box.node().get("input") + ":" + box.node().flag("enabled_newline", false)));
        final Map<String, Integer> occurrences = new HashMap<>();
        for (final var child : box.children()) {
            final int childOccurrence = occurrences.merge(child.node().name(), 1, Integer::sum) - 1;
            controls(child, path, childOccurrence, result);
        }
    }

    private static String controlPath(final NativeUiScene.Node node, final String parent, final int occurrence) {
        final String name = node.name();
        return parent + "/" + name.length() + ":" + name + ":" + occurrence;
    }

    private void finishWheel() {
        this.wheelTarget = null;
        if (!this.wheelMoved) {
            return;
        }
        this.wheelMoved = false;
        final var moved = this.animations.layoutRevision() == this.layoutRevision
            ? this.wheelOrigin.move(this.root, this.scroll.get(this.wheelOrigin.view().node())) : null;
        if (moved == null) {
            this.layout();
        } else {
            this.placeControls(moved);
        }
    }

    private void layout() {
        this.wheelTarget = null;
        this.wheelMoved = false;
        this.wheelOrigin = null;
        NativeUiPresentation.updateStateControls(this.scene, this::controlHovered, this::sliderSelected);
        this.controller.validateVisibleControls();
        this.renderer().prepare(this.scene);
        this.root = new NativeUiLayout(this.renderer(), this.animations).layout(this.scene, this.width, this.height, this.scroll);
        this.placeControls(NativeUiSlider.apply(this.root));
    }

    private void placeControls(final NativeUiLayout.Box root) {
        this.root = root;
        this.geometry.clear();
        this.indexGeometry(this.root);
        this.positionActions(this.root);
        this.layoutRevision = this.animations.layoutRevision();
        // Reflow can reveal an editable control before the next render pass.
        this.synchronize(this.currentDraws((int) this.pointerX, (int) this.pointerY, this.animationTime()));
    }

    private void indexGeometry(final NativeUiLayout.Box box) {
        this.geometry.put(box.node(), box);
        for (final var child : box.children()) {
            this.indexGeometry(child);
        }
    }

    private boolean controlHovered(final NativeUiScene.Node node) {
        return this.controlHovered(this.geometry.get(node), this.pointerX, this.pointerY);
    }

    private boolean controlHovered(final NativeUiLayout.Box box, final double x, final double y) {
        if (box == null) {
            return false;
        }
        final var node = box.node();
        if (node.type().equals("slider") || node.type().equals("slider_box")) {
            return box.visibleBounds().contains(x, y);
        }
        final Action action = this.actions.get(node);
        final NativeInput input = this.inputs.get(node);
        final boolean pointed = this.pointerMoved && box.visibleBounds().contains(x, y);
        if (input != null) {
            return this.getFocused() == input.widget() || pointed;
        }
        return action != null && (action.isFocused() || pointed);
    }

    private boolean sliderSelected(final NativeUiScene.Node node) {
        return this.inputDrag != null && node.has("input")
            && inputIndex(node) == this.inputDrag.index;
    }

    private NativeUiRenderer renderer() {
        if (this.renderer == null) {
            this.renderer = new NativeUiRenderer(this.font, this.images);
        }
        return this.renderer;
    }

    private void positionActions(final NativeUiLayout.Box box) {
        final Action action = this.actions.get(box.node());
        if (action != null) {
            action.place(box);
        }
        final NativeInput input = this.inputs.get(box.node());
        if (input != null) {
            input.place(box);
        }
        for (final var child : box.children()) {
            this.positionActions(child);
        }
    }

    @Override
    public void extractRenderState(final GuiGraphicsExtractor graphics) {
        final int mouseX = graphics.mouseX();
        final int mouseY = graphics.mouseY();
        final float delta = graphics.partialTicks();
        try {
            this.refreshPending |= this.controller.refreshRequested();
            this.refreshPendingScene();
            this.finishWheel();
            this.pointerX = NativeUiGraphics.pointerX(graphics);
            this.pointerY = NativeUiGraphics.pointerY(graphics);
            if (NativeUiPresentation.updateStateControls(this.scene, this::controlHovered, this::sliderSelected)) {
                this.layout();
            }
            final List<NativeUiPresentation.Draw> draws = this.draws(mouseX, mouseY);
            if (this.lifecycle.exiting() && this.lifecycle.exitComplete()) {
                // Commit after extraction instead of holding a finished fade until the next game tick.
                this.minecraft.schedule(this::finishExitIfCurrent);
                return;
            }
            this.synchronize(draws);
            final NativeUiScene.Node tooltip = NativeUiPresentation.hoverText(draws);
            final List<InputDraw> pendingInputs = this.inputDraws(draws);
            int nextInput = 0;
            for (final NativeUiPresentation.Draw draw : draws) {
                final var box = draw.box();
                for (; nextInput < pendingInputs.size() && pendingInputs.get(nextInput).layer() < box.layer(); nextInput++) {
                    pendingInputs.get(nextInput).extract(graphics, mouseX, mouseY, delta);
                }
                final var clip = box.clip();
                if (!NativeUiRenderer.visible(draw)) {
                    continue;
                }
                NativeUiScissor.enable(graphics, clip);
                try {
                    final var node = box.node();
                    this.renderer().draw(graphics, draw, this.animations);
                    if (node.type().equals("custom") && (node.string("renderer", "").equals(NativeUiActorPortraits.RENDERER)
                        || node.string("renderer", "").equals(NativeUiActorPortraits.ACTOR_RENDERER)
                        || node.string("renderer", "").equals(NativeUiActorPortraits.PLAYER_RENDERER))) {
                        this.renderer().portrait(graphics, box, mouseX, mouseY, delta, draw.alpha());
                    }
                    final Action action = this.actions.get(node);
                    if (action != null) {
                        action.extractRenderState(graphics);
                    }
                } finally {
                    graphics.disableScissor();
                }
            }
            for (; nextInput < pendingInputs.size(); nextInput++) {
                pendingInputs.get(nextInput).extract(graphics, mouseX, mouseY, delta);
            }
            if (tooltip != null) {
                final var lines = NativeUiText.hoverTextLines(this.font, tooltip, this.width);
                if (!this.renderer().hoverText(graphics, lines, this.pointerX, this.pointerY, this.width, this.height, this.animations)) {
                    graphics.setTooltipForNextFrame(this.font, lines, mouseX, mouseY);
                }
            }
            if (this.images.failed()) {
                graphics.text(this.font,
                    Component.literal("Some menu images could not load."), 8, this.height - this.font.lineHeight - 8,
                    0xFFFFCCCC, true);
            }
        } catch (final RuntimeException error) {
            this.controller.failed(error);
        }
    }

    private List<NativeUiPresentation.Draw> draws(final int mouseX, final int mouseY) {
        final long now = this.animationTime();
        this.lifecycle.advance(now);
        if (this.animations.layoutRevision() != this.layoutRevision) {
            this.layout();
        }
        return this.currentDraws(mouseX, mouseY, now);
    }

    private List<NativeUiPresentation.Draw> currentDraws(final int mouseX, final int mouseY, final long now) {
        return NativeUiPresentation.draws(this.root, box -> this.controlHovered(box, mouseX, mouseY),
            node -> this.animations.opacityAt(node, now));
    }

    private void synchronize(final List<NativeUiPresentation.Draw> draws) {
        this.eligibleInputs.clear();
        for (final Action action : this.actions.values()) {
            action.setVisible(false);
        }
        for (final NativeInput input : this.inputs.values()) {
            input.widget().setVisible(false);
        }
        for (final NativeUiPresentation.Draw draw : draws) {
            final Action action = this.actions.get(draw.box().node());
            if (action != null) {
                action.setVisible(true);
                action.eligible = draw.enabled() && draw.box().bounds().width() > 0 && draw.box().bounds().height() > 0;
                action.active = action.eligible && draw.alpha() > 0;
                action.setAlpha(draw.alpha());
            }
            final NativeInput input = this.inputs.get(draw.box().node());
            if (input != null) {
                if (draw.enabled() && draw.box().bounds().width() > 0 && draw.box().bounds().height() > 0) {
                    this.eligibleInputs.add(draw.box().node());
                }
                input.widget().setVisible(draw.box().visibleBounds().width() > 0 && draw.box().visibleBounds().height() > 0);
                input.widget().active = draw.enabled() && draw.alpha() > 0;
                input.setEditable(input.widget().active);
                input.widget().setAlpha(draw.alpha());
            }
        }
    }

    private Map<NativeUiScene.Node, Boolean> interactive(final double x, final double y) {
        final Map<NativeUiScene.Node, Boolean> result = new IdentityHashMap<>();
        // Wheel input can pass through a pane's own controls, but not a separate overlay.
        NativeUiScene.Node hit = null;
        for (final var draw : this.draws((int) x, (int) y).reversed()) {
            if (!draw.enabled() || draw.alpha() <= 0) {
                continue;
            }
            final var box = draw.box();
            boolean uncovered = hit == null;
            if (!uncovered && box.node().scroll()) {
                final var content = NativeUiScroll.descendant(box, box.node().string("scroll_content", ""));
                uncovered = find(content == null ? box : content, hit) != null;
            }
            result.put(box.node(), uncovered);
            if (hit == null && box.node().interactive() && box.visibleBounds().contains(x, y)) {
                hit = box.node();
            }
        }
        return result;
    }

    @Override
    public boolean mouseScrolled(final double x, final double y, final double horizontal, final double vertical) {
        return this.guarded(() -> this.scrolled(x, y, horizontal, vertical), true);
    }

    @Override
    public boolean mouseClicked(final MouseButtonEvent event, final boolean doubleClick) {
        return this.guarded(() -> this.clicked(event, doubleClick));
    }

    @Override
    public boolean mouseDragged(final MouseButtonEvent event, final double deltaX, final double deltaY) {
        return this.guarded(() -> this.dragged(event, deltaX, deltaY));
    }

    @Override
    public boolean mouseReleased(final MouseButtonEvent event) {
        return this.guarded(() -> this.released(event));
    }

    @Override
    public boolean keyPressed(final KeyEvent event) {
        return this.guarded(() -> this.pressed(event));
    }

    @Override
    public boolean charTyped(final CharacterEvent event) {
        return this.guarded(() -> {
            final boolean result = super.charTyped(event);
            this.refreshFocusedControl();
            return result;
        });
    }

    /**
     * Input can reflow the scene and reveal a state branch that cannot be drawn. Such a failure takes the same
     * controller fallback as a failed frame, and the consumed event does not reach the world after the screen closes.
     */
    private boolean guarded(final BooleanSupplier input) {
        return this.guarded(input, false);
    }

    private boolean guarded(final BooleanSupplier input, final boolean wheel) {
        if (this.lifecycle.exiting()) {
            return true;
        }
        try {
            if (!wheel) {
                this.finishWheel();
            }
            return input.getAsBoolean();
        } catch (final RuntimeException error) {
            this.controller.failed(error);
            return true;
        }
    }

    private boolean scrolled(final double x, final double y, final double horizontal, final double vertical) {
        // Only the frontmost editor gets first refusal before its surrounding pane scrolls.
        if (!this.inputs.isEmpty() && super.getChildAt(x, y).orElse(null) instanceof MultilineInput editor
            && editor.mouseScrolled(x, y, horizontal, vertical)) {
            return true;
        }
        // A touchpad can send many deltas between frames. Hit-test once at a stationary pointer,
        // but clamp each delta separately so reversing at an edge starts moving immediately.
        if (this.wheelTarget == null || this.wheelX != x || this.wheelY != y) {
            this.finishWheel();
            this.wheelTarget = this.scrollTarget(this.root, x, y, this.interactive(x, y), false);
            this.wheelX = x;
            this.wheelY = y;
        }
        final var target = this.wheelTarget;
        if (target == null) {
            return super.mouseScrolled(x, y, horizontal, vertical);
        }
        final double delta = NativeUiScroll.horizontal(target) && horizontal != 0 ? horizontal : vertical;
        final float maximum = NativeUiScroll.maximum(target);
        final float previous = Math.min(maximum, this.scroll.getOrDefault(target.node(), 0F));
        final float next = Math.clamp(previous - (float) delta * target.node().number("scroll_speed", 18),
            0, maximum);
        if (next != previous) {
            if (this.wheelOrigin == null || this.wheelOrigin.view().node() != target.node()) {
                this.wheelOrigin = new NativeUiLayout.ScrollOrigin(target, previous);
            }
            this.scroll.put(target.node(), next);
            if (!this.wheelMoved) {
                this.scrollAnimation(target.node(), true);
            }
            this.wheelMoved = true;
        }
        return true;
    }

    @Override
    public Optional<GuiEventListener> getChildAt(final double x, final double y) {
        this.finishWheel();
        return super.getChildAt(x, y);
    }

    private boolean clicked(final MouseButtonEvent event, final boolean doubleClick) {
        if (this.controller.inputs() != null && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            for (final var draw : this.draws((int) event.x(), (int) event.y()).reversed()) {
                final var box = draw.box();
                if (!draw.enabled() || draw.alpha() <= 0 || !box.visibleBounds().contains(event.x(), event.y())
                    || !box.node().interactive()) {
                    continue;
                }
                // Let the frontmost control handle the click before capturing a slider underneath.
                if (!box.node().has("input")) {
                    break;
                }
                final int index = inputIndex(box.node());
                if (!this.controller.inputs().isSlider(index)) {
                    break;
                }
                final var owner = sliderOwner(this.root, box.node(), null);
                if (owner == null) {
                    continue;
                }
                this.setFocused(this.actions.getOrDefault(owner.node(), this.actions.get(box.node())));
                this.inputDrag = new InputDrag(index, owner);
                this.slide(this.inputDrag, event.x(), event.y());
                this.setDragging(true);
                return true;
            }
        }
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            final var target = this.scrollTarget(this.root, event.x(), event.y(), this.interactive(event.x(), event.y()), true);
            if (target != null) {
                final var model = NativeUiScroll.model(target, this.scroll.getOrDefault(target.node(), 0F));
                final float pointer = model.pointer(event.x(), event.y());
                final float grab = model.containsThumb(event.x(), event.y()) ? pointer - model.start() : model.extent() / 2;
                this.scrollAnimation(target.node(), false);
                this.drag = new Drag(target.node(), grab);
                this.setDragging(true);
                this.scroll.put(target.node(), model.offsetAt(pointer, grab));
                this.layout();
                return true;
            }
            this.panoramaPanel = NativeUiPanorama.press(this.draws((int) event.x(), (int) event.y()), event.x(), event.y());
            if (this.panoramaPanel != null) {
                this.panoramaX = event.x();
                this.setDragging(true);
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    private boolean dragged(final MouseButtonEvent event, final double deltaX, final double deltaY) {
        if (this.inputDrag != null && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            final InputDrag current = this.inputDrag;
            this.slide(current, event.x(), event.y());
            this.inputDrag = current;
            this.setDragging(true);
            return true;
        }
        if (this.drag != null && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            final var target = find(this.root, this.drag.node);
            final var model = target == null ? null : NativeUiScroll.model(target, this.scroll.getOrDefault(this.drag.node, 0F));
            if (model != null) {
                this.scrollAnimation(this.drag.node, false);
                this.scroll.put(this.drag.node, model.offsetAt(model.pointer(event.x(), event.y()),
                    Math.min(this.drag.grab, model.extent())));
                this.layout();
            }
            return true;
        }
        if (this.panoramaPanel != null && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            if (!NativeUiPanorama.move(this.panoramaPanel, this.draws((int) event.x(), (int) event.y()), (float) (event.x() - this.panoramaX))) {
                this.panoramaPanel = null;
                this.setDragging(false);
            }
            this.panoramaX = event.x();
            return true;
        }
        return super.mouseDragged(event, deltaX, deltaY);
    }

    private boolean released(final MouseButtonEvent event) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && (this.inputDrag != null || this.drag != null || this.panoramaPanel != null)) {
            // A release can arrive before the next frame samples the last pointer motion.
            this.dragged(event, 0, 0);
            if (this.drag != null) {
                this.animations.event(this.drag.node, "scrollbar.released", this.animationTime());
            }
            this.inputDrag = null;
            this.panoramaPanel = null;
            this.drag = null;
            this.setDragging(false);
            return true;
        }
        return super.mouseReleased(event);
    }

    private static NativeUiLayout.Box find(final NativeUiLayout.Box box, final NativeUiScene.Node node) {
        if (box.node() == node) {
            return box;
        }
        for (final var child : box.children()) {
            final var found = find(child, node);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private NativeUiLayout.Box scrollTarget(final NativeUiLayout.Box box, final double x, final double y,
                                             final Map<NativeUiScene.Node, Boolean> interactive, final boolean trackOnly) {
        if (!interactive.containsKey(box.node()) || !box.clip().contains(x, y)) {
            return null;
        }
        // Nested panes take precedence. Among siblings, match paint order, including ties.
        NativeUiLayout.Box front = null;
        for (final var child : box.children()) {
            final var target = this.scrollTarget(child, x, y, interactive, trackOnly);
            if (target != null && (front == null || target.layer() >= front.layer())) {
                front = target;
            }
        }
        if (front != null || !box.node().scroll()) {
            return front;
        }
        if (!trackOnly) {
            return interactive.get(box.node()) && box.bounds().contains(x, y)
                && NativeUiScroll.maximum(box) > 0 ? box : null;
        }
        final var model = NativeUiScroll.model(box, this.scroll.getOrDefault(box.node(), 0F));
        return model != null && model.maximum() > 0 && interactive.getOrDefault(model.originalThumb().node(), false)
            && model.containsTrack(x, y) ? box : null;
    }

    @Override
    public ComponentPath nextFocusPath(final FocusNavigationEvent event) {
        if (!(event instanceof FocusNavigationEvent.ArrowNavigation arrow)) {
            return super.nextFocusPath(event);
        }
        final NativeUiFocus.Direction direction = switch (arrow.direction()) {
            case UP -> NativeUiFocus.Direction.UP;
            case DOWN -> NativeUiFocus.Direction.DOWN;
            case LEFT -> NativeUiFocus.Direction.LEFT;
            case RIGHT -> NativeUiFocus.Direction.RIGHT;
        };
        final NativeUiScene.Node selected = this.getFocused() instanceof Action action ? action.node
            : this.getFocused() instanceof NativeInput input ? input.node() : null;
        final var targets = this.focusTargets();
        final var target = NativeUiFocus.next(targets, selected, direction, this.width, this.height, this.focusHistory);
        if (target == null) {
            return null;
        }
        final var node = target.box().node();
        final GuiEventListener widget = this.actions.containsKey(node) ? this.actions.get(node) : this.inputs.get(node).widget();
        return ComponentPath.path(this, ComponentPath.leaf(widget));
    }

    private List<NativeUiFocus.Target> focusTargets() {
        return NativeUiFocus.targets(this.root, this::focusable);
    }

    private boolean focusable(final NativeUiScene.Node node) {
        final Action action = this.actions.get(node);
        if (action != null) {
            return action.isVisible() && action.eligible;
        }
        final NativeInput input = this.inputs.get(node);
        return input != null && this.eligibleInputs.contains(node);
    }

    /** Selecting an initial control does not count as the user entering an unset editor. */
    @Override
    protected void setInitialFocus() {
        this.initialFocus = true;
        try {
            final var target = NativeUiFocus.initial(this.root, this::focusable,
                node -> "button".equals(node.type()) && !this.actions.containsKey(node) && !this.inputs.containsKey(node), this.width);
            if (target != null) {
                final var node = target.box().node();
                final GuiEventListener widget = this.actions.containsKey(node) ? this.actions.get(node) : this.inputs.get(node).widget();
                this.changeFocus(ComponentPath.path(this, ComponentPath.leaf(widget)));
            }
        } finally {
            this.initialFocus = false;
        }
    }

    /**
     * Native keeps a focused button in its hover state only until the pointer moves. A BonfireMC or Mystrick form
     * opened without mouse movement shows its initial focus and hover text, and does not hover the button under the
     * still pointer. Moving the mouse clears the focus, and the hover state then follows the pointer. Edit boxes keep
     * their focus while text is entered.
     */
    @Override
    public void mouseMoved(final double x, final double y) {
        super.mouseMoved(x, y);
        this.pointerMoved = true;
        if (this.getFocused() instanceof Action) {
            this.setFocused(null);
        }
    }

    @Override
    public void setFocused(final GuiEventListener listener) {
        super.setFocused(listener);
        if (this.root == null) {
            return;
        }
        final NativeUiScene.Node selected = listener instanceof Action action ? action.node
            : listener instanceof NativeInput input ? input.node() : null;
        this.focusHistory.select(this.focusTargets().stream().filter(target -> target.box().node() == selected).findFirst().orElse(null));
    }

    private boolean pressed(final KeyEvent event) {
        // Screen handles Escape before its focused child. Native editors first
        // leave editing mode and retain their selection, without closing the form.
        if (event.isEscape() && this.getFocused() instanceof SingleLineInput input && input.endEditing()) {
            this.refreshFocusedControl();
            return true;
        }
        if (this.controller.inputs() != null && this.getFocused() instanceof Action action && action.node.has("input")
            && (event.key() == InputConstants.KEY_LEFT || event.key() == InputConstants.KEY_RIGHT)) {
            this.controller.inputs().adjust(inputIndex(action.node), event.key() == InputConstants.KEY_LEFT ? -1 : 1);
            this.refreshScene();
            return true;
        }
        // A button-only form uses horizontal focus navigation for Tab, not Java widget order.
        if (this.controller.inputs() == null && switch (event.key()) {
                case InputConstants.KEY_SPACE, InputConstants.KEY_PAGEUP, InputConstants.KEY_PAGEDOWN,
                    InputConstants.KEY_HOME, InputConstants.KEY_END -> true;
                default -> false;
            }) {
            return true;
        }
        if (!(this.getFocused() instanceof NativeInput) && (event.key() == InputConstants.KEY_PAGEUP || event.key() == InputConstants.KEY_PAGEDOWN
            || event.key() == InputConstants.KEY_HOME || event.key() == InputConstants.KEY_END)) {
            final var focused = this.getFocused() instanceof Action action ? action.node
                : this.getFocused() instanceof NativeInput input ? input.node() : null;
            NativeUiLayout.Box target = this.keyboardScroll(this.root, focused);
            if (target == null) {
                target = this.keyboardScroll(this.root, null);
            }
            if (target != null) {
                final float page = NativeUiScroll.horizontal(target) ? target.scrollViewport().width() : target.scrollViewport().height();
                final float maximum = NativeUiScroll.maximum(target);
                final float previous = Math.min(maximum, this.scroll.getOrDefault(target.node(), 0F));
                final float value = switch (event.key()) {
                    case InputConstants.KEY_HOME -> 0;
                    case InputConstants.KEY_END -> maximum;
                    case InputConstants.KEY_PAGEUP -> previous - page;
                    default -> previous + page;
                };
                this.scrollAnimation(target.node(), true);
                this.scroll.put(target.node(), Math.clamp(value, 0, maximum));
                this.layout();
                return true;
            }
        }
        final var direction = switch (event.key()) {
            case InputConstants.KEY_UP -> ScreenDirection.UP;
            case InputConstants.KEY_DOWN -> ScreenDirection.DOWN;
            case InputConstants.KEY_LEFT -> ScreenDirection.LEFT;
            case InputConstants.KEY_RIGHT -> ScreenDirection.RIGHT;
            case InputConstants.KEY_TAB -> this.controller.inputs() == null ? ScreenDirection.RIGHT : null;
            default -> null;
        };
        if (direction != null) {
            // Screen invokes its superclass focus path directly. Route arrows here after editable controls get their input.
            if (this.getFocused() != null && this.getFocused().keyPressed(event)) {
                this.refreshFocusedControl();
                return true;
            }
            final var path = this.nextFocusPath(new FocusNavigationEvent.ArrowNavigation(direction));
            if (path == null) {
                return false;
            }
            if (path.leafComponent() != this.getFocused()) {
                this.changeFocus(path);
                this.refreshFocusedControl();
            }
            return true;
        }
        final boolean result = super.keyPressed(event);
        this.refreshFocusedControl();
        return result;
    }

    private void refreshFocusedControl() {
        this.refreshPendingScene();
        if (this.getFocused() instanceof Action action) {
            this.reveal(this.root, action.node);
        } else if (this.getFocused() instanceof NativeInput input) {
            this.reveal(this.root, input.node());
        }
    }

    private NativeUiLayout.Box keyboardScroll(final NativeUiLayout.Box box, final NativeUiScene.Node focused) {
        for (int i = box.children().size() - 1; i >= 0; i--) {
            final var nested = this.keyboardScroll(box.children().get(i), focused);
            if (nested != null) {
                return nested;
            }
        }
        if (!box.node().scroll() || NativeUiScroll.maximum(box) == 0) {
            return null;
        }
        if (focused != null) {
            return find(box, focused) != null ? box : null;
        }
        return this.actions.values().stream().anyMatch(action -> action.isVisible() && action.active && find(box, action.node) != null) ? box : null;
    }

    private boolean reveal(final NativeUiLayout.Box box, final NativeUiScene.Node focused) {
        if (box.node() == focused) {
            return true;
        }
        for (final var child : box.children()) {
            if (this.reveal(child, focused)) {
                if (box.node().scroll()) {
                    final var control = find(box, focused);
                    if (control == null) {
                        return true;
                    }
                    final var bounds = control.bounds();
                    final var viewport = box.scrollViewport().intersect(box.clip());
                    final boolean horizontal = NativeUiScroll.horizontal(box);
                    final float start = horizontal ? bounds.x() : bounds.y();
                    final float extent = horizontal ? bounds.width() : bounds.height();
                    final float viewportStart = horizontal ? viewport.x() : viewport.y();
                    final float viewportExtent = horizontal ? viewport.width() : viewport.height();
                    final float delta = start < viewportStart ? start - viewportStart
                        : Math.max(0, start + extent - viewportStart - viewportExtent);
                    if (delta != 0) {
                        this.scrollAnimation(box.node(), true);
                        final float maximum = NativeUiScroll.maximum(box);
                        final float previous = Math.min(maximum, this.scroll.getOrDefault(box.node(), 0F));
                        this.scroll.put(box.node(), Math.clamp(previous + delta, 0, maximum));
                        this.layout();
                    }
                }
                return true;
            }
        }
        return false;
    }

    @Override
    public void onClose() {
        if (this.lifecycle.exiting() || !this.controller.current()) {
            return;
        }
        switch (this.controller.dismiss()) {
            case CLOSE -> this.closeScene();
            case STAY -> this.refreshScene();
            case REPLACED -> {
                /* The controller transferred focus to another native screen. */
            }
        }
    }

    public void clearDialog() {
        this.clearDialog(null);
    }

    /** Returns false if this screen does not own a server dialog. */
    public boolean clearDialog(final Runnable onRemoved) {
        if (!this.controller.current() || !this.controller.clearDialog()) {
            return false;
        }
        if (onRemoved != null) {
            this.onDialogRemoved = onRemoved;
        }
        if (!this.lifecycle.exiting() && !this.lifecycle.requestExit(this.animationTime())) {
            this.minecraft.gui.setScreen(null);
        }
        return true;
    }

    private void closeScene() {
        if (this.controller instanceof AnimatedDialog && this.lifecycle.requestExit(this.animationTime())) {
            return;
        }
        this.finishClose();
    }

    private void finishExitIfCurrent() {
        if (this.minecraft.gui.screen() == this && this.controller.current()) {
            this.finishClose();
        }
    }

    private void finishClose() {
        if (this.controller instanceof AnimatedDialog dialog) {
            dialog.finishExit();
        }
        this.minecraft.gui.setScreen(null);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void tick() {
        if (!this.controller.current()) {
            this.minecraft.gui.setScreen(null);
        } else if (this.lifecycle.exiting()) {
            this.lifecycle.advance(this.animationTime());
            if (this.lifecycle.exitComplete()) {
                this.finishExitIfCurrent();
            }
        } else if (this.imageRevision != this.images.revision()) {
            this.imageRevision = this.images.revision();
            try {
                this.layout();
            } catch (final RuntimeException error) {
                this.controller.failed(error);
            }
        }
    }

    @Override
    public void removed() {
        if (this.renderer != null) {
            this.renderer.close();
        }
        this.images.close();
        final Runnable removed = this.onDialogRemoved;
        this.onDialogRemoved = null;
        if (removed != null) {
            removed.run();
        }
    }

    private static int inputIndex(final NativeUiScene.Node node) {
        return node.properties().getAsJsonObject("input").get("index").getAsBigDecimal().intValueExact();
    }

    private void activate(final NativeUiScene.Node node) {
        switch (this.controller.activate(node)) {
            case CLOSE -> this.closeScene();
            case STAY -> this.refreshScene();
            case REPLACED -> {
                /* The controller transferred focus to another native screen. */
            }
        }
    }

    private static NativeUiLayout.Box sliderOwner(final NativeUiLayout.Box box, final NativeUiScene.Node target,
                                                     final NativeUiLayout.Box owner) {
        final var current = box.node().type().equals("slider") ? box : owner;
        if (box.node() == target) {
            return current;
        }
        for (final var child : box.children()) {
            final var found = sliderOwner(child, target, current);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private void slide(final InputDrag drag, final double x, final double y) {
        final boolean vertical = drag.owner.node().string("slider_direction", "horizontal").equals("vertical");
        final float extent = vertical ? drag.owner.bounds().height() : drag.owner.bounds().width();
        if (extent <= 0) {
            return;
        }
        this.controller.inputs().slide(drag.index, NativeUiSlider.pointerFraction(drag.owner, x, y));
        this.refreshScene();
        this.inputDrag = drag;
    }

    private void refreshPendingScene() {
        if (this.refreshPending) {
            this.refreshScene();
        }
    }

    private void refreshScene() {
        this.refreshPending = false;
        try {
            final List<ControlBox> previousControls = new ArrayList<>();
            controls(this.root, "", 0, previousControls);
            final Map<String, NativeUiScene.Node> previousNodes = new HashMap<>();
            for (final var control : previousControls) {
                previousNodes.put(control.key, control.box.node());
            }
            final Map<String, Float> offsets = new HashMap<>();
            this.scrollOffsets(this.scene, "", 0, offsets, false);
            this.controller.refresh();
            this.scene = this.controller.root();
            this.lifecycle.replaceRoot(this.scene, this.animationTime());
            if (this.renderer != null) {
                this.renderer.reset();
            }
            this.scroll.clear();
            this.scrollOffsets(this.scene, "", 0, offsets, true);
            this.layout();
            this.reconcileWidgets();
            final List<ControlBox> currentControls = new ArrayList<>();
            controls(this.root, "", 0, currentControls);
            final Map<NativeUiScene.Node, NativeUiScene.Node> replacements = new IdentityHashMap<>();
            for (final var control : currentControls) {
                final var previous = previousNodes.get(control.key);
                if (previous != null) {
                    replacements.put(previous, control.box.node());
                }
            }
            // A refresh, such as a finished menu image download, must not end a held scrollbar drag.
            if (this.drag != null) {
                final var node = replacements.get(this.drag.node);
                this.drag = node == null ? null : new Drag(node, this.drag.grab);
                if (this.drag == null) {
                    this.setDragging(false);
                }
            }
            this.focusHistory.remap(replacements, this.focusTargets());
        } catch (final RuntimeException error) {
            this.controller.failed(error);
        }
    }

    private void scrollOffsets(final NativeUiScene.Node node, final String parent, final int occurrence,
                               final Map<String, Float> offsets, final boolean restore) {
        final String key = controlPath(node, parent, occurrence);
        if (node.scroll()) {
            if (restore) {
                this.scroll.put(node, offsets.getOrDefault(key, 0F));
            } else {
                offsets.put(key, this.scroll.getOrDefault(node, 0F));
            }
        }
        final Map<String, Integer> occurrences = new HashMap<>();
        for (final var child : node.children()) {
            final int childOccurrence = occurrences.merge(child.name(), 1, Integer::sum) - 1;
            this.scrollOffsets(child, key, childOccurrence, offsets, restore);
        }
    }

    /**
     * Java editors draw at their authored text control's layer and clip, after the edit box's own background images.
     * Without a text control they keep the edit box's layer.
     */
    private List<InputDraw> inputDraws(final List<NativeUiPresentation.Draw> draws) {
        final List<InputDraw> result = new ArrayList<>();
        for (final var draw : draws) {
            final NativeInput input = this.inputs.get(draw.box().node());
            if (input == null || draw.alpha() <= 0) {
                continue;
            }
            final var text = NativeUiPresentation.editBoxControl(draw.box(), "text_control");
            // An empty text label measures zero wide, so visibility comes from the edit box itself.
            if (draw.box().visibleBounds().width() <= 0 || draw.box().visibleBounds().height() <= 0) {
                continue;
            }
            final var owner = text == null ? draw.box() : text;
            result.add(new InputDraw(input, owner.layer(), owner.clip()));
        }
        result.sort(Comparator.comparingDouble(InputDraw::layer));
        return result;
    }

    /** The editor rectangle: the authored text control's origin and line, up to its clip, or the whole edit box. */
    static NativeUiLayout.Rect inputBounds(final NativeUiLayout.Box owner) {
        final var text = NativeUiPresentation.editBoxControl(owner, "text_control");
        if (text == null) {
            return owner.bounds();
        }
        final var limit = owner.bounds().intersect(text.clip());
        final float x = text.bounds().x();
        return new NativeUiLayout.Rect(x, text.bounds().y(), Math.max(1, limit.x() + limit.width() - x),
            Math.max(1, text.bounds().height()));
    }

    private static NativeUiScene.Node inputTextStyle(final NativeUiLayout.Box owner) {
        final String name = owner.node().string("text_control", "");
        final var control = name.isEmpty() ? null : NativeUiScroll.descendant(owner, name);
        return control == null ? owner.node() : control.node();
    }

    /** A dialog freezes its response at activation and sends it when the exit finishes. */
    public interface AnimatedDialog {
        void finishExit();
    }

    private record ControlBox(NativeUiLayout.Box box, String key) {
    }

    private record InputDrag(int index, NativeUiLayout.Box owner) {
    }

    private record InputDraw(NativeInput input, float layer, NativeUiLayout.Rect clip) {
        void extract(final GuiGraphicsExtractor graphics, final int mouseX, final int mouseY, final float delta) {
            NativeUiScissor.enable(graphics, this.clip);
            try {
                this.input.widget().extractRenderState(graphics);
            } finally {
                graphics.disableScissor();
            }
        }
    }

    private interface NativeInput {
        NativeUiScene.Node node();

        AbstractWidget widget();

        void place(NativeUiLayout.Box box);

        void setEditable(boolean editable);
    }

    private final class SingleLineInput extends EditBox implements NativeInput {
        private NativeUiScene.Node node;
        private NativeUiLayout.Box box;
        private boolean mirroring;
        private boolean editing;
        private Component normalHint;
        private Component hoverHint;

        SingleLineInput(final NativeUiLayout.Box box) {
            super(NativeUiSceneScreen.this.font, 0, 0, 1, 1, NativeUiText.component(Action.caption(box.node())));
            this.node = box.node();
            final int index = inputIndex(this.node);
            this.setMaxLength(NativeUiSceneScreen.this.controller.inputs().maxLength(index));
            this.setBordered(false);
            this.place(box);
            this.setValue(NativeUiSceneScreen.this.controller.inputs().text(index));
            this.setResponder(value -> {
                if (this.mirroring) {
                    return;
                }
                NativeUiSceneScreen.this.refreshPending |= NativeUiSceneScreen.this.controller.inputs().setText(index, value);
                for (final var input : NativeUiSceneScreen.this.inputs.values()) {
                    if (input instanceof SingleLineInput peer && peer != this && inputIndex(peer.node) == index) {
                        peer.mirror(value);
                    }
                }
            });
        }

        private void mirror(final String value) {
            this.mirroring = true;
            try {
                this.setValue(value);
            } finally {
                this.mirroring = false;
            }
        }

        @Override
        public void place(final NativeUiLayout.Box box) {
            this.node = box.node();
            this.box = box;
            this.setMessage(NativeUiText.component(Action.caption(this.node)));
            final var bounds = inputBounds(box);
            this.setRectangle(Math.max(1, Math.round(bounds.width())), Math.max(1, Math.round(bounds.height())),
                Math.round(bounds.x()), Math.round(bounds.y()));
            final var style = inputTextStyle(box);
            this.setTextColor(NativeUiRenderer.color(style, 1));
            this.setTextColorUneditable(NativeUiRenderer.color(style, 1));
            // The Java hint replaces the authored placeholder label, so it takes that label's colour.
            final var placeholder = NativeUiPresentation.editBoxControl(box, "place_holder_control");
            final var hint = NativeUiText.component(NativeUiSceneScreen.this.controller.inputs().placeholder(inputIndex(this.node))).copy();
            this.normalHint = placeholder == null ? hint : hint.withColor(NativeUiRenderer.color(placeholder.node(), 1) & 0xFFFFFF);
            this.hoverHint = this.node.has("place_holder_text_hover_color")
                ? hint.copy().withColor(NativeUiRenderer.color(this.node, "place_holder_text_hover_color", 1) & 0xFFFFFF)
                : this.normalHint;
            this.setHint(this.normalHint);
            // EditBox calculates horizontal scrolling when its cursor moves, not
            // when its rectangle changes. Reflow without changing the selection.
            this.setCursorPosition(this.getCursorPosition());
        }

        @Override
        public NativeUiScene.Node node() {
            return this.node;
        }

        @Override
        public AbstractWidget widget() {
            return this;
        }

        @Override
        public void extractWidgetRenderState(final GuiGraphicsExtractor graphics) {
            final int mouseX = graphics.mouseX();
            final int mouseY = graphics.mouseY();
            this.setHint(this.active && (super.isFocused() || this.isMouseOver(mouseX, mouseY)) ? this.hoverHint : this.normalHint);
            super.extractWidgetRenderState(graphics);
        }

        /** Native editors initialize their value when they gain focus, even before any typing. */
        @Override
        public void setFocused(final boolean focused) {
            super.setFocused(focused);
            if (!focused) {
                this.editing = false;
            }
            if (focused && !NativeUiSceneScreen.this.initialFocus) {
                NativeUiSceneScreen.this.refreshPending |=
                NativeUiSceneScreen.this.controller.inputs().setText(inputIndex(this.node), this.getValue());
            }
        }

        // EditBox uses isFocused for its caret and placeholder as well as input.
        // Keep the native selection in the focus path while rendering editing
        // focus separately. Capturing text lets a selected editor start typing.
        @Override
        public boolean isFocused() {
            return super.isFocused() && this.editing;
        }

        @Override
        public ComponentPath getCurrentFocusPath() {
            return super.isFocused() ? ComponentPath.leaf(this) : null;
        }

        @Override
        public boolean capturesInput() {
            return this.active && super.isFocused();
        }

        @Override
        public NarratableEntry.NarrationPriority narrationPriority(final NarrationTrigger trigger) {
            return super.isFocused() ? NarratableEntry.NarrationPriority.FOCUSED : super.narrationPriority(trigger);
        }

        @Override
        public boolean charTyped(final CharacterEvent event) {
            if (super.isFocused() && this.active && event.isAllowedChatCharacter()) {
                this.editing = true;
            }
            return super.charTyped(event);
        }

        @Override
        public boolean preeditUpdated(final PreeditEvent event) {
            if (event != null && super.isFocused() && this.active) {
                this.editing = true;
            }
            return super.preeditUpdated(event);
        }

        @Override
        public boolean keyPressed(final KeyEvent event) {
            if (super.isFocused() && this.active) {
                if (event.key() == InputConstants.KEY_TAB) {
                    return true;
                }
                if (event.isConfirmation()) {
                    if (this.editing) {
                        this.endEditing();
                    } else {
                        this.setFocused(true);
                        this.editing = true;
                    }
                    return true;
                }
                // Vertical navigation belongs to the selected control only after editing ends.
                if (this.editing && (event.key() == InputConstants.KEY_UP || event.key() == InputConstants.KEY_DOWN)) {
                    return true;
                }
                if (event.isSelectAll() || event.isCopy() || event.isPaste() || event.isCut()) {
                    this.editing = true;
                }
            }
            return super.keyPressed(event);
        }

        @Override
        public void onClick(final MouseButtonEvent event, final boolean doubleClick) {
            // The initially selected editor gets no focus change on its first click.
            if (super.isFocused() && !this.editing) {
                this.setFocused(true);
            }
            this.editing = true;
            super.onClick(event, doubleClick);
        }

        private boolean endEditing() {
            if (!this.isFocused()) {
                return false;
            }
            this.editing = false;
            return true;
        }

        /** The whole authored edit box accepts the pointer, not only the text line. */
        @Override
        public boolean isMouseOver(final double x, final double y) {
            return this.isActive() && this.box.visibleBounds().contains(x, y);
        }
    }

    private final class MultilineInput extends NativeUiMultilineInput implements NativeInput {
        private NativeUiLayout.Box box;

        MultilineInput(final NativeUiLayout.Box box) {
            super(NativeUiSceneScreen.this.font, NativeUiText.component(Action.caption(box.node())),
                NativeUiSceneScreen.this.controller.inputs().text(inputIndex(box.node())),
                NativeUiSceneScreen.this.controller.inputs().placeholder(inputIndex(box.node())),
                NativeUiSceneScreen.this.controller.inputs().maxLength(inputIndex(box.node())),
                value -> NativeUiSceneScreen.this.refreshPending |=
                    NativeUiSceneScreen.this.controller.inputs().setText(inputIndex(box.node()), value));
            this.place(box);
        }

        @Override
        public void place(final NativeUiLayout.Box box) {
            this.box = box;
            final var style = inputTextStyle(box);
            this.setMessage(NativeUiText.component(Action.caption(box.node())));
            this.setPlaceholder(NativeUiSceneScreen.this.controller.inputs().placeholder(inputIndex(box.node())));
            this.configure(box.bounds(), NativeUiRenderer.color(style, 1), style.flag("shadow", false));
        }

        @Override
        public NativeUiScene.Node node() {
            return this.box.node();
        }

        @Override
        public AbstractWidget widget() {
            return this;
        }

        @Override
        public boolean isMouseOver(final double x, final double y) {
            return this.box.visibleBounds().contains(x, y) && super.isMouseOver(x, y);
        }
    }

    private record Drag(NativeUiScene.Node node, float grab) {
    }

    private final class Action extends AbstractButton {
        private NativeUiScene.Node node;
        private NativeUiLayout.Box box;
        private boolean eligible;

        Action(final NativeUiLayout.Box box) {
            super(0, 0, 1, 1, NativeUiText.component(caption(box.node())));
            this.node = box.node();
            this.place(box);
        }

        void place(final NativeUiLayout.Box box) {
            this.node = box.node();
            this.setMessage(NativeUiText.component(caption(this.node)));
            final String tooltip = this.node.string("tooltip", "");
            this.setTooltip(tooltip.isEmpty() ? null : Tooltip.create(NativeUiText.component(tooltip)));
            this.box = box;
            final var bounds = box.bounds();
            this.setRectangle(Math.max(1, Math.round(bounds.width())), Math.max(1, Math.round(bounds.height())),
                Math.round(bounds.x()), Math.round(bounds.y()));
        }

        @Override
        public void onPress(final InputWithModifiers input) {
            NativeUiSceneScreen.this.activate(this.node);
        }

        @Override
        protected void extractContents(final GuiGraphicsExtractor graphics) {
            // Native button controls are hit targets. Their authored state children
            // provide visuals; a control without visual children stays transparent.
        }

        @Override
        public ComponentPath nextFocusPath(final FocusNavigationEvent event) {
            return this.node.flag("focus_enabled", false) ? super.nextFocusPath(event) : null;
        }

        @Override
        public boolean isMouseOver(final double x, final double y) {
            return this.box.visibleBounds().contains(x, y) && super.isMouseOver(x, y);
        }

        @Override
        protected void updateWidgetNarration(final NarrationElementOutput output) {
            this.defaultButtonNarrationText(output);
        }

        private static String caption(final NativeUiScene.Node node) {
            final String text = node.string("text", "");
            if (!text.isEmpty()) {
                return text;
            }
            for (final var child : node.children()) {
                final String value = caption(child);
                if (!value.isEmpty()) {
                    return value;
                }
            }
            return node.name();
        }
    }

}
