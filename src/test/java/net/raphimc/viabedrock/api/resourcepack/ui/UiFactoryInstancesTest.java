/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.raphimc.viabedrock.api.resourcepack.ui;

import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonParser;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class UiFactoryInstancesTest {

    @Test
    void onlyBooleanExclusiveRetiresEveryExactRuntimeName() {
        // Bedrock 1.26.60.5: original 141917070 prefix, 1419225b0 retirement and 141922870 detach.
        for (final String exclusive : List.of("true", "false", "1", "1.0", "\"true\"", "null")) {
            final var factory = new UiFactoryInstances();
            final var first = factory.create(event("popup_tip_text", "null"));
            final var peer = factory.create(event("popup", "null"));
            final var duplicate = factory.create(event("popup_tip_text", "null"));
            final var created = factory.create(event("popup_tip_text", exclusive));
            assertEquals(exclusive.equals("true") ? List.of(peer, created) : List.of(first, peer, duplicate, created), factory.instances());
            assertFalse(factory.retire(created.id() + 1));
            assertTrue(factory.retire(created.id()));
            assertEquals(exclusive.equals("true") ? List.of(peer) : List.of(first, peer, duplicate), factory.instances());
        }
    }

    @Test
    void replacementOwnsItsPropertiesAndIgnoresLateRetirementOfThePreviousCreation() {
        final var factory = new UiFactoryInstances();
        final var properties = event("popup_tip_text", "true");
        properties.add("#selected_hover_text", JsonParser.parseString("[\"original\"]"));
        final var first = factory.create(properties);
        properties.getAsJsonArray("#selected_hover_text").set(0, JsonParser.parseString("\"changed\""));
        first.properties().getAsJsonArray("#selected_hover_text").set(0, JsonParser.parseString("\"external\""));
        assertEquals(JsonParser.parseString("[\"original\"]"), first.properties().get("#selected_hover_text"));
        final var replacement = factory.create(properties);
        assertNotEquals(first.id(), replacement.id());
        assertFalse(factory.retire(first.id()));
        assertEquals(List.of(replacement), factory.instances());
    }

    private static JsonObject event(final String name, final String exclusive) {
        final var properties = new JsonObject();
        properties.addProperty("name", name);
        if (!exclusive.equals("null")) {
            properties.add("exclusive", JsonParser.parseString(exclusive));
        }
        return properties;
    }

}
