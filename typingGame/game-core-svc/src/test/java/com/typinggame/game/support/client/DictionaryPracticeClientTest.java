package com.typinggame.game.support.client;

import com.typinggame.dto.dictionary.DictionaryPracticeUpdateDTO;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 词库练习回写：空入参短路，响应缺字段/为 null 按 0 处理，调用异常不得中断结算。
 */
class DictionaryPracticeClientTest {

    private final RestTemplate restTemplate = mock(RestTemplate.class);
    private final DictionaryPracticeClient client =
            new DictionaryPracticeClient(restTemplate, "http://dict/api/v1/internal/dictionaries/");
    private final List<Integer> dictIds = List.of(1);
    private final List<DictionaryPracticeUpdateDTO.PracticeItem> items = List.of(practiceItem());

    private static DictionaryPracticeUpdateDTO.PracticeItem practiceItem() {
        DictionaryPracticeUpdateDTO.PracticeItem item = new DictionaryPracticeUpdateDTO.PracticeItem();
        item.setWord("进化");
        item.setPracticeCount(1);
        item.setErrorCount(0);
        return item;
    }

    @Test
    void emptyInputSkipsRemoteCall() {
        assertEquals(0, client.recordPractice(null, items));
        assertEquals(0, client.recordPractice(List.of(), items));
        assertEquals(0, client.recordPractice(dictIds, null));
        assertEquals(0, client.recordPractice(dictIds, List.of()));
        verifyNoInteractions(restTemplate);
    }

    @Test
    void returnsUpdatedCountFromResponse() {
        when(restTemplate.postForObject(eq("http://dict/api/v1/internal/dictionaries/practice"),
                any(), eq(Map.class))).thenReturn(Map.of("updated", 3));

        assertEquals(3, client.recordPractice(dictIds, items));
        verify(restTemplate).postForObject(eq("http://dict/api/v1/internal/dictionaries/practice"),
                any(DictionaryPracticeUpdateDTO.class), eq(Map.class));
    }

    @Test
    void nullOrMalformedBodyFallsBackToZero() {
        when(restTemplate.postForObject(anyString(), any(), eq(Map.class)))
                .thenReturn(null)
                .thenReturn(Map.of("updated", "3"));

        assertEquals(0, client.recordPractice(dictIds, items));
        assertEquals(0, client.recordPractice(dictIds, items));
    }

    @Test
    void remoteFailureIsSwallowed() {
        when(restTemplate.postForObject(anyString(), any(), eq(Map.class)))
                .thenThrow(new IllegalStateException("dict down"));

        assertDoesNotThrow(() -> assertEquals(0, client.recordPractice(dictIds, items)));
    }
}
