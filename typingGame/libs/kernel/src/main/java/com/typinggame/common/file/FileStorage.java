package com.typinggame.common.file;

import java.io.InputStream;
import java.nio.file.Path;

/**
 * 文件存储统一适配层：业务服务只依赖本接口，本地磁盘与后续对象存储（OSS/CDN）按实现替换，
 * 上传校验仍统一走 {@link FilePolicy}。实现必须线程安全（无请求级可变状态）。
 *
 * <p>存储名只表示文件标识，不含目录；下载地址前缀、访问鉴权由各业务服务按自身边界决定。
 */
public interface FileStorage {

    /**
     * 保存字节内容，返回存储名。
     *
     * @param content   文件内容，调用方已通过 {@link FilePolicy} 校验
     * @param extension 已校验的扩展名（如 png、txt），空串表示无扩展名
     */
    String store(byte[] content, String extension);

    /**
     * 保存输入流，返回存储名；不关闭调用方传入的流，由调用方负责资源释放。
     */
    String store(InputStream input, String extension);

    /**
     * 定位本地文件；非本地存储实现或文件不存在时返回 null，调用方按 404 处理。
     */
    Path locate(String storedName);

    /**
     * 尽力删除文件；文件不存在或存储异常只记录告警，不向调用方抛出，
     * 避免账号注销等批量清理被单个坏文件阻断。
     */
    void deleteQuietly(String storedName);
}
