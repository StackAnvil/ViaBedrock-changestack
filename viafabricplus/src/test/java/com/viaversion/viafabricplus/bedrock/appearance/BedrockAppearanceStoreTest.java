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

import net.pistonmaster.stackanvil.persona.PersonaModel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.viaversion.viafabricplus.bedrock.appearance.BedrockAppearanceStore.Selection;

import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.model.SkinData;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.io.TempDir;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import javax.imageio.ImageIO;

final class BedrockAppearanceStoreTest {

    @TempDir
    Path directory;

    @Test
    void keepsSelectionsAndCapesSeparateByAccount() throws IOException {
        final BedrockAppearanceStore store = this.store();
        final Path skin = this.image(64, 64);
        final Path cape = this.image(64, 32);

        final var imported = store.importSkin("123", skin);
        assertEquals(Selection.CUSTOM, imported.selection());
        assertEquals(Selection.STEVE, store.load("456").selection());

        store.setSlim("123", true);
        final var withCape = store.importCape("123", cape);
        assertTrue(withCape.effectiveSlim());
        assertEquals(64, withCape.cape().getWidth());

        store.select("123", Selection.ALEX);
        assertTrue(store.load("123").effectiveSlim());
        assertNotEquals(withCape.skinId(), store.load("123").skinId());
        store.select("123", Selection.CUSTOM);
        assertTrue(store.load("123").effectiveSlim());
        assertTrue(store.hasCustomSkin("123"));

        assertEquals(Selection.CUSTOM, this.store().load("123").selection());
        assertEquals(Selection.STEVE, this.store().load("456").selection());
        assertNull(store.removeCape("123").cape());
    }

    @Test
    void rejectsInvalidSkinWithoutChangingSelection() throws IOException {
        final BedrockAppearanceStore store = this.store();
        final Path invalid = this.image(64, 48);

        assertThrows(IOException.class, () -> store.importSkin("123", invalid));
        assertEquals(Selection.STEVE, store.load("123").selection());
        assertFalse(store.hasCustomSkin("123"));
    }

    @Test
    void keepsTheModelSelectedByAnImportedSkinPack() throws IOException {
        final BedrockAppearanceStore store = this.store();
        final BufferedImage skin = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);

        store.importSkinImage("123", skin, true);

