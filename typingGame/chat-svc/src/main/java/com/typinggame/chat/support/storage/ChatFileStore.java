package com.typinggame.chat.support.storage;

import com.typinggame.common.file.FilePolicy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/** 聊天附件磁盘存储。业务元数据仍由 ChatAttachmentService 管理；路径安全统一走 FilePolicy。 */
@Component
public class ChatFileStore {
    private final Path directory;

    public ChatFileStore(@Value("${chat.files.dir:data/chat-files}") String directory) {
        this.directory = Path.of(directory);
    }

    public String save(MultipartFile file, String extension) {
        String storedName = UUID.randomUUID() + "." + extension;
        Path target = FilePolicy.resolveWithin(directory, storedName);
        try {
            Files.createDirectories(directory.toAbsolutePath().normalize());
            try (InputStream input = file.getInputStream()) {
                Files.copy(input, target);
            }
        } catch (IOException exception) {
            throw new IllegalStateException("附件保存失败", exception);
        }
        return storedName;
    }

    public Path resolveExisting(String storedName) {
        return FilePolicy.resolveExisting(directory, storedName);
    }

    /**
     * 账号注销：尽力删除磁盘文件；文件已不存在或路径非法都不影响数据库清理，
     * 记录告警由调用方统一处理（避免单个坏文件阻断注销）。
     */
    public void deleteQuietly(String storedName) {
        try {
            Files.deleteIfExists(FilePolicy.resolveWithin(directory, storedName));
        } catch (IOException | RuntimeException exception) {
            org.slf4j.LoggerFactory.getLogger(ChatFileStore.class)
                    .warn("聊天附件删除失败, storedName={}", storedName, exception);
        }
    }
}
