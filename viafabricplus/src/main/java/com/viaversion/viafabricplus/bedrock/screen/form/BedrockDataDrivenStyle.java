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

import net.pistonmaster.stackanvil.oreui.OreUiTheme;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Set;

/**
 * Measurements of the 1.26.60.5 OreUI Form components in GUI pixels (one rem is five). Panel, typography and form
 * spacing come from the gameplay theme for the panel's color mode. Controls use flat colors from the runtime "vanilla"
 * semantic roles (gameplay bundle, IP collection), not theme textures: buttons are {@code secondary}, control rows
 * {@code neutral}, switch tracks {@code primary}/{@code neutral50} and dropdown items {@code neutral60}.
 */
record BedrockDataDrivenStyle(
    int layoutBackground,
    String panelImage, int[] panelSlice, float[] panelBorder, float[] panelPadding,
    float[] textPadding, float textMarginTop, float textMarginBottom,
    int textColor, int textHoverColor, int textShadow,
    float[] closePadding, float closeMarginTop,
    float spacing,
    float dividerHeight, float dividerMarginTop, float dividerMarginBottom, float dividerTopWidth, int dividerTopColor,
    float dividerBottomWidth, int dividerBottomColor,
    float[] buttonPadding, float buttonPaddingBetween,
    float[] imagePadding) {

    /** The data-driven route's centered box: 36rem wide, at most 80% of the screen. */
    static final float PANEL_WIDTH = 180F;
    static final float PANEL_MAXIMUM_HEIGHT = .8F;
    /** One OreUI border or specular line, 0.2rem. */
    static final float LINE = 1F;
    static final float PARAGRAPH_SPACING = 1F;
    static final float SCROLL_PADDING_BOTTOM = 2F;

    // Roles: neutral, secondary, primary, neutral50, neutral60.
    static final int NEUTRAL = 0xFF48494A;
    static final int NEUTRAL_TEXT = 0xFFFFFFFF;
    static final int DIMMER = 0xFFD0D1D4;
    /** The neutral role bevel: a 0.2rem top edge in 10% white and a 0.2rem bottom edge in 30% black. */
    static final int BEVEL_TOP = 0x1AFFFFFF;
    static final int BEVEL_BOTTOM = 0x4D000000;
    static final int SECONDARY = 0xFFD0D1D4;
    static final int SECONDARY_HOVERED = 0xFFB1B2B5;
    static final int SECONDARY_BORDER = 0xFF1E1E1F;
    static final int SECONDARY_SHADOW = 0xFF58585A;
    static final int SECONDARY_TEXT = 0xFF1E1E1F;
    static final int SECONDARY_SPECULAR_TOP = 0x99FFFFFF;
    static final int SECONDARY_SPECULAR_BOTTOM = 0x66FFFFFF;
    static final int SECONDARY_SPECULAR_TOP_HOVERED = 0xCCFFFFFF;
    static final int SECONDARY_SPECULAR_BOTTOM_HOVERED = 0x99FFFFFF;
    static final int PRIMARY = 0xFF3C8527;
    static final int PRIMARY_SPECULAR_TOP = 0x33FFFFFF;
    static final int PRIMARY_SPECULAR_BOTTOM = 0x1AFFFFFF;
    static final int NEUTRAL50 = 0xFF8C8D90;
    static final int NEUTRAL50_BORDER = 0xFF1E1E1F;
    static final int NEUTRAL50_BORDER_DISABLED = 0xFF8C8D90;
    static final int NEUTRAL60 = 0xFF58585A;
    static final int NEUTRAL60_HOVERED = 0xFF48494A;
    static final int NEUTRAL60_PRESSED = 0xFF313233;
    static final int NEUTRAL60_DIMMEST = 0xFF8C8D90;
    static final int SCROLL_RAIL = 0xFF58585A;
    static final int SCROLL_THUMB = 0xFFE6E8EB;
    static final int CARET = 0xFF6CC349;
    static final int INPUT_TEXT = 0xFFFFFFFF;
    static final int INPUT_DISABLED = 0xFF58585A;

    // Component sizes in GUI pixels.
    static final float ROW_PADDING = 12F;
    static final float ROW_SPACER = 6F;
    static final float BUTTON_FACE = 20F;
    static final float BUTTON_HEIGHT = 24F;
    static final float BUTTON_LABEL_PADDING = 10F;
    static final float BUTTON_IMAGE = 12F;
    static final float BUTTON_IMAGE_GAP = 4F;
    static final float SWITCH_ROW_MIN_HEIGHT = 20F;
    static final float SWITCH_LABEL_RESERVE = 34F;
    static final float SWITCH_WIDTH = 30F;
    static final float SWITCH_TRACK_HEIGHT = 14F;
    static final float SWITCH_THUMB = 16F;
    static final float SLIDER_GAP = 4F;
    static final float SLIDER_BOX = 16F;
    static final float SLIDER_INSET = 8F;
    static final float SLIDER_TRACK = 6F;
    static final float SLIDER_THUMB = 16F;
    static final float DROPDOWN_GAP = 2F;
    static final float DROPDOWN_FACE = 21F;
    static final float DROPDOWN_HEIGHT = 25F;
    static final float DROPDOWN_PADDING = 8F;
    static final float DROPDOWN_ITEM = 24F;
    static final float DROPDOWN_LIST_MAXIMUM = 150F;
    static final float FIELD_GAP = 2F;
    static final float FIELD_HEIGHT = 24F;
    static final float[] FIELD_PADDING = {6F, 6F, 4F, 7F};
    static final int[] FIELD_SLICE = {3, 1, 1, 1};
    static final float[] FIELD_BORDER = {3F, 1F, 1F, 1F};

    static final String FIELD_IMAGE = "baseTextField_default";
    static final String FIELD_DISABLED_IMAGE = "baseTextField_disabled";
    static final String SWITCH_ON_IMAGE = "onImage";
    static final String SWITCH_OFF_IMAGE = "offImage";
    static final String CHEVRON_IMAGE = "chevron-down@0.5x.icon";
    static final String CHECK_IMAGE = "checkWhite";
    private static final Set<String> VANILLA_PACKS = Set.of("0575c61f-a5da-4b7f-9961-ffda2908861e", "89ba4088-8cb4-41c2-82de-8d203daf4fcd");

    /** The style for nested mode classes: the panel's color mode, then a text style id. */
    static BedrockDataDrivenStyle of(final OreUiTheme theme, final String... modes) {
        final var values = theme.values(modes);
        final float[] panelPadding = {values.length("panelPaddingTop", 8), values.length("panelPaddingRight", 8),
            values.length("panelPaddingBottom", 10), values.length("panelPaddingLeft", 8)};
        final float[] buttonPadding = {values.length("formButtonPaddingTop", 0), values.length("formButtonPaddingRight", 0),
            values.length("formButtonPaddingBottom", 0), values.length("formButtonPaddingLeft", 0)};
        final float[] imagePadding = {values.length("formImagePaddingTop", 0), values.length("formImagePaddingRight", 0),
            values.length("formImagePaddingBottom", 0), values.length("formImagePaddingLeft", 0)};
        return new BedrockDataDrivenStyle(
            values.color("containerLayoutBackgroundColor", 0x66000000),
            values.image("panelBorderImageSource"), values.slice("panelBorderImageSlice"), values.lengths("panelBorderImageWidth"),
            panelPadding,
            new float[] {0, values.length("panelTextPaddingRight", 0), 0, values.length("panelTextPaddingLeft", 0)},
            values.length("panelTextMarginTop", 0), values.length("panelTextMarginBottom", 0),
            values.color("typographyColor", 0xFF353535), values.color("typographyHoverableColor", 0xFF5C5C5C),
            shadow(values.raw("typographyShadow")),
            new float[] {values.length("panelClosePaddingTop", 8), values.length("panelClosePaddingRight", 8), 0,
                values.length("panelClosePaddingLeft", 4)},
            values.length("panelCloseMarginTop", 0),
            values.length("panelSpacingSize", 6),
            values.length("formDividerHeight", 2), values.length("formDividerMarginTop", 0), values.length("formDividerMarginBottom", 0),
            values.length("formDividerBorderTopWidth", 0), values.color("formDividerBorderTopColor", 0),
            values.length("formDividerBorderBottomWidth", 0), values.color("formDividerBorderBottomColor", 0),
            buttonPadding, values.length("formButtonHorizontalPaddingBetweenLeft", 0),
            imagePadding);
    }

    /** The color of a {@code 0.2rem 0.2rem <color>} text shadow, or 0 for {@code none}. */
    static int shadow(final String value) {
        if (value == null || value.isBlank() || value.trim().equals("none")) {
            return 0;
        }
        final int color = value.indexOf("rgb") >= 0 ? value.indexOf("rgb") : value.indexOf('#');
        if (color < 0) {
            return 0;
        }
        return OreUiTheme.parseColor(value.substring(color), 0);
    }

    /**
     * OreUI's FM image rule for a built-in definition: a path that looks like a URL is refused, and so is a request
     * for a vanilla pack. Java merges accepted packs, so the requested pack only gates whether the image loads.
     */
    static boolean packImage(final String source, final String pack) {
        return !source.isEmpty() && !source.contains("://") && !VANILLA_PACKS.contains(pack);
    }

    /**
     * The slider's value text: {@code value.toFixed(digits)}, or JavaScript number formatting without fixed digits.
     * It uses the bound value, not the snapped step.
     */
    static String sliderText(final double value, final int fixedFormatDigits) {
        if (Double.isNaN(value)) {
            return "NaN";
        }
        if (Double.isInfinite(value)) {
            return value > 0 ? "Infinity" : "-Infinity";
        }
        if (fixedFormatDigits >= 0) {
            if (Math.abs(value) >= 1e21) {
                return javaScriptNumber(value);
            }
            final String fixed = new BigDecimal(Math.abs(value)).setScale(fixedFormatDigits, RoundingMode.HALF_UP).toPlainString();
            return value < 0 && new BigDecimal(fixed).signum() != 0 ? "-" + fixed : fixed;
        }
        return javaScriptNumber(value);
    }

    /** Number::toString for the ranges a slider shows; Java's shortest repr matches the JavaScript digits. */
    static String javaScriptNumber(final double value) {
        if (value == 0) {
            return "0";
        }
        final double magnitude = Math.abs(value);
        if (magnitude >= 1e-6 && magnitude < 1e21) {
            return new BigDecimal(Double.toString(value)).stripTrailingZeros().toPlainString();
        }
        final String text = Double.toString(value).replace("E", "e");
        final int exponent = text.indexOf('e');
        String mantissa = text.substring(0, exponent);
        if (mantissa.endsWith(".0")) {
            mantissa = mantissa.substring(0, mantissa.length() - 2);
        }
        final String power = text.substring(exponent + 1);
        return mantissa + "e" + (power.startsWith("-") ? power : "+" + power);
    }

    /** Slider stops {@code min + i * step}; OreUI defaults a zero step to 1. */
    static int stops(final double min, final double max, final double step) {
        final double size = step == 0 ? 1 : step;
        if (!(max > min) || !(size > 0)) {
            return 1;
        }
        return (int) Math.min(100_000, Math.floor((max - min) / size)) + 1;
    }

    /** The stop nearest the value. */
    static int nearestStop(final double value, final double min, final double step, final int stops) {
        final double size = step == 0 ? 1 : step;
        // OreUI keeps the first stop on ties. Compare the actual stop values, including fractional steps.
        final int lower = Math.clamp((long) Math.floor((value - min) / size), 0, stops - 1);
        if (lower == stops - 1) {
            return lower;
        }
        final double left = min + lower * size;
        final double right = min + (lower + 1) * size;
        return Math.abs(right - value) < Math.abs(left - value) ? lower + 1 : lower;
    }

}
