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
package com.viaversion.viafabricplus.bedrock.render;

import net.minecraft.client.renderer.pipeline.variant.EntityRenderPipelineVariant;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.viaversion.viaversion.libs.gson.JsonElement;
import com.viaversion.viaversion.libs.gson.JsonObject;
import com.viaversion.viaversion.libs.gson.JsonParser;
import java.util.HashMap;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class BedrockActorMaterialDefinitionsTest {

    @Test
    void requiresPatternInputsForHeldAtlasMaterialsAndPreservesTheirGlintFamily() {
        final var materials = read("""
            {"custom:pattern":{"+states":["DisableDepthWrite"]},
             "unsupported:pattern":{"+defines":["USE_EMISSIVE"]}}
            """);
        assertTrue(materials.material("pattern").isEmpty());
        assertTrue(materials.heldItemMaterial("unsupported").isEmpty());
        final var pattern = materials.heldItemMaterial("custom").orElseThrow();
        assertTrue(pattern.pattern());
        assertTrue(pattern.cull());
        assertFalse(pattern.alphaTest());
        assertFalse(pattern.depth().write());
        assertEquals(3, pattern.textureCount());
        assertTrue(BedrockActorRenderTypes.selectPipeline(pattern, false, false).getShaderDefines().flags().contains("PATTERN"));
        final var glint = materials.heldItemMaterial("pattern_glint").orElseThrow();
        assertTrue(glint.pattern());
        assertTrue(glint.glint());
        assertEquals(3, glint.textureCount());
        final var flags = BedrockActorRenderTypes.selectGlintPipeline(glint, false, false,
                BedrockActorRenderTypes.GlintLighting.LIGHTMAP).getShaderDefines().flags();
        assertTrue(flags.containsAll(Set.of("PATTERN", "GLINT", "GLINT_LIGHTMAP")));
    }

    @Test
    void drawsOneOneBlendingAdditivelyAndPlainSourceAlphaBlendingTranslucently() {
        // CubeCraft's lobby logo adds a reflection map through this material over its emissive cube.
        final var materials = read("""
            {"reflection:entity_emissive":{"+defines":["USE_UV_ANIM","ALPHA_TEST"],"+states":["Blending","DisableCulling"],
               "blendSrc":"One","blendDst":"One"},
             "faded:entity":{"+states":["Blending"],"blendSrc":"SourceAlpha","blendDst":"OneMinusSrcAlpha"},
             "half_faded:entity":{"+states":["Blending"],"blendSrc":"SourceAlpha","blendDst":"One"}}
            """);
        final var additive = materials.material("reflection").orElseThrow();
        assertTrue(additive.additive());
        assertTrue(additive.emissive());
        assertFalse(additive.cull());
        final var blend = BedrockActorRenderTypes.selectPipeline(additive, true, false)
                .getColorTargetStates().getFirst().blendFunction().orElseThrow();
        assertEquals(new BlendFunction(
                BlendFactor.ONE, BlendFactor.ONE), blend);
        assertFalse(materials.material("entity_emissive").orElseThrow().additive());
        final var faded = materials.material("faded").orElseThrow();
        assertTrue(faded.blend());
        assertFalse(faded.additive());
        assertTrue(faded.overlay());
        assertEquals(BlendFunction.TRANSLUCENT,
                BedrockActorRenderTypes.selectPipeline(faded, false, false).getColorTargetStates().getFirst().blendFunction().orElseThrow());
        assertTrue(materials.material("half_faded").isEmpty());
    }

    @Test
    void admitsColorMasksOnlyWithNativeTintAndWithoutUnsupportedMaterialCombinations() {
        final var materials = read("""
            {"tinted:entity_alphatest":{"+defines":["USE_COLOR_MASK"],"+states":["DisableAlphaWrite"]},
             "masked:tinted":{"+defines":["MASKED_MULTITEXTURE"]},
             "emissive:tinted":{"+defines":["USE_EMISSIVE"]},
             "glint:tinted":{"+defines":["GLINT"]}}
            """);
        final var tint = new BedrockActorTint(.2F, .7F, .4F, .8F);
        assertTrue(materials.material("tinted").isEmpty());
        final var admitted = materials.material("tinted", tint).orElseThrow();
        assertTrue(admitted.colorMask());
        assertFalse(admitted.alphaWrite());
        final var pipeline = BedrockActorRenderTypes.selectPipeline(admitted, true, false);
        final var writes = pipeline.getColorTargetStates().getFirst();
        assertTrue(writes.writeRed() && writes.writeGreen() && writes.writeBlue());
        assertFalse(writes.writeAlpha());
        assertEquals(1, admitted.textureCount());
        assertEquals(admitted, admitted.withoutEmission());
        assertTrue(materials.material("tinted").isEmpty());
        assertTrue(materials.heldItemMaterial("tinted").isEmpty());
        for (final String name : List.of("masked", "emissive", "glint")) {
            assertTrue(materials.material(name, tint).isEmpty());
        }
    }

    @Test
    void admitsHeldGlintWithoutChangingOrdinaryActorCapabilitiesOrPoisoningTheCache() {
        final var materials = read("""
            {"enchanted:entity_alphatest_glint":{"+defines":["USE_UV_ANIM"],"+states":["DisableDepthWrite"]},
             "one_sided:enchanted":{"-states":["DisableCulling"],"depthFunc":"Less"},
             "plain:enchanted":{"-defines":["GLINT"]},
             "masked:enchanted":{"+defines":["MASKED_MULTITEXTURE"]},
             "emissive:enchanted":{"+defines":["USE_EMISSIVE"]}}
            """);
        assertTrue(materials.material("enchanted").isEmpty());
        assertTrue(materials.worldActorMaterial("enchanted", null, null).orElseThrow().glint());
        final var enchanted = materials.heldItemMaterial("enchanted").orElseThrow();
        assertTrue(enchanted.glint());
        assertTrue(enchanted.alphaTest());
        assertTrue(enchanted.uvAnimation());
        assertFalse(enchanted.cull());
        assertFalse(enchanted.depth().write());
        assertEquals(2, enchanted.textureCount());
        assertEquals(enchanted, enchanted.withoutEmission());
        assertTrue(materials.material("enchanted").isEmpty());
        final var oneSided = materials.heldItemMaterial("one_sided").orElseThrow();
        assertTrue(oneSided.cull());
        assertEquals(CompareOp.GREATER_THAN, oneSided.depth().comparison());
        assertFalse(materials.material("plain").orElseThrow().glint());
        assertEquals(1, materials.material("plain").orElseThrow().textureCount());
        assertTrue(materials.heldItemMaterial("masked").isEmpty());
        assertTrue(materials.heldItemMaterial("emissive").isEmpty());
    }

    @Test
    void retainsMaskedSamplingAcrossInheritanceAndRejectsUnverifiedFamilyCombinations() {
        final var materials = read("""
            {"masked:entity_multitexture_masked":{"+defines":["USE_UV_ANIM"]},
             "single:masked":{"-defines":["MASKED_MULTITEXTURE"]},
             "opaque:masked":{"-defines":["ALPHA_TEST"]},
             "emissive:masked":{"+defines":["USE_EMISSIVE"]}}
            """);
        final var masked = materials.material("masked").orElseThrow();
        assertTrue(masked.masked());
        assertTrue(masked.alphaTest());
        assertTrue(masked.uvAnimation());
        assertEquals(2, masked.textureCount());
        assertEquals(masked, masked.withoutEmission());
        assertFalse(materials.material("single").orElseThrow().masked());
        assertEquals(1, materials.material("single").orElseThrow().textureCount());
        assertTrue(materials.material("opaque").isEmpty());
        assertTrue(materials.material("emissive").isEmpty());
    }

    @Test
    void retainsOpaqueCoverageAcrossInheritanceAndEmissionChanges() {
        final var materials = read("""
            {"opaque:entity":{}, "two_sided:entity_nocull":{},
             "emission:entity_emissive":{"+defines":["USE_UV_ANIM"]},
             "cutout:emission":{"+defines":["ALPHA_TEST"]},
             "removed:cutout":{"-defines":["ALPHA_TEST"]}}
            """);
        final var opaque = materials.material("opaque").orElseThrow();
        assertFalse(opaque.alphaTest());
        assertTrue(opaque.cull());
        assertFalse(opaque.emissive());
        assertFalse(materials.material("two_sided").orElseThrow().cull());
        final var emission = materials.material("emission").orElseThrow();
        assertFalse(emission.alphaTest());
        assertTrue(emission.emissive());
        assertTrue(emission.uvAnimation());
        assertTrue(materials.material("cutout").orElseThrow().alphaTest());
        assertEquals(emission, materials.material("removed").orElseThrow());
        assertEquals(new BedrockActorMaterialDefinitions.Material(false, true, false, true, false, false, BedrockActorDepth.DEFAULT), emission.withoutEmission());
    }

    @Test
    void inheritsSupportedDepthComparisonAndAllowsAnExplicitOverrideToRecoverIt() {
        final var materials = read("""
            {"declared:entity_alphatest":{"depthFunc":"LessEqual"},
             "inherited:declared":{},
             "always:declared":{"depthFunc":"Always"},
             "unsupported:always":{"depthFunc":"Unknown"},
             "restored:always":{"depthFunc":"LessEqual"}}
            """);
        // Native's undeclared default is the strict Less that keeps the first of two coplanar faces, such as both sides
        // of a zero-depth sign under DisableCulling; vanilla iron_golem and villager_v2 declare LessEqual to redraw layers.
        assertEquals(CompareOp.GREATER_THAN,
                materials.material("entity_alphatest").orElseThrow().depth().comparison());
        final var expected = materials.material("declared").orElseThrow();
        assertEquals(CompareOp.GREATER_THAN_OR_EQUAL, expected.depth().comparison());
        assertEquals(expected, materials.material("inherited").orElseThrow());
        assertEquals(expected, materials.material("restored").orElseThrow());
        assertEquals(CompareOp.ALWAYS_PASS, materials.material("always").orElseThrow().depth().comparison());
        assertTrue(materials.material("unsupported").isEmpty());
        for (final String value : List.of("null", "true", "4", "[\"LessEqual\"]", "{}", "\"lessEqual\"")) {
            final var malformed = read("{\"invalid:entity_alphatest\":{\"depthFunc\":" + value + "}}");
            assertTrue(malformed.material("invalid").isEmpty());
        }
    }

    @Test
    void inheritsDepthStateAndRestoresTheDeclaredComparisonAfterRemovingDisableFlags() {
        final var materials = read("""
            {"equal:entity_emissive_alpha":{"depthFunc":"Equal"},
             "read_only:equal":{"+states":["DisableDepthWrite"]},
             "disabled:read_only":{"+states":["DisableDepthTest"]},
             "restore_test:disabled":{"-states":["DisableDepthTest"]},
             "restore_write:restore_test":{"-states":["DisableDepthWrite"]},
             "strict:entity_emissive":{"depthFunc":"Less"},
             "strict_read_only:strict":{"+states":["DisableDepthWrite"]},
             "strict_opaque:strict":{"-defines":["USE_EMISSIVE"]}}
            """);
        final var equal = materials.material("equal").orElseThrow();
        assertEquals(CompareOp.EQUAL, equal.depth().comparison());
        assertEquals(equal, materials.material("restore_write").orElseThrow());
        final var readOnly = materials.material("read_only").orElseThrow();
        assertFalse(readOnly.depth().write());
        assertEquals(readOnly, materials.material("restore_test").orElseThrow());
        assertEquals(BedrockActorDepth.DISABLED, materials.material("disabled").orElseThrow().depth());
        assertEquals(readOnly.depth(), readOnly.withoutEmission().depth());
        // A strict body test still admits its split emission pass, which lands on the body's own depth.
        assertTrue(materials.material("strict").orElseThrow().emissive());
        assertTrue(materials.material("strict_read_only").orElseThrow().emissive());
        assertTrue(materials.material("strict_opaque").orElseThrow().depth().write());
    }

    @Test
    void resolvesNativeGpuMetadataWithCpuSkinnedBuffersWithoutBroadeningServerShaders() {
        final var source = document("""
            {"entity_static":{"vertexShader":"shaders/entity.vertex","fragmentShader":"shaders/entity.fragment",
                "vertexFields":[{"field":"Position"},{"field":"Normal"},{"field":"UV0"}],
                "variants":[{"skinning":{"+defines":["USE_SKINNING"]}}],
                "+samplerStates":[{"samplerIndex":0,"textureFilter":"Point"}]},
             "entity:entity_static":{"+defines":["USE_OVERLAY"]},
             "entity_alphatest:entity":{"+defines":["ALPHA_TEST"],"+states":["DisableCulling"]},
             "custom:entity_alphatest":{},"unsafe:custom":{"depthFunc":"Unknown"}}
            """);
        final var compiled = BedrockActorMaterialDefinitions.read(List.of(BedrockActorMaterialDefinitions.nativeDefinitions(source)));
        assertFalse(compiled.material("custom").orElseThrow().cull());
        assertTrue(compiled.material("unsafe").isEmpty());
        assertTrue(BedrockActorMaterialDefinitions.read(List.of(source)).material("custom").isEmpty());
        assertTrue(source.getAsJsonObject("materials").getAsJsonObject("entity_static").has("variants"));
    }

    @Test
    void serverCopiesOfNativeDefinitionsResolveWhileChangedSamplersKeepTheFallback() {
        // Mystrick Games ships a verbatim copy of the vanilla entity.material; its player costumes use entity_alphatest.
        final String vanilla = """
            {"entity_static":{"vertexShader":"shaders/entity.vertex","fragmentShader":"shaders/entity.fragment",
                "vertexFields":[{"field":"Position"},{"field":"Normal"},{"field":"UV0"}],
                "+samplerStates":[{"samplerIndex":0,"textureFilter":"Point"}]},
             "entity:entity_static":{"+defines":["USE_OVERLAY"]},
             "entity_alphatest:entity":{"+defines":["ALPHA_TEST"],"+states":["DisableCulling"]}}
            """;
        final var nativeSources = new HashMap<String, JsonElement>();
        document(vanilla).getAsJsonObject("materials").asMap().forEach(nativeSources::put);
        final var copy = BedrockActorMaterialDefinitions.serverDefinitions(document(vanilla), nativeSources);
        assertFalse(BedrockActorMaterialDefinitions.read(List.of(copy)).material("entity_alphatest").orElseThrow().cull());

        final var changed = document(vanilla.replace("\"Point\"", "\"Bilinear\""));
        final var server = BedrockActorMaterialDefinitions.serverDefinitions(changed, nativeSources);
        assertTrue(BedrockActorMaterialDefinitions.read(List.of(server)).material("entity_alphatest").isEmpty());
    }

    @Test
    void resolvesNativeAlphaTestInheritanceAndCulling() {
        final var materials = read("""
            {"banner:entity":{"+defines":["ALPHA_TEST"]},
             "double_sided:banner":{"+states":["DisableCulling"]},
             "single_sided:double_sided":{"-states":["DisableCulling"]}}
            """);
        assertTrue(materials.material("banner").orElseThrow().cull());
        assertFalse(materials.material("double_sided").orElseThrow().cull());
        assertTrue(materials.material("single_sided").orElseThrow().cull());
        assertFalse(materials.material("entity_alphatest").orElseThrow().cull());
        assertTrue(materials.material("entity_alphatest_one_sided").orElseThrow().cull());
    }

    @Test
    void resolvesEmissiveAlphaInheritanceWithoutAcceptingOtherEffects() {
        final var materials = read("""
            {"cube:entity_emissive_alpha_one_sided":{},
             "double_sided:cube":{"+states":["DisableCulling"]},
             "unsupported:cube":{"+defines":["USE_ONLY_EMISSIVE"]}}
            """);
        assertTrue(materials.material("cube").orElseThrow().cull());
        assertTrue(materials.material("cube").orElseThrow().emissive());
        assertFalse(materials.material("double_sided").orElseThrow().cull());
        assertTrue(materials.material("double_sided").orElseThrow().emissive());
        assertTrue(materials.material("entity_emissive_alpha").orElseThrow().emissive());
        assertTrue(materials.material("unsupported").isEmpty());
    }

    @Test
    void higherPackReplacesTheWholeDefinitionAndItsParent() {
        final var materials = BedrockActorMaterialDefinitions.read(List.of(document("""
            {"banner:entity_alphatest":{"+states":["DisableDepthWrite"]},
             "dependent:banner":{}}
            """), document("""
            {"banner:entity_alphatest_one_sided":{}}
            """)));
        assertTrue(materials.material("dependent").orElseThrow().cull());
        final var separatePack = read("""
            {"banner:entity_alphatest":{}}
            """);
        assertFalse(separatePack.material("banner").orElseThrow().cull());
    }

    @Test
    void replacementAndRemovalSelectEffectiveShaderFlags() {
        final var materials = read("""
            {"emission:entity_alphatest":{"+defines":["USE_EMISSIVE"]},
             "removed:emission":{"-defines":["USE_EMISSIVE"]},
             "replacement:emission":{"defines":["USE_OVERLAY","ALPHA_TEST"],"states":[]},
             "opaque:entity_alphatest":{"-defines":["ALPHA_TEST"]}}
            """);
        assertTrue(materials.material("emission").orElseThrow().emissive());
        assertFalse(materials.material("removed").orElseThrow().emissive());
        assertFalse(materials.material("replacement").orElseThrow().emissive());
        assertFalse(materials.material("removed").orElseThrow().cull());
        assertTrue(materials.material("replacement").orElseThrow().cull());
        assertFalse(materials.material("opaque").orElseThrow().alphaTest());
    }

    @Test
    void admitsTheNativeAlphaBlendedActorFamiliesAndTheirDepthAndOverlayStates() {
        final var materials = read("""
            {"entity_static":{"vertexShader":"shaders/entity.vertex","fragmentShader":"shaders/entity.fragment"},
             "entity:entity_static":{"+defines":["USE_OVERLAY"]},
             "entity_nocull:entity":{"+states":["DisableCulling"]},
             "breeze_wind:entity_static":{"+defines":["USE_UV_ANIM","ALPHA_TEST"],
               "+states":["Blending","DisableCulling","DisableDepthWrite"]},
             "slime_outer:entity":{"+states":["Blending"]},
             "entity_emissive_layer_alpha_blend:entity_nocull":{"+defines":["USE_COLOR_MASK","ALPHA_TEST"],
               "+states":["Blending"],"depthFunc":"Equal","blendSrc":"SourceAlpha","blendDst":"OneMinusSrcAlpha"},
             "warden_layer:entity_emissive_layer_alpha_blend":{}}
            """);
        final var breeze = materials.material("breeze_wind").orElseThrow();
        assertTrue(breeze.blend());
        assertTrue(breeze.alphaTest());
        assertFalse(breeze.overlay());
        assertFalse(breeze.cull());
        assertFalse(breeze.depth().write());
        assertEquals(BlendFunction.TRANSLUCENT,
                BedrockActorRenderTypes.selectPipeline(breeze, false, false).getColorTargetStates().getFirst().blendFunction().orElseThrow());
        assertEquals(0.5F, BedrockShaderPipelines.alphaReference(BedrockActorRenderTypes.selectPipeline(breeze, false, false)));

        final var slime = materials.material("slime_outer").orElseThrow();
        assertTrue(slime.blend());
        assertFalse(slime.alphaTest());
        assertTrue(slime.cull());
        assertTrue(slime.depth().write());
        assertSame(BedrockShaderPipelines.entity(EntityRenderPipelineVariant.TRANSLUCENT_CULL),
                BedrockShaderPipelines.equivalent(BedrockActorRenderTypes.selectPipeline(slime, false, false)));
        assertTrue(Float.isNaN(BedrockShaderPipelines.alphaReference(BedrockActorRenderTypes.selectPipeline(slime, false, false))));

        final var tint = new BedrockActorTint(.2F, .7F, .4F, .7F);
        assertTrue(materials.material("warden_layer").isEmpty());
        final var warden = materials.material("warden_layer", tint).orElseThrow();
        assertTrue(warden.blend());
        assertTrue(warden.colorMask());
        assertTrue(warden.alphaTest());
        assertFalse(warden.cull());
        assertEquals(CompareOp.EQUAL, warden.depth().comparison());
        assertSame(BedrockShaderPipelines.entity(EntityRenderPipelineVariant.TRANSLUCENT),
                BedrockShaderPipelines.equivalent(BedrockActorRenderTypes.selectPipeline(warden, false, false)));
    }

    @Test
    void admitsMultitextureAndSecondTextureFamiliesWithoutLooseningVerifiedCombinations() {
        final var materials = read("""
            {"entity_multitexture:entity":{"+defines":["USE_MULTITEXTURE"]},
             "entity_multitexture_color_mask:entity_multitexture":{"+defines":["COLOR_SECOND_TEXTURE"]},
             "entity_multitexture_alpha_test_color_mask:entity_multitexture_color_mask":
               {"+defines":["ALPHA_TEST"],"+states":["DisableCulling"]},
             "llama:entity_multitexture":{},
             "horse:entity_multitexture_alpha_test_color_mask":{},
             "bad_blend:entity_multitexture":{"+states":["Blending"]},
             "multiplicative:entity":{"+defines":["ALPHA_TEST","USE_COLOR_MASK","MULTIPLICATIVE_TINT",
               "MULTIPLICATIVE_TINT_COLOR"],"+states":["DisableCulling"]}}
            """);
        final var llama = materials.material("llama").orElseThrow();
        assertTrue(llama.multitexture());
        assertFalse(llama.secondTexture());
        assertFalse(llama.alphaTest());
        assertEquals(3, llama.textureCount());
        assertTrue(BedrockActorRenderTypes.selectPipeline(llama, false, false)
                .getShaderDefines().flags().contains("USE_MULTITEXTURE"));
        assertTrue(materials.material("bad_blend").isEmpty());
        // Horse armor carries the third-layer color, so it needs a controller tint.
        assertTrue(materials.material("horse").isEmpty());
        final var horse = materials.material("horse", new BedrockActorTint(1, 1, 1, 1)).orElseThrow();
        assertTrue(horse.multitexture());
        assertTrue(horse.secondTexture());
        assertTrue(horse.alphaTest());
        assertTrue(BedrockActorRenderTypes.selectPipeline(horse, false, false).getShaderDefines().flags()
                .containsAll(Set.of("USE_MULTITEXTURE", "COLOR_SECOND_TEXTURE")));
        assertTrue(materials.material("multiplicative").isEmpty());
        assertTrue(materials.material("multiplicative", new BedrockActorTint(1, 1, 1, 1)).isEmpty());
        final var fish = materials.material("multiplicative", new BedrockActorTint(1, 1, 1, 1),
                new BedrockActorTint(1, 1, 1, 1)).orElseThrow();
        assertTrue(fish.multiplicativeTint());
        assertTrue(fish.colorMask());
        assertTrue(fish.alphaTest());
        assertFalse(fish.cull());
        assertEquals(2, fish.textureCount());
        assertTrue(BedrockActorRenderTypes.selectPipeline(fish, false, false).getShaderDefines().flags()
                .containsAll(Set.of("COLOR_MASK", "MULTIPLICATIVE_TINT")));
    }

    @Test
    void unsupportedShaderAndRenderStatesRetainFallback() {
        final var materials = read("""
            {"shader:entity_alphatest":{"fragmentShader":"shaders/other.fragment"},
             "blend:entity_alphatest":{"+states":["Blending"],"blendSrc":"One","blendDst":"SourceAlpha"},
             "depth:entity_alphatest":{"depthFunc":"Unknown"},
             "uv:entity_alphatest":{"+defines":["USE_UV_ANIM"]},
             "malformed:entity_alphatest":{"defines":false}}
            """);
        for (String name : List.of("shader", "blend", "depth", "malformed", "missing")) {
            assertTrue(materials.material(name).isEmpty());
        }
    }

    @Test
    void recognizesUvAnimationOnlyAlongsideVerifiedShaderEffects() {
        final var materials = read("""
            {"moving:entity_alphatest":{"+defines":["USE_UV_ANIM"]},
             "emissive:entity_emissive_alpha_one_sided":{"+defines":["USE_UV_ANIM"]},
             "unsupported:moving":{"+defines":["USE_COLOR_MASK"]}}
            """);
        assertTrue(materials.material("moving").orElseThrow().uvAnimation());
        assertTrue(materials.material("emissive").orElseThrow().uvAnimation());
        assertTrue(materials.material("emissive").orElseThrow().emissive());
        assertFalse(materials.material("entity_alphatest").orElseThrow().uvAnimation());
        assertTrue(materials.material("unsupported").isEmpty());
    }

    @Test
    void ignoresVerifiedNoOpDefinesWithoutIgnoringShaderEffectsOrStates() {
        final var materials = read("""
            {"compatibility:entity_alphatest_one_sided":{"+defines":["USE_MASK","Blending","USE_UV_ANIM"]},
             "inherited:compatibility":{"+defines":["USE_EMISSIVE"],"+states":["DisableCulling"]},
             "stationary:inherited":{"-defines":["USE_UV_ANIM"]},
             "color_mask:compatibility":{"+defines":["USE_COLOR_MASK"]},
             "unknown:compatibility":{"+defines":["FUTURE_SHADER_EFFECT"]},
             "blend_state:compatibility":{"+states":["EnableAlphaToCoverage"]}}
            """);
        assertEquals(new BedrockActorMaterialDefinitions.Material(true, true, false, true, false, false, BedrockActorDepth.DEFAULT), materials.material("compatibility").orElseThrow());
        assertEquals(new BedrockActorMaterialDefinitions.Material(true, false, true, true, false, false, BedrockActorDepth.DEFAULT), materials.material("inherited").orElseThrow());
        assertEquals(new BedrockActorMaterialDefinitions.Material(true, false, true, false, false, false, BedrockActorDepth.DEFAULT), materials.material("stationary").orElseThrow());
        for (String name : List.of("color_mask", "unknown", "blend_state")) {
            assertTrue(materials.material(name).isEmpty());
        }
    }

    @Test
    void cyclicAndMissingParentsDoNotResolve() {
        final var materials = read("""
            {"a:b":{},"b:a":{},"self:self":{},"missing_parent:absent":{}}
            """);
        for (String name : List.of("a", "b", "self", "missing_parent")) {
            assertTrue(materials.material(name).isEmpty());
        }
    }

    @Test
    void malformedDocumentsPreserveValidNeighborDefinitions() {
        final var materials = BedrockActorMaterialDefinitions.read(List.of(
            document("null"), document("[]"), document("false"), document("\"invalid\""),
            document("{\"banner:entity_alphatest_one_sided\":{}}")));
        assertTrue(materials.material("banner").orElseThrow().cull());
    }

    private static BedrockActorMaterialDefinitions read(final String materials) {
        return BedrockActorMaterialDefinitions.read(List.of(document(materials)));
    }

    private static JsonObject document(final String materials) {
        return JsonParser.parseString("{\"materials\":" + materials + "}").getAsJsonObject();
    }

}
