package dev.elifian.chaoslumen.common.pack.properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class LumenPropertiesPreprocessorTest {
    @Test
    void continuedLineBranch() {
        String text = """
                #ifdef FANCY\r
                block.1=oak_leaves fancy_leaves \\\r
                #else\r
                block.1=oak_leaves plain_leaves \\\r
                #endif\r
                 vine\r
                block.2=stone\r
                """;
        List<String> problems = new ArrayList<>();

        String output = LumenPropertiesPreprocessor.preprocess(text, Map.of(), "block.properties", problems);

        assertTrue(problems.isEmpty());
        assertEquals("block.1=oak_leaves plain_leaves vine\nblock.2=stone\n", output);
    }
}
