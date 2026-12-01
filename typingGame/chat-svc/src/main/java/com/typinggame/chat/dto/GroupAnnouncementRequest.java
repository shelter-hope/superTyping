package com.typinggame.chat.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

/** 群公告更新请求。 */
@Data
public class GroupAnnouncementRequest {
    @Size(max = 500, message = "群公告不能超过500字")
    private String announcement;
}
