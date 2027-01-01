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
package com.viaversion.viafabricplus.bedrock.appearance;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

final class BedrockClassicAccountTest {

    private static final String PACK_ID = new UUID(12, 34).toString();
    private static final String OLD_PACK_ID = new UUID(56, 78).toString();
    private static final String CAPE_ID = new UUID(90, 12).toString();

    @TempDir
    Path directory;

    @Test
    void keepsNativeIdentityAndOriginalIndexWhenEarlierTexturesAreUnavailable() throws Exception {
        final var skin = pack().skins().getFirst();
        assertEquals(1, skin.index());
        assertEquals(PACK_ID, skin.packId());
        assertEquals(PACK_ID + "." + skin.index(), skin.recipeId());
        assertEquals(PACK_ID + "_" + skin.localizationName(), skin.skinId());
        assertNotEquals(skin.name(), skin.localizationName());
        assertNotEquals(PACK_ID + "_serialization", skin.skinId());
    }

    @Test
    void persistsPackIdentityAcrossReloadAndPresetSelectionAndClearsItOnImageImport() throws Exception {
        final var pack = pack();
        final var skin = pack.skins().getFirst();
        final var store = this.store();
        final var imported = store.importPackSkin("123", pack, skin, skin.slim());
        assertEquals(skin.skinId(), imported.skinId());
        assertEquals(imported.skinId(), this.store().load("123").skinId());
        store.select("123", BedrockAppearanceStore.Selection.STEVE);
        assertNotEquals(imported.skinId(), store.load("123").skinId());
        store.select("123", BedrockAppearanceStore.Selection.CUSTOM);
        assertEquals(imported.skinId(), store.load("123").skinData("").skinId());
        store.setSlim("123", !skin.slim());
        assertNotEquals(imported.skinId(), store.load("123").skinId());
        store.setSlim("123", skin.slim());
        assertEquals(imported.skinId(), store.load("123").skinId());
        store.importSkinImage("123", new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB), skin.slim());
        assertNotEquals(imported.skinId(), this.store().load("123").skinId());
    }

    @Test
    void replacesClassicReferenceWhilePreservingPersonaColorsCapesEmotesAndSettings() throws Exception {
        final var wardrobe = wardrobe();
        final var skin = pack().skins().getFirst();
        final var before = wardrobe.slots().getFirst().profile().deepCopy();
        final var request = BedrockCharacterProfiles.classicSelectionRequest(wardrobe, 1, skin);
        final var objects = request.getAsJsonArray("appearanceObjects");
        final var settings = objects.get(0).getAsJsonObject().getAsJsonObject("personaAppearance");
        final var edited = objects.get(1).getAsJsonObject().getAsJsonObject("personaAppearance");
        assertEquals(wardrobe.settingsProfile().getAsJsonObject("personaCollection"), settings.getAsJsonObject("personaCollection"));
        final var entries = edited.getAsJsonObject("personaCollection").getAsJsonArray("universalApp");
        final var original = before.getAsJsonObject("personaCollection").getAsJsonArray("universalApp");
        final var header = entries.get(0).getAsJsonObject();
        assertTrue(header.get("skin").getAsBoolean());
        assertEquals(skin.slim(), "slim".equals(header.get("cs_arm").getAsString()));
        assertEquals(original.get(0).getAsJsonObject().get("arm"), header.get("arm"));
        assertEquals(original.get(0).getAsJsonObject().get("skcol"), header.get("skcol"));
        for (int index = 1; index < original.size() - 1; index++) {
            assertEquals(original.get(index), entries.get(index));
        }
        assertEquals(skin.recipeId(), entries.get(entries.size() - 1).getAsJsonObject().get("id").getAsString());
        assertEquals(before, wardrobe.slots().getFirst().profile());
        assertEquals(wardrobe.slots().getFirst().arm(), newSlot(edited).arm());
        assertTrue(newSlot(edited).classic());
        assertEquals(skin.slim(), newSlot(edited).classicSlim());
    }

    @Test
    void preparesClassicPixelsAndArmWidthInsteadOfTheRetainedPersonaModel() throws Exception {
        final var pack = pack();
        final var skin = pack.skins().getFirst();
        final var request = BedrockCharacterProfiles.classicSelectionRequest(wardrobe(), 1, skin);
        final var profile = request.getAsJsonArray("appearanceObjects").get(1).getAsJsonObject().getAsJsonObject("personaAppearance");
        profile.getAsJsonObject("personaCollection").getAsJsonArray("universalApp").get(0).getAsJsonObject().addProperty("cs_arm", "wide");
        final var prepared = new BedrockCharacterProfiles.PreparedClassicCharacter(newSlot(profile), pack, skin);
        final var wire = prepared.skinData();
        assertFalse(wire.persona());
        assertEquals(skin.skinId(), wire.skinId());
        assertEquals(0xFF226688, wire.skinData().getRGB(0, 0));
        final var imported = prepared.importInto(this.store(), "123");
        assertEquals(wire.skinId(), imported.skinId());
        assertFalse(imported.effectiveSlim());
        assertNull(imported.persona());
        assertTrue(this.store().usesAccountCharacter("123", prepared.slot()));
        this.store().setSlim("123", true);
        assertFalse(this.store().usesAccountCharacter("123", prepared.slot()));
    }

    @Test
    void keepsEmoteWheelBeforeClassicReferenceAndReturnsToPersonaWhenEditingArms() throws Exception {
        final var before = wardrobe();
        final var skin = pack().skins().getFirst();
        final var request = BedrockCharacterProfiles.classicSelectionRequest(before, 1, skin);
        final var profile = request.getAsJsonArray("appearanceObjects").get(1).getAsJsonObject().getAsJsonObject("personaAppearance");
        final var slot = newSlot(profile);
        final var wardrobe = new BedrockCharacterProfiles.AccountWardrobe(List.of(slot), 1, before.profileVersion(), before.settingsProfile());
        assertEquals("emote/e", BedrockCharacterProfiles.emoteIds(slot, List.of()).getFirst());
        final var emote = new BedrockCharacterProfiles.WardrobeItem(new UUID(2, 3).toString(), "emote", "persona_emote", "",
            new UUID(4, 5).toString(), true, 0, false);
        final var edited = BedrockCharacterProfiles.emoteChangeRequest(wardrobe, 1, List.of(emote), emote, 3, false)
            .getAsJsonArray("appearanceObjects").get(1).getAsJsonObject().getAsJsonObject("personaAppearance");
        final var editedSlot = newSlot(edited);
        assertTrue(editedSlot.classic());
        final var ids = BedrockCharacterProfiles.emoteIds(editedSlot, List.of(emote));
        assertEquals(4, ids.size());
        assertTrue(emote.matches(ids.get(3)));
        assertTrue(editedSlot.pieceIds().contains(skin.recipeId()));
        final var persona = BedrockCharacterProfiles.armSizeChangeRequest(wardrobe, 1, "slim")
            .getAsJsonArray("appearanceObjects").get(1).getAsJsonObject().getAsJsonObject("personaAppearance");
        final var restored = newSlot(persona);
        assertFalse(restored.classic());
        assertEquals(slot.classicSlim(), restored.classicSlim());
        assertTrue(restored.pieceIds().contains(skin.recipeId()));
    }

    private BedrockAppearanceStore store() {
        return new BedrockAppearanceStore(this.directory, _ -> new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB));
    }

    private static BedrockCharacterProfiles.Slot newSlot(final JsonObject profile) throws Exception {
        final var original = wardrobe();
        final var entries = profile.getAsJsonObject("personaCollection").getAsJsonArray("universalApp");
        final var ids = entries.asList().stream().filter(entry -> entry.isJsonObject() && entry.getAsJsonObject().has("id"))
            .map(entry -> entry.getAsJsonObject().get("id").getAsString()).toList();
        return new BedrockCharacterProfiles.Slot(1, original.slots().getFirst().arm(), original.slots().getFirst().skinColor(),
            ids, "hash", profile);
    }

    private static BedrockCharacterProfiles.AccountWardrobe wardrobe() {
        final var profile = JsonParser.parseString("""
            {"version":"0.0.1","personaCollection":{"universalApp":[
              {"arm":"wide","skcol":"#aabbcc","skin":false},
              {"id":"persona-piece/d","col":["#123456","#0"]},
              {"id":"cape"},{"id":"emote/e"},{"id":"/e"},{"id":"/e"},{"id":"/e"},{"id":"old"}]}}
            """).getAsJsonObject();
        final var entries = profile.getAsJsonObject("personaCollection").getAsJsonArray("universalApp");
        entries.get(2).getAsJsonObject().addProperty("id", CAPE_ID);
        entries.get(7).getAsJsonObject().addProperty("id", OLD_PACK_ID + ".0");
        final var settings = JsonParser.parseString("""
            {"version":"0.1.0","personaCollection":{"universalApp":[
              {"lastUsedPersonaSlot":"persona_profile_persona1","id":"preserved","isTitleLocked":true}]}}
            """).getAsJsonObject();
        return new BedrockCharacterProfiles.AccountWardrobe(List.of(new BedrockCharacterProfiles.Slot(1, "wide", "#aabbcc",
            List.of("persona-piece/d", CAPE_ID, "emote/e", OLD_PACK_ID + ".0"), "hash", profile)), 1, 1, settings);
    }

    private static BedrockClassicSkinPack pack() throws Exception {
        final var manifest = new JsonObject();
        final var header = new JsonObject();
        header.addProperty("uuid", PACK_ID);
        manifest.add("header", header);
        final var module = new JsonObject();
        module.addProperty("type", "skin_pack");
        final var modules = new JsonArray();
        modules.add(module);
        manifest.add("modules", modules);
        final var image = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0, 0, 0xFF226688);
        final var png = new ByteArrayOutputStream();
        ImageIO.write(image, "PNG", png);
        return BedrockClassicSkinPack.read("pack", Map.of(
            "manifest.json", manifest.toString().getBytes(StandardCharsets.UTF_8),
            "skins.json", """
                {"localization_name":"pack","serialize_name":"different","skins":[
                  {"localization_name":"missing","geometry":"geometry.humanoid.custom","texture":"missing.png"},
                  {"localization_name":"localized","serialize_name":"serialization",
                   "geometry":"geometry.humanoid.customSlim","texture":"skin.png"}]}
                """.getBytes(StandardCharsets.UTF_8),
            "texts/en_US.lang", "skin.pack.localized=Display name".getBytes(StandardCharsets.UTF_8),
            "skin.png", png.toByteArray()), _ -> null);
    }

}
