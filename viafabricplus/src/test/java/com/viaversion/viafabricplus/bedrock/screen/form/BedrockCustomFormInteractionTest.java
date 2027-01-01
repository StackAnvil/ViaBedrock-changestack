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
package com.viaversion.viafabricplus.bedrock.screen.form;

import com.viaversion.viafabricplus.bedrock.MinecraftFixture;
import net.minecraft.client.InputType;
import com.viaversion.viafabricplus.bedrock.UiProgramFixtures;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;
import net.pistonmaster.stackanvil.jsonui.NativeUiLayout;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiSceneScreen;
import com.viaversion.viafabricplus.bedrock.screen.ui.NativeUiScene;
import java.lang.reflect.InvocationTargetException;
import java.util.function.Predicate;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.StringSplitter;
import net.minecraft.client.gui.Font;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.server.Bootstrap;
import net.raphimc.viabedrock.api.resourcepack.ui.ServerFormUi;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

final class BedrockCustomFormInteractionTest {

    @Test
    void updatesDependentVisibilityAndDropdownResponsesThroughScreenEvents() throws Exception {
        withScreen(program(), (state, screen) -> {
            assertEquals(0, find(root(screen), node -> node.name().equals("dependent")).bounds().width());
            click(screen, input(screen, 1, "toggle"));
            assertTrue(state.response().getBoolean("1").orElseThrow());
            assertEquals(30, find(root(screen), node -> node.name().equals("dependent")).bounds().width());
            click(screen, input(screen, 2, "toggle"));
            final var option = find(root(screen), node -> node.properties().has("input")
                && node.properties().getAsJsonObject("input").has("option")
                && node.properties().getAsJsonObject("input").get("option").getAsInt() == 2);
            assertTrue(option.bounds().height() > 0);
            click(screen, option);
            assertEquals(0, find(root(screen), node -> node.name().equals("options")).bounds().height());
            final var response = state.response();
            assertTrue(response.getBoolean("1").orElseThrow());
            assertEquals(2, Integer.parseInt(response.getString("2").orElseThrow()));
            assertFalse(response.contains("0"));
            assertFalse(response.contains("6"));
            click(screen, input(screen, 1, "toggle"));
            assertEquals(0, find(root(screen), node -> node.name().equals("dependent")).bounds().width());
        });
    }

    @Test
    void clickingAnOverlappingToggleLeavesTheCoveredSliderUnchanged() throws Exception {
        final var program = program();
        final var toggle = program.getAsJsonObject("definitions").getAsJsonObject("server_form.main_screen_content")
            .getAsJsonObject("value").getAsJsonArray("controls").get(0).getAsJsonObject().getAsJsonObject("toggle");
        toggle.addProperty("layer", 20);
        toggle.add("offset", JsonParser.parseString("[0,110]"));
        withScreen(program, (state, screen) -> {
            final float before = state.response().getFloat("3").orElseThrow();
            click(screen, input(screen, 1, "toggle"));
            assertTrue(state.response().getBoolean("1").orElseThrow());
            assertEquals(before, state.response().getFloat("3").orElseThrow());
        });
    }

    @Test
    void arrowsAdjustTheClickedSliderWithoutChangingThePreviousToggle() throws Exception {
        withScreen(program(), (state, screen) -> {
            click(screen, input(screen, 1, "toggle"));
            final var slider = input(screen, 4, "slider").bounds();
            final var end = event(slider.x() + slider.width() - 2, slider.y() + 10);
            assertTrue(screen.mouseClicked(end, false));
            assertTrue(screen.mouseReleased(end));
            assertEquals("2", state.response().getString("4").orElseThrow());

            assertTrue(screen.keyPressed(new KeyEvent(InputConstants.KEY_LEFT, 0, 0, false)));
            assertTrue(state.response().getBoolean("1").orElseThrow());
            assertEquals("1", state.response().getString("4").orElseThrow());
        });
    }

    @Test
    void sliderUsesTheReleasePositionWithoutTheDragFrame() throws Exception {
        withScreen(program(), (state, screen) -> {
            final var range = input(screen, 3, "slider");
            assertTrue(screen.mouseClicked(event(range.bounds().x() + 25, range.bounds().y() + 10), false));
            assertTrue(screen.mouseReleased(event(range.bounds().x() + 100, range.bounds().y() + 10)));
            assertEquals(3, state.response().getFloat("3").orElseThrow());
        });
    }

