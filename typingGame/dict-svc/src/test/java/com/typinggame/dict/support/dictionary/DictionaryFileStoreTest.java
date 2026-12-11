package com.typinggame.dict.support.dictionary;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 词库文件存储护栏（T15）：统一扩展名白名单、大小上限与目录穿越防护。
 */
class DictionaryFileStoreTest {

    private final Path root = createRoot();

    @AfterEach
    void cleanUp() throws Exception {
        if (Files.isDirectory(root)) {
            try (var files = Files.list(root)) {
                files.forEach(path -> {
                    try {
                        Files.deleteIfExists(path);
                    } catch (Exception ignored) {
                        // 临时目录清理失败不影响断言
                    }
                });
            }
            Files.deleteIfExists(root);
        }
    }

    @Test
    void savesAllowedFileAndResolvesStoredName() {
        DictionaryFileStore store = new DictionaryFileStore(root.toString());

        DictionaryFileStore.Stored stored = store.save("words.txt", "hello".getBytes(StandardCharsets.UTF_8));

        assertTrue(stored.fileName().endsWith(".txt"));
        assertTrue(stored.fileUrl().startsWith("/api/v1/dictionaries/files/"));
        assertNotNull(store.resolve(stored.fileName()));
    }

    @Test
    void rejectsUnsupportedExtensionAndMissingFile() {
        DictionaryFileStore store = new DictionaryFileStore(root.toString());

        assertThrows(IllegalArgumentException.class,
                () -> store.save("words.pdf", "x".getBytes(StandardCharsets.UTF_8)));
        assertThrows(IllegalArgumentException.class, () -> store.resolve("missing.txt"));
    }

    @Test
    void rejectsTraversalNames() {
        DictionaryFileStore store = new DictionaryFileStore(root.toString());

        assertThrows(IllegalArgumentException.class, () -> store.resolve("../secret.txt"));
        assertThrows(IllegalArgumentException.class, () -> store.resolve("sub/secret.txt"));
    }

    private static Path createRoot() {
        try {
            return Files.createTempDirectory("dict-store");
        } catch (Exception exception) {
            throw new IllegalStateException("无法创建测试目录", exception);
        }
    }
}
