package com.typinggame.chat.support.storage;

import com.typinggame.common.file.FileStorage;
import com.typinggame.common.file.LocalFileStorage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Path;

/**
 * 聊天附件存储：装配统一 {@link FileStorage}（当前本地磁盘），业务元数据仍由 ChatAttachmentService 管理；
 * 下载鉴权按会话 ACL 在本服务决定，存储实现可替换为对象存储而不影响调用方。
 */
@Component
public class ChatFileStore {
    private final FileStorage storage;

    public ChatFileStore(@Value("${chat.files.dir:data/chat-files}") String directory) {
        this.storage = new LocalFileStorage(Path.of(directory));
    }

    public String save(MultipartFile file, String extension) {
        try {
            return storage.store(file.getInputStream(), extension);
        } catch (IOException exception) {
            throw new IllegalStateException("附件保存失败", exception);
        }
    }

    public Path resolveExisting(String storedName) {
        return storage.locate(storedName);
    }

    /** 账号注销：尽力删除磁盘文件，失败由统一存储层记录告警，不阻断数据库清理。 */
    public void deleteQuietly(String storedName) {
        storage.deleteQuietly(storedName);
    }
}
