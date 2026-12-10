package com.typinggame.admin.dto;

import lombok.Data;

import java.util.List;

/**
 * 远程应用 iframe 沙箱接入信息（前端 RemoteAppEntry 对应子集）。
 * sandbox 固定 iframe；allowedOrigins 为 postMessage 白名单（空名单在配置侧已被拦截）。
 */
@Data
public class RemoteAppEntryDTO {

    /** 独立部署的应用入口 URL。 */
    private String entryUrl;

    /** postMessage 握手白名单来源。 */
    private List<String> allowedOrigins;

    /** 沙箱形态，当前固定 "iframe"。 */
    private String sandbox;
}
