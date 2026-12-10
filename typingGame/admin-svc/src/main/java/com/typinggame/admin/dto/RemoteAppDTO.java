package com.typinggame.admin.dto;

import lombok.Data;

import java.util.List;

/**
 * 工作台远程应用清单条目（GET /api/v1/workbench/apps）。
 * 字段为前端 WorkbenchAppManifest 远程子集：routes 由前端桥接路由生成，本端点不下发。
 */
@Data
public class RemoteAppDTO {

    /** 应用 id（前端 registry.remote 注册键），来自配置 key。 */
    private String id;

    private String title;

    private String blurb;

    /** 展示图标（透传前端 manifest.icon，由前端负责渲染与校验）。 */
    private String icon;

    /** 启动台排序权重，升序；同序按 id 稳定排序。 */
    private Integer order;

    /** 启动台分组（game/social/ai/tool/biz），与前端白名单枚举一致。 */
    private String category;

    /** 声明的数据域（profile/friends/stats/admin，与前端 APP_PERMISSIONS 白名单一致）。 */
    private List<String> permissions;

    /** 应用挂载路径（桥接路由生成依据）。 */
    private String basePath;

    /** 应用首页路径。 */
    private String homePath;

    /** iframe 沙箱接入信息。 */
    private RemoteAppEntryDTO remote;
}
