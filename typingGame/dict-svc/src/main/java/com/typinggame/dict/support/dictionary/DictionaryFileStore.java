package com.typinggame.dict.support.dictionary;

import com.typinggame.common.file.FilePolicy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/** 词库文件磁盘存储；校验规则与路径安全统一走 FilePolicy，解析规则仍由 DictionaryTextParser 负责。 */
@Component
public class DictionaryFileStore {
    private static final FilePolicy.Spec DICTIONARY_SPEC = new FilePolicy.Spec(
            FilePolicy.DICTIONARY_MAX_BYTES,
            DictionaryTextParser.ALLOWED_EXTENSIONS,
            "词库文件不能超过 1MB",
            "只接受 txt 或 csv 文件");

    private final Path root;

    public DictionaryFileStore(@Value("${typing.storage.dir:data/dictionary-files}") String directory) {
        this.root = Path.of(directory).toAbsolutePath().normalize();
    }

    public Stored save(String originalName, byte[] bytes) {
        FilePolicy.Validated validated = FilePolicy.validate(
                originalName, bytes == null ? 0 : bytes.length, DICTIONARY_SPEC);
        String storedName = UUID.randomUUID() + "." + validated.extension();
        Path target = FilePolicy.resolveWithin(root, storedName);
        try {
            Files.createDirectories(root);
            Files.write(target, bytes);
        } catch (IOException exception) {
            throw new IllegalStateException("词库文件保存失败", exception);
        }
        return new Stored(storedName, "/api/v1/dictionaries/files/" + storedName);
    }

    public Path resolve(String name) {
        Path path = FilePolicy.resolveWithin(root, name);
        if (!Files.isRegularFile(path)) {
            throw new IllegalArgumentException("文件不存在");
        }
        return path;
    }

    /**
     * 账号注销：尽力删除词库文件；文件缺失或路径非法只记录告警，不阻断数据库清理。
     */
    public void deleteQuietly(String fileName) {
        if (fileName == null || fileName.isBlank()) {
            return;
        }
        try {
            Files.deleteIfExists(FilePolicy.resolveWithin(root, fileName));
        } catch (IOException | RuntimeException exception) {
            org.slf4j.LoggerFactory.getLogger(DictionaryFileStore.class)
                    .warn("词库文件删除失败, fileName={}", fileName, exception);
        }
    }

    public record Stored(String fileName, String fileUrl) {
    }
}
