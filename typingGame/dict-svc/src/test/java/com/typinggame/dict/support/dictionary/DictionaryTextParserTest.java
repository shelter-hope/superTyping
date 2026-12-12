package com.typinggame.dict.support.dictionary;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DictionaryTextParserTest {
    @Test
    void parsesCsvAndRejectsOtherTypes() {
        List<String> words = DictionaryTextParser.parse("words.csv", "word,difficulty\ncat,1\ntree,2\n");
        assertEquals(List.of("cat", "tree"), words);
        assertThrows(IllegalArgumentException.class, () -> DictionaryTextParser.parse("notes.md", "cat"));
    }

    @Test
    void splitsPlainTextOnWhitespace() {
        assertEquals(List.of("alpha", "beta"), DictionaryTextParser.parse("words.txt", "alpha\nbeta alpha"));
    }

    @Test
    void rejectsNullOversizeAndEmptyContent() {
        assertThrows(IllegalArgumentException.class, () -> DictionaryTextParser.parse("words.txt", null));
        String oversize = "a".repeat(DictionaryTextParser.MAX_BYTES + 1);
        assertThrows(IllegalArgumentException.class, () -> DictionaryTextParser.parse("words.txt", oversize));
        assertThrows(IllegalArgumentException.class, () -> DictionaryTextParser.parse("words.txt", " \n\t\r"));
    }

    @Test
    void stripsControlCharsAndDropsOverlongWords() {
        String longWord = "b".repeat(101);
        // CSV 单元格不按空白切分，控制字符留给 add 清理；超长词与清理后为空的单元格整体丢弃
        List<String> words = DictionaryTextParser.parse("words.csv",
                "word\nbad\u0000word\n" + longWord + "\n\u007f");

        assertEquals(List.of("badword"), words);
    }
}
