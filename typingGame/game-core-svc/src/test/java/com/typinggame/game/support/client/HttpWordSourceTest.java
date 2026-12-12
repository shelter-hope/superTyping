package com.typinggame.game.support.client;

import com.typinggame.game.domain.game.service.word.WordSource;
import com.typinggame.dto.dictionary.DictionaryWordItemDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * 词库内部客户端护栏：空入参不发起远程调用、词条空值过滤，
 * 以及 dict-svc 异常时按空词库降级而不是把对局打成 500。
 */
class HttpWordSourceTest {

    private RestTemplate restTemplate;
    private HttpWordSource wordSource;

    @BeforeEach
    void setUp() {
        restTemplate = mock(RestTemplate.class);
        wordSource = new HttpWordSource(restTemplate, "http://dict-svc/dict-svc/api/v1/internal/dictionaries");
    }

    @Test
    void emptyOrNullIdsSkipRemoteCall() {
        assertTrue(wordSource.allowedCustomDictIds(List.of(), 7).isEmpty());
        assertTrue(wordSource.activeSystemDictIds(null).isEmpty());
        verifyNoInteractions(restTemplate);
    }

    @Test
    void idsAreReturnedFromRemote() {
        doReturn(ResponseEntity.ok(List.of(3, 5))).when(restTemplate).exchange(
                anyString(), eq(HttpMethod.POST), any(HttpEntity.class), any(ParameterizedTypeReference.class));

        assertEquals(List.of(3, 5), wordSource.allowedCustomDictIds(List.of(3, 5, 9), 7));
    }

    @Test
    void nullIdBodyFallsBackToEmpty() {
        doReturn(ResponseEntity.ok(null)).when(restTemplate).exchange(
                anyString(), eq(HttpMethod.POST), any(HttpEntity.class), any(ParameterizedTypeReference.class));

        assertTrue(wordSource.activeSystemDictIds(List.of(1)).isEmpty());
    }

    @Test
    void idQueryFailureDegradesToEmpty() {
        doThrow(new RestClientException("down")).when(restTemplate).exchange(
                anyString(), eq(HttpMethod.POST), any(HttpEntity.class), any(ParameterizedTypeReference.class));

        assertTrue(wordSource.allowedCustomDictIds(List.of(1), 7).isEmpty());
    }

    @Test
    void wordsAreFilteredAndMapped() {
        DictionaryWordItemDTO valid = new DictionaryWordItemDTO("hello", 2);
        DictionaryWordItemDTO blank = new DictionaryWordItemDTO(" ", 1);
        DictionaryWordItemDTO nullWord = new DictionaryWordItemDTO(null, 1);
        doReturn(ResponseEntity.ok(java.util.Arrays.asList(valid, null, blank, nullWord)))
                .when(restTemplate).exchange(
                        anyString(), eq(HttpMethod.POST), any(HttpEntity.class),
                        any(ParameterizedTypeReference.class));

        List<WordSource.WordEntry> words = wordSource.customWords(List.of(1));

        assertEquals(1, words.size());
        assertEquals("hello", words.get(0).word());
        assertEquals(2, words.get(0).difficultyLevel());
    }

    @Test
    void emptyWordBodyDegradesToEmpty() {
        doReturn(ResponseEntity.ok(List.of())).when(restTemplate).exchange(
                anyString(), eq(HttpMethod.POST), any(HttpEntity.class), any(ParameterizedTypeReference.class));

        assertTrue(wordSource.systemWords(List.of(1)).isEmpty());
    }

    @Test
    void wordQueryFailureDegradesToEmpty() {
        doThrow(new RestClientException("down")).when(restTemplate).exchange(
                anyString(), eq(HttpMethod.POST), any(HttpEntity.class), any(ParameterizedTypeReference.class));

        assertTrue(wordSource.systemWords(List.of(1)).isEmpty());
    }

    @Test
    void trailingSlashInBaseUrlIsTrimmed() {
        HttpWordSource trimmed = new HttpWordSource(restTemplate, "http://dict-svc/base/");
        doReturn(ResponseEntity.ok(List.of(1))).when(restTemplate).exchange(
                anyString(), eq(HttpMethod.POST), any(HttpEntity.class), any(ParameterizedTypeReference.class));
        ArgumentCaptor<String> url = ArgumentCaptor.forClass(String.class);

        trimmed.activeSystemDictIds(List.of(1));

        org.mockito.Mockito.verify(restTemplate).exchange(
                url.capture(), eq(HttpMethod.POST), any(HttpEntity.class), any(ParameterizedTypeReference.class));
        assertEquals("http://dict-svc/base/ids", url.getValue());
    }
}