        assertTrue(this.store().load("123").effectiveSlim());
        assertThrows(IOException.class, () -> store.importSkinImage("123",
            new BufferedImage(64, 48, BufferedImage.TYPE_INT_ARGB), false));
        assertTrue(this.store().load("123").effectiveSlim());
    }

    @Test
    void restoresGeometryAliasesForPreviouslySavedClassicSkins() throws IOException {
        final var model =
                BedrockClassicModel.read(
                        """
                        {"format_version":"1.12.0","minecraft:geometry":[{
                          "description":{"identifier":"geometry.saved","texture_width":64,"texture_height":64},
                          "animationArmsOutFront":true,"bones":[{"name":"body",
                            "cubes":[{"origin":[-4,12,-2],"size":[8,12,4],"uv":[16,16]}]}]}]}
                        """,
                        "geometry.saved");
        final var original =
                new BedrockClassicOptions(
                        Map.of(
                                "move.arms", "animation.example.arms", "look_at_target", ""),
                        Map.of("hide_armor", false));
        final var imported =
                this.store()
                        .importSkinImage(
                                "123",
                                new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB),
                                false,
                                model,
                                original);
        final Path saved = this.directory.resolve("appearances/123/classic-model.json");
        final var document =
                JsonParser.parseString(Files.readString(saved))
                        .getAsJsonObject();
        document.add("options", original.write());
        Files.writeString(saved, document.toString());
        final var expected =
                new BedrockClassicOptions(
                        Map.of(
                                "move.arms",
                                "animation.player.move.arms.zombie",
                                "riding.arms",
                                "animation.player.riding.arms.zombie",
                                "holding",
                                "animation.player.holding.zombie",
                                "look_at_target",
                                ""),
                        original.rendering());
        final var restored = this.store().load("123");
        assertEquals(expected, imported.classicOptions());
        assertEquals(expected, restored.classicOptions());
        assertEquals(imported.skinId(), restored.skinId());
        assertEquals(model, restored.classicModel());
        assertEquals(
                expected,
                BedrockClassicOptions.read(
                        JsonParser.parseString(
                                        restored.skinData("").skinResourcePatch())
                                .getAsJsonObject()));
        document.remove("options");
        Files.writeString(saved, document.toString());
        assertEquals(
                BedrockClassicOptions.read(new JsonObject(), model),
                this.store().load("123").classicOptions());
    }

    @Test
    void expandsLegacyLimbsAndPersistsTheConvertedSkin() throws IOException {
        final BufferedImage source = new BufferedImage(64, 32, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 32; y++) {
            for (int x = 0; x < 64; x++) {
                source.setRGB(x, y, 0xFF000000 | y << 8 | x);
            }
        }
        source.setRGB(32, 0, 0); // Keep the authored hat rather than treating it as a background.
        final var imported = this.store().importSkinImage("123", source, false);
        assertEquals(64, imported.skin().getHeight());
        assertEquals(source.getRGB(7, 16), imported.skin().getRGB(20, 48));
        assertEquals(source.getRGB(3, 20), imported.skin().getRGB(24, 52));
        assertEquals(source.getRGB(11, 31), imported.skin().getRGB(16, 63));
        assertEquals(source.getRGB(43, 20), imported.skin().getRGB(40, 52));
        assertEquals(source.getRGB(51, 31), imported.skin().getRGB(32, 63));
        assertEquals(0, imported.skin().getRGB(0, 32));
        assertEquals(0, imported.skin().getRGB(48, 48));
        assertEquals(32, source.getHeight());
        final var restored = this.store().load("123");
        assertEquals(imported.skin().getRGB(40, 52), restored.skin().getRGB(40, 52));
        assertEquals(64, restored.skin().getHeight());
        final Path png = this.directory.resolve("legacy.png");
        ImageIO.write(source, "png", png.toFile());
        assertEquals(
                restored.skin().getRGB(40, 52),
                this.store().importSkin("456", png).skin().getRGB(40, 52));
    }

    @ParameterizedTest
    @ValueSource(ints = {6, 8})
    void persistsAccountCharacterAndReturnsToClassicSkin(final int digits) throws IOException {
        final String skinColor = String.format("#%0" + digits + "x", digits == 8 ? 0xFF2474A8L : 0x2474A8L);
        final BedrockAppearanceStore store = this.store();
        final var model = new PersonaModel.Converted(
            new BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB),
            "{\"minecraft:geometry\":[]}", "{\"geometry\":{\"default\":\"geometry.test\"}}", List.of(
                new PersonaModel.Animation(
                    new BufferedImage(32, 64, BufferedImage.TYPE_INT_ARGB), 1, 2, 1)));

        final var profile = new BedrockPersonaProfile(List.of(
            new SkinData.PersonaPieceData("piece", "Hair", "pack", true, "")),
            List.of(new SkinData.PersonaPieceTintData("Hair",
                List.of("#ff112233", "#0", "#0", "#0"))));
        final var selected = store.importPersona("123", model, "profile-hash", "slim", skinColor, profile);
        assertEquals(Selection.PERSONA, selected.selection());
        assertTrue(selected.effectiveSlim());
        final var restored = this.store().load("123");
        assertEquals("profile-hash", restored.persona().profileHash());
        assertEquals(profile, restored.persona().profile());
        assertEquals(2, restored.persona().animations().getFirst().frames());
        assertEquals(64, restored.persona().animations().getFirst().image().getHeight());
        assertEquals(skinColor, restored.persona().skinColor());
        assertEquals(skinColor, restored.skinData("").skinColor());
        assertEquals(128, restored.skin().getWidth());

        store.select("123", Selection.STEVE);
        assertNull(this.store().load("123").persona());
    }

    @Test
    void loadsDefaultSkinsWithoutLocalProtocolMappings() throws IOException {
        assertNull(BedrockProtocol.MAPPINGS.getBedrockSkinPacks());
        final var store = new BedrockAppearanceStore(this.directory.resolve("native-presets"));
        final var steve = store.load("offline");
        final var alex = store.select("offline", Selection.ALEX);
        assertEquals(64, steve.skin().getWidth());
        assertEquals(64, steve.skin().getHeight());
        assertFalse(steve.effectiveSlim());
        assertTrue(alex.effectiveSlim());
        assertFalse(Arrays.equals(
                steve.skin().getRGB(0, 0, 64, 64, null, 0, 64),
                alex.skin().getRGB(0, 0, 64, 64, null, 0, 64)));
        assertNull(BedrockProtocol.MAPPINGS.getBedrockSkinPacks());
    }

    @Test
    void wearsAnEarlierImportedSkinWithItsGeometryAfterAnotherImport() throws IOException {
        final BedrockAppearanceStore store = this.store();
        final var model = BedrockClassicModel.read("""
                {"format_version":"1.12.0","minecraft:geometry":[{
                  "description":{"identifier":"geometry.saved","texture_width":128,"texture_height":128},
                  "bones":[{"name":"body","cubes":[{"origin":[-4,12,-2],"size":[8,12,4],"uv":[16,16]}]}]}]}
                """, "geometry.saved");
        final BufferedImage packTexture = new BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB);
        packTexture.setRGB(3, 5, 0xFF336699);
        store.importSkinImage("123", packTexture, true, model, BedrockClassicOptions.EMPTY);
        store.saveCustomSkin("123", "Bluebird");
        store.importSkin("123", this.image(64, 64));
        store.saveCustomSkin("123", "plain.png");
        final var cape = store.importCape("123", this.image(64, 32));

        final var saved = store.savedSkins("123");
        assertEquals(2, saved.size());
        final String bluebird = saved.stream().filter(skin -> skin.name().equals("Bluebird")).findFirst().orElseThrow().id();
        final var worn = this.store().wearSavedSkin("123", bluebird);

        assertEquals(Selection.CUSTOM, worn.selection());
        assertEquals(model, worn.classicModel());
        assertTrue(worn.effectiveSlim());
        assertEquals(0xFF336699, worn.skin().getRGB(3, 5));
        assertEquals(cape.capeId(), worn.capeId());
        assertEquals(model, this.store().load("123").classicModel());
        assertTrue(store.savedSkins("456").isEmpty());
    }

    @Test
    void keepsOneSavedEntryPerSkinAndRemovingItKeepsTheWornSkin() throws IOException {
        final BedrockAppearanceStore store = this.store();
        store.importSkin("123", this.image(64, 64));
        store.saveCustomSkin("123", "first\0name");
        store.importSkin("123", this.image(64, 64));
        store.saveCustomSkin("123", "again");

        final var saved = store.savedSkins("123");
        assertEquals(1, saved.size());
        assertEquals("firstname", saved.getFirst().name());
        store.removeSavedSkin("123", saved.getFirst().id());

        assertTrue(store.savedSkins("123").isEmpty());
        assertEquals(Selection.CUSTOM, store.load("123").selection());
        assertThrows(IOException.class, () -> store.wearSavedSkin("123", "../../456"));
    }

    private BedrockAppearanceStore store() {
        return new BedrockAppearanceStore(this.directory.resolve("appearances"),
            _ -> new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB));
    }

    private Path image(final int width, final int height) throws IOException {
        final Path path = this.directory.resolve(width + "x" + height + ".png");
        ImageIO.write(
                new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB),
                "png",
                path.toFile());
        return path;
    }

}
