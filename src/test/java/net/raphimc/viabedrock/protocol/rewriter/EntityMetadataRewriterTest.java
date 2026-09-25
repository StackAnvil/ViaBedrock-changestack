package net.raphimc.viabedrock.protocol.rewriter;

import net.raphimc.viabedrock.protocol.data.enums.bedrock.ActorFlags;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EntityMetadataRewriterTest {

    @Test
    void keepsBeeAngerWhenNectarChanges() {
        assertEquals((byte) 0x0A, EntityMetadataRewriter.beeFlags(Set.of(ActorFlags.ANGRY), true));
        assertEquals((byte) 0x02, EntityMetadataRewriter.beeFlags(Set.of(ActorFlags.ANGRY), false));
        assertEquals((byte) 0x08, EntityMetadataRewriter.beeFlags(Set.of(), true));
    }

}
