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
package net.raphimc.viabedrock.protocol.rewriter.blockentity;

import com.viaversion.nbt.tag.*;
import com.viaversion.viaversion.api.connection.UserConnection;
import com.viaversion.viaversion.api.minecraft.BlockPosition;
import com.viaversion.viaversion.api.minecraft.blockentity.BlockEntity;
import com.viaversion.viaversion.api.minecraft.blockentity.BlockEntityImpl;
import com.viaversion.viaversion.libs.mcstructs.text.TextComponent;
import net.lenni0451.mcstructs_bedrock.text.utils.BedrockTextUtils;
import net.raphimc.viabedrock.api.chunk.BedrockBlockEntity;
import net.raphimc.viabedrock.api.util.PacketFactory;
import net.raphimc.viabedrock.api.util.TextUtil;
import net.raphimc.viabedrock.protocol.BedrockProtocol;
import net.raphimc.viabedrock.protocol.data.generated.bedrock.CustomBlockTags;
import net.raphimc.viabedrock.protocol.rewriter.BlockStateRewriter;
import net.raphimc.viabedrock.protocol.storage.ChunkTracker;
import net.raphimc.viabedrock.protocol.storage.ClientSettingsStorage;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import net.raphimc.viabedrock.protocol.data.enums.DyeColor;
import net.raphimc.viabedrock.protocol.rewriter.BlockEntityRewriter;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

public class SignBlockEntityRewriter implements BlockEntityRewriter.Rewriter {

    private static final String[] TEXT_CONTAINER_KEYS = {"FrontText", "BackText"};
    // The Bedrock client lays out at most the first 512 UTF-8 bytes of a sign face's text.
    private static final int MAX_TEXT_BYTES = 512;
    /** Marks a face that Bedrock draws at full brightness without the outline that Java adds to glowing text. */
    public static final String FULL_BRIGHT_TAG = "viabedrock:full_bright";
    /** False when Bedrock starts each drawn row without the formatting of the rows before it. */
    public static final String PERSIST_FORMATTING_TAG = "viabedrock:persist_formatting";

    private final boolean hanging;

    public SignBlockEntityRewriter() {
        this(false);
    }

    public SignBlockEntityRewriter(final boolean hanging) {
        this.hanging = hanging;
    }

    public static void upgradeData(final CompoundTag data) {
        if (data.get("Text1") instanceof StringTag) {
            final StringBuilder textBuilder = new StringBuilder();
            for (int i = 1; i <= 4; i++) {
                if (!textBuilder.isEmpty()) {
                    textBuilder.append("\n§r");
                }
                textBuilder.append(data.getString("Text" + i, ""));
            }

            final CompoundTag frontText = new CompoundTag();
            frontText.putString("Text", textBuilder.toString());
            frontText.putByte("IgnoreLighting", (byte) 0);
            frontText.putByte("PersistFormatting", (byte) 1);

            data.clear();
            data.put("FrontText", frontText);
        } else if (data.get("Text") instanceof StringTag) {
            if (!(data.get("TextIgnoreLegacyBugResolved") instanceof ByteTag textIgnoreLegacyBugResolvedTag && textIgnoreLegacyBugResolvedTag.asByte() != 0)) {
                data.putByte("HideGlowOutline", (byte) 1);
            }

            final CompoundTag frontText = data.copy();
            data.keySet().removeIf(key -> !key.equals("IsWaxed") && !key.equals("LockedForEditingBy"));
            data.put("FrontText", frontText);
        }
    }

    public static void sanitizeData(final CompoundTag data) {
        for (String textContainerKey : TEXT_CONTAINER_KEYS) {
            if (!(data.get(textContainerKey) instanceof CompoundTag)) {
                final CompoundTag textContainer = new CompoundTag();
                textContainer.putByte("IgnoreLighting", (byte) 0);
                textContainer.putByte("PersistFormatting", (byte) 1);
                data.put(textContainerKey, textContainer);
            }
            final CompoundTag textContainer = data.getCompoundTag(textContainerKey);
            final CompoundTag sanitizedTextContainer = new CompoundTag();
            if (textContainer.get("FilteredText") instanceof StringTag filteredText) {
                sanitizedTextContainer.put("FilteredText", filteredText);
            } else {
                sanitizedTextContainer.putString("FilteredText", "");
            }
            if (textContainer.get("HideGlowOutline") instanceof ByteTag hideGlowOutline) {
                sanitizedTextContainer.put("HideGlowOutline", hideGlowOutline);
            } else {
                sanitizedTextContainer.putByte("HideGlowOutline", (byte) 0);
            }
            if (textContainer.get("IgnoreLighting") instanceof ByteTag ignoreLighting) {
                sanitizedTextContainer.put("IgnoreLighting", ignoreLighting);
            } else {
                sanitizedTextContainer.putByte("IgnoreLighting", (byte) 1);
            }
            if (textContainer.get("PersistFormatting") instanceof ByteTag persistFormatting) {
                sanitizedTextContainer.put("PersistFormatting", persistFormatting);
            } else {
                sanitizedTextContainer.putByte("PersistFormatting", (byte) 0);
            }
            if (textContainer.get("SignTextColor") instanceof IntTag signTextColor) {
                sanitizedTextContainer.put("SignTextColor", signTextColor);
            } else {
                sanitizedTextContainer.putInt("SignTextColor", DyeColor.BLACK.signColor());
            }
            if (textContainer.get("Text") instanceof StringTag text) {
                sanitizedTextContainer.put("Text", text);
            } else {
                sanitizedTextContainer.putString("Text", "");
            }
            if (textContainer.get("TextOwner") instanceof StringTag textOwner) {
                sanitizedTextContainer.put("TextOwner", textOwner);
            } else {
                sanitizedTextContainer.putString("TextOwner", "");
            }
            data.put(textContainerKey, sanitizedTextContainer);
        }
        if (!(data.get("IsWaxed") instanceof ByteTag)) {
            data.putByte("IsWaxed", (byte) 0);
        }
        if (!(data.get("LockedForEditingBy") instanceof LongTag)) {
            data.putLong("LockedForEditingBy", -1L);
        }
    }

