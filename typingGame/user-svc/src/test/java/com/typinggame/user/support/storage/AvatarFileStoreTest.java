package com.typinggame.user.support.storage;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 头像存储：保存后可用返回名定位到磁盘文件；读取流失败必须转为统一 IllegalStateException。
 */
class AvatarFileStoreTest {

    @Test
    void saveThenLocateReturnsStoredFile(@TempDir Path directory) throws IOException {
        AvatarFileStore store = new AvatarFileStore(directory.toString());
        byte[] content = "avatar-bytes".getBytes();
        MockMultipartFile file = new MockMultipartFile("file", "avatar.png", "image/png", content);

        String storedName = store.save(file, "png");
        Path located = store.locate(storedName);

        assertTrue(storedName.endsWith(".png"));
        assertEquals(directory.toAbsolutePath().normalize(), located.getParent());
        assertArrayEquals(content, Files.readAllBytes(located));
    }

    @Test
    void saveWrapsIOException(@TempDir Path directory) throws IOException {
        AvatarFileStore store = new AvatarFileStore(directory.toString());
        MultipartFile file = mock(MultipartFile.class);
        when(file.getInputStream()).thenThrow(new IOException("磁盘读取失败"));

        IllegalStateException error = assertThrows(IllegalStateException.class, () -> store.save(file, "png"));

        assertEquals("头像文件保存失败", error.getMessage());
    }

    @Test
    void saveRejectedWhenInputStreamMissing(@TempDir Path directory) throws IOException {
        AvatarFileStore store = new AvatarFileStore(directory.toString());
        MultipartFile file = mock(MultipartFile.class);
        when(file.getInputStream()).thenReturn(null);

        assertThrows(IllegalArgumentException.class, () -> store.save(file, ""));
    }
}
