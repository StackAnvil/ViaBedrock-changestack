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

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class BedrockCharacterProfilesTest {

    @Test
    void distinguishesFreelyAvailablePiecesFromRedemptionRequirements() {
        final var item = JsonParser.parseString("""
            {"contentType":"PersonaDurable","title":"Piece","id":"product","pieceType":"persona_arms",
             "price":{"listPrice":0},"ownership":"NotOwned",
             "packIdentity":[{"type":"persona_piece","uuid":"pack"}],"flags":[],"requiresRedeem":false}
            """).getAsJsonObject();
        assertTrue(BedrockCharacterProfiles.catalogItem(item).freelyAvailable());
        item.addProperty("requiresRedeem", true);
        assertFalse(BedrockCharacterProfiles.catalogItem(item).freelyAvailable());
        item.addProperty("ownership", "Purchased");
        assertTrue(BedrockCharacterProfiles.catalogItem(item).owned());
    }

    @Test
    void aNewAccountWithoutSavedCharactersHasFiveEmptySlotsAndItsClassicSkin() throws Exception {
        // Shape returned for a new account: only the settings profile, pointing at the default Steve skin.
        final JsonObject profiles = JsonParser.parseString("""
            {"result":[
              {"slotname":"personaProfile","version":"0.0.0","profileHash":"settings","personaCollection":{"universalApp":[
                {"id":"c18e65aa-7b21-4637-9b63-8ad63622ef01_Steve","isPlatformLocked":false,"isTiltleLocked":false,
                 "packId":"c18e65aa-7b21-4637-9b63-8ad63622ef01","typeId":"skin"}]}}
            ],"profileVersion":13}
            """).getAsJsonObject();
        final var wardrobe = BedrockCharacterProfiles.parse(profiles);

        assertEquals(5, wardrobe.slots().size());
        assertTrue(wardrobe.slots().stream().noneMatch(BedrockCharacterProfiles.Slot::occupied));
        assertEquals("personaProfile4", wardrobe.slots().get(3).profile().get("slotname").getAsString());
        assertEquals(0, wardrobe.activeSlot());
        assertThrows(IOException.class, () -> BedrockCharacterProfiles.selectionRequest(wardrobe, 1));
    }

    @Test
    void separatesCharacterSlotsFromTheAccountSettingsProfile() throws Exception {
        final JsonObject profiles = JsonParser.parseString("""
            {"result":[
              {"slotname":"personaProfile3","version":"0.0.1","profileHash":"third","personaCollection":{"universalApp":[
                {"arm":"slim","cs_arm":"slim","skcol":"#ffccaa","skin":false},{"id":"hat"},{"col":["#ff0000","#0"],"id":"top"}]}},
              {"slotname":"personaProfile1","version":"0.0.1","profileHash":"first","personaCollection":{"universalApp":[
                {"arm":"wide","skcol":"#aabbcc","skin":"base"},{"id":"hair"}]}},
              {"slotname":"personaProfile2","version":"0.0.1","personaCollection":{"universalApp":[]}},
              {"slotname":"personaProfile4","version":"0.0.1","personaCollection":{"universalApp":[]}},
              {"slotname":"personaProfile5","version":"0.0.1","personaCollection":{"universalApp":[]}},
              {"slotname":"personaProfile","version":"0.1.0","personaCollection":{"universalApp":[
                {"id":"settings","lastUsedPersonaSlot":"persona_profile_persona3","isPlatformLocked":false}]}}
            ],"profileVersion":70}
            """).getAsJsonObject();
        final var wardrobe = BedrockCharacterProfiles.parse(profiles);

        assertEquals(5, wardrobe.slots().size());
        assertEquals("wide", wardrobe.slots().getFirst().arm());
        assertEquals("#aabbcc", wardrobe.slots().getFirst().skinColor());
        assertEquals(1, wardrobe.slots().getFirst().pieceIds().size());
        assertFalse(wardrobe.slots().get(1).occupied());
        assertTrue(wardrobe.slots().get(2).occupied());
        assertEquals(2, wardrobe.slots().get(2).pieceIds().size());
        assertEquals(3, wardrobe.activeSlot());
        assertEquals(70, wardrobe.profileVersion());
        assertEquals("slim", wardrobe.slots().get(2).profile().getAsJsonObject("personaCollection")
            .getAsJsonArray("universalApp").get(0).getAsJsonObject().get("cs_arm").getAsString());

        final JsonObject selection = BedrockCharacterProfiles.selectionRequest(wardrobe, 1);
        final var objects = selection.getAsJsonArray("appearanceObjects");
        assertEquals(2, objects.size());
        final var settings = objects.get(0).getAsJsonObject().getAsJsonObject("personaAppearance");
        assertEquals("persona_profile_persona1", settings.getAsJsonObject("personaCollection")
            .getAsJsonArray("universalApp").get(0).getAsJsonObject().get("lastUsedPersonaSlot").getAsString());
        assertFalse(settings.getAsJsonObject("personaCollection").getAsJsonArray("universalApp")
            .get(0).getAsJsonObject().get("isPlatformLocked").getAsBoolean());
        assertEquals("persona_profile_persona3", wardrobe.settingsProfile().getAsJsonObject("personaCollection")
            .getAsJsonArray("universalApp").get(0).getAsJsonObject().get("lastUsedPersonaSlot").getAsString());
        assertEquals("base", objects.get(1).getAsJsonObject().getAsJsonObject("personaAppearance")
            .getAsJsonObject("personaCollection").getAsJsonArray("universalApp")
            .get(0).getAsJsonObject().get("skin").getAsString());
    }

    @Test
    void retainsPricedOffersAlongsideFreeAndOwnedPersonaPieces() {
        final JsonObject response = JsonParser.parseString("""
            {"result":{"layout":[{"rows":[{"components":[{"items":[
              {"id":"free","contentType":"PersonaDurable","title":"Blue Hat","pieceType":"persona_head",
                "thumbnail":{"url":"https://example.test/hat.png"},"price":{"listPrice":0},
                "ownership":"NotOwned","packIdentity":[{"type":"persona_piece","uuid":"pack-free"}]},
              {"id":"paid","contentType":"PersonaDurable","title":"Paid Hat","pieceType":"persona_head",
                "thumbnail":{"url":"https://example.test/paid.png"},"price":{"listPrice":120},
                "ownership":"NotOwned","packIdentity":[{"type":"persona_piece","uuid":"pack-paid"}]},
              {"id":"owned","contentType":"PersonaDurable","title":"Owned Hat","pieceType":"persona_head",
                "thumbnail":{"url":"https://example.test/owned.png"},"price":{"listPrice":120},
                "ownership":"Owned","packIdentity":[{"type":"persona_piece","uuid":"pack-owned"}]},
              {"id":"cape","contentType":"PersonaDurable","title":"Owned Cape","pieceType":"persona_capes",
                "thumbnail":{"url":"https://example.test/cape.png"},"price":null,
                "ownership":"Purchased","packIdentity":[{"type":"persona_piece","uuid":"pack-cape"}]}
            ]}]}]}]}}
            """).getAsJsonObject();

        final var items = BedrockCharacterProfiles.catalogItems(response);
        assertEquals(4, items.size());
        assertEquals("pack-free", items.getFirst().packId());
        assertEquals("https://example.test/hat.png", items.getFirst().thumbnailUrl());
        assertEquals(120, items.get(1).price());
        assertFalse(items.get(1).canEquip());
        assertEquals("pack-owned", items.get(2).packId());
        assertTrue(items.get(2).canEquip());
        assertEquals("pack-cape", items.get(3).packId());
    }

    @Test
    void replacesOrRemovesOnlyTheSelectedCategoryPiece() throws Exception {
        final JsonObject profiles = JsonParser.parseString("""
            {"result":[
              {"slotname":"personaProfile1","version":"0.0.1","profileHash":"first","personaCollection":{"universalApp":[
                {"arm":"wide","skcol":"#aabbcc","skin":false},
                {"id":"pack-steve/d","col":["#aabbcc","#0","#0","#0"]},{"id":"top/1"}]}},
              {"slotname":"personaProfile2","version":"0.0.1","profileHash":"second","personaCollection":{"universalApp":[
                {"arm":"wide","skcol":"#aabbcc","skin":false},
                {"id":"pack-alex/f","col":["#112233","#0","#0","#0"]},{"id":"top/2"},{"id":"hat/1"}]}},
              {"slotname":"personaProfile3","version":"0.0.1","personaCollection":{"universalApp":[]}},
              {"slotname":"personaProfile4","version":"0.0.1","personaCollection":{"universalApp":[]}},
              {"slotname":"personaProfile5","version":"0.0.1","personaCollection":{"universalApp":[]}},
              {"slotname":"personaProfile","version":"0.1.0","personaCollection":{"universalApp":[
                {"id":"settings","lastUsedPersonaSlot":"persona_profile_persona1"}]}}
            ]}
            """).getAsJsonObject();
        final var wardrobe = BedrockCharacterProfiles.parse(profiles);
        final var steve = new BedrockCharacterProfiles.WardrobeItem("steve", "Steve hair", "persona_hair", "", "pack-steve", true, -1, false);
        final var alex = new BedrockCharacterProfiles.WardrobeItem("alex", "Alex hair", "persona_hair", "", "pack-alex", true, -1, false);
        final var category = List.of(steve, alex);

        final var replacement = BedrockCharacterProfiles.pieceChangeRequest(wardrobe, 1, category, alex, false)
            .getAsJsonArray("appearanceObjects");
        final var replacedPieces = replacement.get(1).getAsJsonObject().getAsJsonObject("personaAppearance")
            .getAsJsonObject("personaCollection").getAsJsonArray("universalApp");
        assertEquals("pack-alex/f", replacedPieces.get(1).getAsJsonObject().get("id").getAsString());
        assertEquals("#112233", replacedPieces.get(1).getAsJsonObject().getAsJsonArray("col").get(0).getAsString());
        assertEquals("top/1", replacedPieces.get(2).getAsJsonObject().get("id").getAsString());
        assertEquals("pack-steve/d", wardrobe.slots().getFirst().pieceIds().getFirst());
        assertEquals("persona_profile_persona1", replacement.get(0).getAsJsonObject()
            .getAsJsonObject("personaAppearance").getAsJsonObject("personaCollection")
            .getAsJsonArray("universalApp").get(0).getAsJsonObject().get("lastUsedPersonaSlot").getAsString());

        final var removal = BedrockCharacterProfiles.pieceChangeRequest(wardrobe, 1, category, steve, true)
            .getAsJsonArray("appearanceObjects").get(1).getAsJsonObject().getAsJsonObject("personaAppearance")
            .getAsJsonObject("personaCollection").getAsJsonArray("universalApp");
        assertEquals(2, removal.size());
        assertEquals("top/1", removal.get(1).getAsJsonObject().get("id").getAsString());

        final var hat = new BedrockCharacterProfiles.WardrobeItem("hat", "Hat", "persona_head", "", "hat", true, -1, false);
        final var added = BedrockCharacterProfiles.pieceChangeRequest(wardrobe, 1, List.of(hat), hat, false)
            .getAsJsonArray("appearanceObjects").get(1).getAsJsonObject().getAsJsonObject("personaAppearance")
            .getAsJsonObject("personaCollection").getAsJsonArray("universalApp");
        assertEquals(4, added.size());
        assertEquals("hat/1", added.get(3).getAsJsonObject().get("id").getAsString());

        final var presetEntries = BedrockCharacterProfiles.createStarterRequest(wardrobe, 3,
            BedrockCharacterProfiles.Starter.ALEX).getAsJsonArray("appearanceObjects").get(1).getAsJsonObject()
            .getAsJsonObject("personaAppearance").getAsJsonObject("personaCollection").getAsJsonArray("universalApp");
        final String presetId = presetEntries.get(4).getAsJsonObject().get("id").getAsString();
        final var presetItem = new BedrockCharacterProfiles.WardrobeItem(presetId, presetId, "persona_top", "",
            presetId.substring(0, 36), true, -1, false);
        assertTrue(BedrockCharacterProfiles.hasPresetPiece(presetItem));
        final var fromPreset = BedrockCharacterProfiles.pieceChangeRequest(wardrobe, 1,
            List.of(presetItem), presetItem, false).getAsJsonArray("appearanceObjects").get(1).getAsJsonObject()
            .getAsJsonObject("personaAppearance").getAsJsonObject("personaCollection").getAsJsonArray("universalApp");
        assertEquals(presetId, fromPreset.get(fromPreset.size() - 1).getAsJsonObject().get("id").getAsString());

        final var skinColor = BedrockCharacterProfiles.colorChangeRequest(wardrobe, 1,
            BedrockCharacterProfiles.ColorTarget.SKIN, "#ffffe1c0", List.of())
            .getAsJsonArray("appearanceObjects").get(1).getAsJsonObject().getAsJsonObject("personaAppearance")
            .getAsJsonObject("personaCollection").getAsJsonArray("universalApp");
        assertEquals("#ffffe1c0", skinColor.get(0).getAsJsonObject().get("skcol").getAsString());
        assertEquals("pack-steve/d", skinColor.get(1).getAsJsonObject().get("id").getAsString());

        final var hairColor = BedrockCharacterProfiles.colorChangeRequest(wardrobe, 1,
            BedrockCharacterProfiles.ColorTarget.HAIR, "#ff3aafd9", category)
            .getAsJsonArray("appearanceObjects").get(1).getAsJsonObject().getAsJsonObject("personaAppearance")
            .getAsJsonObject("personaCollection").getAsJsonArray("universalApp");
        assertEquals("#ff3aafd9", hairColor.get(1).getAsJsonObject().getAsJsonArray("col").get(0).getAsString());
        assertEquals("#0", hairColor.get(1).getAsJsonObject().getAsJsonArray("col").get(1).getAsString());
        assertEquals("#aabbcc", hairColor.get(0).getAsJsonObject().get("skcol").getAsString());
    }

    @Test
    void equipsUnsavedCatalogPiecesAndPreservesCategoryTints() throws Exception {
        final var slot = BedrockPersonaProfileTest.starterSlot(BedrockCharacterProfiles.Starter.STEVE);
        final var settings = JsonParser.parseString("{\"version\":\"0.1.0\",\"personaCollection\":{\"universalApp\":[{\"lastUsedPersonaSlot\":\"persona_profile_persona1\"}]}}").getAsJsonObject();
        final var wardrobe = new BedrockCharacterProfiles.AccountWardrobe(List.of(slot), 1, 1, settings);
        final var existing = new BedrockCharacterProfiles.WardrobeItem("old", "Old", "persona_hair", "",
            "2bb1473b-9a5c-4eae-9fd5-82302a6aa3da", false, 0, false);
        final var owned = new BedrockCharacterProfiles.WardrobeItem("new", "New", "persona_hair", "",
            "11111111-1111-4111-8111-111111111111", true, -1, false);
        final var oldEntries = slot.profile().getAsJsonObject("personaCollection").getAsJsonArray("universalApp");
        final var request = BedrockCharacterProfiles.pieceChangeRequest(wardrobe, 1, List.of(existing, owned), owned, false);
        final var edited = request.getAsJsonArray("appearanceObjects").get(1).getAsJsonObject()
            .getAsJsonObject("personaAppearance").getAsJsonObject("personaCollection").getAsJsonArray("universalApp");
        assertEquals(oldEntries.size(), edited.size());
        assertEquals(owned.packId(), edited.get(5).getAsJsonObject().get("id").getAsString());
        assertEquals(oldEntries.get(5).getAsJsonObject().get("col"), edited.get(5).getAsJsonObject().get("col"));
        assertNotEquals(owned.packId(), oldEntries.get(5).getAsJsonObject().get("id").getAsString());
        for (int index = 0; index < oldEntries.size(); index++) {
            if (index != 5) {
                assertEquals(oldEntries.get(index), edited.get(index));
            }
        }
        final var hat = new BedrockCharacterProfiles.WardrobeItem("hat", "Hat", "persona_head", "",
            "22222222-2222-4222-8222-222222222222", true, -1, false);
        final var withHat = BedrockCharacterProfiles.pieceChangeRequest(wardrobe, 1, List.of(hat), hat, false)
            .getAsJsonArray("appearanceObjects").get(1).getAsJsonObject().getAsJsonObject("personaAppearance")
            .getAsJsonObject("personaCollection").getAsJsonArray("universalApp");
        assertEquals(hat.packId(), withHat.get(withHat.size() - 5).getAsJsonObject().get("id").getAsString());
        for (int index = 0; index < 4; index++) {
            assertEquals(oldEntries.get(oldEntries.size() - 4 + index), withHat.get(withHat.size() - 4 + index));
        }
        final var free = new BedrockCharacterProfiles.WardrobeItem("free", "Free", "persona_hair", "", owned.packId(), false, 0, false);
        assertTrue(BedrockCharacterProfiles.catalogRecipe(free).get("id").getAsString().endsWith("/f"));
        final var emote = new BedrockCharacterProfiles.WardrobeItem("emote", "Emote", "persona_emote", "", owned.packId(), true, -1, false);
        assertTrue(BedrockCharacterProfiles.catalogRecipe(emote).get("id").getAsString().endsWith("/e"));
    }

    @Test
    void changesOnlyTheSelectedEyeColorChannel() throws Exception {
        final JsonObject profiles = JsonParser.parseString("""
            {"result":[
              {"slotname":"personaProfile1","version":"0.0.1","profileHash":"first","personaCollection":{"universalApp":[
                {"arm":"wide","skcol":"#ffb37b62","skin":false},
                {"id":"eye-pack/d","col":["#ff523d89","#ff2e180e","#ffe9ecec","#0"]}]}},
              {"slotname":"personaProfile2","version":"0.0.1","personaCollection":{"universalApp":[]}},
              {"slotname":"personaProfile3","version":"0.0.1","personaCollection":{"universalApp":[]}},
              {"slotname":"personaProfile4","version":"0.0.1","personaCollection":{"universalApp":[]}},
              {"slotname":"personaProfile5","version":"0.0.1","personaCollection":{"universalApp":[]}},
              {"slotname":"personaProfile","version":"0.1.0","personaCollection":{"universalApp":[
                {"id":"settings","lastUsedPersonaSlot":"persona_profile_persona1"}]}}
            ]}
            """).getAsJsonObject();
        final var wardrobe = BedrockCharacterProfiles.parse(profiles);
        final var eye = new BedrockCharacterProfiles.WardrobeItem("eye", "Eyes", "persona_eyes", "", "eye-pack", true, -1, false);

        final var entries = BedrockCharacterProfiles.colorChangeRequest(wardrobe, 1,
            BedrockCharacterProfiles.ColorTarget.IRIS, "#ffaabd52", List.of(eye))
            .getAsJsonArray("appearanceObjects").get(1).getAsJsonObject().getAsJsonObject("personaAppearance")
            .getAsJsonObject("personaCollection").getAsJsonArray("universalApp");

        assertEquals("#ffaabd52", entries.get(1).getAsJsonObject().getAsJsonArray("col").get(0).getAsString());
        assertEquals("#ff2e180e", entries.get(1).getAsJsonObject().getAsJsonArray("col").get(1).getAsString());
        assertEquals("#ffe9ecec", entries.get(1).getAsJsonObject().getAsJsonArray("col").get(2).getAsString());
        assertEquals("#ffb37b62", entries.get(0).getAsJsonObject().get("skcol").getAsString());

        final var eyebrows = BedrockCharacterProfiles.colorChangeRequest(wardrobe, 1,
            BedrockCharacterProfiles.ColorTarget.EYEBROWS, "#ffede5f8", List.of(eye))
            .getAsJsonArray("appearanceObjects").get(1).getAsJsonObject().getAsJsonObject("personaAppearance")
            .getAsJsonObject("personaCollection").getAsJsonArray("universalApp")
            .get(1).getAsJsonObject().getAsJsonArray("col");
        assertEquals("#ff523d89", eyebrows.get(0).getAsString());
        assertEquals("#ffede5f8", eyebrows.get(1).getAsString());
        assertEquals("#ffe9ecec", eyebrows.get(2).getAsString());

        final var sclera = BedrockCharacterProfiles.colorChangeRequest(wardrobe, 1,
            BedrockCharacterProfiles.ColorTarget.SCLERA, "#fff3e3cf", List.of(eye))
            .getAsJsonArray("appearanceObjects").get(1).getAsJsonObject().getAsJsonObject("personaAppearance")
            .getAsJsonObject("personaCollection").getAsJsonArray("universalApp")
            .get(1).getAsJsonObject().getAsJsonArray("col");
        assertEquals("#ff523d89", sclera.get(0).getAsString());
        assertEquals("#ff2e180e", sclera.get(1).getAsString());
        assertEquals("#fff3e3cf", sclera.get(2).getAsString());
    }

    @Test
    void copiesAndDeletesCharactersWithoutChangingOtherSlots() throws Exception {
        final JsonObject profiles = JsonParser.parseString("""
            {"result":[
              {"slotname":"personaProfile1","version":"0.1.0","profileHash":"first","personaCollection":{"universalApp":[
                {"arm":"wide","cs_arm":"wide","skcol":"#ffffe1c0","skin":false},
                {"id":"eyes/one","col":["#0","#1","#2","#3"]}]}},
              {"slotname":"personaProfile2","version":"0.1.0","profileHash":"second","personaCollection":{"universalApp":[
                {"arm":"slim","cs_arm":"slim","skcol":"#ffb37b62","skin":false},
                {"id":"eyes/two","col":["#4","#5","#6","#7"]}]}},
              {"slotname":"personaProfile3","version":"0.1.0","profileHash":"third","personaCollection":{"universalApp":[
                {"arm":"wide","cs_arm":"wide","skcol":"#ffffe1c0","skin":false}]}},
              {"slotname":"personaProfile4","version":"0.1.0","personaCollection":{"universalApp":[]}},
              {"slotname":"personaProfile5","version":"0.1.0","personaCollection":{"universalApp":[]}},
              {"slotname":"personaProfile","version":"0.1.0","personaCollection":{"universalApp":[
                {"id":"settings","lastUsedPersonaSlot":"persona_profile_persona1","isPlatformLocked":false}]}}
            ]}
            """).getAsJsonObject();
        final var wardrobe = BedrockCharacterProfiles.parse(profiles);

        final var copy = BedrockCharacterProfiles.copyActiveRequest(wardrobe, 3).getAsJsonArray("appearanceObjects");
        final var copied = copy.get(1).getAsJsonObject().getAsJsonObject("personaAppearance");
        assertEquals(wardrobe.slots().getFirst().profile().get("personaCollection"), copied.get("personaCollection"));
        assertEquals("persona_profile_persona3", copy.get(0).getAsJsonObject().getAsJsonObject("personaAppearance")
            .getAsJsonObject("personaCollection").getAsJsonArray("universalApp")
            .get(0).getAsJsonObject().get("lastUsedPersonaSlot").getAsString());
        assertFalse(wardrobe.slots().get(2).occupied());

        final var created = BedrockCharacterProfiles.createStarterRequest(wardrobe, 3,
            BedrockCharacterProfiles.Starter.ZURI)
            .getAsJsonArray("appearanceObjects");
        final var starter = created.get(1).getAsJsonObject().getAsJsonObject("personaAppearance");
        final var starterPieces = starter.getAsJsonObject("personaCollection").getAsJsonArray("universalApp");
        assertEquals(14, starterPieces.size());
        assertTrue(starterPieces.get(0).getAsJsonObject().has("skin"));
        assertEquals(4, starterPieces.get(3).getAsJsonObject().getAsJsonArray("col").size());

        final var recipes = new HashSet<String>();
        for (final var preset : BedrockCharacterProfiles.Starter.values()) {
            final var request = BedrockCharacterProfiles.createStarterRequest(wardrobe, 3, preset);
            final var appearance = request.getAsJsonArray("appearanceObjects").get(1).getAsJsonObject()
                .getAsJsonObject("personaAppearance").getAsJsonObject("personaCollection")
                .getAsJsonArray("universalApp");
            assertTrue(appearance.size() >= 14);
            assertTrue(appearance.get(0).getAsJsonObject().has("cs_arm"));
            recipes.add(appearance.toString());
        }
        assertEquals(BedrockCharacterProfiles.Starter.values().length, recipes.size());
        assertEquals("persona_profile_persona3", created.get(0).getAsJsonObject().getAsJsonObject("personaAppearance")
            .getAsJsonObject("personaCollection").getAsJsonArray("universalApp")
            .get(0).getAsJsonObject().get("lastUsedPersonaSlot").getAsString());
        assertFalse(wardrobe.slots().get(2).occupied());

        final var deletion = BedrockCharacterProfiles.deleteRequest(wardrobe, 1).getAsJsonArray("appearanceObjects");
        final var remaining = deletion.get(1).getAsJsonObject().getAsJsonObject("personaAppearance")
            .getAsJsonObject("personaCollection").getAsJsonArray("universalApp");
        assertEquals(1, remaining.size());
        assertEquals(wardrobe.slots().getFirst().profile().getAsJsonObject("personaCollection")
            .getAsJsonArray("universalApp").get(0), remaining.get(0));
        assertEquals("persona_profile_persona2", deletion.get(0).getAsJsonObject().getAsJsonObject("personaAppearance")
            .getAsJsonObject("personaCollection").getAsJsonArray("universalApp")
            .get(0).getAsJsonObject().get("lastUsedPersonaSlot").getAsString());
        assertTrue(deletion.get(0).getAsJsonObject().getAsJsonObject("personaAppearance")
            .get("offlineUpdate").getAsBoolean());
        assertEquals(1, wardrobe.slots().getFirst().pieceIds().size());
        assertEquals("eyes/two", wardrobe.slots().get(1).pieceIds().getFirst());
    }

    @Test
    void usesNativeDefaultsWithoutAnActiveCharacterAndPreservesExplicitWheelOverrides() throws Exception {
        final var defaults = BedrockCharacterProfiles.defaultEmoteIds();
        assertEquals(4, defaults.stream().distinct().count());
        assertTrue(defaults.stream().allMatch(id -> BedrockEmotes.isBuiltin(id.split("/", 2)[0])));
        for (final var preset : BedrockCharacterProfiles.Starter.values()) {
            final var slot = BedrockPersonaProfileTest.starterSlot(preset);
            assertEquals(defaults, BedrockCharacterProfiles.emoteIds(slot, List.of()));
            final var wardrobe = new BedrockCharacterProfiles.AccountWardrobe(List.of(slot), 0, 1, new JsonObject());
            assertEquals(defaults, BedrockCharacterProfiles.emoteIds(wardrobe, List.of()));
            final var active = new BedrockCharacterProfiles.AccountWardrobe(List.of(slot), 1, 1, new JsonObject());
            final var entries = slot.profile().getAsJsonObject("personaCollection").getAsJsonArray("universalApp");
            final var selected = List.of(defaults.get(3), "/e", defaults.get(2), defaults.get(0));
            for (int index = 0; index < 4; index++) {
                entries.get(entries.size() - 4 + index).getAsJsonObject().addProperty("id", selected.get(index));
            }
            assertEquals(selected, BedrockCharacterProfiles.emoteIds(active, List.of()));
            for (int index = 0; index < 4; index++) {
                entries.get(entries.size() - 4 + index).getAsJsonObject().addProperty("id", "/e");
            }
            assertTrue(BedrockCharacterProfiles.emoteIds(active, List.of()).stream().allMatch("/e"::equals));
            assertEquals(defaults, BedrockCharacterProfiles.emoteIds(wardrobe, List.of()));
        }
    }

    @Test
    void fillsAndReordersTheFourEmoteWheelPositions() throws Exception {
        final JsonObject profiles = JsonParser.parseString("""
            {"result":[
              {"slotname":"personaProfile1","version":"0.1.0","profileHash":"first","personaCollection":{"universalApp":[
                {"arm":"wide","skin":false},{"id":"body/d"},{"id":"emote-alpha/de"},
                {"id":"/e"},{"id":"/e"},{"id":"/e"}]}},
              {"slotname":"personaProfile2","version":"0.1.0","profileHash":"second","personaCollection":{"universalApp":[
                {"arm":"wide","skin":false},{"id":"body/d"}]}},
              {"slotname":"personaProfile3","version":"0.1.0","personaCollection":{"universalApp":[]}},
              {"slotname":"personaProfile4","version":"0.1.0","personaCollection":{"universalApp":[]}},
              {"slotname":"personaProfile5","version":"0.1.0","personaCollection":{"universalApp":[]}},
              {"slotname":"personaProfile","version":"0.1.0","personaCollection":{"universalApp":[
                {"lastUsedPersonaSlot":"persona_profile_persona1"}]}}
            ]}
            """).getAsJsonObject();
        final var wardrobe = BedrockCharacterProfiles.parse(profiles);
        final var alpha = new BedrockCharacterProfiles.WardrobeItem("alpha", "First", "persona_emote", "", "emote-alpha", true, -1, false);
        final var category = List.of(alpha);

        final var moved = BedrockCharacterProfiles.emoteChangeRequest(wardrobe, 1, category, alpha, 2, false)
            .getAsJsonArray("appearanceObjects").get(1).getAsJsonObject().getAsJsonObject("personaAppearance")
            .getAsJsonObject("personaCollection").getAsJsonArray("universalApp");
        assertEquals("/e", moved.get(2).getAsJsonObject().get("id").getAsString());
        assertEquals("emote-alpha/de", moved.get(4).getAsJsonObject().get("id").getAsString());
        assertEquals("emote-alpha/de", BedrockCharacterProfiles.emoteIds(wardrobe.slots().getFirst(), category).getFirst());

        final var added = BedrockCharacterProfiles.emoteChangeRequest(wardrobe, 2, category, alpha, 1, false)
            .getAsJsonArray("appearanceObjects").get(1).getAsJsonObject().getAsJsonObject("personaAppearance")
            .getAsJsonObject("personaCollection").getAsJsonArray("universalApp");
        assertEquals(6, added.size());
        assertEquals("/e", added.get(2).getAsJsonObject().get("id").getAsString());
        assertEquals("emote-alpha/de", added.get(3).getAsJsonObject().get("id").getAsString());
        assertEquals(2, wardrobe.slots().get(1).profile().getAsJsonObject("personaCollection")
            .getAsJsonArray("universalApp").size());

        final var removed = BedrockCharacterProfiles.emoteChangeRequest(wardrobe, 1, category, alpha, 0, true)
            .getAsJsonArray("appearanceObjects").get(1).getAsJsonObject().getAsJsonObject("personaAppearance")
            .getAsJsonObject("personaCollection").getAsJsonArray("universalApp");
        assertEquals("/e", removed.get(2).getAsJsonObject().get("id").getAsString());
        assertEquals("body/d", removed.get(1).getAsJsonObject().get("id").getAsString());
    }

    @Test
    void previewsOnlyTheActivePersonaWithAnEquippedCape() {
        final String cape = "11111111-1111-4111-8111-111111111111";
        final var persona = new BedrockCharacterProfiles.Slot(1, "wide", "", List.of("body/d", cape), "first", new JsonObject());
        final var plain = new BedrockCharacterProfiles.Slot(2, "wide", "", List.of(cape + "/d", "/e"), "second", new JsonObject());
        final var classic = new BedrockCharacterProfiles.Slot(3, "wide", "", List.of(cape), "third",
            JsonParser.parseString("""
                {"personaCollection":{"universalApp":[{"skin":true}]}}
                """).getAsJsonObject());
        final var slots = List.of(persona, plain, classic);
        assertEquals(persona, new BedrockCharacterProfiles.AccountWardrobe(slots, 1, 1, new JsonObject()).capePreview().orElseThrow());
        for (final int active : List.of(0, 2, 3)) {
            assertTrue(new BedrockCharacterProfiles.AccountWardrobe(slots, active, 1, new JsonObject()).capePreview().isEmpty());
        }
    }

    @Test
    void putsCatalogCapesBeforeEmotesAndReplacesTheEquippedCape() throws Exception {
        final JsonObject profiles = JsonParser.parseString("""
            {"result":[
              {"slotname":"personaProfile1","version":"0.1.0","profileHash":"first","personaCollection":{"universalApp":[
                {"arm":"wide","skin":false},{"id":"body/d"},{"id":"emote/de"},
                {"id":"/e"},{"id":"/e"},{"id":"/e"}]}},
              {"slotname":"personaProfile2","version":"0.1.0","profileHash":"second","personaCollection":{"universalApp":[
                {"arm":"wide","skin":false},{"id":"body/d"},
                {"id":"11111111-1111-4111-8111-111111111111"}]}},
              {"slotname":"personaProfile3","version":"0.1.0","personaCollection":{"universalApp":[]}},
              {"slotname":"personaProfile4","version":"0.1.0","personaCollection":{"universalApp":[]}},
              {"slotname":"personaProfile5","version":"0.1.0","personaCollection":{"universalApp":[]}},
              {"slotname":"personaProfile","version":"0.1.0","personaCollection":{"universalApp":[
                {"lastUsedPersonaSlot":"persona_profile_persona1"}]}}
            ]}
            """).getAsJsonObject();
        final var wardrobe = BedrockCharacterProfiles.parse(profiles);
        final var first = new BedrockCharacterProfiles.WardrobeItem("first", "First cape", "persona_capes", "",
            "11111111-1111-4111-8111-111111111111", true, -1, false);
        final var second = new BedrockCharacterProfiles.WardrobeItem("second", "Second cape", "persona_capes", "",
            "22222222-2222-4222-8222-222222222222", true, -1, false);
        final var category = List.of(first, second);

        final var inserted = BedrockCharacterProfiles.capeChangeRequest(wardrobe, 1, category, second, false)
            .getAsJsonArray("appearanceObjects").get(1).getAsJsonObject().getAsJsonObject("personaAppearance")
            .getAsJsonObject("personaCollection").getAsJsonArray("universalApp");
        assertEquals("22222222-2222-4222-8222-222222222222", inserted.get(2).getAsJsonObject().get("id").getAsString());
        assertEquals("emote/de", inserted.get(3).getAsJsonObject().get("id").getAsString());

        final var replaced = BedrockCharacterProfiles.capeChangeRequest(wardrobe, 2, category, second, false)
            .getAsJsonArray("appearanceObjects").get(1).getAsJsonObject().getAsJsonObject("personaAppearance")
            .getAsJsonObject("personaCollection").getAsJsonArray("universalApp");
        assertEquals(3, replaced.size());
        assertEquals("22222222-2222-4222-8222-222222222222", replaced.get(2).getAsJsonObject().get("id").getAsString());

        final var removed = BedrockCharacterProfiles.capeChangeRequest(wardrobe, 2, category, first, true)
            .getAsJsonArray("appearanceObjects").get(1).getAsJsonObject().getAsJsonObject("personaAppearance")
            .getAsJsonObject("personaCollection").getAsJsonArray("universalApp");
        assertEquals(2, removed.size());
        assertEquals("body/d", removed.get(1).getAsJsonObject().get("id").getAsString());
        assertEquals("11111111-1111-4111-8111-111111111111", wardrobe.slots().get(1).pieceIds().getLast());
    }

    @Test
    void changesNativeHeightPairAndArmSizeWithoutAlteringOtherPieces() throws Exception {
        final JsonObject profiles = JsonParser.parseString("""
            {"result":[
              {"slotname":"personaProfile1","version":"0.1.0","profileHash":"first","personaCollection":{"universalApp":[
                {"arm":"wide","cs_arm":"wide","skin":false},
                {"id":"8f96d1f8-e9bb-40d2-acc8-eb79746c5d7c/d"},
                {"id":"1042557f-d1f9-44e3-ba78-f404e8fb7363/d"},
                {"id":"eyes/d","col":["#1","#2","#3","#4"]},
                {"id":"11111111-1111-4111-8111-111111111111"},
                {"id":"emote/de"},{"id":"/e"},{"id":"/e"},{"id":"/e"}]}},
              {"slotname":"personaProfile2","version":"0.1.0","personaCollection":{"universalApp":[]}},
              {"slotname":"personaProfile3","version":"0.1.0","personaCollection":{"universalApp":[]}},
              {"slotname":"personaProfile4","version":"0.1.0","personaCollection":{"universalApp":[]}},
              {"slotname":"personaProfile5","version":"0.1.0","personaCollection":{"universalApp":[]}},
              {"slotname":"personaProfile","version":"0.1.0","personaCollection":{"universalApp":[
                {"lastUsedPersonaSlot":"persona_profile_persona1"}]}}
            ]}
            """).getAsJsonObject();
        final var wardrobe = BedrockCharacterProfiles.parse(profiles);
        assertEquals(BedrockCharacterProfiles.Height.MEDIUM,
            BedrockCharacterProfiles.height(wardrobe.slots().getFirst()).orElseThrow());

        final var changedArm = BedrockCharacterProfiles.armSizeChangeRequest(wardrobe, 1, "slim")
            .getAsJsonArray("appearanceObjects").get(1).getAsJsonObject().getAsJsonObject("personaAppearance")
            .getAsJsonObject("personaCollection").getAsJsonArray("universalApp");
        assertEquals("slim", changedArm.get(0).getAsJsonObject().get("arm").getAsString());
        assertEquals("wide", changedArm.get(0).getAsJsonObject().get("cs_arm").getAsString());
        assertEquals(wardrobe.slots().getFirst().profile().getAsJsonObject("personaCollection")
            .getAsJsonArray("universalApp").get(3), changedArm.get(3));

        final var changedHeight = BedrockCharacterProfiles.heightChangeRequest(wardrobe, 1,
                BedrockCharacterProfiles.Height.TALL)
            .getAsJsonArray("appearanceObjects").get(1).getAsJsonObject().getAsJsonObject("personaAppearance")
            .getAsJsonObject("personaCollection").getAsJsonArray("universalApp");
        assertEquals(9, changedHeight.size());
        assertEquals("eyes/d", changedHeight.get(1).getAsJsonObject().get("id").getAsString());
        assertEquals("11111111-1111-4111-8111-111111111111",
            changedHeight.get(2).getAsJsonObject().get("id").getAsString());
        assertEquals("7b75b1d1-1ff6-4ca7-a8d8-49e5f3b3ff97/d",
            changedHeight.get(3).getAsJsonObject().get("id").getAsString());
        assertEquals("b6e896c8-a385-4284-b1f3-94696698d1e8/d",
            changedHeight.get(4).getAsJsonObject().get("id").getAsString());
        assertEquals("emote/de", changedHeight.get(5).getAsJsonObject().get("id").getAsString());
        assertEquals("/e", changedHeight.get(8).getAsJsonObject().get("id").getAsString());
        assertEquals("wide", wardrobe.slots().getFirst().arm());
    }

}
