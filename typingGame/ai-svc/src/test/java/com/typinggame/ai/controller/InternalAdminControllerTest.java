package com.typinggame.ai.controller;

import com.typinggame.ai.dto.AiUsageSummaryDTO;
import com.typinggame.ai.service.AiUsageQueryService;
import com.typinggame.ai.service.InternalAdminService;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import com.typinggame.vo.ResultMessage;

import java.lang.reflect.Method;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class InternalAdminControllerTest {

    @Test
    void returnsUsageSummaryFromQueryService() {
        AiUsageQueryService queryService = mock(AiUsageQueryService.class);
        AiUsageSummaryDTO summary = new AiUsageSummaryDTO(7, List.of(), 0, 0, 0, 0, 0, 0, null);
        when(queryService.dailyUsage(7)).thenReturn(summary);
        InternalAdminController controller = new InternalAdminController(
                mock(InternalAdminService.class), queryService);

        ResponseEntity<ResultMessage<AiUsageSummaryDTO>> response = controller.usage(7);

        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getData()).isSameAs(summary);
    }

    @Test
    void usageEndpointDefaultsToSevenDays() throws NoSuchMethodException {
        Method method = InternalAdminController.class.getMethod("usage", int.class);

        assertThat(method.getAnnotation(GetMapping.class).value()).containsExactly("/ai-usage");
        assertThat(method.getParameters()[0].getAnnotation(RequestParam.class).defaultValue()).isEqualTo("7");
    }
}
