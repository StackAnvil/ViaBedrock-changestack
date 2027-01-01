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

import net.pistonmaster.stackanvil.marketplace.MarketplaceCatalog;
import net.pistonmaster.stackanvil.persona.PersonaAssembler;
import net.pistonmaster.stackanvil.persona.PersonaModel;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.stream.StreamSupport;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import javax.imageio.ImageIO;

final class BedrockPersonaAssetsTest {

    @Test
    void acceptsNativeContentHostsAndRejectsDeceptiveAssetLocations() {
        for (final String host
                : new String[] {
                    "xforgeassets001.xboxlive.com",
                    "content1.prod.catalog.playfab.com",
                    "content2.prod.catalog.playfab.com"
                }) {
            final URI asset = URI.create("https://" + host + "/pack.zip");
            assertDoesNotThrow(() -> MarketplaceCatalog.validateDownload(asset));
            for (final URI invalid
                    : new URI[] {
                        URI.create("http://" + host + "/pack.zip"),
                        URI.create("https://" + host + ".example.com/pack.zip"),
                        URI.create("https://" + host + "@example.com/pack.zip"),
                        URI.create("https://" + host + ":8443/pack.zip"),
                        URI.create("https://" + host + "/pack.zip#fragment")
                    }) {
                assertThrows(
                        IOException.class,
                        () -> MarketplaceCatalog.validateDownload(invalid));
            }
        }
        assertThrows(IOException.class, () -> MarketplaceCatalog.validateDownload(null));
    }

