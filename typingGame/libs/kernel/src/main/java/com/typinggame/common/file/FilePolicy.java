package com.typinggame.common.file;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 文件上传统一契约（T15）：头像、IM 附件、词库导入三处上传共用同一套文件名清洗、
 * 扩展名与 MIME 解析、大小校验和存储路径越界防护。
 * 各服务只保留自己的存储目录与下载鉴权策略（头像/词库为公开读，IM 附件走会话 ACL），
 * 不得再各自复制这些校验规则。纯静态工具类，无状态，线程安全。
 */
public final class FilePolicy {

    /** 头像上传上限 2MB。 */
    public static final long AVATAR_MAX_BYTES = 2L * 1024 * 1024;
    /** 词库导入上限 1MB。 */
    public static final long DICTIONARY_MAX_BYTES = 1024L * 1024;

    /** 浏览器未提供类型时使用的通用二进制类型，视为未知并交由扩展名判定。 */
    public static final String OCTET_STREAM = "application/octet-stream";

    /** 规范扩展名 -> MIME；表格是唯一事实源，新增格式只在此维护。 */
    private static final Map<String, String> MEDIA_TYPES = Map.ofEntries(
            Map.entry("jpg", "image/jpeg"),
            Map.entry("jpeg", "image/jpeg"),
            Map.entry("png", "image/png"),
            Map.entry("gif", "image/gif"),
            Map.entry("webp", "image/webp"),
            Map.entry("pdf", "application/pdf"),
            Map.entry("txt", "text/plain"),
            Map.entry("csv", "text/csv"),
            Map.entry("zip", "application/zip"),
            Map.entry("mp3", "audio/mpeg"),
            Map.entry("wav", "audio/wav"),
            Map.entry("m4a", "audio/mp4"),
            Map.entry("aac", "audio/aac"),
            Map.entry("ogg", "audio/ogg"),
            Map.entry("webm", "audio/webm")
    );

    /** 头像只按 Content-Type 校验，需要由 MIME 反查落盘扩展名（jpeg 统一收敛为 jpg）。 */
    private static final Map<String, String> AVATAR_EXTENSIONS = Map.of(
            "image/jpeg", "jpg",
            "image/png", "png",
            "image/gif", "gif",
            "image/webp", "webp"
    );

    private FilePolicy() {
    }

    /** 校验通过的文件元数据：originalName 已清洗，mediaType 以扩展名为准。 */
    public record Validated(String originalName, String extension, String mediaType, long sizeBytes) {
    }

    /** 单类上传的约束：大小上限 + 允许扩展名 + 面向用户的错误文案。 */
    public record Spec(long maxBytes, Set<String> allowedExtensions, String sizeHint, String extensionHint) {
    }

    /**
     * 按规格校验上传文件：先清洗文件名并取扩展名，再做扩展名白名单与大小校验。
     * 内容类型不在此校验，调用方按需用 {@link #matchesFamily} / {@link #isCompatible} 补充。
     */
    public static Validated validate(String originalFilename, long sizeBytes, Spec spec) {
        String originalName = sanitizeName(originalFilename);
        String extension = extensionOf(originalName);
        if (!spec.allowedExtensions().contains(extension)) {
            throw new IllegalArgumentException(spec.extensionHint());
        }
        requireSize(sizeBytes, spec.maxBytes(), spec.sizeHint());
        return new Validated(originalName, extension, mediaTypeFor(extension), sizeBytes);
    }

    /** 空文件按「未选择文件」处理，超过上限时返回调用方给定的提示。 */
    public static void requireSize(long sizeBytes, long maxBytes, String sizeHint) {
        if (sizeBytes <= 0) {
            throw new IllegalArgumentException("请选择文件");
        }
        if (sizeBytes > maxBytes) {
            throw new IllegalArgumentException(sizeHint);
        }
    }

    /** 去掉路径前缀与控制字符/引号等展示风险字符；超长保留尾部以保住扩展名。 */
    public static String sanitizeName(String original) {
        String name = original == null ? "" : original;
        int separator = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        if (separator >= 0) {
            name = name.substring(separator + 1);
        }
        name = name.replaceAll("[\\x00-\\x1F\\x7F\\\\\"'<>|:*?]", "_").trim();
        if (name.length() > 200) {
            name = name.substring(name.length() - 200);
        }
        return name.isBlank() ? "file" : name;
    }

    /** 取小写扩展名；无扩展名或点号结尾返回空串（不做白名单判断）。 */
    public static String extensionOf(String name) {
        if (name == null) {
            return "";
        }
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) {
            return "";
        }
        return name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    /** 扩展名对应的规范 MIME；未知扩展名回退 {@link #OCTET_STREAM}。 */
    public static String mediaTypeFor(String extension) {
        return MEDIA_TYPES.getOrDefault(extension == null ? "" : extension.toLowerCase(Locale.ROOT), OCTET_STREAM);
    }

    /** 头像等仅凭 Content-Type 校验的场景：返回落盘扩展名，不支持的类型返回 null。 */
    public static String avatarExtensionFor(String contentType) {
        return AVATAR_EXTENSIONS.get(normalizedContentType(contentType));
    }

    /** 归一化 Content-Type（小写、去参、去空白）；缺失时返回空串。 */
    public static String normalizedContentType(String raw) {
        if (raw == null) {
            return "";
        }
        String media = raw.trim().toLowerCase(Locale.ROOT);
        int parameter = media.indexOf(';');
        return parameter < 0 ? media : media.substring(0, parameter).trim();
    }

    /** 判断提供的 Content-Type 是否属于指定族（如 image/、audio/）；未知类型放行给扩展名判定。 */
    public static boolean matchesFamily(String rawContentType, String familyPrefix) {
        String media = normalizedContentType(rawContentType);
        return media.isEmpty() || OCTET_STREAM.equals(media) || media.startsWith(familyPrefix);
    }

    /** 判断提供的 Content-Type 与扩展名推导出的 MIME 是否兼容（含 zip 别名与 text/* 通配）。 */
    public static boolean isCompatible(String rawContentType, String expectedMediaType) {
        String media = normalizedContentType(rawContentType);
        if (media.isEmpty() || OCTET_STREAM.equals(media) || media.equals(expectedMediaType)) {
            return true;
        }
        if ("application/zip".equals(expectedMediaType)) {
            return "application/x-zip-compressed".equals(media);
        }
        if ("text/plain".equals(expectedMediaType)) {
            return media.startsWith("text/");
        }
        return false;
    }

    /**
     * 将已落盘文件名解析为 root 下的绝对路径，拒绝绝对路径、目录分隔符与 `..`，
     * 防止上传/下载接口被用于目录穿越。文件是否存在由调用方决定。
     */
    public static Path resolveWithin(Path root, String storedName) {
        Path normalizedRoot = root.toAbsolutePath().normalize();
        if (storedName == null || storedName.isBlank()) {
            throw new IllegalArgumentException("文件名不合法");
        }
        if (storedName.contains("/") || storedName.contains("\\") || storedName.contains("..")) {
            throw new IllegalArgumentException("文件名不合法");
        }
        Path path = normalizedRoot.resolve(storedName).normalize();
        if (!path.startsWith(normalizedRoot)) {
            throw new IllegalArgumentException("文件名不合法");
        }
        return path;
    }

    /** 解析已落盘文件；不存在或名称非法时返回 null，供下载接口按 404 处理。 */
    public static Path resolveExisting(Path root, String storedName) {
        try {
            Path path = resolveWithin(root, storedName);
            return Files.isRegularFile(path) ? path : null;
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }
}
