package com.typinggame.common.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * traceId 入口契约：合法透传、非法值兜底为 UUID、链路执行期间 MDC 可用，
 * 且无论成功或异常都在 finally 清理，避免线程池复用串号。
 */
class TraceIdFilterTest {

    private final TraceIdFilter filter = new TraceIdFilter();

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    @Test
    void validHeaderIsTrimmedPropagatedAndCleared() throws Exception {
        HttpServletRequest request = mock(HttpServletRequest.class);
        HttpServletResponse response = mock(HttpServletResponse.class);
        FilterChain chain = mock(FilterChain.class);
        when(request.getHeader(TraceIdFilter.TRACE_HEADER)).thenReturn("  abc-1234  ");
        List<String> observed = new ArrayList<>();
        doAnswer(invocation -> {
            observed.add(MDC.get(TraceIdFilter.MDC_KEY));
            return null;
        }).when(chain).doFilter(request, response);

        filter.doFilterInternal(request, response, chain);

        assertThat(observed).containsExactly("abc-1234");
        verify(response).setHeader(TraceIdFilter.TRACE_HEADER, "abc-1234");
        assertThat(MDC.get(TraceIdFilter.MDC_KEY)).isNull();
    }

    @Test
    void missingOrInvalidHeaderGeneratesUuid() throws Exception {
        for (String candidate : new String[]{null, "short", "has space 123", "x".repeat(65)}) {
            assertGeneratedTraceId(candidate);
        }
    }

    @Test
    void exceptionFromChainStillClearsMdc() throws Exception {
        HttpServletRequest request = mock(HttpServletRequest.class);
        HttpServletResponse response = mock(HttpServletResponse.class);
        FilterChain chain = mock(FilterChain.class);
        when(request.getHeader(TraceIdFilter.TRACE_HEADER)).thenReturn("abc-1234");
        doThrow(new ServletException("boom")).when(chain).doFilter(request, response);

        assertThatThrownBy(() -> filter.doFilterInternal(request, response, chain))
                .isInstanceOf(ServletException.class);
        assertThat(MDC.get(TraceIdFilter.MDC_KEY)).isNull();
    }

    private void assertGeneratedTraceId(String candidate) throws Exception {
        HttpServletRequest request = mock(HttpServletRequest.class);
        HttpServletResponse response = mock(HttpServletResponse.class);
        FilterChain chain = mock(FilterChain.class);
        when(request.getHeader(TraceIdFilter.TRACE_HEADER)).thenReturn(candidate);

        filter.doFilterInternal(request, response, chain);

        verify(response).setHeader(org.mockito.ArgumentMatchers.eq(TraceIdFilter.TRACE_HEADER),
                org.mockito.ArgumentMatchers.matches("[0-9a-f-]{36}"));
        verify(chain).doFilter(request, response);
    }
}
