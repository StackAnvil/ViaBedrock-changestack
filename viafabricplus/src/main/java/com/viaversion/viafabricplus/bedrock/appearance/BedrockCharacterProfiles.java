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

import net.pistonmaster.stackanvil.persona.ProfileEmotes;

import net.pistonmaster.stackanvil.persona.CharacterProfiles;

import net.pistonmaster.stackanvil.marketplace.OwnedSkinPacks;
import net.pistonmaster.stackanvil.persona.PersonaAssembler;
import net.pistonmaster.stackanvil.persona.PersonaModel;
import net.pistonmaster.stackanvil.persona.PersonaTint;

import net.pistonmaster.stackanvil.persona.PersonaStyle;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.viaversion.viafabricplus.bedrock.ViaFabricPlusBedrock;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.raphimc.minecraftauth.bedrock.BedrockAuthManager;
import net.raphimc.viabedrock.protocol.model.SkinData;

/** Reads the five Character Creator recipes saved to a Bedrock account. */
public final class BedrockCharacterProfiles {

    // Swatches from the native Dressing Room in Bedrock 1.26.51.
    public static final List<String> SKIN_COLORS = List.of(
        "#ffede5f8", "#ffffe1c0", "#ffffd7c0", "#ffebd0b0", "#ffffcd96", "#ffffbba8",
        "#ffee9a73", "#fff1936e", "#ffd8844b", "#ffab7a41", "#ffb37b62", "#ffb9674a",
        "#ff7e5337", "#ff4f3b12", "#ff6a360f", "#ff3e2f16", "#ff38281b", "#ff3e1a0a",
        "#ff281c10", "#ff2a1919", "#ff646775", "#ff9698a2", "#ffed8dac", "#ffbd44b3",
        "#ff792aac", "#ff35399d", "#ff3aafd9", "#ff158991", "#ff546d1b", "#ff70b919",
        "#fff8c627", "#ffd87d3e", "#ffa12722"
    );
    public static final List<String> HAIR_COLORS = List.of(
        "#ffede5f8", "#ffefe1bb", "#fffbe28a", "#ffdfbe7a", "#ffc7962d", "#ffad7a49",
        "#ffeb983f", "#ffe99027", "#ff8a6294", "#ffa1570b", "#ff933f1e", "#ff6e2800",
        "#ff441600", "#ff7b5028", "#ff654529", "#ff442711", "#ff2e180e", "#ff2f2f2f",
        "#ff2c1a1a", "#ff202832", "#ff281928", "#ff1b110d", "#ff646775", "#ff9698a2",
        "#ffed8dac", "#ffbd44b3", "#ff792aac", "#ff35399d", "#ff3aafd9", "#ff158991",
        "#ff546d1b", "#ff70b919", "#fff8c627", "#ffd87d3e", "#ffa12722"
    );
    public static final List<String> EYE_COLORS = List.of(
        "#ffe9ecec", "#ff86baea", "#ff5c82a4", "#ff94a7b7", "#ff523d89", "#ff1b2e3f",
        "#ffa7cb96", "#ff78946c", "#ffaabd52", "#ff236224", "#ff3d5732", "#ff436753",
        "#ffbc8c70", "#ffaa8c3b", "#ff514613", "#ff582c1d", "#ff79482a", "#ff381d00",
        "#ff240303", "#ff692b34", "#ff3e4447", "#ff8e8e86", "#ffed8dac", "#ffbd44b3",
        "#ff792aac", "#ff35399d", "#ff3aafd9", "#ff158991", "#ff546d1b", "#ff70b919",
        "#fff8c627", "#ffd87d3e", "#ffa12722", "#ff141519"
    );
    public static final List<String> SCLERA_COLORS = List.of(
        "#ffe9ecec", "#fff3e3cf", "#ffd1b99c", "#ffa9957d", "#ff86baea", "#ff5c82a4",
        "#ff94a7b7", "#ff1b2e3f", "#ffa7cb96", "#ff78946c", "#ffaabd52", "#ff3d5732",
        "#ffbc8c70", "#ffaa8c3b", "#ff514613", "#ff79482a", "#ff472210", "#ffd3cbc6",
        "#ff8e8e86", "#ffed8dac", "#ffbd44b3", "#ff792aac", "#ff35399d", "#ff3aafd9",
        "#ff158991", "#ff546d1b", "#ff70b919", "#fff8c627", "#ffd87d3e", "#ffa12722",
        "#ff141519"
    );
    public static final List<String> MOUTH_COLORS =
            List.of(
                    "#ffede5f8",
                    "#ffffe1c0",
                    "#ffe57f61",
                    "#ffffcd96",
                    "#ffefbbb1",
                    "#ffffbba8",
                    "#ffee9a73",
                    "#ffff8769",
                    "#ffab7a41",
                    "#ffaa613f",
                    "#ff4f3b12",
                    "#ff774320",
                    "#ff3e2f16",
                    "#ff45220e",
                    "#ff302218",
                    "#ff2a1919",
                    "#ff646775",
                    "#ff9698a2",
                    "#ffed8dac",
                    "#ffbd44b3",
                    "#ff792aac",
                    "#ff35399d",
                    "#ff3aafd9",
                    "#ff158991",
                    "#ff546d1b",
                    "#ff70b919",
                    "#fff8c627",
                    "#ffd87d3e",
                    "#ffa12722");
    // Preset appearances from the nine default characters bundled with Bedrock 1.26.51.
    private static final Map<Starter, JsonObject> STARTER_CHARACTERS = loadStarterCharacters();
    private static final URI PROFILES = URI.create("https://persona-secondary.franchise.minecraft-services.net/api/v1.0/appearance/retrieve"
        + "?profilenames=personaProfile1&profilenames=personaProfile2&profilenames=personaProfile3"
        + "&profilenames=personaProfile4&profilenames=personaProfile5&profilenames=personaProfile");
    private static final URI APPEARANCE = URI.create("https://persona-secondary.franchise.minecraft-services.net/api/v1.0/appearance");
    private static final URI STORE = URI.create("https://store.mktpl.minecraft-services.net/api/v2.0/layout/pages/");
    private static final URI AVATAR = URI.create("https://persona-secondary.franchise.minecraft-services.net/api/v1.0/profile/image/avatar");
    private static final URI MODEL = URI.create("https://persona-secondary.franchise.minecraft-services.net/api/v1.0/profile/image/ModelBinary");
    private static final Pattern CAPE_ID = Pattern.compile("[0-9a-fA-F]{8}(?:-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}");
    private static final Pattern CLASSIC_ID = Pattern.compile("([0-9a-fA-F]{8}(?:-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12})\\.([0-9]+)");
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    private BedrockCharacterProfiles() {
    }

    private static Map<Starter, JsonObject> loadStarterCharacters() {
        final Map<Starter, JsonObject> characters = new EnumMap<>(Starter.class);
        final var input = BedrockCharacterProfiles.class.getResourceAsStream(
            "/assets/viafabricplus-bedrock/character-presets.json");
        if (input == null) {
            throw new IllegalStateException("The Bedrock starter character catalog is missing");
        }
        try (var reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
            final JsonObject catalog = JsonParser.parseReader(reader).getAsJsonObject();
            for (final JsonElement element : catalog.getAsJsonArray("presets")) {
                final JsonObject preset = element.getAsJsonObject();
                final Starter starter = Starter.valueOf(string(preset, "name").toUpperCase(Locale.ROOT));
                final JsonObject recipe = new JsonObject();
                recipe.add("version", catalog.get("version").deepCopy());
                final JsonObject collection = new JsonObject();
                collection.add("universalApp", preset.getAsJsonArray("appearance").deepCopy());
                recipe.add("personaCollection", collection);
                characters.put(starter, recipe);
            }
        } catch (final IOException e) {
            throw new IllegalStateException("Could not load the Bedrock starter characters", e);
        }
        if (characters.size() != Starter.values().length) {
            throw new IllegalStateException("The Bedrock starter character catalog is incomplete");
        }
        return Map.copyOf(characters);
    }

