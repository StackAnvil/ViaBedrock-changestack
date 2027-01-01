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

import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.raphimc.viabedrock.api.resourcepack.ui.ServerFormUi;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class BedrockActionFormSourceTest {

    // Mystrick's Map Voting and vanilla server_form show a loading indicator while #texture is 'loading'.
    private static final String UI = """
        {"namespace":"server_form","third_party_server_screen":{"$screen_content":"server_form.main_screen_content"},
         "main_screen_content":{"type":"grid","collection_name":"form_buttons","grid_item_template":"server_form.tile"},
         "tile":{"type":"button","$pressed_button_name":"button.form_button_click","controls":[
           {"image":{"type":"image","bindings":[
             {"binding_collection_name":"form_buttons","binding_name":"#form_button_texture","binding_name_override":"#texture","binding_type":"collection"},
             {"binding_collection_name":"form_buttons","binding_name":"#form_button_texture_file_system","binding_name_override":"#texture_file_system","binding_type":"collection"}]}},
           {"loading":{"type":"panel","bindings":[{"binding_type":"view","resolve_sibling_scope":true,"source_control_name":"image",
             "source_property_name":"(#texture = 'loading')","target_property_name":"#visible"}]}}]}}
        """;

    @Test
    void aUrlButtonImageShowsTheLoadingIndicatorUntilItsDownloadSucceeds() {
        final var ui = new ServerFormUi(List.of(Map.of("ui/server_form.json", UI.getBytes(StandardCharsets.UTF_8))));
        final var form = JsonParser.parseString("""
            {"type":"form","title":"Map Voting","content":"","elements":[
              {"type":"button","text":"Serenity","image":{"type":"url","data":"https://example.invalid/serenity.jpg"}},
              {"type":"button","text":"Defract","image":{"type":"url","data":"https://example.invalid/defract.jpg"}}]}
            """).getAsJsonObject();
        final Map<String, CompletableFuture<Object>> downloads = new HashMap<>();
        final var source = new BedrockActionFormSource(ui, form, url -> downloads.computeIfAbsent(url, _ -> new CompletableFuture<>()));

        assertTrue(loading(source.resolve(), 0));
        assertTrue(loading(source.resolve(), 1));
        assertFalse(source.takeChanged());

        downloads.get("https://example.invalid/serenity.jpg").complete(new Object());
        downloads.get("https://example.invalid/defract.jpg").completeExceptionally(new Exception("HTTP 404"));
        assertTrue(source.takeChanged());
        assertFalse(source.takeChanged());
        final JsonObject scene = source.resolve();
        assertFalse(loading(scene, 0));
        assertEquals("https://example.invalid/serenity.jpg", image(scene, 0).get("texture").getAsString());
        // Native keeps the loading value after a failed download.
        assertTrue(loading(scene, 1));
        assertFalse(image(scene, 1).has("texture"));
    }

    private static JsonObject tile(final JsonObject scene, final int index) {
        return scene.getAsJsonObject("root").getAsJsonArray("children").get(index).getAsJsonObject();
    }

    private static JsonObject image(final JsonObject scene, final int index) {
        return tile(scene, index).getAsJsonArray("children").get(0).getAsJsonObject();
    }

    private static boolean loading(final JsonObject scene, final int index) {
        return tile(scene, index).getAsJsonArray("children").get(1).getAsJsonObject().get("visible").getAsBoolean();
    }

}
