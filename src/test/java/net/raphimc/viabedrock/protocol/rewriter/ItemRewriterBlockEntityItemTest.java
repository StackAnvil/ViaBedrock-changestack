/*
 * This file is part of ViaBedrock - https://github.com/RaphiMC/ViaBedrock
 * Copyright (C) 2026 RK_01/RaphiMC and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package net.raphimc.viabedrock.protocol.rewriter;

import com.viaversion.nbt.tag.CompoundTag;
import com.viaversion.nbt.tag.ListTag;
import net.raphimc.viabedrock.protocol.model.BedrockItem;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class ItemRewriterBlockEntityItemTest {

    @Test
    void lecternBookKeepsItsPagesWhenReadFromBlockEntity() {
        final CompoundTag bookData = new CompoundTag();
        final ListTag<CompoundTag> pages = new ListTag<>(CompoundTag.class);
        final CompoundTag firstPage = new CompoundTag();
        firstPage.putString("text", "First page");
        pages.add(firstPage);
        final CompoundTag secondPage = new CompoundTag();
        secondPage.putString("text", "Second page");
        pages.add(secondPage);
        bookData.put("pages", pages);
        final CompoundTag book = new CompoundTag();
        book.putString("Name", "minecraft:writable_book");
        book.putByte("Count", (byte) 1);
        book.put("tag", bookData);

        final BedrockItem item = ItemRewriter.itemFromTag(book, Map.of("minecraft:writable_book", 244));

        assertEquals(244, item.identifier());
        assertEquals(1, item.amount());
        assertSame(bookData, item.tag());
        assertEquals(2, ((ListTag<?>) item.tag().get("pages")).size());
    }

}
