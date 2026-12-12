package com.typinggame.vo;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 统一响应结构的工厂方法契约：所有服务的出站成功/失败结构都依赖它。
 */
class ResultMessageTest {

    @Test
    void successCarriesData() {
        ResultMessage<String> message = ResultMessage.success("data");

        assertEquals(200, message.getCode());
        assertEquals("success", message.getMsg());
        assertEquals("data", message.getData());
    }

    @Test
    void successWithoutDataIsNullPayload() {
        ResultMessage<Void> message = ResultMessage.success();

        assertEquals(200, message.getCode());
        assertNull(message.getData());
    }

    @Test
    void errorDefaultsTo500() {
        ResultMessage<Void> message = ResultMessage.error("boom");

        assertEquals(500, message.getCode());
        assertEquals("boom", message.getMsg());
        assertNull(message.getData());
    }

    @Test
    void errorKeepsExplicitCodeAndPayload() {
        ResultMessage<String> message = ResultMessage.error(409, "冲突", "detail");

        assertEquals(409, message.getCode());
        assertEquals("冲突", message.getMsg());
        assertEquals("detail", message.getData());
    }
}
