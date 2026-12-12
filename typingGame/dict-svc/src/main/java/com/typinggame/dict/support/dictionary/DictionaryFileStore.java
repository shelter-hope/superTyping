package com.typinggame.dict.support.dictionary;

import com.typinggame.common.file.FilePolicy;
import com.typinggame.common.file.FileStorage;
import com.typinggame.common.file.LocalFileStorage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.file.Path;

/**
 * 词库文件存储：校验规则与路径安全统一走 FilePolicy，落盘统一走 {@link FileStorage}；
 * 解析规则仍由 DictionaryTextParser 负责，下载地址前缀由本服务决定。
 */
@Component
public class DictionaryFileStore {
    private static final FilePolicy.Spec DICTIONARY_SPEC = new FilePolicy.Spec(
            FilePolicy.DICTIONARY_MAX_BYTES,
            DictionaryTextParser.ALLOWED_EXTENSIONS,
            "词库文件不能超过 1MB",
            "只接受 txt 或 csv 文件");

    private final FileStorage storage;

    public DictionaryFileStore(@Value("${typing.storage.dir:data/dictionary-files}") String directory) {
        this.storage = new LocalFileStorage(Path.of(directory));
    }

    public Stored save(String originalName, byte[] bytes) {
        FilePolicy.Validated validated = FilePolicy.validate(
                originalName, bytes == null ? 0 : bytes.length, DICTIONARY_SPEC);
        String storedName = storage.store(bytes, validated.extension());
        return new Stored(storedName, "/api/v1/dictionaries/files/" + storedName);
    }

    public Path resolve(String name) {
        Path path = storage.locate(name);
        if (path == null) {
            throw new IllegalArgumentException("文件不存在");
        }
        return path;
    }

    /**
     * 账号注销：尽力删除词库文件；文件缺失或路径非法只记录告警，不阻断数据库清理。
     */
    public void deleteQuietly(String fileName) {
        storage.deleteQuietly(fileName);
    }

    public record Stored(String fileName, String fileUrl) {
    }
}
