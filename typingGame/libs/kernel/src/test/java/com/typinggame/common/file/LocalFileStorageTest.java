package com.typinggame.common.file;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 统一存储适配层护栏：三处文件能力（头像/IM 附件/词库导入）依赖的保存、定位、删除与路径安全行为。
 */
class LocalFileStorageTest {

    @TempDir
    Path root;

    @Test
    void storesBytesWithGeneratedNameAndReadsBack() throws Exception {
        LocalFileStorage storage = new LocalFileStorage(root);

        String storedName = storage.store("hello".getBytes(StandardCharsets.UTF_8), "txt");

        assertTrue(storedName.endsWith(".txt"));
        Path located = storage.locate(storedName);
        assertNotNull(located);
        assertEquals("hello", Files.readString(located));
    }

    @Test
    void storesStreamWithoutClosingCallerInput() {
        LocalFileStorage storage = new LocalFileStorage(root);
        ByteArrayInputStream input = new ByteArrayInputStream("voice".getBytes(StandardCharsets.UTF_8));

        String storedName = storage.store(input, "MP3");

        assertTrue(storedName.endsWith(".mp3"));
        assertNotNull(storage.locate(storedName));
    }

    @Test
    void fallsBackToPlainNameWhenExtensionIsUnsafe() {
        LocalFileStorage storage = new LocalFileStorage(root);

        String storedName = storage.store(new byte[]{1}, "../evil");

        assertTrue(storedName.matches("[0-9a-fA-F-]{36}"));
        assertNotNull(storage.locate(storedName));
    }

    @Test
    void rejectsTraversalNamesAndDeletesQuietly() {
        LocalFileStorage storage = new LocalFileStorage(root);
        String storedName = storage.store(new byte[]{1}, "png");

        assertNull(storage.locate("../" + storedName));
        storage.deleteQuietly("../" + storedName);
        assertNotNull(storage.locate(storedName));

        storage.deleteQuietly(storedName);
        assertNull(storage.locate(storedName));
        storage.deleteQuietly(storedName);
    }

    @Test
    void rejectsNullContent() {
        LocalFileStorage storage = new LocalFileStorage(root);
        assertThrows(IllegalArgumentException.class, () -> storage.store((byte[]) null, "png"));
        assertThrows(IllegalArgumentException.class, () -> storage.store((java.io.InputStream) null, "png"));
    }

    @Test
    void wrapsIoFailureAsIllegalStateForBothStoreOverloads() throws Exception {
        // 用普通文件充当根目录，使 createDirectories 抛 IOException，验证异常被包装而非原样抛出
        Path blockedRoot = Files.createFile(root.resolve("blocked"));
        LocalFileStorage storage = new LocalFileStorage(blockedRoot);

        assertThrows(IllegalStateException.class, () -> storage.store(new byte[]{1}, "png"));
        assertThrows(IllegalStateException.class,
                () -> storage.store(new ByteArrayInputStream(new byte[]{1}), "png"));
    }

    @Test
    void deleteQuietlyIgnoresBlankNamesAndIoFailure() throws Exception {
        LocalFileStorage storage = new LocalFileStorage(root);
        storage.deleteQuietly(null);
        storage.deleteQuietly("   ");

        // 非空目录删除会抛 DirectoryNotEmptyException，deleteQuietly 必须吞掉且不误删
        Path busy = Files.createDirectories(root.resolve("busy"));
        Files.writeString(busy.resolve("f.txt"), "x");
        storage.deleteQuietly("busy");
        assertTrue(Files.exists(busy));
    }
}