    @Test
    void dragsInvertedRangesAndFloatStepsAcrossTheFullOwnerTrack() throws Exception {
        withScreen(program(), (state, screen) -> {
            final var range = input(screen, 3, "slider");
            assertTrue(screen.mouseClicked(event(range.bounds().x() + 25, range.bounds().y() + 10), false));
            assertEquals(7, state.response().getFloat("3").orElseThrow());
            final var thumb = input(screen, 3, "slider_box");
            assertEquals(range.bounds().x() + 20, thumb.bounds().x() + thumb.bounds().width() / 2, .001F);
            assertEquals(20, thumb.children().get(3).bounds().width());
            assertEquals(0, thumb.children().get(1).bounds().width());
            assertTrue(screen.mouseDragged(event(range.bounds().x() + 100, range.bounds().y() + 10), 75, 0));
            assertEquals(3, state.response().getFloat("3").orElseThrow());
            assertTrue(screen.mouseReleased(event(range.bounds().x() + 100, range.bounds().y() + 10)));
            pointer(screen, range.bounds().x() + 95, range.bounds().y() + 10);
            invokeLayout(screen);
            final var hovered = input(screen, 3, "slider_box");
            assertEquals(20, hovered.children().get(1).bounds().width());
            assertEquals(0, hovered.children().get(3).bounds().width());
            final var steps = input(screen, 4, "slider");
            assertTrue(screen.mouseClicked(event(steps.bounds().x() + 24.99, steps.bounds().y() + 10), false));
            assertEquals(0, Integer.parseInt(state.response().getString("4").orElseThrow()));
            assertTrue(screen.mouseDragged(event(steps.bounds().x() + 25, steps.bounds().y() + 10), .01, 0));
            assertEquals(1, Integer.parseInt(state.response().getString("4").orElseThrow()));
            assertTrue(screen.mouseDragged(event(steps.bounds().x() + 100, steps.bounds().y() + 10), 75, 0));
            assertEquals(2, Integer.parseInt(state.response().getString("4").orElseThrow()));
            assertTrue(screen.mouseReleased(event(steps.bounds().x() + 100, steps.bounds().y() + 10)));
            state.slide(3, .099999994F);
            assertEquals(3, state.response().getFloat("3").orElseThrow());
            state.slide(3, .10000000149F);
            assertEquals(4, state.response().getFloat("3").orElseThrow());
        });
    }

    @Test
    void keepsTheOnlyStepOptionValidAcrossPointerInteraction() throws Exception {
        withScreen(program(), (state, screen) -> {
            final var slider = input(screen, 5, "slider");
            assertTrue(screen.mouseClicked(event(slider.bounds().x(), slider.bounds().y() + 10), false));
            assertTrue(screen.mouseDragged(event(slider.bounds().x() + 100, slider.bounds().y() + 10), 100, 0));
            assertTrue(screen.mouseReleased(event(slider.bounds().x() + 100, slider.bounds().y() + 10)));
            assertEquals(0, Integer.parseInt(state.response().getString("5").orElseThrow()));
        });
    }

    @Test
    void rejectsAnUnsupportedRetainedStateChildWhenHoverActivatesIt() throws Exception {
        final var program = program();
        final var hover = program.getAsJsonObject("definitions").getAsJsonObject("server_form.thumb")
            .getAsJsonObject("value").getAsJsonArray("controls").get(1).getAsJsonObject().getAsJsonObject("over");
        hover.add("controls", JsonParser.parseString("[{\"future\":{\"type\":\"unsupported_widget\",\"size\":[10,10]}}]"));
        withScreen(program, (_, screen) -> {
            final var thumb = input(screen, 3, "slider_box");
            assertEquals(0, thumb.children().get(1).children().getFirst().bounds().width());
            pointer(screen, thumb.bounds().x() + 5, thumb.bounds().y() + 5);
            final var failure = assertThrows(InvocationTargetException.class, () -> invokeLayout(screen));
            assertInstanceOf(IllegalArgumentException.class, failure.getCause());
        });
    }

    private static JsonObject program() {
        return JsonParser.parseString("""
            {"form":{"type":"custom_form","title":"","content":[
              {"type":"label","text":"Prose"},{"type":"toggle","text":"Enabled","default":false},
              {"type":"dropdown","text":"Choice","options":["A","B","C"],"default":1},
              {"type":"slider","text":"Range","min":3,"max":8,"step":1,"default":3},
              {"type":"step_slider","text":"Steps","steps":["A","B","C"],"default":0},
              {"type":"step_slider","text":"Only","steps":["A"],"default":0},{"type":"divider"}]},
             "definitions":{
              "server_form.main_screen_content":{"parent":"","value":{"type":"panel","size":[240,210],"anchor_from":"top_left","anchor_to":"top_left","controls":[
                {"toggle":{"type":"toggle","collection_index":1,"size":[100,20],"offset":[0,0],"anchor_from":"top_left","anchor_to":"top_left"}},
                {"dependent":{"type":"panel","collection_index":1,"size":[30,10],"offset":[150,0],"anchor_from":"top_left","anchor_to":"top_left","bindings":[{"binding_name":"#custom_toggle_state","binding_name_override":"#visible"}]}},
                {"dropdown":{"type":"panel","collection_index":2,"size":[100,60],"offset":[0,25],"anchor_from":"top_left","anchor_to":"top_left","controls":[
                  {"expand":{"type":"toggle","size":[100,20],"anchor_from":"top_left","anchor_to":"top_left"}},
                  {"options":{"type":"stack_panel","size":[100,"100%c"],"offset":[0,20],"anchor_from":"top_left","anchor_to":"top_left","visible":"#custom_dropdown","collection_name":"custom_dropdown","factory":{"control_name":"@server_form.option"}}}]}},
                {"range@server_form.track":{"collection_index":3,"offset":[0,110],"slider_inverted":true,"bindings":[{"binding_name":"#custom_slider_value","binding_name_override":"#slider_value"}]}},
                {"steps@server_form.track":{"collection_index":4,"offset":[0,140],"bindings":[{"binding_name":"#custom_slider_step_value","binding_name_override":"#slider_value"},{"binding_name":"#custom_slider_steps","binding_name_override":"#slider_steps"}]}},
                {"only@server_form.track":{"collection_index":5,"offset":[0,170],"bindings":[{"binding_name":"#custom_slider_step_value","binding_name_override":"#slider_value"},{"binding_name":"#custom_slider_steps","binding_name_override":"#slider_steps"}]}}
              ]}},
              "server_form.option":{"parent":"","value":{"type":"toggle","size":[100,20],"bindings":[{"binding_name":"#custom_radio_toggled","binding_name_override":"#toggle_state"}]}},
              "server_form.track":{"parent":"","value":{"type":"slider","size":[100,20],"anchor_from":"top_left","anchor_to":"top_left","default_control":"normal","hover_control":"over","slider_box_control":"thumb","controls":[
                {"normal":{"type":"panel","size":[100,20]}},{"over":{"type":"panel","size":[100,20],"visible":false}},
                {"thumb@server_form.thumb":{}}]}},
              "server_form.thumb":{"parent":"","value":{"type":"slider_box","size":[20,20],"default_control":"normal","hover_control":"over","locked_control":"locked","indent_control":"indent","controls":[
                {"normal":{"type":"panel","size":[20,20]}},{"over":{"type":"panel","size":[20,20],"visible":false}},
                {"locked":{"type":"panel","size":[20,20],"visible":false}},{"indent":{"type":"panel","size":[20,20],"visible":false}}]}}
             }}
            """).getAsJsonObject();
    }