    /** Java sends the four plain editor lines on close, even when the player made no changes. */
    public static CompoundTag edit(final UserConnection user, final BedrockBlockEntity source, final boolean front, final List<String> lines) {
        final CompoundTag result = source == null ? new CompoundTag() : source.tag().copy();
        upgradeData(result);
        sanitizeData(result);
        final CompoundTag face = result.getCompoundTag(front ? "FrontText" : "BackText");
        final ClientSettingsStorage settings = user.get(ClientSettingsStorage.class);
        final String filtered = face.getString("FilteredText", "");
        final String shown = settings != null && settings.textFiltering() && !filtered.isEmpty() ? filtered : face.getString("Text");
        final String[] original = resolve(face, shown, user.get(ResourcePackStorage.class).getTexts().lookup()).split("\n");
        for (int i = 0; i < lines.size(); i++) {
            final String plain = i < original.length ? TextUtil.stringToTextComponent(original[i]).asUnformattedString() : "";
            if (!lines.get(i).equals(plain)) {
                int end = lines.size();
                while (end > 0 && lines.get(end - 1).isEmpty()) {
                    end--;
                }
                face.putString("Text", String.join("\n", lines.subList(0, end)));
                face.putString("FilteredText", "");
                break;
            }
        }
        return result;
    }

    private static String resolve(final CompoundTag face, final String text, final Function<String, String> lookup) {
        if (face.get("SignTextColor") instanceof IntTag color && color.asInt() >>> 24 < 100) {
            return "";
        }
        return truncateUtf8(TextUtil.resolveRawText(text, lookup), MAX_TEXT_BYTES);
    }

    @Override
    public BlockEntity toJava(final UserConnection user, final BedrockBlockEntity bedrockBlockEntity) {
        final ResourcePackStorage packs = user == null ? null : user.get(ResourcePackStorage.class);
        final StockSignLayout layout;
        if (packs != null && packs.getPresentation().usesStockBedrock() && packs.isLoadedOnJavaClient()) {
            final ClientSettingsStorage settings = user.get(ClientSettingsStorage.class);
            layout = new StockSignLayout(this.hanging, settings == null ? "" : settings.locale(), packs.getJsonUiProgram()::bitmapAdvance);
        } else {
            layout = null;
        }
        return this.translate(bedrockBlockEntity, packs == null ? Function.identity() : packs.getTexts().lookup(), layout);
    }

    /** Never seed the editor with line breaks or hyphens inserted for display. */
    public static boolean prepareEditor(final UserConnection user, final BlockPosition position) {
        final ChunkTracker chunks = user.get(ChunkTracker.class);
        final BedrockBlockEntity entity = chunks.getBlockEntity(position);
        if (entity == null) {
            return false;
        }
        final String tag = user.get(BlockStateRewriter.class).tag(chunks.getBlockState(position));
        if (!CustomBlockTags.SIGN.equals(tag) && !CustomBlockTags.HANGING_SIGN.equals(tag)) {
            return false;
        }
        final ResourcePackStorage packs = user.get(ResourcePackStorage.class);
        if (packs.getPresentation().usesStockBedrock() && packs.isLoadedOnJavaClient()) {
            final BlockEntity original = new SignBlockEntityRewriter().translate(entity, packs.getTexts().lookup(), null);
            PacketFactory.sendJavaBlockEntityData(user, position, original.withTypeId(BedrockProtocol.MAPPINGS.getJavaBlockEntities().get(tag)));
        }
        return true;
    }

