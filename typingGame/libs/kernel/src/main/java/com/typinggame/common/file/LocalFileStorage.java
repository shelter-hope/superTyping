package com.typinggame.common.file;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * 本地磁盘存储实现：文件名由 UUID 生成，路径解析复用 {@link FilePolicy#resolveWithin} 防止目录穿越。
 * 无请求级状态，可单例使用；切换对象存储时新增实现并在装配处替换即可，业务服务无需改动。
 */
public final class LocalFileStorage implements FileStorage {

    private static final Logger log = LoggerFactory.getLogger(LocalFileStorage.class);
    /** 扩展名只保留字母数字，避免调用方拼出路径片段或不可见字符。 */
    private static final Pattern SAFE_EXTENSION = Pattern.compile("[a-z0-9]{1,10}");

    private final Path root;

    public LocalFileStorage(Path root) {
        this.root = root.toAbsolutePath().normalize();
    }

    @Override
    public String store(byte[] content, String extension) {
        if (content == null) {
            throw new IllegalArgumentException("文件内容不能为空");
        }
        String storedName = newName(extension);
        Path target = FilePolicy.resolveWithin(root, storedName);
        try {
            Files.createDirectories(root);
            Files.write(target, content);
        } catch (IOException exception) {
            throw new IllegalStateException("文件保存失败", exception);
        }
        return storedName;
    }

    @Override
    public String store(InputStream input, String extension) {
        if (input == null) {
            throw new IllegalArgumentException("文件内容不能为空");
        }
        String storedName = newName(extension);
        Path target = FilePolicy.resolveWithin(root, storedName);
        try {
            Files.createDirectories(root);
            Files.copy(input, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException exception) {
            throw new IllegalStateException("文件保存失败", exception);
        }
        return storedName;
    }

    @Override
    public Path locate(String storedName) {
        return FilePolicy.resolveExisting(root, storedName);
    }

    @Override
    public void deleteQuietly(String storedName) {
        if (storedName == null || storedName.isBlank()) {
            return;
        }
        try {
            Files.deleteIfExists(FilePolicy.resolveWithin(root, storedName));
        } catch (IllegalArgumentException exception) {
            // 非法存储名属于预期输入问题，不打印完整堆栈，避免脏数据刷爆日志
            log.warn("文件删除被拒绝, storedName={}, reason={}", storedName, exception.getMessage());
        } catch (IOException | RuntimeException exception) {
            log.warn("文件删除失败, storedName={}", storedName, exception);
        }
    }

    /** UUID 加安全扩展名；扩展名非法时退化为无扩展名，避免抛出难以定位的 IO 异常。 */
    private static String newName(String extension) {
        String normalized = extension == null ? "" : extension.trim().toLowerCase(Locale.ROOT);
        return SAFE_EXTENSION.matcher(normalized).matches()
                ? UUID.randomUUID() + "." + normalized
                : UUID.randomUUID().toString();
    }
}
