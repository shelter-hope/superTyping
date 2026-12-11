package com.typinggame.common.file;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 统一文件契约（T15）护栏：三处上传依赖的清洗、扩展名/MIME、大小与路径越界规则。
 */
class FilePolicyTest {

    @Test
    void sanitizeNameStripsDirectoriesAndDangerousCharacters() {
        assertEquals("a.png", FilePolicy.sanitizeName("C:\\tmp\\a.png"));
        assertEquals("a_b_.png", FilePolicy.sanitizeName("/x/a<b>.png"));
        assertEquals("file", FilePolicy.sanitizeName("   "));
        assertEquals("file", FilePolicy.sanitizeName(null));
        assertEquals(200, FilePolicy.sanitizeName("x".repeat(300) + ".txt").length());
    }

    @Test
    void extensionIsLowercaseAndEmptyWhenMissing() {
        assertEquals("png", FilePolicy.extensionOf("A.PNG"));
        assertEquals("", FilePolicy.extensionOf("noext"));
        assertEquals("", FilePolicy.extensionOf("trailing."));
        assertEquals("", FilePolicy.extensionOf(null));
    }

    @Test
    void mediaTypeComesFromExtensionTable() {
        assertEquals("image/jpeg", FilePolicy.mediaTypeFor("jpg"));
        assertEquals("audio/mpeg", FilePolicy.mediaTypeFor("MP3"));
        assertEquals(FilePolicy.OCTET_STREAM, FilePolicy.mediaTypeFor("exe"));
        assertEquals("png", FilePolicy.avatarExtensionFor("image/png"));
        assertEquals("jpg", FilePolicy.avatarExtensionFor("image/jpeg; charset=binary"));
        assertNull(FilePolicy.avatarExtensionFor("application/pdf"));
    }

    @Test
    void validateRejectsUnsupportedExtensionAndOversize() {
        FilePolicy.Spec spec = new FilePolicy.Spec(
                FilePolicy.DICTIONARY_MAX_BYTES, Set.of("txt", "csv"), "词库文件不能超过 1MB", "只接受 txt 或 csv 文件");

        FilePolicy.Validated accepted = FilePolicy.validate("words.csv", 10, spec);
        assertEquals("words.csv", accepted.originalName());
        assertEquals("csv", accepted.extension());
        assertEquals("text/csv", accepted.mediaType());

        assertThrows(IllegalArgumentException.class, () -> FilePolicy.validate("words.pdf", 10, spec));
        assertThrows(IllegalArgumentException.class, () -> FilePolicy.validate("words.txt", spec.maxBytes() + 1, spec));
        assertThrows(IllegalArgumentException.class, () -> FilePolicy.validate("words.txt", 0, spec));
    }

    @Test
    void contentTypeCompatibilityRules() {
        assertTrue(FilePolicy.matchesFamily(null, "image/"));
        assertTrue(FilePolicy.matchesFamily(FilePolicy.OCTET_STREAM, "image/"));
        assertTrue(FilePolicy.matchesFamily("image/png", "image/"));
        assertFalse(FilePolicy.matchesFamily("application/pdf", "image/"));

        assertTrue(FilePolicy.isCompatible("application/x-zip-compressed", "application/zip"));
        assertTrue(FilePolicy.isCompatible("text/x-markdown", "text/plain"));
        assertTrue(FilePolicy.isCompatible("", "image/png"));
        assertFalse(FilePolicy.isCompatible("image/png", "application/pdf"));
    }

    @Test
    void resolveWithinRejectsTraversal() {
        Path root = Path.of("target/file-policy-root");
        assertEquals(root.toAbsolutePath().normalize().resolve("a.png"), FilePolicy.resolveWithin(root, "a.png"));
        assertThrows(IllegalArgumentException.class, () -> FilePolicy.resolveWithin(root, "../evil.png"));
        assertThrows(IllegalArgumentException.class, () -> FilePolicy.resolveWithin(root, "sub/a.png"));
        assertThrows(IllegalArgumentException.class, () -> FilePolicy.resolveWithin(root, "sub\\a.png"));
        assertThrows(IllegalArgumentException.class, () -> FilePolicy.resolveWithin(root, " "));
        assertNull(FilePolicy.resolveExisting(root, "../evil.png"));
        assertNull(FilePolicy.resolveExisting(root, "missing.png"));
    }

    @Test
    void resolveExistingReturnsWritableRegularFile() throws IOException {
        Path root = Files.createTempDirectory("file-policy");
        Path file = Files.writeString(root.resolve("words.txt"), "hello");
        assertEquals(file, FilePolicy.resolveExisting(root, "words.txt"));
        Files.deleteIfExists(file);
        Files.deleteIfExists(root);
    }
}
