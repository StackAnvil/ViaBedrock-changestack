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
import net.pistonmaster.stackanvil.jsonui.NativeUiPresentation;

import com.viaversion.viafabricplus.bedrock.MinecraftFixture;
import net.minecraft.client.InputType;
import net.minecraft.client.gui.narration.NarrationTrigger;
import com.google.gson.JsonArray;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import com.viaversion.viafabricplus.bedrock.injection.mixin.features.input.MixinNativeUiInput;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.StringSplitter;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.navigation.FocusNavigationEvent;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class NativeUiSceneScreenInteractionTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void aSecondEditorContinuesTheSameSearchValue() throws Exception {
        final var panel = control("panel", 200, 100, 0);
        final var editors = new JsonArray();
        for (int y : new int[]{0, 30}) {
            final var editor = control("edit_box", 100, 20, y);
            editor.addProperty("focus_enabled", true);
            final var input = new JsonObject();
            input.addProperty("index", 0);
            input.addProperty("type", "input");
            editor.add("input", input);
            editors.add(editor);
        }
        panel.add("children", editors);
        final var envelope = new JsonObject();
        envelope.addProperty("format", 1);
        envelope.add("root", panel);
        final var controller = new Controller(NativeUiController.Activation.STAY,
            NativeUiScene.parse(envelope.toString(), Set.of()).root());
        controller.values = mock(NativeUiController.Inputs.class);
        when(controller.values.maxLength(0)).thenReturn(40);
        when(controller.values.placeholder(0)).thenReturn("");
        when(controller.values.text(0)).thenReturn("");
        withScreen(controller, (_, screen) -> {
            assertTrue(screen.mouseClicked(event(10, 10), false));
            assertTrue(screen.charTyped(new CharacterEvent('r')));
            assertTrue(screen.mouseClicked(event(85, 40), false));
            assertTrue(screen.charTyped(new CharacterEvent('x')));
            verify(controller.values).setText(0, "rx");
        });
    }

    @Test
    void selectedEditorKeepsTabInputAndLeavesEditingBeforeClosing() throws Exception {
        for (final InputType previousInput : List.of(InputType.MOUSE, InputType.KEYBOARD_TAB)) {
            final var panel = control("panel", 200, 100, 0);
            final var editors = new JsonArray();
            for (int index = 0; index < 2; index++) {
                final var editor = control("edit_box", 100, 20, index * 30);
                editor.addProperty("focus_enabled", true);
                editor.addProperty("place_holder_control", "hint");
                final var hoverColor = new JsonArray();
                hoverColor.add(0);
                hoverColor.add(1);
                hoverColor.add(0);
                editor.add("place_holder_text_hover_color", hoverColor);
                final var hint = control("label", 100, 20, 0);
                hint.addProperty("name", "hint");
                hint.addProperty("text", "hint");
                final var hintColor = new JsonArray();
                hintColor.add(.5F);
                hintColor.add(.5F);
                hintColor.add(.5F);
                hint.add("color", hintColor);
                final var labels = new JsonArray();
                labels.add(hint);
                editor.add("children", labels);
                final var input = new JsonObject();
                input.addProperty("index", index);
                input.addProperty("type", "input");
                editor.add("input", input);
                editors.add(editor);
            }
            panel.add("children", editors);
            final var envelope = new JsonObject();
            envelope.addProperty("format", 1);
            envelope.add("root", panel);
            final var controller = new Controller(NativeUiController.Activation.STAY,
                NativeUiScene.parse(envelope.toString(), Set.of()).root());
            final String[] values = {null, null};
            controller.values = mock(NativeUiController.Inputs.class);
            when(controller.values.maxLength(anyInt())).thenReturn(100);
            when(controller.values.placeholder(anyInt())).thenReturn("hint");
            when(controller.values.text(anyInt())).thenAnswer(call -> {
                final String value = values[(int) call.getArgument(0)];
                return value == null ? "" : value;
            });
            when(controller.values.setText(anyInt(), anyString())).thenAnswer(call -> {
                values[(int) call.getArgument(0)] = call.getArgument(1);
                return true;
            });
            withScreen(controller, (game, screen) -> {
                when(game.getLastInputType()).thenReturn(previousInput);
                screen.setInitialFocus();
                assertArrayEquals(new String[]{null, null}, values);
                assertTrue(screen.mouseClicked(event(10, 10), false));
                assertArrayEquals(new String[]{"", null}, values);
            });
            values[0] = null;
            withScreen(controller, (game, screen) -> {
                when(game.getLastInputType()).thenReturn(previousInput);
                screen.setInitialFocus();
                final var selected = screen.getFocused();
                assertNotNull(selected);
                assertNotNull(selected.getCurrentFocusPath());
                assertTrue(selected.capturesInput());
                assertFalse(selected.isFocused(), "Initial selection must still show the placeholder without a caret");
                assertEquals(NarratableEntry.NarrationPriority.FOCUSED,
                    assertInstanceOf(NarratableEntry.class, selected).narrationPriority(NarrationTrigger.KEYBOARD));
                final var graphics = mock(GuiGraphicsExtractor.class);
                final List<Component> hints = new ArrayList<>();
                doAnswer(call -> {
                    hints.add(call.getArgument(1));
                    return null;
                }).when(graphics).text(eq(game.font), any(Component.class), anyInt(), anyInt(), anyInt());
                assertInstanceOf(EditBox.class, selected).extractWidgetRenderState(graphics);
                assertEquals(List.of("hint"), hints.stream().map(Component::getString).toList());
                assertEquals(0x00FF00, hints.getFirst().getStyle().getColor().getValue());
                hints.clear();
                final var other = screen.children().stream().filter(child -> child != selected && child instanceof EditBox)
                    .map(EditBox.class::cast).findFirst().orElseThrow();
                other.extractWidgetRenderState(graphics);
                assertEquals(List.of("hint"), hints.stream().map(Component::getString).toList());
                assertEquals(0x7F7F7F, hints.getFirst().getStyle().getColor().getValue());
                assertArrayEquals(new String[]{null, null}, values);
                assertTrue(screen.keyPressed(new KeyEvent(InputConstants.KEY_TAB, '\t', 0, false)));
                assertSame(selected, screen.getFocused());
                assertTrue(screen.charTyped(new CharacterEvent('x')));
                assertArrayEquals(new String[]{"x", null}, values);
                assertTrue(selected.isFocused());
                assertTrue(screen.keyPressed(new KeyEvent(InputConstants.KEY_TAB, '\t', InputConstants.MOD_SHIFT, false)));
                assertTrue(screen.charTyped(new CharacterEvent('y')));
                assertArrayEquals(new String[]{"xy", null}, values);
                assertTrue(screen.keyPressed(new KeyEvent(InputConstants.KEY_ESCAPE, 0, 0, false)));
                assertEquals(0, controller.cancels);
                assertSame(selected, screen.getFocused());
                assertNotNull(selected.getCurrentFocusPath());
                assertFalse(selected.isFocused());
                assertTrue(selected.capturesInput());
                assertArrayEquals(new String[]{"xy", null}, values);
                assertTrue(screen.keyPressed(new KeyEvent(InputConstants.KEY_A, 'a', InputConstants.MOD_CONTROL, false)));
                assertTrue(screen.charTyped(new CharacterEvent('z')));
                assertArrayEquals(new String[]{"z", null}, values);
                assertTrue(screen.keyPressed(new KeyEvent(InputConstants.KEY_ESCAPE, 0, 0, false)));
                assertEquals(0, controller.cancels);
                assertTrue(screen.mouseClicked(event(10, 10), false));
                assertTrue(selected.isFocused(), "Clicking the already selected editor must enter editing again");
                assertTrue(screen.keyPressed(new KeyEvent(InputConstants.KEY_ESCAPE, 0, 0, false)));
                assertEquals(0, controller.cancels);
                assertTrue(screen.keyPressed(new KeyEvent(InputConstants.KEY_ESCAPE, 0, 0, false)));
                assertEquals(1, controller.cancels);
            });
        }
    }

    @Test
    void enterStartsAndEndsEditingBeforeEscapeClosesTheForm() throws Exception {
        final var fixture = editors();
        withScreen(fixture.controller(), (_, screen) -> {
            screen.setInitialFocus();
            final var editor = screen.getFocused();
            assertTrue(screen.keyPressed(new KeyEvent(InputConstants.KEY_RETURN, 0, 0, false)));
            assertTrue(editor.isFocused());
            assertTrue(screen.keyPressed(new KeyEvent(InputConstants.KEY_ESCAPE, 0, 0, false)));
            assertEquals(0, fixture.controller().cancels);
            assertSame(editor, screen.getFocused());
            assertFalse(editor.isFocused());

            assertTrue(screen.charTyped(new CharacterEvent('e')));
            assertTrue(screen.keyPressed(new KeyEvent(InputConstants.KEY_RETURN, 0, 0, false)));
            assertFalse(editor.isFocused());
            assertArrayEquals(new String[]{"e", null}, fixture.values());
            assertTrue(screen.keyPressed(new KeyEvent(InputConstants.KEY_ESCAPE, 0, 0, false)));
            assertEquals(1, fixture.controller().cancels);
            assertTrue(fixture.controller().responses.isEmpty(), "Enter must change editor state without submitting the form");
        });
    }

    @Test
    void verticalArrowsKeepTypedTextInTheEditingFieldButNavigateTheSelectedField() throws Exception {
        final var fixture = editors();
        withScreen(fixture.controller(), (_, screen) -> {
            screen.setInitialFocus();
            final var first = screen.getFocused();
            assertTrue(screen.keyPressed(new KeyEvent(InputConstants.KEY_DOWN, 0, 0, false)));
            assertNotSame(first, screen.getFocused());
            assertNotNull(screen.getFocused().getCurrentFocusPath());
            assertFalse(screen.getFocused().isFocused(), "Keyboard selection must not begin editing");
            assertTrue(screen.keyPressed(new KeyEvent(InputConstants.KEY_UP, 0, 0, false)));
            assertSame(first, screen.getFocused());
            assertFalse(first.isFocused());
            assertTrue(screen.charTyped(new CharacterEvent('a')));
            assertTrue(screen.keyPressed(new KeyEvent(InputConstants.KEY_DOWN, 0, 0, false)));
            assertSame(first, screen.getFocused());
            assertTrue(screen.charTyped(new CharacterEvent('b')));
            assertArrayEquals(new String[]{"ab", ""}, fixture.values());
            assertTrue(screen.keyPressed(new KeyEvent(InputConstants.KEY_UP, 0, 0, false)));
            assertSame(first, screen.getFocused());

            assertTrue(screen.keyPressed(new KeyEvent(InputConstants.KEY_ESCAPE, 0, 0, false)));
            assertTrue(screen.keyPressed(new KeyEvent(InputConstants.KEY_DOWN, 0, 0, false)));
            assertNotSame(first, screen.getFocused());
            assertTrue(screen.charTyped(new CharacterEvent('c')));
            assertArrayEquals(new String[]{"ab", "c"}, fixture.values());
        });
    }

    @Test
    void focusedToggleKeepsItsSelectedHoverBranchInLayoutAndDraws() throws Exception {
        final var toggle = control("toggle", 100, 16, 30);
        toggle.addProperty("action", 0);
        toggle.addProperty("focus_enabled", true);
        toggle.addProperty("toggle_state", true);
        toggle.addProperty("checked_control", "normal");
        toggle.addProperty("checked_hover_control", "over");
        final var states = new JsonArray();
        for (final String name : List.of("normal", "over")) {
            final var state = control("panel", 30, 16, 0);
            state.addProperty("name", name);
            state.addProperty("visible_when_active", true);
            states.add(state);
        }
        toggle.add("children", states);
        final var envelope = new JsonObject();
        envelope.addProperty("format", 1);
        envelope.add("root", toggle);
        final var controller = new Controller(NativeUiController.Activation.STAY,
            NativeUiScene.parse(envelope.toString(), Set.of()).root());
        withScreen(controller, (_, screen) -> {
            screen.setFocused(screen.children().getFirst());
            final var reflow = NativeUiSceneScreen.class.getDeclaredMethod("layout");
            reflow.setAccessible(true);
            reflow.invoke(screen);
            final var presentation = NativeUiSceneScreen.class.getDeclaredMethod("draws", int.class, int.class);
            presentation.setAccessible(true);
            @SuppressWarnings("unchecked")
            final var draws = (List<NativeUiPresentation.Draw>) presentation.invoke(screen, -1, -1);
            final var selected = draws.stream().filter(draw -> draw.box().node().name().equals("over")).findFirst().orElseThrow();
            assertEquals(16, selected.box().bounds().height());
            assertFalse(draws.stream().anyMatch(draw -> draw.box().node().name().equals("normal")));
        });
    }

    @Test
    void hostPointerConversionKeepsAuthoredActionEdgesOnBothRoundedViewportAxes() throws Exception {
        for (final int[] size : List.of(new int[]{1920, 1000, 960, 500}, new int[]{1000, 1920, 1000, 1920})) {
            final var viewport = NativeUiViewport.desktop(size[0], size[1], 0, 3);
            final boolean horizontal = size[0] < size[1];
            final var root = control("panel", viewport.width(), viewport.height(), 0);
            final var button = control("button", 20, 20, horizontal ? 10 : 220);
            button.getAsJsonArray("offset").set(0, new JsonPrimitive(horizontal ? 430 : 10));
            button.addProperty("action", 177);
            final var children = new JsonArray();
            children.add(button);
            root.add("children", children);
            final var envelope = new JsonObject();
            envelope.addProperty("format", 1);
            envelope.add("root", root);
            final var controller = new Controller(NativeUiController.Activation.STAY,
                    NativeUiScene.parse(envelope.toString(), Set.of()).root());
            final var window = mock(Window.class);
            when(window.getGuiScaledWidth()).thenReturn(Math.ceilDiv(size[0], 3));
            when(window.getGuiScaledHeight()).thenReturn(Math.ceilDiv(size[1], 3));
            when(window.getScreenWidth()).thenReturn(size[2]);
            when(window.getScreenHeight()).thenReturn(size[3]);
            // The last physical pixel inside the authored action, including a HiDPI host window.
            final double physicalX = horizontal ? 899 : 42;
            final double physicalY = horizontal ? 22 : 959;
            final var host = new MouseButtonEvent(MouseHandler.getScaledXPos(window, physicalX * size[2] / size[0]),
                    MouseHandler.getScaledYPos(window, physicalY * size[3] / size[1]),
                    new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0));
            try (var current = mockStatic(NativeUiViewport.class)) {
                current.when(NativeUiViewport::current).thenReturn(viewport);
                withScreen(controller, (_, screen) -> {
                    screen.width = viewport.width();
                    screen.height = viewport.height();
                    screen.init();
                    final var conversion = MixinNativeUiInput.class.getDeclaredMethod("nativeEvent", Screen.class, MouseButtonEvent.class);
                    conversion.setAccessible(true);
                    final var nativeEvent = (MouseButtonEvent) conversion.invoke(null, screen, host);
                    assertTrue(screen.mouseClicked(nativeEvent, false),
                            "A physical point inside the authored action must remain inside after host input conversion: " + nativeEvent);
                    assertEquals(List.of(177), controller.responses);
                });
            }
        }
    }

    @ParameterizedTest
    @EnumSource(NativeUiController.Activation.class)
    void preservesDomainActionIndicesAndDoesNotCloseTheReplacementScreen(final NativeUiController.Activation activation) throws Exception {
        final var controller = new Controller(activation);
        withScreen(controller, (game, screen) -> {
            assertEquals(3, screen.children().size());
            final var selected = screen.getChildAt(10, 40).orElseThrow();
            assertTrue(screen.mouseClicked(event(10, 40), false));
            assertEquals(List.of(177), controller.responses);
            if (activation == NativeUiController.Activation.CLOSE) {
                verify(game.gui).setScreen(null);
            } else {
                verify(game.gui, never()).setScreen(any());
            }
            assertEquals(activation == NativeUiController.Activation.STAY ? 1 : 0, controller.refreshes);
            if (activation == NativeUiController.Activation.STAY) {
                assertSame(selected, screen.getChildAt(10, 40).orElseThrow());
            }
            assertEquals(0, controller.cancels);
            assertTrue(controller.validated.stream().anyMatch(node -> node.action() == 177));
        });
    }

    @Test
    void animatedDialogCommitsTheChoiceOnlyAtExitCompletion() throws Exception {
        final var controller = new Controller(NativeUiController.Activation.CLOSE);
        attachDialogExit(controller);
        final long[] now = {0};
        withScreen(controller, () -> now[0], (game, screen) -> {
            when(game.gui.screen()).thenReturn(screen);
            assertTrue(screen.mouseClicked(event(10, 40), false));
            now[0] = 300_000_000L;
            screen.tick();
            assertTrue(screen.mouseClicked(event(10, 40), false));
            assertEquals(List.of(177), controller.responses);
            assertEquals(0, controller.finished);
            verify(game.gui, never()).setScreen(any());
            now[0] = 401_000_000L;
            screen.tick();
            assertEquals(1, controller.finished);
            verify(game.gui).setScreen(null);
        });
    }

    private static void attachDialogExit(final Controller controller) {
        final var track = new JsonObject();
        track.addProperty("anim_type", "alpha");
        track.addProperty("from", 1);
        track.addProperty("to", 0);
        track.addProperty("duration", .4);
        track.addProperty("play_event", "screen.exit_pop");
        track.addProperty("end_event", "screen.exit_end");
        final var tracks = new JsonArray();
        tracks.add(track);
        AnimationPrograms.attach(controller.root().properties(), tracks, false);
    }

    @Test
    void completedRenderFrameClosesTheDialogWithoutWaitingForTheTick() throws Exception {
        final var controller = new Controller(NativeUiController.Activation.CLOSE);
        attachDialogExit(controller);
        final long[] now = {0};
        withScreen(controller, () -> now[0], (game, screen) -> {
            when(game.gui.screen()).thenReturn(screen);
            final List<Runnable> tasks = new ArrayList<>();
            doAnswer(call -> {
                tasks.add(call.getArgument(0));
                return null;
            }).when(game).schedule(any(Runnable.class));
            screen.onClose();
            now[0] = 401_000_000L;
            screen.extractRenderState(mock(GuiGraphicsExtractor.class));
            verify(game.gui, never()).setScreen(any());
            tasks.getFirst().run();
            verify(game.gui).setScreen(null);
            assertEquals(1, controller.finished);
        });
    }

    @Test
    void serverCloseAcknowledgesRemovalOnceEvenWhenTheScreenIsReplaced() throws Exception {
        final var controller = new Controller(NativeUiController.Activation.STAY);
        controller.dialog = true;
        attachDialogExit(controller);
        final var acknowledgements = new ArrayList<Integer>();
        withScreen(controller, (_, screen) -> {
            assertTrue(screen.clearDialog(() -> acknowledgements.add(1)));
            assertTrue(acknowledgements.isEmpty());
            screen.removed();
        });
        assertEquals(List.of(1), acknowledgements);
    }

    @Test
    void serverDialogClearWaitsForTheAuthoredExitAndIgnoresInputDuringIt() throws Exception {
        final var controller = new Controller(NativeUiController.Activation.STAY);
        controller.dialog = true;
        attachDialogExit(controller);
        final long[] now = {0};
        withScreen(controller, () -> now[0], (game, screen) -> {
            when(game.gui.screen()).thenReturn(screen);
            screen.clearDialog();
            now[0] = 250_000_000L;
            screen.tick();
            screen.clearDialog();
            assertTrue(screen.mouseClicked(event(10, 40), false));
            screen.onClose();
            verify(game.gui, never()).setScreen(any());
            assertTrue(controller.responses.isEmpty());
            assertEquals(0, controller.cancels);
            now[0] = 401_000_000L;
            screen.tick();
            verify(game.gui).setScreen(null);
        });
    }

    @Test
    void serverDialogClearClosesOnlyAnAdmittedDialogWithoutSendingCancellation() throws Exception {
        for (final boolean dialog : new boolean[]{false, true}) {
            final var controller = new Controller(NativeUiController.Activation.STAY);
            controller.dialog = dialog;
            withScreen(controller, (game, screen) -> {
                screen.clearDialog();
                if (dialog) {
                    verify(game.gui).setScreen(null);
                } else {
                    verify(game.gui, never()).setScreen(any());
                }
                assertEquals(0, controller.cancels);
                assertTrue(controller.responses.isEmpty());
            });
        }
    }

    @Test
    void overlappingActionsFollowTheSameNestedLayerOrderAsTheirDraws() throws Exception {
        for (final boolean reversed : new boolean[]{false, true}) {
            final var background = control("button", 100, 20, 0);
            background.addProperty("layer", 2);
            background.addProperty("action", 10);
            final var foreground = control("button", 100, 20, 0);
            foreground.addProperty("layer", 2);
            foreground.addProperty("action", 20);
            final var wrapper = control("panel", 100, 20, 0);
            final var nested = new JsonArray();
            nested.add(foreground);
            wrapper.add("children", nested);
            final var root = control("panel", 200, 100, 0);
            final var children = new JsonArray();
            children.add(reversed ? wrapper : background);
            children.add(reversed ? background : wrapper);
            root.add("children", children);
            final var scene = new JsonObject();
            scene.addProperty("format", 1);
            scene.add("root", root);
            final var controller = new Controller(NativeUiController.Activation.STAY,
                    NativeUiScene.parse(scene.toString(), Set.of()).root());
            withScreen(controller, (_, screen) -> {
                assertTrue(screen.mouseClicked(event(10, 10), false));
                assertEquals(List.of(reversed ? 10 : 20), controller.responses);
                screen.mouseReleased(event(10, 10));
                wrapper.addProperty("layer", reversed ? 1 : -1);
                controller.root = NativeUiScene.parse(scene.toString(), Set.of()).root();
                final var refresh = NativeUiSceneScreen.class.getDeclaredMethod("refreshScene");
                refresh.setAccessible(true);
                refresh.invoke(screen);
                assertTrue(screen.mouseClicked(event(10, 10), false));
                assertEquals(reversed ? List.of(10, 20) : List.of(20, 10), controller.responses);
            });
        }
    }

    @Test
    void abandonsTheStaleConnectionWithoutSendingCancellation() throws Exception {
        final var controller = new Controller(NativeUiController.Activation.STAY);
        withScreen(controller, (game, screen) -> {
            controller.current = false;
            screen.tick();
            verify(game.gui).setScreen(null);
            // Minecraft.setScreenAndShow draws one frame without the level, which flashed black behind the closing scene.
            verify(game, never()).setScreenAndShow(any());
            assertTrue(controller.responses.isEmpty());
            assertEquals(0, controller.cancels);
        });
    }

    @Test
    void requiresAuthoredFocusWithoutDisablingPointerActions() throws Exception {
        for (final var entry : List.of(Map.entry(JsonNull.INSTANCE, false), Map.entry(new JsonPrimitive(false), false),
                Map.entry(new JsonPrimitive(true), true), Map.entry(new JsonPrimitive(0), false),
                Map.entry(new JsonPrimitive(-1), true), Map.entry(new JsonPrimitive(1), true),
                Map.entry(new JsonPrimitive(1.0), false), Map.entry(new JsonPrimitive("true"), false))) {
            final var value = entry.getKey();
            final var root = root();
            final var target = root.children().get(1);
            if (!value.isJsonNull()) {
                target.properties().add("focus_enabled", value);
            }
            final var controller = new Controller(NativeUiController.Activation.STAY, root);
            withScreen(controller, (_, screen) -> {
                final var action = screen.getChildAt(10, 40).orElseThrow();
                assertEquals(entry.getValue(), action.nextFocusPath(new FocusNavigationEvent.TabNavigation(true)) != null);
                assertTrue(screen.mouseClicked(event(10, 40), false));
                assertEquals(List.of(177), controller.responses);
            });
        }
    }

    @Test
    void arrowInputFollowsAuthoredOverridesStopsAndWrapsWithoutSubmittingResponses() throws Exception {
        final var root = root();
        for (int index = 0; index < root.children().size(); index++) {
            root.children().get(index).properties().addProperty("focus_enabled", true);
            root.children().get(index).properties().addProperty("focus_identifier", "control_" + index);
        }
        root.children().getFirst().properties().addProperty("focus_change_down", "control_2");
        root.children().getLast().properties().addProperty("focus_change_up", "FOCUS_OVERRIDE_STOP");
        final var controller = new Controller(NativeUiController.Activation.STAY, root);
        withScreen(controller, (_, screen) -> {
            final var first = screen.getChildAt(10, 10).orElseThrow();
            final var last = screen.getChildAt(10, 70).orElseThrow();
            assertTrue(screen.keyPressed(new KeyEvent(InputConstants.KEY_DOWN, 0, 0, false)));
            assertSame(first, screen.getFocused());
            assertTrue(screen.keyPressed(new KeyEvent(InputConstants.KEY_DOWN, 0, 0, false)));
            assertSame(last, screen.getFocused());
            assertTrue(screen.keyPressed(new KeyEvent(InputConstants.KEY_UP, 0, 0, false)));
            assertSame(last, screen.getFocused());
            assertTrue(screen.keyPressed(new KeyEvent(InputConstants.KEY_DOWN, 0, 0, false)));
            assertSame(first, screen.getFocused());
            assertTrue(controller.responses.isEmpty());
            assertEquals(0, controller.refreshes);
        });
    }

    @Test
    void remembersTheLastControlInTheGroupAcrossRetainedSceneRefreshes() throws Exception {
        final var root = control("panel", 200, 100, 0);
        final var children = new JsonArray();
        for (final String name : List.of("left", "right")) {
            final var group = control("panel", 80, 100, 0);
            group.addProperty("name", name);
            group.getAsJsonArray("offset").set(0, new JsonPrimitive(name.equals("right") ? 100 : 0));
            group.addProperty("focus_container", true);
            group.addProperty("use_last_focus", true);
            final var buttons = new JsonArray();
            for (int index = 0; index < 2; index++) {
                final var button = control("button", 60, 20, index * 30);
                button.addProperty("focus_enabled", true);
                button.addProperty("action", index);
                buttons.add(button);
            }
            group.add("children", buttons);
            children.add(group);
        }
        root.add("children", children);
        final var envelope = new JsonObject();
        envelope.addProperty("format", 1);
        envelope.add("root", root);
        final var controller = new Controller(NativeUiController.Activation.STAY, NativeUiScene.parse(envelope.toString(), Set.of()).root());
        controller.replaceRootOnRefresh = true;
        withScreen(controller, (_, screen) -> {
            final var left = screen.getChildAt(10, 10).orElseThrow();
            final var rightBottom = screen.getChildAt(110, 40).orElseThrow();
            screen.setFocused(rightBottom);
            screen.setFocused(left);
            assertTrue(screen.mouseClicked(event(10, 10), false));
            assertEquals(1, controller.refreshes);
            assertSame(left, screen.getFocused());
            assertTrue(screen.keyPressed(new KeyEvent(InputConstants.KEY_RIGHT, 0, 0, false)));
            assertSame(rightBottom, screen.getFocused());
            assertEquals(1, controller.responses.size());
        });
    }

    private static Controller repeatedPanes(final boolean overlapping) {
        final var children = new JsonArray();
        for (int pane = 0; pane < 2; pane++) {
            final var group = control("panel", 90, 70, 0);
            group.getAsJsonArray("offset").set(0, new JsonPrimitive(overlapping ? 0 : pane * 100));
            if (overlapping && pane == 0) {
                group.addProperty("layer", 20);
            }
            final var scroll = control("scroll_view", 90, 70, 0);
            scroll.addProperty("scroll_view_port", "viewport");
            scroll.addProperty("scroll_content", "items");
            final var viewport = control("panel", 90, 70, 0);
            viewport.addProperty("name", "viewport");
            final var items = control("stack_panel", 90, 140, 0);
            items.addProperty("name", "items");
            final var buttons = new JsonArray();
            for (int index = 0; index < 4; index++) {
                final var button = control("button", 90, 35, 0);
                button.addProperty("action", pane * 100 + index);
                buttons.add(button);
            }
            items.add("children", buttons);
            final var content = new JsonArray();
            content.add(items);
            viewport.add("children", content);
            final var scrollChildren = new JsonArray();
            scrollChildren.add(viewport);
            scroll.add("children", scrollChildren);
            final var groupChildren = new JsonArray();
            groupChildren.add(scroll);
            group.add("children", groupChildren);
            children.add(group);
        }
        final var refresh = control("button", 200, 15, 85);
        refresh.addProperty("action", 177);
        children.add(refresh);
        final var root = control("panel", 200, 100, 0);
        root.add("children", children);
        final var envelope = new JsonObject();
        envelope.addProperty("format", 1);
        envelope.add("root", root);
        return new Controller(NativeUiController.Activation.STAY, NativeUiScene.parse(envelope.toString(), Set.of()).root());
    }

    @Test
    void wheelScrollsTheFrontPaneEvenWhenDeclaredFirst() throws Exception {
        final var controller = repeatedPanes(true);
        withScreen(controller, (_, screen) -> {
            assertTrue(screen.mouseScrolled(10, 10, 0, -100));
            assertTrue(screen.mouseClicked(event(10, 5), false));
            assertEquals(List.of(2), controller.responses);
        });
    }

    @Test
    void refreshingRepeatedScrollPanesKeepsTheirIndependentClickTargets() throws Exception {
        final var controller = repeatedPanes(false);
        controller.replaceRootOnRefresh = true;
        withScreen(controller, (_, screen) -> {
            assertTrue(screen.mouseScrolled(10, 10, 0, -1));
            assertTrue(screen.mouseScrolled(110, 10, 0, -3));
            final var left = screen.getChildAt(10, 5).orElseThrow();
            final var right = screen.getChildAt(110, 5).orElseThrow();
            assertTrue(screen.mouseClicked(event(10, 90), false));
            assertEquals(1, controller.refreshes);
            assertSame(left, screen.getChildAt(10, 5).orElseThrow());
            assertSame(right, screen.getChildAt(110, 5).orElseThrow());
            assertTrue(screen.mouseClicked(event(10, 5), false));
            assertTrue(screen.mouseClicked(event(110, 5), false));
            assertEquals(List.of(177, 0, 101), controller.responses);
        });
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void arrowNavigationRevealsAnOffscreenControlWithoutWrappingWithinTheScrollView(final boolean editable) throws Exception {
        final var root = control("scroll_view", 100, 50, 0);
        root.addProperty("scroll_view_port", "viewport");
        root.addProperty("scroll_content", "items");
        final var viewport = control("panel", 100, 50, 0);
        viewport.addProperty("name", "viewport");
        final var items = control("stack_panel", 100, 120, 0);
        items.addProperty("name", "items");
        final var buttons = new JsonArray();
        for (int index = 0; index < 3; index++) {
            final var button = control(editable && index > 0 ? "edit_box" : "button", 100, 40, 0);
            if (editable && index > 0) {
                final var input = new JsonObject();
                input.addProperty("index", index);
                button.add("input", input);
            }
            button.addProperty("focus_enabled", true);
            button.addProperty("action", index);
            buttons.add(button);
        }
        items.add("children", buttons);
        final var content = new JsonArray();
        content.add(items);
        viewport.add("children", content);
        final var children = new JsonArray();
        children.add(viewport);
        root.add("children", children);
        final var envelope = new JsonObject();
        envelope.addProperty("format", 1);
        envelope.add("root", root);
        final var controller = new Controller(NativeUiController.Activation.STAY, NativeUiScene.parse(envelope.toString(), Set.of()).root());
        if (editable) {
            controller.values = mock(NativeUiController.Inputs.class);
            when(controller.values.maxLength(anyInt())).thenReturn(32);
            when(controller.values.text(anyInt())).thenReturn("");
            when(controller.values.placeholder(anyInt())).thenReturn("");
        }
        withScreen(controller, (_, screen) -> {
            final var first = screen.getChildAt(10, 10).orElseThrow();
            screen.setFocused(first);
            assertTrue(screen.keyPressed(new KeyEvent(InputConstants.KEY_DOWN, 0, 0, false)));
            assertNotSame(first, screen.getFocused());
            assertTrue(screen.keyPressed(new KeyEvent(InputConstants.KEY_DOWN, 0, 0, false)));
            final var last = screen.getFocused();
            assertNotSame(first, last);
            assertSame(last, screen.getChildAt(10, 30).orElseThrow());
            if (editable) {
                assertNotNull(last.getCurrentFocusPath());
                assertFalse(last.isFocused(), "Arrow navigation selects the editor without starting text editing");
                assertTrue(screen.charTyped(new CharacterEvent('x')));
                verify(controller.values).setText(2, "x");
            } else {
                assertTrue(last.isFocused());
            }
            assertTrue(screen.keyPressed(new KeyEvent(InputConstants.KEY_DOWN, 0, 0, false)));
            assertSame(last, screen.getFocused());
            assertTrue(controller.responses.isEmpty());
        });
    }

    @Test
    void arrowRevealOfAnUnrenderableHoverBranchFallsBackInsteadOfEscapingTheKeyHandler() throws Exception {
        final var root = control("scroll_view", 100, 50, 0);
        root.addProperty("scroll_view_port", "viewport");
        root.addProperty("scroll_content", "items");
        final var viewport = control("panel", 100, 50, 0);
        viewport.addProperty("name", "viewport");
        final var items = control("stack_panel", 100, 80, 0);
        items.addProperty("name", "items");
        final var toggles = new JsonArray();
        for (int index = 0; index < 2; index++) {
            final var toggle = control("toggle", 100, 40, 0);
            toggle.addProperty("action", index);
            toggle.addProperty("focus_enabled", true);
            toggle.addProperty("unchecked_hover_control", "over");
            // A pack can hide a control the screen cannot draw until the toggle is hovered or selected.
            final var hover = control("unsupported_widget", 100, 40, 0);
            hover.addProperty("name", "over");
            hover.addProperty("visible", false);
            final var states = new JsonArray();
            states.add(hover);
            toggle.add("children", states);
            toggles.add(toggle);
        }
        items.add("children", toggles);
        final var content = new JsonArray();
        content.add(items);
        viewport.add("children", content);
        final var children = new JsonArray();
        children.add(viewport);
        root.add("children", children);
        final var envelope = new JsonObject();
        envelope.addProperty("format", 1);
        envelope.add("root", root);
        final var controller = new Controller(NativeUiController.Activation.STAY, NativeUiScene.parse(envelope.toString(), Set.of()).root());
        controller.recordFailures = true;
        withScreen(controller, (_, screen) -> {
            screen.setFocused(screen.getChildAt(10, 10).orElseThrow());
            // Selecting the partly hidden second toggle scrolls it into view and reflows its hover branch.
            assertTrue(assertDoesNotThrow(() -> screen.keyPressed(new KeyEvent(InputConstants.KEY_DOWN, 0, 0, false))));
            assertEquals(1, controller.failures.size());
            assertTrue(controller.failures.getFirst().getMessage().contains("unsupported_widget"));
            assertTrue(controller.responses.isEmpty());
        });
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void tabNavigatesRightOnButtonListsEvenWithShift(final boolean horizontal) throws Exception {
        final var root = control("panel", 200, 100, 0);
        final var buttons = new JsonArray();
        for (int index = 0; index < 3; index++) {
            final var button = control("button", horizontal ? 50 : 108, 32, horizontal ? 0 : index * 32);
            button.getAsJsonArray("offset").set(0, new JsonPrimitive(horizontal ? 10 + 65 * index : 46));
            button.addProperty("focus_enabled", true);
            button.addProperty("action", index);
            buttons.add(button);
        }
        root.add("children", buttons);
        final var envelope = new JsonObject();
        envelope.addProperty("format", 1);
        envelope.add("root", root);
        final var controller = new Controller(NativeUiController.Activation.STAY, NativeUiScene.parse(envelope.toString(), Set.of()).root());
        withScreen(controller, (_, screen) -> {
            screen.setFocused(screen.getChildAt(100, 16).orElseThrow());
            final int modifiers = horizontal ? InputConstants.MOD_SHIFT : 0;
            assertTrue(screen.keyPressed(new KeyEvent(InputConstants.KEY_TAB, 0, modifiers, false)));
            assertTrue(screen.keyPressed(new KeyEvent(InputConstants.KEY_RETURN, 0, 0, false)));
            assertEquals(List.of(horizontal ? 2 : 1), controller.responses);
        });
    }

    @Test
    void actionFormKeepsArrowSelectionAndScrollUntilEnterActivatesTheButton() throws Exception {
        final var controller = scrollingButtons();
        withScreen(controller, (_, screen) -> {
            screen.setFocused(screen.getChildAt(50, 50).orElseThrow());
            assertTrue(screen.keyPressed(new KeyEvent(InputConstants.KEY_DOWN, 0, 0, false)));
            final var second = screen.getFocused();
            assertSame(second, screen.getChildAt(50, 50).orElseThrow());
            screen.keyPressed(new KeyEvent(InputConstants.KEY_TAB, 0, InputConstants.MOD_SHIFT, false));
            assertSame(second, screen.getFocused());
            for (final int key : new int[]{InputConstants.KEY_PAGEUP, InputConstants.KEY_HOME, InputConstants.KEY_END,
                InputConstants.KEY_PAGEDOWN, InputConstants.KEY_TAB, InputConstants.KEY_SPACE}) {
                screen.keyPressed(new KeyEvent(key, 0, 0, false));
                assertSame(second, screen.getFocused());
                assertSame(second, screen.getChildAt(50, 50).orElseThrow());
                assertTrue(controller.responses.isEmpty());
            }
            assertTrue(screen.keyPressed(new KeyEvent(InputConstants.KEY_RETURN, 0, 0, false)));
            assertEquals(List.of(1), controller.responses);
        });
    }

    @Test
    void fractionalWheelBurstReversesAtTheEdgeAndClicksTheNewButtonBeforeRendering() throws Exception {
        final var controller = scrollingButtons();
        withScreen(controller, (_, screen) -> {
            final int initial = controller.validations;
            for (int i = 0; i < 16; i++) {
                assertTrue(screen.mouseScrolled(50, 50, 0, 0.5));
            }
            assertTrue(screen.getChildAt(50, 50).isPresent());
            assertEquals(initial, controller.validations, "Scrolling past the top should not reflow the form");
            for (int i = 0; i < 16; i++) {
                assertTrue(screen.mouseScrolled(50, 50, 0, -0.25));
            }
            assertEquals(initial, controller.validations, "A burst should not reflow the form per delta");
            assertTrue(screen.mouseClicked(event(50, 80), false));
            assertEquals(List.of(1), controller.responses);
        });
    }

    @Test
    void wheelMovesTheScrollbarGrabPointAndKeepsTheOriginalButtonAfterReturning() throws Exception {
        final var controller = scrollingButtons();
        withScreen(controller, (_, screen) -> {
            final var first = screen.getChildAt(50, 50).orElseThrow();
            final int initial = controller.validations;
            assertTrue(screen.mouseScrolled(50, 50, 0, -100));
            assertNotSame(first, screen.getChildAt(50, 50).orElseThrow());
            assertTrue(screen.mouseScrolled(50, 50, 0, 100));
            assertSame(first, screen.getChildAt(50, 50).orElseThrow());
            assertEquals(initial, controller.validations);
            assertTrue(screen.mouseScrolled(50, 50, 0, -100));
            assertTrue(screen.mouseClicked(event(196, 76), false));
            assertTrue(screen.mouseDragged(event(196, 1), 0, -75));
            assertTrue(screen.mouseReleased(event(196, 1)));
            assertSame(first, screen.getChildAt(50, 50).orElseThrow());
        });
    }

    private static Controller scrollingButtons(final JsonObject... overlays) {
        final var items = named(control("stack_panel", 192, 400, 0), "items");
        final var buttons = new JsonArray();
        for (int index = 0; index < 4; index++) {
            final var button = control("button", 192, 100, 0);
            button.addProperty("focus_enabled", true);
            button.addProperty("action", index);
            buttons.add(button);
        }
        items.add("children", buttons);
        final var thumb = named(control("scrollbar_box", 8, 16, 0), "thumb");
        thumb.addProperty("draggable", "vertical");
        final var track = named(control("scroll_track", 8, 100, 0), "track");
        track.add("children", children(thumb));
        final var bar = named(control("panel", 8, 100, 0), "bar");
        bar.add("children", children(track));
        final var viewport = named(control("panel", 192, 100, 0), "viewport");
        viewport.add("children", children(items));
        final var stack = named(control("stack_panel", 200, 100, 0), "stack");
        stack.addProperty("orientation", "horizontal");
        stack.add("children", children(viewport, bar));
        final var root = named(control("scroll_view", 200, 100, 0), "view");
        root.addProperty("scroll_content", "items");
        root.addProperty("scroll_view_port", "viewport");
        root.addProperty("scrollbar_track", "track");
        root.addProperty("scrollbar_box", "thumb");
        root.add("children", children(stack));
        for (final var overlay : overlays) {
            root.getAsJsonArray("children").add(overlay);
        }
        final var envelope = new JsonObject();
        envelope.addProperty("format", 1);
        envelope.add("root", root);
        return new Controller(NativeUiController.Activation.STAY, NativeUiScene.parse(envelope.toString(), Set.of()).root());
    }

    @Test
    void buttonOverTheScrollbarReceivesTheClickWithoutScrolling() throws Exception {
        final var overlay = named(control("button", 200, 20, 80), "overlay");
        overlay.addProperty("action", 4);
        overlay.addProperty("layer", 20);
        final var controller = scrollingButtons(overlay);
        withScreen(controller, (_, screen) -> {
            screen.mouseScrolled(196, 90, 0, -100);
            assertTrue(screen.mouseClicked(event(196, 90), false));
            screen.mouseReleased(event(196, 90));
            assertTrue(screen.mouseClicked(event(50, 50), false));
            assertEquals(List.of(4, 0), controller.responses);
        });
    }

    @Test
    void scrollbarReleaseMovesTheHitTargetWithoutTheDragFrame() throws Exception {
        final var controller = scrollingButtons();
        withScreen(controller, (_, screen) -> {
            assertTrue(screen.mouseClicked(event(196, 10), false));
            assertTrue(screen.mouseReleased(event(196, 90)));
            assertTrue(screen.mouseClicked(event(50, 50), false));
            assertEquals(List.of(3), controller.responses);
        });
    }

    @Test
    void scrollbarDragContinuesAcrossTheSceneRefresh() throws Exception {
        final var controller = scrollingButtons();
        controller.replaceRootOnRefresh = true;
        withScreen(controller, (_, screen) -> {
            assertTrue(screen.mouseClicked(event(196, 10), false));
            // A finished menu image download refreshes the scene while the pointer still holds the thumb.
            final var refresh = NativeUiSceneScreen.class.getDeclaredMethod("refreshScene");
            refresh.setAccessible(true);
            refresh.invoke(screen);
            assertEquals(1, controller.refreshes);
            assertTrue(screen.mouseDragged(event(196, 90), 0, 80));
            assertTrue(screen.mouseReleased(event(196, 90)));
            assertTrue(screen.mouseClicked(event(50, 50), false));
            assertEquals(List.of(3), controller.responses);
        });
    }

    private static JsonObject named(final JsonObject control, final String name) {
        control.addProperty("name", name);
        return control;
    }

    private static JsonArray children(final JsonObject... controls) {
        final var result = new JsonArray();
        for (final var control : controls) {
            result.add(control);
        }
        return result;
    }

    @Test
    void openingAnAuthoredScreenExpandsControlsWaitingForTheEntranceEvent() throws Exception {
        final var scene = NativeUiScene.parse("""
                {"format":1,"root":{"type":"panel","name":"root","size":[200,100],"children":[
                  {"type":"button","name":"choice","action":177,"anchor_from":"top_left","anchor_to":"top_left",
                   "size":[80,40],"animation_program":{"roots":[0],"tracks":[
                     {"anim_type":"size","from":[0,0],"to":[80,40],"duration":0.2,"play_event":"screen.entrance_push"}
                   ]}}
                ]}}
                """, Set.of());
        final var controller = new Controller(NativeUiController.Activation.STAY, scene.root());
        final var clock = new AtomicLong();
        withScreen(controller, clock::get, (_, screen) -> {
            clock.set(500_000_000L);
            assertTrue(screen.mouseClicked(event(70, 30), false));
            assertEquals(List.of(177), controller.responses);
        });
    }

    @Test
    void retainedFormRefreshKeepsMovingAndCompletedAnimationsButNewScreensStartFresh() throws Exception {
        final var animated = control("button", 20, 20, 0);
        animated.addProperty("name", "moving_action");
        animated.addProperty("action", 177);
        final var program = new JsonObject();
        final var track = new JsonObject();
        track.addProperty("anim_type", "offset");
        final var from = new JsonArray();
        from.add(0);
        from.add(0);
        track.add("from", from);
        final var to = new JsonArray();
        to.add(100);
        to.add(0);
        track.add("to", to);
        track.addProperty("duration", 20);
        final var tracks = new JsonArray();
        tracks.add(track);
        program.add("tracks", tracks);
        final var roots = new JsonArray();
        roots.add(0);
        program.add("roots", roots);
        animated.add("animation_program", program);
        final var panel = control("panel", 200, 100, 0);
        final var children = new JsonArray();
        children.add(animated);
        panel.add("children", children);
        final var envelope = new JsonObject();
        envelope.addProperty("format", 1);
        envelope.add("root", panel);
        final var controller = new Controller(NativeUiController.Activation.STAY,
                NativeUiScene.parse(envelope.toString(), Set.of()).root());
        controller.replaceRootOnRefresh = true;
        controller.values = mock(NativeUiController.Inputs.class);
        final var clock = new AtomicLong();
        withScreen(controller, clock::get, (_, screen) -> {
            assertTrue(screen.getChildAt(5, 5).isPresent());
            clock.set(10_000_000_000L);
            assertTrue(screen.mouseClicked(event(55, 5), false));
            assertEquals(List.of(177), controller.responses);
            assertTrue(screen.getChildAt(55, 5).isPresent(), "A binding refresh must keep the moving hit target in place");
            assertTrue(screen.getChildAt(5, 5).isEmpty());
            clock.set(20_000_000_000L);
            assertTrue(screen.mouseClicked(event(105, 5), false));
            assertEquals(List.of(177, 177), controller.responses);
            assertTrue(screen.getChildAt(105, 5).isPresent(), "Completed animations must stay at their endpoint after refresh");
        });
        withScreen(controller, clock::get, (_, screen) -> {
            assertTrue(screen.getChildAt(5, 5).isPresent(), "A newly created host must start a fresh animation");
            assertTrue(screen.getChildAt(105, 5).isEmpty());
        });
    }

    private static EditorFixture editors() {
        final var panel = control("panel", 200, 100, 0);
        final var children = new JsonArray();
        for (int index = 0; index < 2; index++) {
            final var editor = control("edit_box", 100, 20, index * 30);
            editor.addProperty("focus_enabled", true);
            final var input = new JsonObject();
            input.addProperty("index", index);
            input.addProperty("type", "input");
            editor.add("input", input);
            children.add(editor);
        }
        panel.add("children", children);
        final var envelope = new JsonObject();
        envelope.addProperty("format", 1);
        envelope.add("root", panel);
        final var controller = new Controller(NativeUiController.Activation.STAY, NativeUiScene.parse(envelope.toString(), Set.of()).root());
        final String[] values = {null, null};
        controller.values = mock(NativeUiController.Inputs.class);
        when(controller.values.maxLength(anyInt())).thenReturn(100);
        when(controller.values.placeholder(anyInt())).thenReturn("");
        when(controller.values.text(anyInt())).thenAnswer(call -> {
            final String value = values[(int) call.getArgument(0)];
            return value == null ? "" : value;
        });
        when(controller.values.setText(anyInt(), anyString())).thenAnswer(call -> {
            values[(int) call.getArgument(0)] = call.getArgument(1);
            return true;
        });
        return new EditorFixture(controller, values);
    }

    private static void withScreen(final Controller controller, final Interaction interaction) throws Exception {
        withScreen(controller, System::nanoTime, interaction);
    }

    private static void withScreen(final Controller controller, final LongSupplier clock, final Interaction interaction) throws Exception {
        final Font font = mock(Font.class);
        when(font.getSplitter()).thenReturn(new StringSplitter((_, _) -> 6));
        when(font.width(anyString())).thenAnswer(call -> ((String) call.getArgument(0)).length() * 6);
        when(font.plainSubstrByWidth(anyString(), anyInt())).thenAnswer(call -> {
            final String value = call.getArgument(0);
            return value.substring(0, Math.min(value.length(), Math.max(0, ((int) call.getArgument(1)) / 6)));
        });
        when(font.plainSubstrByWidth(anyString(), anyInt(), anyBoolean())).thenAnswer(call -> {
            final String value = call.getArgument(0);
            final int length = Math.min(value.length(), Math.max(0, ((int) call.getArgument(1)) / 6));
            return (boolean) call.getArgument(2) ? value.substring(value.length() - length) : value.substring(0, length);
        });
        final Minecraft game = mock(Minecraft.class);
        when(game.getLastInputType()).thenReturn(InputType.MOUSE);
        when(game.getSoundManager()).thenReturn(mock(SoundManager.class));
        final var field = Minecraft.class.getField("font");
        field.setAccessible(true);
        field.set(game, font);
        final var gui = Minecraft.class.getField("gui");
        gui.setAccessible(true);
        gui.set(game, mock(Gui.class));
        try (var _ = MinecraftFixture.use(game)) {
            final var screen = new NativeUiSceneScreen(controller, clock);
            screen.width = 200;
            screen.height = 100;
            screen.init();
            try {
                interaction.run(game, screen);
            } finally {
                screen.removed();
            }
        }
    }

    private static MouseButtonEvent event(final double x, final double y) {
        return new MouseButtonEvent(x, y, new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0));
    }

    private static NativeUiScene.Node root() {
        final var root = control("panel", 200, 100, 0);
        final var children = new JsonArray();
        for (final int index : new int[] {2, 177, -1}) {
            final var button = control("button", 100, 20, children.size() * 30);
            button.addProperty("action", index);
            button.addProperty("default_control", "normal");
            children.add(button);
        }
        root.add("children", children);
        final var scene = new JsonObject();
        scene.addProperty("format", 1);
        scene.add("root", root);
        return NativeUiScene.parse(scene.toString(), Set.of()).root();
    }

    private static JsonObject control(final String type, final int width, final int height, final int y) {
        final var control = new JsonObject();
        control.addProperty("name", "repeated_template");
        control.addProperty("type", type);
        control.addProperty("anchor_from", "top_left");
        control.addProperty("anchor_to", "top_left");
        final var size = new JsonArray();
        size.add(width);
        size.add(height);
        control.add("size", size);
        final var offset = new JsonArray();
        offset.add(0);
        offset.add(y);
        control.add("offset", offset);
        return control;
    }

    private record EditorFixture(Controller controller, String[] values) {
    }

    private static final class Controller implements NativeUiController, NativeUiSceneScreen.AnimatedDialog {
        private int finished;
        private final Activation activation;
        private NativeUiScene.Node root;
        private boolean replaceRootOnRefresh;
        private boolean dialog;
        private Inputs values;
        private final List<Integer> responses = new ArrayList<>();
        private List<NativeUiScene.Node> validated = List.of();
        private int refreshes;
        private int cancels;
        private int validations;
        private boolean current = true;
        private boolean recordFailures;
        private final List<RuntimeException> failures = new ArrayList<>();

        private Controller(final Activation activation) {
            this(activation, NativeUiSceneScreenInteractionTest.root());
        }

        private Controller(final Activation activation, final NativeUiScene.Node root) {
            this.activation = activation;
            this.root = root;
        }

        @Override
        public void finishExit() {
            this.finished++;
        }

        @Override
        public Inputs inputs() {
            return this.values;
        }

        @Override
        public String title() {
            return "";
        }

        @Override
        public NativeUiScene.Node root() {
            return this.root;
        }

        @Override
        public void validateVisibleControls() {
            this.validations++;
            NativeUiScene.validateVisibleControls(this.root, Set.of());
        }

        @Override
        public void validateResponseControls(final List<NativeUiScene.Node> controls) {
            this.validated = controls;
        }

        @Override
        public boolean current() {
            return this.current;
        }

        @Override
        public Activation activate(final NativeUiScene.Node node) {
            this.responses.add(node.action());
            return this.activation;
        }

        @Override
        public void cancel() {
            this.cancels++;
        }

        @Override
        public boolean clearDialog() {
            return this.dialog;
        }

        @Override
        public void failed(final RuntimeException error) {
            if (!this.recordFailures) {
                throw error;
            }
            this.failures.add(error);
        }

        @Override
        public void refresh() {
            this.refreshes++;
            if (this.replaceRootOnRefresh) {
                this.root = copy(this.root);
            }
        }

        private static NativeUiScene.Node copy(final NativeUiScene.Node node) {
            return new NativeUiScene.Node(node.name(), node.type(), node.properties().deepCopy(),
                node.children().stream().map(Controller::copy).toList(), node.action());
        }
    }

    private interface Interaction {
        void run(Minecraft game, NativeUiSceneScreen screen) throws Exception;
    }

}
