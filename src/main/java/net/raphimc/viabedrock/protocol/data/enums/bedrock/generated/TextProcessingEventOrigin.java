// THIS FILE IS AUTO-GENERATED. DO NOT EDIT!
package net.raphimc.viabedrock.protocol.data.enums.bedrock.generated;

import com.viaversion.viaversion.libs.fastutil.ints.Int2ObjectMap;
import com.viaversion.viaversion.libs.fastutil.ints.Int2ObjectOpenHashMap;

public enum TextProcessingEventOrigin {

    unknown(0),
    ServerChatPublic(1),
    ServerChatWhisper(2),
    SignText(3),
    AnvilText(4),
    BookAndQuillText(5),
    CommandBlockText(6),
    BlockActorDataText(7),
    JoinEventText(8),
    LeaveEventText(9),
    SlashCommandChat(10),
    CartographyText(11),
    KickCommand(12),
    TitleCommand(13),
    SummonCommand(14),
    ServerForm(15),
    DataDrivenUI(16),
    ;

    private static final Int2ObjectMap<TextProcessingEventOrigin> BY_VALUE = new Int2ObjectOpenHashMap<>();

    static {
        for (TextProcessingEventOrigin value : values()) {
            if (!BY_VALUE.containsKey(value.value)) {
                BY_VALUE.put(value.value, value);
            }
        }
    }

    public static TextProcessingEventOrigin getByValue(final int value) {
        return BY_VALUE.get(value);
    }

    public static TextProcessingEventOrigin getByValue(final int value, final TextProcessingEventOrigin fallback) {
        return BY_VALUE.getOrDefault(value, fallback);
    }

    public static TextProcessingEventOrigin getByName(final String name) {
        for (TextProcessingEventOrigin value : values()) {
            if (value.name().equalsIgnoreCase(name)) {
                return value;
            }
        }
        return null;
    }

    public static TextProcessingEventOrigin getByName(final String name, final TextProcessingEventOrigin fallback) {
        for (TextProcessingEventOrigin value : values()) {
            if (value.name().equalsIgnoreCase(name)) {
                return value;
            }
        }
        return fallback;
    }

    private final int value;

    TextProcessingEventOrigin(final TextProcessingEventOrigin value) {
        this(value.value);
    }

    TextProcessingEventOrigin(final int value) {
        this.value = value;
    }

    public int getValue() {
        return this.value;
    }

}