    private static void withScreen(final JsonObject program, final Interaction interaction) throws Exception {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        final var core = com.viaversion.viaversion.libs.gson.JsonParser.parseString(program.toString()).getAsJsonObject();
        final var resolver = new ServerFormUi(UiProgramFixtures.program(core));
        final var source = resolver.resolve(core.getAsJsonObject("form"));
        assertNotNull(source);
        final var state = new BedrockCustomFormState(resolver, core.getAsJsonObject("form"), source);
        final Font font = mock(Font.class);
        when(font.getSplitter()).thenReturn(new StringSplitter((_, _) -> 6));
        final Minecraft game = mock(Minecraft.class);
        when(game.getLastInputType()).thenReturn(InputType.MOUSE);
        when(game.getSoundManager()).thenReturn(mock(SoundManager.class));
        final var field = Minecraft.class.getField("font");
        field.setAccessible(true);
        field.set(game, font);
        try (var _ = MinecraftFixture.use(game)) {
            final var screen = new NativeUiSceneScreen(new BedrockFormController(null, 0, state.scene(), state));
            screen.width = 240;
            screen.height = 210;
            final var init = NativeUiSceneScreen.class.getDeclaredMethod("init");
            init.setAccessible(true);
            init.invoke(screen);
            interaction.run(state, screen);
        }
    }

    private static NativeUiLayout.Box root(final NativeUiSceneScreen screen) throws Exception {
        final var field = NativeUiSceneScreen.class.getDeclaredField("root");
        field.setAccessible(true);
        return (NativeUiLayout.Box) field.get(screen);
    }

    private static NativeUiLayout.Box input(final NativeUiSceneScreen screen, final int index,
                                                final String type) throws Exception {
        return find(root(screen), node -> node.type().equals(type) && node.properties().has("input")
            && node.properties().getAsJsonObject("input").get("index").getAsInt() == index
            && !node.properties().getAsJsonObject("input").has("option"));
    }

    private static NativeUiLayout.Box find(final NativeUiLayout.Box box, final Predicate<NativeUiScene.Node> predicate) {
        if (predicate.test(box.node())) {
            return box;
        }
        for (final var child : box.children()) {
            final var found = find(child, predicate);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private static void click(final NativeUiSceneScreen screen, final NativeUiLayout.Box box) {
        assertNotNull(box);
        final var event = event(box.bounds().x() + 5, box.bounds().y() + 5);
        assertTrue(screen.mouseClicked(event, false));
        screen.mouseReleased(event);
    }

    private static MouseButtonEvent event(final double x, final double y) {
        return new MouseButtonEvent(x, y, new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0));
    }

    private static void pointer(final NativeUiSceneScreen screen, final double x, final double y) throws Exception {
        for (final String axis : new String[] {"X", "Y"}) {
            final var field = NativeUiSceneScreen.class.getDeclaredField("pointer" + axis);
            field.setAccessible(true);
            field.setDouble(screen, axis.equals("X") ? x : y);
        }
    }

    private static void invokeLayout(final NativeUiSceneScreen screen) throws Exception {
        final var method = NativeUiSceneScreen.class.getDeclaredMethod("layout");
        method.setAccessible(true);
        method.invoke(screen);
    }

    private interface Interaction {
        void run(BedrockCustomFormState state, NativeUiSceneScreen screen) throws Exception;
    }

}