    public static CompletableFuture<AccountWardrobe> load(final BedrockAuthManager account) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return loadNow(account);
            } catch (final Exception e) {
                throw new IllegalStateException("Could not load Bedrock character profiles", e);
            }
        });
    }

    public static CompletableFuture<AccountWardrobe> selectSlot(final BedrockAuthManager account, final int slotNumber) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                final AccountWardrobe current = loadNow(account);
                final JsonObject requestBody = selectionRequest(current, slotNumber);
                final String authorization = account.getMinecraftSession().getUpToDate().getAuthorizationHeader();
                final HttpRequest request = HttpRequest.newBuilder(APPEARANCE)
                    .timeout(Duration.ofSeconds(15))
                    .header("Authorization", authorization)
                    .header("session-id", UUID.randomUUID().toString())
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .PUT(HttpRequest.BodyPublishers.ofString(requestBody.toString())).build();
                final JsonObject response = send(request);
                final JsonObject hashes = object(object(response, "result"), "profileHashes");
                if (!hashes.has("PlayerProfileHash_personaProfile")
                    || !hashes.has("PlayerProfileHash_personaProfile" + slotNumber)) {
                    throw new IOException("Bedrock did not confirm the selected character slot");
                }
                final ParsedProfiles refreshed = parseProfiles(readProfiles(account));
                if (refreshed.activeSlot() != slotNumber) {
                    throw new IOException("Bedrock did not save the selected character slot");
                }
                return new AccountWardrobe(refreshed.slots(), refreshed.activeSlot(),
                    refreshed.profileVersion(), refreshed.settings());
            } catch (final Exception e) {
                throw new IllegalStateException("Could not select a Bedrock character slot", e);
            }
        });
    }

    public static CompletableFuture<AccountWardrobe> changePiece(final BedrockAuthManager account, final int slotNumber,
                                                                       final String expectedProfileHash,
                                                                       final List<WardrobeItem> categoryItems,
                                                                       final WardrobeItem selectedItem, final boolean remove) {
        return updateProfile(account, slotNumber, expectedProfileHash,
            current -> pieceChangeRequest(current, slotNumber, categoryItems, selectedItem, remove));
    }

    public static CompletableFuture<AccountWardrobe> changeLimb(final BedrockAuthManager account, final int slotNumber,
                                                               final String expectedProfileHash, final List<WardrobeItem> categoryItems,
                                                               final WardrobeItem selectedItem, final BedrockLimbSide side, final boolean remove) {
        return updateProfile(account, slotNumber, expectedProfileHash,
            current -> limbChangeRequest(current, slotNumber, categoryItems, selectedItem, side, remove));
    }

    public static boolean canEditLimbSides(final AccountWardrobe wardrobe, final Slot slot,
                                            final List<WardrobeItem> categoryItems, final WardrobeItem item) {
        if (!("persona_arms".equals(item.type()) || "persona_legs".equals(item.type()))
            || !item.canEquip()) {
            return false;
        }
        try {
            if (!BedrockLimbSide.supportsSides(string(recipeFor(wardrobe, item), "id"))) {
                return false;
            }
        } catch (final IOException _) {
            return false;
        }
        return slot.pieceIds().stream().filter(id -> categoryItems.stream().anyMatch(piece -> piece.matches(id)))
            .allMatch(BedrockLimbSide::supportsSides);
    }

    public static boolean limbEquipped(final Slot slot, final WardrobeItem item, final BedrockLimbSide side) {
        int mask = 0;
        for (final String id : slot.pieceIds()) {
            if (item.matches(id)) {
                mask |= BedrockLimbSide.fromRecipe(id).mask();
            }
        }
        return (mask & side.mask()) == side.mask();
    }

    public static boolean canResetLimb(final Slot slot, final Category category,
                                      final List<WardrobeItem> items, final BedrockLimbSide side) {
        if (!slot.occupied() || !(category == Category.ARMS || category == Category.LEGS)
            || items.isEmpty() || items.stream().anyMatch(item ->
                !(category == Category.ARMS ? "persona_arms" : "persona_legs").equals(item.type()))) {
            return false;
        }
        final List<String> equipped = slot.pieceIds().stream()
            .filter(id -> items.stream().anyMatch(item -> item.matches(id))).toList();
        return equipped.stream().allMatch(BedrockLimbSide::supportsSides)
            && equipped.stream().anyMatch(id -> (BedrockLimbSide.fromRecipe(id).mask() & side.mask()) != 0);
    }

    public static CompletableFuture<AccountWardrobe> resetLimb(final BedrockAuthManager account,
                                                               final int slotNumber, final String expectedProfileHash,
                                                               final Category category, final List<WardrobeItem> items,
                                                               final BedrockLimbSide side) {
        return updateProfile(account, slotNumber, expectedProfileHash,
            current -> limbResetRequest(current, slotNumber, category, items, side));
    }

    public static CompletableFuture<AccountWardrobe> changeEmote(final BedrockAuthManager account, final int slotNumber,
                                                                       final String expectedProfileHash,
                                                                       final List<WardrobeItem> categoryItems,
                                                                       final WardrobeItem selectedItem, final int wheelSlot,
                                                                       final boolean remove) {
        return updateProfile(account, slotNumber, expectedProfileHash,
            current -> emoteChangeRequest(current, slotNumber, categoryItems, selectedItem, wheelSlot, remove));
    }

    public static CompletableFuture<AccountWardrobe> changeCape(final BedrockAuthManager account, final int slotNumber,
                                                                  final String expectedProfileHash,
                                                                  final List<WardrobeItem> categoryItems,
                                                                  final WardrobeItem selectedItem, final boolean remove) {
        return updateProfile(account, slotNumber, expectedProfileHash,
            current -> capeChangeRequest(current, slotNumber, categoryItems, selectedItem, remove));
    }

    public static CompletableFuture<AccountWardrobe> changeArmSize(final BedrockAuthManager account, final int slotNumber,
                                                                    final String expectedProfileHash, final String armSize) {
        return updateProfile(account, slotNumber, expectedProfileHash,
            current -> armSizeChangeRequest(current, slotNumber, armSize));
    }

    public static CompletableFuture<AccountWardrobe> changeHeight(final BedrockAuthManager account, final int slotNumber,
                                                                   final String expectedProfileHash, final Height height) {
        return updateProfile(account, slotNumber, expectedProfileHash,
            current -> heightChangeRequest(current, slotNumber, height));
    }

    public static CompletableFuture<AccountWardrobe> changeColor(final BedrockAuthManager account, final int slotNumber,
                                                                  final String expectedProfileHash, final ColorTarget target,
                                                                  final String color, final List<WardrobeItem> categoryItems) {
        return load(account).thenCompose(current -> {
            try {
                colorChangeRequest(current, slotNumber, target, color, categoryItems);
                final Slot slot = current.slots().get(slotNumber - 1);
                if (!slot.profileHash().equals(expectedProfileHash)) {
                    throw new IOException("This character changed on your account. Refresh before editing it");
                }
                return loadColorTargets(account, slot, List.of(target), categoryItems);
            } catch (final IOException e) {
                return CompletableFuture.<List<ColorTarget>>failedFuture(e);
            }
        }).thenCompose(available -> {
            if (!available.contains(target)) {
                return CompletableFuture.failedFuture(new IOException("The equipped character piece does not allow this color change"));
            }
            // Asset acquisition can take time. Read and check the profile again immediately before saving.
            return updateProfile(account, slotNumber, expectedProfileHash,
                current -> colorChangeRequest(current, slotNumber, target, color, categoryItems));
        });
    }

    public static CompletableFuture<List<ColorTarget>> loadColorTargets(final BedrockAuthManager account, final Slot slot,
                                                                       final List<ColorTarget> requested,
                                                                       final List<WardrobeItem> categoryItems) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return BedrockPersonaColors.load(account, slot, requested, categoryItems);
            } catch (final IOException e) {
                throw new IllegalStateException("Could not load Bedrock character colors", e);
            }
        });
    }

    public static CompletableFuture<AccountWardrobe> copyActiveToSlot(final BedrockAuthManager account, final int slotNumber,
                                                                       final String expectedProfileHash) {
        return updateProfile(account, slotNumber, expectedProfileHash,
            current -> copyActiveRequest(current, slotNumber));
    }

    public static CompletableFuture<AccountWardrobe> createStarterCharacter(final BedrockAuthManager account, final int slotNumber,
                                                                             final String expectedProfileHash, final Starter starter) {
        return updateProfile(account, slotNumber, expectedProfileHash,
            current -> createStarterRequest(current, slotNumber, starter));
    }

    public static CompletableFuture<AccountWardrobe> deleteSlot(final BedrockAuthManager account, final int slotNumber,
                                                                  final String expectedProfileHash) {
        return updateProfile(account, slotNumber, expectedProfileHash,
            current -> deleteRequest(current, slotNumber));
    }

    private static CompletableFuture<AccountWardrobe> updateProfile(final BedrockAuthManager account, final int slotNumber,
                                                                     final String expectedProfileHash, final ProfileEdit edit) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                if (slotNumber < 1 || slotNumber > 5) {
                    throw new IOException("Character slot is out of range");
                }
                final AccountWardrobe current = loadNow(account);
                if (!current.slots().get(slotNumber - 1).profileHash().equals(expectedProfileHash)) {
                    throw new IOException("This character changed on your account. Refresh before editing it");
                }
                final JsonObject requestBody = edit.apply(current);
                final String authorization = account.getMinecraftSession().getUpToDate().getAuthorizationHeader();
                final HttpRequest request = HttpRequest.newBuilder(APPEARANCE)
                    .timeout(Duration.ofSeconds(15))
                    .header("Authorization", authorization)
                    .header("session-id", UUID.randomUUID().toString())
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .PUT(HttpRequest.BodyPublishers.ofString(requestBody.toString())).build();
                final JsonObject hashes = object(object(send(request), "result"), "profileHashes");
                if (!hashes.has("PlayerProfileHash_personaProfile")
                    || !hashes.has("PlayerProfileHash_personaProfile" + slotNumber)) {
                    throw new IOException("Bedrock did not confirm the character edit");
                }
                final AccountWardrobe refreshed = parse(readProfiles(account));
                final JsonObject expectedSettings = requestBody.getAsJsonArray("appearanceObjects").get(0)
                    .getAsJsonObject().getAsJsonObject("personaAppearance").getAsJsonObject("personaCollection");
                if (!expectedSettings.equals(refreshed.settingsProfile().getAsJsonObject("personaCollection"))) {
                    throw new IOException("Bedrock did not save the active character slot");
                }
                final JsonObject expected = requestBody.getAsJsonArray("appearanceObjects").get(1)
                    .getAsJsonObject().getAsJsonObject("personaAppearance").getAsJsonObject("personaCollection");
                if (!expected.equals(refreshed.slots().get(slotNumber - 1).profile().getAsJsonObject("personaCollection"))) {
                    throw new IOException("Bedrock did not save the character edit");
                }
                return refreshed;
            } catch (final Exception e) {
                throw new IllegalStateException("Could not edit the Bedrock character", e);
            }
        });
    }

    private static AccountWardrobe loadNow(final BedrockAuthManager account) throws IOException, InterruptedException {
        return parse(readProfiles(account));
    }

    static AccountWardrobe parse(final JsonObject profiles) throws IOException {
        final ParsedProfiles parsed = parseProfiles(profiles);
        return new AccountWardrobe(parsed.slots(), parsed.activeSlot(), parsed.profileVersion(), parsed.settings());
    }

    private static JsonObject readProfiles(final BedrockAuthManager account) throws IOException, InterruptedException {
        final String authorization = account.getMinecraftSession().getUpToDate().getAuthorizationHeader();
        final HttpRequest profilesRequest = HttpRequest.newBuilder(PROFILES)
            .timeout(Duration.ofSeconds(15))
            .header("Authorization", authorization)
            .header("session-id", UUID.randomUUID().toString())
            .header("Accept", "application/json")
            .GET().build();
        return send(profilesRequest);
    }

    static JsonObject selectionRequest(final AccountWardrobe wardrobe, final int slotNumber) throws IOException {
        return CharacterProfiles.selectionRequest(profiles(wardrobe), slotNumber);
    }

    public static CompletableFuture<AccountWardrobe> selectClassic(final BedrockAuthManager account,
                                                                  final OwnedSkinPacks.Item owned,
                                                                  final BedrockClassicSkinPack pack,
                                                                  final BedrockClassicSkinPack.Skin skin) {
        if (!pack.skins().contains(skin) || !owned.packId().equals(skin.packId()) || skin.skinId().isBlank()) {
            return CompletableFuture.failedFuture(new IOException("Invalid account skin selection"));
        }
        return load(account).thenCompose(before -> {
            final int slot = before.activeSlot();
            if (slot < 1 || slot > before.slots().size()) {
                return CompletableFuture.failedFuture(new IOException("Select a character slot first"));
            }
            return updateProfile(account, slot, before.slots().get(slot - 1).profileHash(), current -> {
                if (current.activeSlot() != slot) {
                    throw new IOException("The active character changed. Select the skin again");
                }
                if (!current.slots().get(slot - 1).profile().getAsJsonObject("personaCollection")
                    .equals(before.slots().get(slot - 1).profile().getAsJsonObject("personaCollection"))) {
                    throw new IOException("This character changed on your account. Select the skin again");
                }
                return classicSelectionRequest(current, slot, skin);
            });
        });
    }

    static JsonObject classicSelectionRequest(final AccountWardrobe wardrobe, final int slotNumber,
                                              final BedrockClassicSkinPack.Skin skin) throws IOException {
        if (slotNumber < 1 || slotNumber > wardrobe.slots().size() || skin.skinId().isBlank() || skin.index() < 0) {
            throw new IOException("Invalid account skin selection");
        }
        final JsonObject edited = wardrobe.slots().get(slotNumber - 1).profile().deepCopy();
        final JsonObject collection = object(edited, "personaCollection");
        final JsonArray entries = array(collection, "universalApp");
        if (entries.isEmpty() || !entries.get(0).isJsonObject() || !entries.get(0).getAsJsonObject().has("skin")) {
            throw new IOException("Create a character before selecting an account skin");
        }
        final JsonObject header = entries.get(0).getAsJsonObject();
        header.addProperty("skin", true);
        header.addProperty("cs_arm", skin.slim() ? "slim" : "wide");
        edited.addProperty("version", "0.1.0");
        final JsonArray retained = new JsonArray();
        for (final var entry : entries) {
            if (!entry.isJsonObject() || !CLASSIC_ID.matcher(string(entry.getAsJsonObject(), "id")).matches()) {
                retained.add(entry.deepCopy());
            }
        }
        final JsonObject selected = new JsonObject();
        selected.addProperty("id", skin.recipeId());
        retained.add(selected);
        collection.add("universalApp", retained);
        return editRequest(slotNumber, settingsForSlot(wardrobe, slotNumber), edited);
    }

    static JsonObject copyActiveRequest(final AccountWardrobe wardrobe, final int slotNumber) throws IOException {
        return CharacterProfiles.copyActiveRequest(profiles(wardrobe), slotNumber);
    }

    static JsonObject createStarterRequest(final AccountWardrobe wardrobe, final int slotNumber,
                                           final Starter starter) throws IOException {
        requireEmptySlot(wardrobe, slotNumber);
        return editRequest(slotNumber, settingsForSlot(wardrobe, slotNumber), STARTER_CHARACTERS.get(starter));
    }

    private static void requireEmptySlot(final AccountWardrobe wardrobe, final int slotNumber) throws IOException {
        CharacterProfiles.requireEmptySlot(profiles(wardrobe), slotNumber);
    }

    static JsonObject deleteRequest(final AccountWardrobe wardrobe, final int slotNumber) throws IOException {
        return CharacterProfiles.deleteRequest(profiles(wardrobe), slotNumber);
    }

    private static JsonObject settingsForSlot(final AccountWardrobe wardrobe, final int slotNumber) throws IOException {
        return CharacterProfiles.settingsForSlot(profiles(wardrobe), slotNumber);
    }

    static JsonObject pieceChangeRequest(final AccountWardrobe wardrobe, final int slotNumber,
                                         final List<WardrobeItem> categoryItems, final WardrobeItem selectedItem,
                                         final boolean remove) throws IOException {
        if (!remove && !selectedItem.canEquip()) {
            throw new IOException("Acquire this wardrobe item before equipping it");
        }
        if (slotNumber < 1 || slotNumber > wardrobe.slots().size() || !categoryItems.contains(selectedItem)) {
            throw new IOException("Invalid character piece selection");
        }
        final Slot target = wardrobe.slots().get(slotNumber - 1);
        if (!target.occupied()) {
            throw new IOException("Create a character before editing its pieces");
        }
        final JsonObject edited = target.profile().deepCopy();
        final JsonArray entries = array(object(edited, "personaCollection"), "universalApp");
        final int existing = matchingPieceIndex(entries, categoryItems);
        final String existingId = existing < 0 ? "" : string(entries.get(existing).getAsJsonObject(), "id");
        if (remove) {
            if (existing < 0 || !selectedItem.matches(existingId)) {
                throw new IOException("This piece is not equipped in the selected character");
            }
            entries.remove(existing);
        } else {
            if (selectedItem.matches(existingId)) {
                throw new IOException("This piece is already equipped");
            }
            JsonObject source = null;
            for (final Slot slot : wardrobe.slots()) {
                for (final JsonElement entry : array(object(slot.profile(), "personaCollection"), "universalApp")) {
                    if (entry.isJsonObject() && selectedItem.matches(string(entry.getAsJsonObject(), "id"))) {
                        source = entry.getAsJsonObject();
                        break;
                    }
                }
                if (source != null) {
                    break;
                }
            }
            if (source == null) {
                source = presetPiece(selectedItem);
            }
            if (source == null) {
                source = catalogRecipe(selectedItem);
                if (existing >= 0 && entries.get(existing).getAsJsonObject().has("col")) {
                    source.add("col", entries.get(existing).getAsJsonObject().get("col").deepCopy());
                }
            }
            if (existing < 0) {
                final int wheel = emoteStart(entries, List.of());
                if (wheel < 0) {
                    entries.add(source.deepCopy());
                } else {
                    final JsonArray reordered = new JsonArray();
                    for (int index = 0; index <= entries.size(); index++) {
                        if (index == wheel) {
                            reordered.add(source.deepCopy());
                        }
                        if (index < entries.size()) {
                            reordered.add(entries.get(index));
                        }
                    }
                    object(edited, "personaCollection").add("universalApp", reordered);
                }
            } else {
                entries.set(existing, source.deepCopy());
            }
        }
        return personaEditRequest(wardrobe, slotNumber, edited);
    }

    static JsonObject limbChangeRequest(final AccountWardrobe wardrobe, final int slotNumber,
                                       final List<WardrobeItem> categoryItems, final WardrobeItem selectedItem,
                                       final BedrockLimbSide side, final boolean remove) throws IOException {
        if (!remove && !selectedItem.canEquip()) {
            throw new IOException("Acquire this wardrobe item before equipping it");
        }
        final String type = selectedItem.type();
        if (slotNumber < 1 || slotNumber > wardrobe.slots().size() || !categoryItems.contains(selectedItem)
            || !("persona_arms".equals(type) || "persona_legs".equals(type))
            || categoryItems.stream().anyMatch(item -> !type.equals(item.type()))) {
            throw new IOException("Invalid character limb selection");
        }
        final Slot slot = wardrobe.slots().get(slotNumber - 1);
        if (!slot.occupied()) {
            throw new IOException("Create a character before editing its limbs");
        }
        if (remove && !limbEquipped(slot, selectedItem, side)) {
            throw new IOException("This piece is not equipped on the selected limbs");
        }
        final JsonObject edited = slot.profile().deepCopy();
        final JsonArray entries = array(object(edited, "personaCollection"), "universalApp");
        JsonObject source = null;
        JsonElement previousColors = null;
        for (final JsonElement element : entries) {
            final JsonObject entry = element.getAsJsonObject();
            final String id = string(entry, "id");
            final boolean category = categoryItems.stream().anyMatch(item -> item.matches(id));
            if (!category || remove && !selectedItem.matches(id)) {
                continue;
            }
            if (selectedItem.matches(id)) {
                source = entry.deepCopy();
            }
            final int mask = BedrockLimbSide.fromRecipe(id).mask();
            if ((mask & side.mask()) != 0 && entry.has("col")) {
                previousColors = entry.get("col");
            }
        }
        final JsonArray kept = withoutLimbSide(entries,
            id -> categoryItems.stream().anyMatch(item -> item.matches(id))
                && (!remove || selectedItem.matches(id)), side);
        if (!remove) {
            if (source == null) {
                source = recipeFor(wardrobe, selectedItem).deepCopy();
            }
            source.addProperty("id", side.recipe(string(source, "id")));
            if (!source.has("col") && previousColors != null) {
                source.add("col", previousColors.deepCopy());
            }
            final int wheel = emoteStart(kept, List.of());
            kept.asList().add(wheel < 0 ? kept.size() : wheel, source);
        }
        object(edited, "personaCollection").add("universalApp", kept);
        return personaEditRequest(wardrobe, slotNumber, edited);
    }

    static JsonObject limbResetRequest(final AccountWardrobe wardrobe, final int slotNumber,
                                       final Category category, final List<WardrobeItem> items,
                                       final BedrockLimbSide side) throws IOException {
        if (slotNumber < 1 || slotNumber > wardrobe.slots().size()
            || !canResetLimb(wardrobe.slots().get(slotNumber - 1), category, items, side)) {
            throw new IOException("This character has no removable piece on the selected limbs");
        }
        final JsonObject edited = wardrobe.slots().get(slotNumber - 1).profile().deepCopy();
        final JsonObject collection = object(edited, "personaCollection");
        collection.add("universalApp", withoutLimbSide(array(collection, "universalApp"),
            id -> items.stream().anyMatch(item -> item.matches(id)), side));
        return personaEditRequest(wardrobe, slotNumber, edited);
    }

    private static JsonArray withoutLimbSide(final JsonArray entries, final Predicate<String> matches,
                                             final BedrockLimbSide side) throws IOException {
        final JsonArray kept = new JsonArray();
        for (final JsonElement element : entries) {
            final JsonObject entry = element.getAsJsonObject().deepCopy();
            final String id = string(entry, "id");
            if (!matches.test(id)) {
                kept.add(entry);
                continue;
            }
            final int remaining = BedrockLimbSide.fromRecipe(id).mask() & ~side.mask();
            if (remaining != 0) {
                entry.addProperty("id", BedrockLimbSide.fromMask(remaining).recipe(id));
                kept.add(entry);
            }
        }
        return kept;
    }

    static JsonObject emoteChangeRequest(final AccountWardrobe wardrobe, final int slotNumber,
                                         final List<WardrobeItem> categoryItems, final WardrobeItem selectedItem,
                                         final int wheelSlot, final boolean remove) throws IOException {
        if (!remove && !selectedItem.canEquip()) {
            throw new IOException("Acquire this wardrobe item before equipping it");
        }
        if (slotNumber < 1 || slotNumber > wardrobe.slots().size() || wheelSlot < 0 || wheelSlot >= 4
            || !categoryItems.contains(selectedItem) || categoryItems.stream().anyMatch(item -> !"persona_emote".equals(item.type()))) {
            throw new IOException("Invalid emote selection");
        }
        final Slot target = wardrobe.slots().get(slotNumber - 1);
        if (!target.occupied()) {
            throw new IOException("Create a character before editing its emotes");
        }
        final JsonObject edited = target.profile().deepCopy();
        JsonArray entries = array(object(edited, "personaCollection"), "universalApp");
        int start = emoteStart(entries, categoryItems);
        if (start < 0) {
            start = emoteEnd(entries);
            final JsonArray reordered = new JsonArray();
            for (int index = 0; index <= entries.size(); index++) {
                if (index == start) {
                    for (int wheel = 0; wheel < 4; wheel++) {
                        reordered.add(emptyEmote());
                    }
                }
                if (index < entries.size()) {
                    reordered.add(entries.get(index).deepCopy());
                }
            }
            object(edited, "personaCollection").add("universalApp", reordered);
            entries = reordered;
        } else if (emoteEnd(entries) - start != 4) {
            throw new IOException("This character has an incomplete emote wheel");
        }
        final String equippedId = string(entries.get(start + wheelSlot).getAsJsonObject(), "id");
        if (remove) {
            if (!selectedItem.matches(equippedId)) {
                throw new IOException("This emote is not in the selected wheel position");
            }
            entries.set(start + wheelSlot, emptyEmote());
        } else {
            if (selectedItem.matches(equippedId)) {
                throw new IOException("This emote is already in the selected wheel position");
            }
            final JsonObject source = recipeFor(wardrobe, selectedItem).deepCopy();
            for (int index = 0; index < 4; index++) {
                if (selectedItem.matches(string(entries.get(start + index).getAsJsonObject(), "id"))) {
                    entries.set(start + index, emptyEmote());
                }
            }
            entries.set(start + wheelSlot, source.deepCopy());
        }
        return editRequest(wardrobe, slotNumber, edited);
    }

    static JsonObject capeChangeRequest(final AccountWardrobe wardrobe, final int slotNumber,
                                        final List<WardrobeItem> categoryItems, final WardrobeItem selectedItem,
                                        final boolean remove) throws IOException {
        if (!remove && !selectedItem.canEquip()) {
            throw new IOException("Acquire this wardrobe item before equipping it");
        }
        if (slotNumber < 1 || slotNumber > wardrobe.slots().size() || !categoryItems.contains(selectedItem)
            || categoryItems.stream().anyMatch(item -> !"persona_capes".equals(item.type()))) {
            throw new IOException("Invalid cape selection");
        }
        final Slot target = wardrobe.slots().get(slotNumber - 1);
        if (!target.occupied()) {
            throw new IOException("Create a character before editing its cape");
        }
        final JsonObject edited = target.profile().deepCopy();
        final JsonObject collection = object(edited, "personaCollection");
        final JsonArray entries = array(collection, "universalApp");
        int existing = -1;
        for (int index = 0; index < entries.size(); index++) {
            if (entries.get(index).isJsonObject()
                && CAPE_ID.matcher(string(entries.get(index).getAsJsonObject(), "id")).matches()) {
                if (existing >= 0) {
                    throw new IOException("This character has multiple saved capes");
                }
                existing = index;
            }
        }
        if (remove) {
            if (existing < 0 || !selectedItem.matches(string(entries.get(existing).getAsJsonObject(), "id"))) {
                throw new IOException("This cape is not equipped in the selected character");
            }
            entries.remove(existing);
        } else {
            if (!CAPE_ID.matcher(selectedItem.packId()).matches()) {
                throw new IOException("This cape has no complete pack ID");
            }
            if (existing >= 0 && selectedItem.matches(string(entries.get(existing).getAsJsonObject(), "id"))) {
                throw new IOException("This cape is already equipped");
            }
            final JsonObject cape = new JsonObject();
            cape.addProperty("id", selectedItem.packId());
            if (existing >= 0) {
                entries.set(existing, cape);
            } else {
                final int emotes = emoteStart(entries, List.of());
                final int insertion = emotes < 0 ? entries.size() : emotes;
                final JsonArray reordered = new JsonArray();
                for (int index = 0; index <= entries.size(); index++) {
                    if (index == insertion) {
                        reordered.add(cape);
                    }
                    if (index < entries.size()) {
                        reordered.add(entries.get(index).deepCopy());
                    }
                }
                collection.add("universalApp", reordered);
            }
        }
        return editRequest(wardrobe, slotNumber, edited);
    }

    public static Optional<Height> height(final Slot slot) {
        Height selected = null;
        for (final Height option : Height.values()) {
            if (slot.pieceIds().contains(option.firstId) && slot.pieceIds().contains(option.secondId)) {
                if (selected != null) {
                    return Optional.empty();
                }
                selected = option;
            }
        }
        return Optional.ofNullable(selected);
    }

    static JsonObject armSizeChangeRequest(final AccountWardrobe wardrobe, final int slotNumber,
                                           final String armSize) throws IOException {
        return CharacterProfiles.armSizeChangeRequest(profiles(wardrobe), slotNumber, armSize);
    }

    static JsonObject heightChangeRequest(final AccountWardrobe wardrobe, final int slotNumber,
                                          final Height height) throws IOException {
        if (slotNumber < 1 || slotNumber > wardrobe.slots().size() || height == null) {
            throw new IOException("Invalid character height");
        }
        final Slot target = wardrobe.slots().get(slotNumber - 1);
        final Height previous = height(target).orElseThrow(() -> new IOException("This character has no known height recipe"));
        if (previous == height) {
            throw new IOException("This height is already equipped");
        }
        final JsonObject edited = target.profile().deepCopy();
        final JsonObject collection = object(edited, "personaCollection");
        final JsonArray entries = array(collection, "universalApp");
        final JsonArray remaining = new JsonArray();
        int removed = 0;
        for (final JsonElement entry : entries) {
            if (!entry.isJsonObject()) {
                remaining.add(entry.deepCopy());
                continue;
            }
            final String id = string(entry.getAsJsonObject(), "id");
            if (previous.contains(id)) {
                removed++;
            } else {
                for (final Height option : Height.values()) {
                    if (option.contains(id)) {
                        throw new IOException("This character has conflicting height entries");
                    }
                }
                remaining.add(entry.deepCopy());
            }
        }
        if (removed != 2) {
            throw new IOException("This character has an incomplete height recipe");
        }
        final int emotes = emoteStart(remaining, List.of());
        final int insertion = emotes < 0 ? remaining.size() : emotes;
        final JsonArray reordered = new JsonArray();
        for (int index = 0; index <= remaining.size(); index++) {
            if (index == insertion) {
                final JsonObject first = new JsonObject();
                first.addProperty("id", height.firstId);
                reordered.add(first);
                final JsonObject second = new JsonObject();
                second.addProperty("id", height.secondId);
                reordered.add(second);
            }
            if (index < remaining.size()) {
                reordered.add(remaining.get(index));
            }
        }
        collection.add("universalApp", reordered);
        return personaEditRequest(wardrobe, slotNumber, edited);
    }

    public static List<String> emoteIds(final AccountWardrobe wardrobe, final List<WardrobeItem> categoryItems) {
        return wardrobe.activeSlot() < 1 ? defaultEmoteIds()
                : emoteIds(wardrobe.slots().get(wardrobe.activeSlot() - 1), categoryItems);
    }

    public static List<String> emoteIds(final Slot slot, final List<WardrobeItem> categoryItems) {
        return emoteIds(slot.profile(), categoryItems);
    }

    static List<String> defaultEmoteIds() {
        return emoteIds(STARTER_CHARACTERS.get(Starter.STEVE), List.of());
    }

    private static List<String> emoteIds(final JsonObject profile, final List<WardrobeItem> categoryItems) {
        final JsonArray entries = array(object(profile, "personaCollection"), "universalApp");
        final int start = emoteStart(entries, categoryItems);
        final List<String> ids = new ArrayList<>(4);
        for (int index = 0; index < 4; index++) {
            ids.add(start < 0 || start + index >= emoteEnd(entries) ? ""
                : string(entries.get(start + index).getAsJsonObject(), "id"));
        }
        return List.copyOf(ids);
    }

    public static boolean hasPresetPiece(final WardrobeItem item) {
        return presetPiece(item) != null;
    }

    private static JsonObject presetPiece(final WardrobeItem item) {
        for (final Starter starter : Starter.values()) {
            for (final JsonElement entry : array(object(STARTER_CHARACTERS.get(starter), "personaCollection"), "universalApp")) {
                if (entry.isJsonObject() && item.matches(string(entry.getAsJsonObject(), "id"))) {
                    return entry.getAsJsonObject();
                }
            }
        }
        return null;
    }

    private static JsonObject recipeFor(final AccountWardrobe wardrobe, final WardrobeItem item) throws IOException {
        for (final Slot slot : wardrobe.slots()) {
            for (final JsonElement entry : array(object(slot.profile(), "personaCollection"), "universalApp")) {
                if (entry.isJsonObject() && item.matches(string(entry.getAsJsonObject(), "id"))) {
                    return entry.getAsJsonObject();
                }
            }
        }
        final JsonObject preset = presetPiece(item);
        return preset != null ? preset : catalogRecipe(item);
    }

    static JsonObject catalogRecipe(final WardrobeItem item) throws IOException {
        try {
            UUID.fromString(item.packId());
        } catch (final IllegalArgumentException e) {
            throw new IOException("This wardrobe item has an invalid pack ID", e);
        }
        final JsonObject recipe = new JsonObject();
        final boolean builtin = BedrockPersonaProfile.defaultType(item.packId()) != null;
        final String suffix = "persona_emote".equals(item.type()) ? builtin ? "/de" : "/e"
            : builtin ? "/d" : item.owned() ? "" : "/f";
        recipe.addProperty("id", item.packId() + suffix);
        return recipe;
    }

    private static int emoteStart(final JsonArray entries, final List<WardrobeItem> categoryItems) {
        return ProfileEmotes.emoteStart(entries, id -> categoryItems.stream().anyMatch(item -> item.matches(id)));
    }

    private static int emoteEnd(final JsonArray entries) {
        return ProfileEmotes.emoteEnd(entries);
    }

    private static JsonObject personaEditRequest(final AccountWardrobe wardrobe, final int slotNumber,
                                                 final JsonObject edited) throws IOException {
        return CharacterProfiles.personaEditRequest(profiles(wardrobe), slotNumber, edited);
    }

    private static JsonObject emptyEmote() {
        final JsonObject entry = new JsonObject();
        entry.addProperty("id", "/e");
        return entry;
    }

    static JsonObject colorChangeRequest(final AccountWardrobe wardrobe, final int slotNumber,
                                         final ColorTarget target, final String color,
                                         final List<WardrobeItem> categoryItems) throws IOException {
        final List<String> palette = target.palette();
        if (slotNumber < 1 || slotNumber > wardrobe.slots().size() || !palette.contains(color)) {
            throw new IOException("Invalid character color");
        }
        if (!wardrobe.slots().get(slotNumber - 1).occupied()) {
            throw new IOException("Create a character before editing its colors");
        }
        final JsonObject edited = wardrobe.slots().get(slotNumber - 1).profile().deepCopy();
        final JsonArray entries = array(object(edited, "personaCollection"), "universalApp");
        if (entries.isEmpty() || !entries.get(0).isJsonObject()) {
            throw new IOException("This character has no base appearance");
        }
        if (target == ColorTarget.SKIN) {
            final JsonObject base = entries.get(0).getAsJsonObject();
            if (!base.has("skcol")) {
                throw new IOException("This character has no skin color");
            }
            base.addProperty("skcol", color);
        } else {
            final String type = target.pieceType;
            if (categoryItems.isEmpty() || categoryItems.stream().anyMatch(item -> !type.equals(item.type()))) {
                throw new IOException("Character color needs the matching piece category");
            }
            final int index = matchingPieceIndex(entries, categoryItems);
            if (index < 0) {
                throw new IOException("This character has no matching piece to tint");
            }
            final JsonObject piece = entries.get(index).getAsJsonObject();
            final JsonArray colors;
            if (piece.has("col")) {
                colors = array(piece, "col");
            } else {
                // Native tint insertion starts with four transparent channels.
                colors = new JsonArray(4);
                for (int channel = 0; channel < 4; channel++) {
                    colors.add("#0");
                }
                piece.add("col", colors);
            }
            if (colors.size() != 4) {
                throw new IOException("This character piece has no native color channels");
            }
            colors.set(target.channel(), new JsonPrimitive(color));
        }
        return personaEditRequest(wardrobe, slotNumber, edited);
    }

    private static JsonObject editRequest(final AccountWardrobe wardrobe, final int slotNumber,
                                          final JsonObject edited) throws IOException {
        return editRequest(slotNumber, wardrobe.settingsProfile(), edited);
    }

    private static JsonObject editRequest(final int slotNumber, final JsonObject settings,
                                          final JsonObject edited) throws IOException {
        return CharacterProfiles.editRequest(slotNumber, settings, edited);
    }

    private static int matchingPieceIndex(final JsonArray entries, final List<WardrobeItem> categoryItems) {
        for (int index = 0; index < entries.size(); index++) {
            if (!entries.get(index).isJsonObject()) {
                continue;
            }
            final String id = string(entries.get(index).getAsJsonObject(), "id");
            if (categoryItems.stream().anyMatch(item -> item.matches(id))) {
                return index;
            }
        }
        return -1;
    }

    private static JsonObject appearanceObject(final String name, final JsonObject profile) throws IOException {
        return CharacterProfiles.appearanceObject(name, profile);
    }

    public static CompletableFuture<List<WardrobeItem>> loadItems(final BedrockAuthManager account, final Category category) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                final String authorization = account.getMinecraftSession().getUpToDate().getAuthorizationHeader();
                final HttpRequest request = HttpRequest.newBuilder(STORE.resolve(category.page()))
                    .timeout(Duration.ofSeconds(15))
                    .header("Authorization", authorization)
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString("{\"entitlements\":[],\"inventoryVersion\":\"\",\"listVersion\":\"\"}"))
                    .build();
                return catalogItems(send(request));
            } catch (final Exception e) {
                throw new IllegalStateException("Could not load Bedrock wardrobe items", e);
            }
        });
    }

    public static CompletableFuture<String> loadActiveAvatar(final BedrockAuthManager account) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                final String authorization = account.getMinecraftSession().getUpToDate().getAuthorizationHeader();
                final HttpRequest request = HttpRequest.newBuilder(AVATAR)
                    .timeout(Duration.ofSeconds(15))
                    .header("Authorization", authorization)
                    .header("Accept", "image/png")
                    .GET().build();
                final HttpResponse<byte[]> response = HTTP.send(request, HttpResponse.BodyHandlers.ofByteArray());
                final byte[] image = response.body();
                if (response.statusCode() / 100 != 2 || image.length < 8 || image.length > 2 * 1024 * 1024
                    || image[0] != (byte) 0x89 || image[1] != 'P' || image[2] != 'N' || image[3] != 'G') {
                    throw new IOException("Bedrock did not return a valid character preview");
                }
                return Base64.getEncoder().encodeToString(image);
            } catch (final Exception e) {
                throw new IllegalStateException("Could not load Bedrock character preview", e);
            }
        });
    }

    public static CompletableFuture<PreparedCharacter> loadActiveModel(final BedrockAuthManager account) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                final AccountWardrobe before = loadNow(account);
                if (before.activeSlot() < 1 || before.activeSlot() > before.slots().size()) {
                    throw new IOException("Select a character slot first");
                }
                final Slot active = before.slots().get(before.activeSlot() - 1);
                if (!active.occupied() || active.profileHash().isBlank()) {
                    throw new IOException("The active character has no saved appearance");
                }
                if (active.classic()) {
                    final var candidates = active.pieceIds().stream().map(CLASSIC_ID::matcher)
                        .filter(Matcher::matches).toList();
                    if (candidates.size() != 1) {
                        throw new IOException("This classic selection has no downloadable skin-pack reference");
                    }
                    final var reference = candidates.getFirst();
                    final BedrockClassicSkinPack pack;
                    if (BedrockClassicAssets.STANDARD_PACK.equalsIgnoreCase(reference.group(1))) {
                        // Starter skins come with the game, so the Store never lists their pack.
                        pack = BedrockClassicAssets.loadStandard().join();
                    } else {
                        final var selected = BedrockOwnedSkinPacks.list(account).join().stream()
                            .filter(item -> item.packId().equalsIgnoreCase(reference.group(1))).findFirst().orElse(null);
                        if (selected == null) {
                            ViaFabricPlusBedrock.impl().logger().warn("The active classic skin pack {} is not in the owned pack list",
                                reference.group(1));
                            throw new IOException("Its skin pack is not in this account's owned packs");
                        }
                        pack = BedrockOwnedSkinPacks.load(account, selected).join();
                    }
                    final int index = Integer.parseInt(reference.group(2));
                    final var skin = pack.skins().stream().filter(value -> value.index() == index).findFirst()
                        .orElseThrow(() -> new IOException("The saved classic skin is not supported by this pack"));
                    validateActive(account, active);
                    return new PreparedClassicCharacter(active, pack, skin);
                }
                final List<WardrobeItem> catalog = new ArrayList<>();
                if (active.pieceIds().stream().anyMatch(id -> !id.endsWith("/d") && !id.endsWith("/de")
                    && !id.endsWith("/dl") && !id.endsWith("/dr")
                    && !id.endsWith("/e") && !id.matches("[0-9a-fA-F-]{36}\\.[0-9]+"))) {
                    final Category[] categories = Category.values();
                    for (int offset = 0; offset < categories.length; offset += 4) {
                        final List<CompletableFuture<List<WardrobeItem>>> requests = new ArrayList<>();
                        for (int index = offset; index < Math.min(offset + 4, categories.length); index++) {
                            requests.add(loadItems(account, categories[index]));
                        }
                        for (final var category : requests) {
                            catalog.addAll(category.join());
                        }
                    }
                }
                final BedrockPersonaProfile profile = BedrockPersonaProfile.from(active, catalog);
                final var packs = BedrockPersonaAssets.load(account, profile, active, catalog);
                final PersonaModel.Converted converted;
                if (BedrockPersonaBody.available(active, profile, packs)) {
                    final var cape = BedrockPersonaCape.read(active, packs);
                    converted = BedrockPersonaBody.assemble(active, packs,
                        cape == null ? null : BedrockBuiltinAssets.load().model("geometry.cape"));
                } else {
                    final String authorization = account.getMinecraftSession().getUpToDate().getAuthorizationHeader();
                    final HttpRequest request = HttpRequest.newBuilder(MODEL)
                        .timeout(Duration.ofSeconds(20))
                        .header("Authorization", authorization)
                        .header("session-id", UUID.randomUUID().toString())
                        .header("Accept", "model/gltf-binary, application/octet-stream")
                        .GET().build();
                    final HttpResponse<byte[]> response = HTTP.send(request, HttpResponse.BodyHandlers.ofByteArray());
                    if (response.statusCode() / 100 != 2) {
                        throw new IOException("Bedrock character model request failed: HTTP " + response.statusCode());
                    }
                    converted = PersonaModel.convert(response.body());
                }
                final var assembled = PersonaAssembler.assemble(converted, active, packs);
                validateActive(account, active);
                return new PreparedPersonaCharacter(active, assembled, profile);
            } catch (final Exception e) {
                throw new IllegalStateException("Could not load the active Bedrock character model", e);
            }
        });
    }

    private static void validateActive(final BedrockAuthManager account, final Slot active) throws Exception {
        final AccountWardrobe after = loadNow(account);
        if (after.activeSlot() != active.number()
            || !after.slots().get(active.number() - 1).profile().getAsJsonObject("personaCollection")
                .equals(active.profile().getAsJsonObject("personaCollection"))) {
            throw new IOException("The active character changed while its model was loading");
        }
    }

    private static CharacterProfiles.AccountWardrobe profiles(final AccountWardrobe wardrobe) {
        final var slots = wardrobe.slots().stream().map(slot -> new CharacterProfiles.Slot(slot.number(),
                slot.arm(), slot.skinColor(), slot.pieceIds(), slot.profileHash(), slot.profile())).toList();
        return new CharacterProfiles.AccountWardrobe(slots, wardrobe.activeSlot(), wardrobe.profileVersion(), wardrobe.settingsProfile());
    }

    private static ParsedProfiles parseProfiles(final JsonObject profiles) throws IOException {
        final var parsed = CharacterProfiles.parse(profiles);
        final var slots = parsed.slots().stream().map(slot -> new Slot(slot.number(), slot.arm(),
                slot.skinColor(), slot.pieceIds(), slot.profileHash(), slot.profile())).toList();
        return new ParsedProfiles(slots, parsed.activeSlot(), parsed.profileVersion(), parsed.settingsProfile());
    }

    static List<WardrobeItem> catalogItems(final JsonObject response) {
        final Map<String, WardrobeItem> items = new LinkedHashMap<>();
        for (final JsonElement section : array(object(response, "result"), "layout")) {
            if (!section.isJsonObject()) {
                continue;
            }
            for (final JsonElement row : array(section.getAsJsonObject(), "rows")) {
                if (!row.isJsonObject()) {
                    continue;
                }
                for (final JsonElement component : array(row.getAsJsonObject(), "components")) {
                    if (!component.isJsonObject()) {
                        continue;
                    }
                    for (final JsonElement entry : array(component.getAsJsonObject(), "items")) {
                        if (!entry.isJsonObject()) {
                            continue;
                        }
                        final WardrobeItem item = catalogItem(entry.getAsJsonObject());
                        if (item != null) {
                            items.putIfAbsent(item.id(), item);
                        }
                    }
                }
            }
        }
        return List.copyOf(items.values());
    }

    static WardrobeItem catalogItem(final JsonObject item) {
        if (!"PersonaDurable".equals(string(item, "contentType")) || string(item, "title").isBlank()) {
            return null;
        }
        final JsonObject price = object(item, "price");
        final int amount;
        try {
            amount = price.has("listPrice") && price.get("listPrice").isJsonPrimitive()
                && price.get("listPrice").getAsJsonPrimitive().isNumber()
                ? price.get("listPrice").getAsBigDecimal().intValueExact() : -1;
        } catch (ArithmeticException | NumberFormatException _) {
            return null;
        }
        final boolean owned = "Owned".equalsIgnoreCase(string(item, "ownership"))
            || "Purchased".equalsIgnoreCase(string(item, "ownership"));
        if (amount < 0 && !owned) {
            return null;
        }
        String packId = "";
        for (final JsonElement identity : array(item, "packIdentity")) {
            if (identity.isJsonObject() && "persona_piece".equals(string(identity.getAsJsonObject(), "type"))) {
                packId = string(identity.getAsJsonObject(), "uuid");
                break;
            }
        }
        if (packId.isBlank()) {
            return null;
        }
        final JsonElement redemption = item.get("requiresRedeem");
        if (redemption != null && (!redemption.isJsonPrimitive() || !redemption.getAsJsonPrimitive().isBoolean())) {
            return null;
        }
        final boolean requiresRedeem = redemption != null && redemption.getAsBoolean();
        return new WardrobeItem(string(item, "id"), string(item, "title"), string(item, "pieceType"),
            string(object(item, "thumbnail"), "url"), packId, owned, amount, requiresRedeem);
    }

    private static JsonObject send(final HttpRequest request) throws IOException, InterruptedException {
        final HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() / 100 != 2) {
            throw new IOException("Bedrock wardrobe request failed: HTTP " + response.statusCode());
        }
        try {
            return JsonParser.parseString(response.body()).getAsJsonObject();
        } catch (final RuntimeException e) {
            throw new IOException("Bedrock wardrobe returned invalid JSON", e);
        }
    }

    private static JsonObject object(final JsonObject parent, final String key) {
        return parent.has(key) && parent.get(key).isJsonObject() ? parent.getAsJsonObject(key) : new JsonObject();
    }

    private static JsonArray array(final JsonObject parent, final String key) {
        return parent.has(key) && parent.get(key).isJsonArray() ? parent.getAsJsonArray(key) : new JsonArray();
    }

    private static String string(final JsonObject parent, final String key) {
        return parent.has(key) && parent.get(key).isJsonPrimitive() ? parent.get(key).getAsString() : "";
    }

    public enum Starter {
        ALEX, NOOR, ARI, SUNNY, MAKENA, EFE, ZURI, KAI, STEVE;

        public String label() {
            final String name = this.name().toLowerCase(Locale.ROOT);
            return Character.toUpperCase(name.charAt(0)) + name.substring(1);
        }

        public String skinColor() {
            return array(object(STARTER_CHARACTERS.get(this), "personaCollection"), "universalApp")
                .get(0).getAsJsonObject().get("skcol").getAsString();
        }
    }

    public enum ColorTarget {
        SKIN("persona_skin", -1),
        HAIR("persona_hair", 0),
        FACIAL_HAIR("persona_facial_hair", 0),
        IRIS("persona_eyes", 0),
        EYEBROWS("persona_eyes", 1),
        SCLERA("persona_eyes", 2),
        MOUTH("persona_mouth", 2);

        private final String pieceType;
        private final int channel;

        ColorTarget(final String pieceType, final int channel) {
            this.pieceType = pieceType;
            this.channel = channel;
        }

        public int channel() {
            return this.channel;
        }

        public String pieceType() {
            return this.pieceType;
        }

        public List<String> palette() {
            return switch (this) {
                case SKIN -> SKIN_COLORS;
                case HAIR, FACIAL_HAIR, EYEBROWS -> HAIR_COLORS;
                case IRIS -> EYE_COLORS;
                case SCLERA -> SCLERA_COLORS;
                case MOUTH -> MOUTH_COLORS;
            };
        }

        public int paletteIndex(final String value) {
            try {
                final int color = PersonaTint.parseColor(value);
                final List<String> palette = this.palette();
                for (int index = 0; index < palette.size(); index++) {
                    if (PersonaTint.parseColor(palette.get(index)) == color) {
                        return index;
                    }
                }
            } catch (final IOException _) {
                // Invalid saved colors have no selected swatch.
            }
            return -1;
        }
    }

    public enum Height {
        SMALLER("Smaller", "c3ea4527-e2d7-4aae-86a4-0bb3d1b98d84/d", "142782c6-93bb-4e5a-af32-df6cd4164dca/d"),
        SMALL("Small", "98ec3d94-064e-493f-b251-04761563c5a8/d", "05539998-c08b-408f-9211-4f42fd8bebc1/d"),
        MEDIUM("Medium", "1042557f-d1f9-44e3-ba78-f404e8fb7363/d", "8f96d1f8-e9bb-40d2-acc8-eb79746c5d7c/d"),
        TALL("Tall", "7b75b1d1-1ff6-4ca7-a8d8-49e5f3b3ff97/d", "b6e896c8-a385-4284-b1f3-94696698d1e8/d");

        private final String label;
        private final String firstId;
        private final String secondId;

        Height(final String label, final String firstId, final String secondId) {
            this.label = label;
            this.firstId = firstId;
            this.secondId = secondId;
        }

        public String label() {
            return this.label;
        }

        private boolean contains(final String id) {
            return this.firstId.equals(id) || this.secondId.equals(id);
        }
    }

    @FunctionalInterface
    private interface ProfileEdit {
        JsonObject apply(AccountWardrobe current) throws IOException;
    }

    public record AccountWardrobe(List<Slot> slots, int activeSlot,
                                  int profileVersion, JsonObject settingsProfile) {
        public Optional<Slot> capePreview() {
            if (this.activeSlot < 1 || this.activeSlot > this.slots.size()) {
                return Optional.empty();
            }
            final Slot active = this.slots.get(this.activeSlot - 1);
            if (active.classic() || active.profileHash().isBlank()) {
                return Optional.empty();
            }
            return active.pieceIds().stream().anyMatch(id -> CAPE_ID.matcher(id).matches())
                ? Optional.of(active) : Optional.empty();
        }
    }

    private record ParsedProfiles(List<Slot> slots, int activeSlot, int profileVersion, JsonObject settings) {
    }

    public record Slot(int number, String arm, String skinColor, List<String> pieceIds, String profileHash, JsonObject profile) implements PersonaStyle {
        @Override
        public String bodySize() {
            return BedrockCharacterProfiles.height(this)
                    .map(value -> value.name().toLowerCase(Locale.ROOT))
                    .orElse("");
        }

        @Override
        public JsonArray recipes() {
            return this.profile.getAsJsonObject("personaCollection").getAsJsonArray("universalApp");
        }

        public boolean occupied() {
            return !this.pieceIds.isEmpty();
        }

        public boolean classic() {
            final JsonArray entries = array(object(this.profile, "personaCollection"), "universalApp");
            if (entries.isEmpty() || !entries.get(0).isJsonObject()) {
                return false;
            }
            final JsonElement skin = entries.get(0).getAsJsonObject().get("skin");
            return skin != null && skin.isJsonPrimitive() && skin.getAsJsonPrimitive().isBoolean() && skin.getAsBoolean();
        }

        public boolean classicSlim() {
            final JsonArray entries = array(object(this.profile, "personaCollection"), "universalApp");
            return !entries.isEmpty() && entries.get(0).isJsonObject()
                && "slim".equals(string(entries.get(0).getAsJsonObject(), "cs_arm"));
        }
    }

    public enum Category {
        BASES("DressingRoom_Bases", "Bases"),
        HAIRS("DressingRoom_Hairs", "Hairs"),
        EYES("DressingRoom_Eyes", "Eyes"),
        MOUTHS("DressingRoom_Mouths", "Mouths"),
        FACIAL_HAIRS("DressingRoom_FacialHairs", "Facial hair"),
        ARMS("DressingRoom_Arms", "Arms"),
        LEGS("DressingRoom_Legs", "Legs"),
        TOPS("DressingRoom_Tops", "Tops"),
        BOTTOMS("DressingRoom_Bottoms", "Bottoms"),
        OUTERWEAR("DressingRoom_Outerwears", "Outerwear"),
        HEADWEAR("DressingRoom_Headwears", "Headwear"),
        GLOVES("DressingRoom_Gloves", "Gloves"),
        FOOTWEAR("DressingRoom_Footwears", "Footwear"),
        FACE_ITEMS("DressingRoom_FaceItems", "Face items"),
        BACK_ITEMS("DressingRoom_BackItems", "Back items"),
        CAPES("DressingRoom_Capes", "Capes"),
        EMOTES("DressingRoom_Emotes", "Emotes");

        private final String page;
        private final String label;

        Category(final String page, final String label) {
            this.page = page;
            this.label = label;
        }

        public String page() {
            return this.page;
        }

        public List<ColorTarget> colorTargets() {
            return switch (this) {
                case HAIRS -> List.of(ColorTarget.HAIR);
                case FACIAL_HAIRS -> List.of(ColorTarget.FACIAL_HAIR);
                case MOUTHS -> List.of(ColorTarget.MOUTH);
                case EYES -> List.of(ColorTarget.IRIS, ColorTarget.EYEBROWS, ColorTarget.SCLERA);
                default -> List.of();
            };
        }

        public String label() {
            return this.label;
        }
    }

    public record WardrobeItem(String id, String name, String type, String thumbnailUrl, String packId,
                               boolean owned, int price, boolean requiresRedeem) {
        public boolean freelyAvailable() {
            return this.price == 0 && !this.requiresRedeem;
        }

        public boolean canEquip() {
            return this.owned || this.freelyAvailable() || BedrockPersonaProfile.defaultType(this.packId) != null;
        }

        public boolean matches(final String pieceId) {
            return !this.packId.isBlank() && (pieceId.equalsIgnoreCase(this.packId)
                || pieceId.regionMatches(true, 0, this.packId + "/", 0, this.packId.length() + 1));
        }
    }

    public sealed interface PreparedCharacter permits PreparedPersonaCharacter, PreparedClassicCharacter {
        Slot slot();

        SkinData skinData() throws IOException;

        BedrockAppearanceStore.Appearance importInto(BedrockAppearanceStore store, String accountId) throws IOException;
    }

    public record PreparedPersonaCharacter(Slot slot, PersonaModel.Converted model,
                                           BedrockPersonaProfile profile) implements PreparedCharacter {
        @Override
        public BedrockAppearanceStore.Appearance importInto(final BedrockAppearanceStore store, final String accountId) throws IOException {
            return store.importPersona(accountId, this.model, this.slot.profileHash(), this.slot.arm(), this.slot.skinColor(), this.profile);
        }

        @Override
        public SkinData skinData() {
            final var persona = new BedrockAppearanceStore.Persona(this.model.geometry(), this.model.resourcePatch(),
                this.slot.profileHash(), this.slot.arm(), this.slot.skinColor(), this.profile, BedrockPersonaAnimations.toSkin(this.model.animations()));
            return new BedrockAppearanceStore.Appearance(BedrockAppearanceStore.Selection.PERSONA,
                "slim".equals(this.slot.arm()), this.model.atlas(), null, "persona_" + this.slot.profileHash(), "", null, BedrockClassicOptions.EMPTY, persona).skinData("");
        }
    }

    public record PreparedClassicCharacter(Slot slot, BedrockClassicSkinPack pack,
                                           BedrockClassicSkinPack.Skin skin) implements PreparedCharacter {
        @Override
        public BedrockAppearanceStore.Appearance importInto(final BedrockAppearanceStore store, final String accountId) throws IOException {
            return store.importPackSkin(accountId, this.pack, this.skin, this.slot.classicSlim());
        }

        @Override
        public SkinData skinData() throws IOException {
            return new BedrockAppearanceStore.Appearance(BedrockAppearanceStore.Selection.CUSTOM,
                this.slot.classicSlim(), this.pack.image(this.skin), this.pack.cape(this.skin), this.skin.skinId(),
                this.skin.cape() == null ? "" : this.skin.recipeId(), this.skin.model(), this.skin.options(), null).skinData("");
        }
    }

}
