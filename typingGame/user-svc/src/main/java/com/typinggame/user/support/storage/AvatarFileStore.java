package com.typinggame.user.support.storage;

import com.typinggame.common.file.FileStorage;
import com.typinggame.common.file.LocalFileStorage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Path;

/**
 * 头像存储：装配统一 {@link FileStorage}（当前本地磁盘），目录与静态资源映射保持一致；
 * 头像为公开读（/uploads/avatars/**），访问控制由 WebConfig 与网关负责。
 */
@Component
public class AvatarFileStore {

    /** 头像 URL 前缀，与 WebConfig 的 /uploads/** 静态映射对应。 */
    public static final String URL_PREFIX = "/uploads/avatars/";

    private final FileStorage storage;

    public AvatarFileStore(@Value("${typing.storage.avatar-dir:uploads/avatars}") String directory) {
        this.storage = new LocalFileStorage(Path.of(directory));
    }

    public String save(MultipartFile file, String extension) {
        try {
            return storage.store(file.getInputStream(), extension);
        } catch (IOException exception) {
            throw new IllegalStateException("头像文件保存失败", exception);
        }
    }

    public Path locate(String storedName) {
        return storage.locate(storedName);
    }
}