    BlockEntity translate(final BedrockBlockEntity bedrockBlockEntity, final Function<String, String> lookup, final StockSignLayout layout) {
        final CompoundTag bedrockTag = bedrockBlockEntity.tag().copy();
        upgradeData(bedrockTag);
        final CompoundTag javaTag = new CompoundTag();

        if (bedrockTag.get("FrontText") instanceof CompoundTag frontText) {
            javaTag.put("front_text", this.translateText(frontText, lookup, layout));
        }
        if (bedrockTag.get("BackText") instanceof CompoundTag backText) {
            javaTag.put("back_text", this.translateText(backText, lookup, layout));
        }
        this.copy(bedrockTag, javaTag, "IsWaxed", "is_waxed", ByteTag.class);

        return new BlockEntityImpl(bedrockBlockEntity.packedXZ(), bedrockBlockEntity.y(), -1, javaTag);
    }

    private CompoundTag translateText(final CompoundTag bedrockText, final Function<String, String> lookup, final StockSignLayout layout) {
        final CompoundTag javaText = new CompoundTag();
        final boolean persist = bedrockText.get("PersistFormatting") instanceof ByteTag flag && flag.asByte() != 0;
        if (!persist) {
            javaText.putBoolean(PERSIST_FORMATTING_TAG, false);
        }
        final boolean ignoreLighting = !(bedrockText.get("IgnoreLighting") instanceof ByteTag ignoreLightingTag) || ignoreLightingTag.asByte() != 0;
        final boolean hideGlowOutline = bedrockText.get("HideGlowOutline") instanceof ByteTag hideGlowOutlineTag && hideGlowOutlineTag.asByte() != 0;
        if (!hideGlowOutline && ignoreLighting) {
            javaText.putByte("has_glowing_text", (byte) 1);
        } else if (ignoreLighting) {
            javaText.putBoolean(FULL_BRIGHT_TAG, true);
        }

        if (bedrockText.get("SignTextColor") instanceof IntTag color) {
            javaText.putString("color", DyeColor.getClosestDyeColor(color.asInt()).name().toLowerCase());
        }
        final String text = resolve(bedrockText, bedrockText.getString("Text", ""), lookup);
        javaText.put("messages", messages(bedrockText, text, persist, ignoreLighting, layout));
        final String filtered = bedrockText.getString("FilteredText", "");
        if (!filtered.isEmpty()) {
            javaText.put("filtered_messages", messages(bedrockText, resolve(bedrockText, filtered, lookup), persist, ignoreLighting, layout));
        }
        return javaText;
    }

    private static ListTag<CompoundTag> messages(final CompoundTag bedrockText, final String original, final boolean persist, final boolean ignoreLighting, final StockSignLayout layout) {
        final String text = layout == null ? original : layout.wrap(original, persist);
        final List<TextComponent> components = new ArrayList<>();
        if (persist) {
            for (String line : BedrockTextUtils.split(text, "\n")) {
                components.add(TextUtil.stringToTextComponent(line));
            }
        } else {
            for (String line : text.split("\n")) {
                components.add(TextUtil.stringToTextComponent(line));
            }
        }

        if (bedrockText.get("SignTextColor") instanceof IntTag signTextColorTag) {
            final int signTextColor = signTextColorTag.asInt();
            // Bedrock keeps formatting colors on undyed black text, but a dye color replaces them.
            final boolean dyed = (signTextColor & 0xFFFFFF) != 0;
            for (TextComponent component : components) {
                component.forEach(c -> {
                    if (dyed || c.getStyle().getColor() == null) {
                        c.getStyle().setColor(signTextColor);
                    }
                });
            }
        }

        if (!ignoreLighting) {
            // Bedrock tints colored text on unlit signs with half the light color. Java multiplies by the light alone.
            for (TextComponent component : components) {
                component.forEach(c -> {
                    if (c.getStyle().getColor() != null) {
                        c.getStyle().setColor(halveRgb(c.getStyle().getColor().getRgbValue()));
                    }
                });
            }
        }

        final ListTag<CompoundTag> messages = new ListTag<>(CompoundTag.class);
        for (int i = 0; i < 4; i++) {
            messages.add(TextUtil.ensureCompoundTag(components.size() > i ? TextUtil.textComponentToNbt(components.get(i)) : TextUtil.stringToNbt("")));
        }
        return messages;
    }

    private static int halveRgb(final int rgb) {
        return ((((rgb >> 16) & 0xFF) + 1) >> 1) << 16 | ((((rgb >> 8) & 0xFF) + 1) >> 1) << 8 | (((rgb & 0xFF) + 1) >> 1);
    }

    /** Keeps the whole characters within the byte limit. The native client cuts the raw bytes instead. */
    private static String truncateUtf8(final String text, final int maxBytes) {
        int bytes = 0;
        for (int i = 0; i < text.length(); ) {
            final int codePoint = text.codePointAt(i);
            bytes += codePoint < 0x80 ? 1 : codePoint < 0x800 ? 2 : codePoint < 0x10000 ? 3 : 4;
            if (bytes > maxBytes) {
                return text.substring(0, i);
            }
            i += Character.charCount(codePoint);
        }
        return text;
    }

}
