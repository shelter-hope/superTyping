package com.typinggame.admin.support.security;

/**
 * 后台三分域：平台管理 / 内容运营 / 数据分析。
 *
 * <p>职责边界：只描述「分区」这一领域概念，不承载角色判断；
 * 角色准入与路径归属见 {@link AdminDomainPolicy}。前端 `features/admin/adminDomains.ts` 为同构副本。
 */
public enum AdminDomain {

    /** 平台管理：账号、系统参数、高级配置、操作日志、实验室。 */
    PLATFORM("平台管理"),

    /** 内容运营：系统词库、系统公告、怪物配置、游戏规则。 */
    CONTENT("内容运营"),

    /** 数据分析：概览、记录、趋势、统计、排行与聊天/AI 数据查看（默认只读）。 */
    DATA("数据分析");

    private final String label;

    AdminDomain(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