    @Test
    void decodesOnlyThePackAuthorizedByTheReceipt() throws Exception {
        final String id = UUID.randomUUID().toString();
        final byte[] key = new byte[32];
        final byte[] fileKey = new byte[32];
        final byte[] data = new byte[8192];
        new Random(17).nextBytes(key);
        Arrays.fill(fileKey, (byte) 'a');
        new Random(31).nextBytes(data);
        final JsonObject receipt = new JsonObject();
        final JsonObject receiptData = new JsonObject();
        final JsonObject entitlement = new JsonObject();
        final String entity = UUID.randomUUID().toString();
        final String device = UUID.randomUUID().toString();
        receipt.addProperty("EntityId", entity);
        receiptData.addProperty("DeviceId", device);
        receipt.add("ReceiptData", receiptData);
        final byte[] wrapped = new byte[64];
        for (int index = 0; index < key.length; index++) {
            wrapped[index * 2] = (byte) (key[index] ^ entity.charAt(index) ^ device.charAt(index));
        }
        entitlement.addProperty("PackId", id);
        entitlement.addProperty("ContentKey", Base64.getEncoder().encodeToString(wrapped));
        final JsonArray entitlements = new JsonArray();
        entitlements.add(entitlement);
        receipt.add("EntitlementReceipts", entitlements);
        final var keys = BedrockMarketplaceAssets.receiptKeys(receipt);
        assertArrayEquals(key, keys.get(id));
        assertFalse(keys.containsKey(UUID.randomUUID().toString()));
        final byte[] archive = archive(id, key, fileKey, data);
        assertArrayEquals(
                data,
                BedrockMarketplaceAssets.decode(archive, id, List.of(keys.get(id)))
                        .files()
                        .get("texture.png"));
        assertThrows(
                IOException.class,
                () ->
                        BedrockMarketplaceAssets.decode(
                                archive, UUID.randomUUID().toString(), List.of(key)));
        assertThrows(
                IOException.class,
                () -> BedrockMarketplaceAssets.decode(archive, id, List.of(new byte[32])));
        assertThrows(
                IOException.class,
                () -> BedrockMarketplaceAssets.decode(new byte[8], id, List.of(key)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"ppack0.zip", "spack0.zip", "named_skinpack.zip"})
    void resolvesSharedReceiptKeysWithoutChangingPackIdentityChecks(final String wrapperName)
            throws Exception {
        final String id = UUID.randomUUID().toString();
        final byte[] key = new byte[32];
        final byte[] fileKey = new byte[32];
        final byte[] data = new byte[4096];
        new Random(63).nextBytes(key);
        Arrays.fill(fileKey, (byte) 'b');
        new Random(7).nextBytes(data);
        final byte[] inner = archive(id, key, fileKey, data);
        final ByteArrayOutputStream wrapped = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(wrapped)) {
            zip.putNextEntry(new ZipEntry(wrapperName));
            zip.write(inner);
            zip.closeEntry();
        }
        final var candidates = List.of(new byte[32], new byte[32], key, key);
        assertArrayEquals(
                data,
                BedrockMarketplaceAssets.decode(wrapped.toByteArray(), id, candidates)
                        .files()
                        .get("texture.png"));
        assertThrows(
                IOException.class,
                () -> BedrockMarketplaceAssets.decode(wrapped.toByteArray(), id, List.of()));
        assertThrows(
                IOException.class,
                () ->
                        BedrockMarketplaceAssets.decode(
                                wrapped.toByteArray(), id, List.of(new byte[32])));
        assertThrows(
                IOException.class,
                () ->
                        BedrockMarketplaceAssets.decode(
                                wrapped.toByteArray(), UUID.randomUUID().toString(), candidates));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void limitsSharedKeyLoadingToMatchingZeroPricePersonaCatalogItems(final boolean requiresRedeem)
            throws Exception {
        final String pack = UUID.randomUUID().toString();
        final String product = UUID.randomUUID().toString();
        final var catalog = new BedrockCharacterProfiles.WardrobeItem(
                product, "Free piece", "persona_skin", "", pack, false, 0, requiresRedeem);
        final var reference = BedrockPersonaAssets.Reference.from(catalog);
        assertEquals(!requiresRedeem, catalog.canEquip());
        assertTrue(reference.zeroPrice());
        final JsonObject item = new JsonObject();
        final JsonObject properties = new JsonObject();
        final JsonObject identity = new JsonObject();
        item.addProperty("Id", product);
        item.addProperty("ContentType", "PersonaDurable");
        properties.addProperty("price", 0);
        identity.addProperty("type", "persona_piece");
        identity.addProperty("uuid", pack);
        final JsonArray identities = new JsonArray();
        identities.add(identity);
        properties.add("packIdentity", identities);
        item.add("DisplayProperties", properties);
        assertTrue(BedrockPersonaAssets.freePersonaItem(item, reference));
        assertFalse(
                BedrockPersonaAssets.freePersonaItem(
                        item, new BedrockPersonaAssets.Reference(pack, product, false)));
        properties.addProperty("price", 1);
        assertFalse(BedrockPersonaAssets.freePersonaItem(item, reference));
        properties.addProperty("price", 0);
        identity.addProperty("uuid", UUID.randomUUID().toString());
        assertFalse(BedrockPersonaAssets.freePersonaItem(item, reference));
        identity.addProperty("uuid", pack);
        item.addProperty("Id", UUID.randomUUID().toString());
        assertFalse(BedrockPersonaAssets.freePersonaItem(item, reference));
        item.addProperty("Id", product);
        item.addProperty("ContentType", "Durable");
        assertFalse(BedrockPersonaAssets.freePersonaItem(item, reference));
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_FREE_PERSONA_ASSETS", matches = ".+")
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_OFFICIAL_PERSONA", matches = ".+")
    void assemblesUnownedFreeHairAndClothingWithAccountReceiptKeys() throws Exception {
        final Path directory = Path.of(System.getenv("STACKANVIL_FREE_PERSONA_ASSETS"));
        final var receipt =
                JsonParser.parseString(Files.readString(directory.resolve("receipt.json")))
                        .getAsJsonObject();
        final var keys = BedrockMarketplaceAssets.receiptKeys(receipt);
        final var starter =
                BedrockPersonaProfileTest.starterSlot(BedrockCharacterProfiles.Starter.STEVE);
        final var packs =
                new LinkedHashMap<>(
                        BedrockPersonaBodyTest.packs(
                                BedrockPersonaBodyTest.assets(),
                                BedrockPersonaProfile.from(starter, List.of())));
        final JsonObject profile = starter.profile().deepCopy();
        final var entries =
                profile.getAsJsonObject("personaCollection").getAsJsonArray("universalApp");
        final List<BedrockCharacterProfiles.WardrobeItem> catalog = new ArrayList<>();
        for (final String pack
                : List.of(
                        "1b8b4670-1efd-4fdf-e1e1-3103c02408ad",
                        "407b2bc1-9c4e-4364-ad2f-da2f324dd9e3")) {
            assertFalse(keys.containsKey(pack));
            final var item =
                    JsonParser.parseString(
                                    Files.readString(directory.resolve(pack + "-catalog.json")))
                            .getAsJsonObject()
                            .getAsJsonObject("data")
                            .getAsJsonObject("Item");
            final var properties = item.getAsJsonObject("DisplayProperties");
            final String type = properties.get("pieceType").getAsString();
            packs.keySet().removeIf(id -> type.equals(BedrockPersonaProfile.defaultType(id)));
            final var entry =
                    new BedrockCharacterProfiles.WardrobeItem(
                            item.get("Id").getAsString(),
                            "Free piece",
                            type,
                            "",
                            pack,
                            false,
                            0, false);
            assertTrue(
                    BedrockPersonaAssets.freePersonaItem(
                            item, BedrockPersonaAssets.Reference.from(entry)));
            catalog.add(entry);
            packs.put(
                    pack,
                    BedrockMarketplaceAssets.decode(
                            Files.readAllBytes(directory.resolve(pack + ".zip")),
                            pack,
                            keys.values()));
            entries.asList()
                    .removeIf(
                            element ->
                                    element.getAsJsonObject().has("id")
                                            && type.equals(
                                                    BedrockPersonaProfile.defaultType(
                                                            element.getAsJsonObject()
                                                                    .get("id")
                                                                    .getAsString()
                                                                    .split("/", 2)[0])));
            entries.add(JsonParser.parseString("{\"id\":\"" + pack + "/f\"}"));
        }
        final var slot = BedrockPersonaBodyTest.slot(profile, starter.arm(), starter.skinColor());
        final var handles = BedrockPersonaProfile.from(slot, catalog);
        assertTrue(BedrockPersonaBody.available(slot, handles, packs));
        final var body = BedrockPersonaBody.assemble(slot, packs, null);
        final var nativeBody =
                ImageIO.read(directory.resolve("outfit-image-0.png").toFile());
        assertArrayEquals(
                nativeBody.getRGB(0, 0, 128, 128, null, 0, 128),
                body.atlas().getRGB(1, 1, 128, 128, null, 0, 128));
        final var assembled = PersonaAssembler.assemble(body, slot, packs);
        // Evaluate the target game's compositor over the decoded layers independently.
        // The model service differs at twelve translucent hair pixels in its static face.
        final var nativeFace =
                ImageIO.read(
                        directory.resolve("native-compositor-face.png").toFile());
        final var face = assembled.animations().getFirst();
        assertArrayEquals(
                nativeFace.getRGB(0, 0, 32, 64, null, 0, 32),
                face.image().getRGB(0, 0, 32, 64, null, 0, 32));
        assertFalse(assembled.geometry().isBlank());
        assertFalse(assembled.animations().isEmpty());
        assertTrue(assembled.atlas().getWidth() > 128);
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "STACKANVIL_PERSONA_ASSETS", matches = ".+")
    void assemblesTheEntitledAnimatedArmsFromPrivateNativeAssets() throws Exception {
        final Path directory = Path.of(System.getenv("STACKANVIL_PERSONA_ASSETS"));
        final var receipt =
                JsonParser.parseString(Files.readString(directory.resolve("receipt.json")))
                        .getAsJsonObject();
        final String id = "cb19d2bc-73c7-7bf2-6810-0fa769b1a04d";
        final var pack =
                BedrockMarketplaceAssets.decode(
                        Files.readAllBytes(directory.resolve("arms-pack.zip")),
                        id,
                        List.of(BedrockMarketplaceAssets.receiptKeys(receipt).get(id)));
        final var preview =
                PersonaModel.convert(
                        Files.readAllBytes(directory.resolve("arms-model.glb")));
        final var slot =
                BedrockPersonaProfileTest.starterSlot(BedrockCharacterProfiles.Starter.STEVE);
        final var assembled = PersonaAssembler.assemble(preview, slot, Map.of(id, pack));
        assertEquals(1, assembled.animations().size());
        final var animation = assembled.animations().getFirst();
        assertEquals(16, animation.frames());
        assertEquals(32, animation.image().getWidth());
        assertEquals(512, animation.image().getHeight());
        final var restored =
                BedrockPersonaAnimations.read(
                                BedrockPersonaAnimations.write(BedrockPersonaAnimations.toSkin(assembled.animations())))
                        .getFirst();
        assertArrayEquals(
                animation.image().getRGB(0, 0, 32, 512, null, 0, 32),
                restored.image().getRGB(0, 0, 32, 512, null, 0, 32));
        final var models =
                JsonParser.parseString(assembled.geometry())
                        .getAsJsonObject()
                        .getAsJsonArray("minecraft:geometry");
        assertEquals(2, models.size());
        final var bones = models.get(0).getAsJsonObject().getAsJsonArray("bones");
        for (final var element : bones) {
            final var bone = element.getAsJsonObject();
            if (bone.get("name").getAsString().endsWith("armarmor")) {
                assertFalse(bone.has("poly_mesh"));
            }
        }
        final var animatedBones = models.get(1).getAsJsonObject().getAsJsonArray("bones");
        assertEquals(
                10,
                StreamSupport.stream(animatedBones.spliterator(), false)
                        .filter(bone -> bone.getAsJsonObject().has("cubes"))
                        .mapToInt(bone -> bone.getAsJsonObject().getAsJsonArray("cubes").size())
                        .sum());
    }

    private static byte[] archive(
            final String id, final byte[] key, final byte[] fileKey, final byte[] data)
            throws Exception {
        final JsonObject manifest = new JsonObject();
        final JsonObject header = new JsonObject();
        header.addProperty("uuid", id);
        manifest.add("header", header);
        final JsonObject index = new JsonObject();
        final JsonObject entry = new JsonObject();
        entry.addProperty("path", "texture.png");
        entry.addProperty("key", new String(fileKey, StandardCharsets.ISO_8859_1));
        final JsonArray content = new JsonArray();
        content.add(entry);
        index.add("content", content);
        final ByteArrayOutputStream contents = new ByteArrayOutputStream();
        final byte[] prefix = new byte[256];
        prefix[4] = (byte) 0xFC;
        prefix[5] = (byte) 0xB9;
        prefix[6] = (byte) 0xCF;
        prefix[7] = (byte) 0x9B;
        prefix[16] = (byte) id.length();
        System.arraycopy(id.getBytes(StandardCharsets.UTF_8), 0, prefix, 17, id.length());
        contents.write(prefix);
        contents.write(encrypt(index.toString().getBytes(StandardCharsets.UTF_8), key));
        final ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(output)) {
            for (final var file
                    : Map.of(
                                    "manifest.json",
                                    manifest.toString().getBytes(StandardCharsets.UTF_8),
                                    "contents.json",
                                    contents.toByteArray(),
                                    "texture.png",
                                    encrypt(data, fileKey))
                            .entrySet()) {
                zip.putNextEntry(new ZipEntry(file.getKey()));
                zip.write(file.getValue());
                zip.closeEntry();
            }
        }
        return output.toByteArray();
    }

    private static byte[] encrypt(final byte[] data, final byte[] key) throws Exception {
        final Cipher cipher = Cipher.getInstance("AES/CFB8/NoPadding");
        cipher.init(
                Cipher.ENCRYPT_MODE,
                new SecretKeySpec(key, "AES"),
                new IvParameterSpec(Arrays.copyOf(key, 16)));
        return cipher.doFinal(data);
    }

}
