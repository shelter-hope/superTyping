package com.typinggame.civ.dto;

import java.util.List;

/** 文明树完整快照：前端一次加载后本地完成布局、筛选与检索。 */
public record CivTreeView(
        List<EraView> eras,
        List<DomainView> domains,
        List<TechNodeView> nodes
) {
}
