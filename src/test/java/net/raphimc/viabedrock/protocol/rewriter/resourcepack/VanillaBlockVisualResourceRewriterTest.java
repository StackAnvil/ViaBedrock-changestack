package net.raphimc.viabedrock.protocol.rewriter.resourcepack;

import net.raphimc.viabedrock.api.resourcepack.ResourcePack;
import net.raphimc.viabedrock.api.resourcepack.content.InMemoryContent;
import net.raphimc.viabedrock.protocol.storage.ResourcePackStorage;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

final class VanillaBlockVisualResourceRewriterTest {

    @Test
    void resolvesAcceptedPixelsAboveBuiltinAndLeavesJavaFallbackWhenMissing() {
        final var storage = new ResourcePackStorage(List.of(pack(0xFF445566)), List.of(pack(0xFF112233)));
        final var output = VanillaBlockVisualResourceRewriter.convert(storage);
        final var image = output.getImage("assets/viabedrock/textures/block/native/redstone_torch_on.png").getImage();
        assertEquals(0xFF445566, image.getRGB(7, 6));
        assertEquals(1, output.getFilesDeep("", ".png").size());
        assertEquals(3, output.getFilesDeep("", ".json").size());
        assertTrue(VanillaBlockVisualResourceRewriter.convert(new ResourcePackStorage(List.of())).getFilesDeep("", "").isEmpty());
    }

    private static ResourcePack pack(final int color) {
        final var content = new InMemoryContent();
        content.putString("manifest.json", "{\"format_version\":2,\"header\":{\"uuid\":\"" + java.util.UUID.randomUUID() + "\",\"version\":[1,0,0],\"name\":\"test\"}}");
        final var image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(7, 6, color);
        content.putPngImage("textures/blocks/redstone_torch_on.png", image);
        return new ResourcePack(content);
    }

}
