package com.typinggame.dict.controller;

import com.typinggame.dict.entity.CustomDictionary;
import com.typinggame.dict.entity.SystemDictionary;
import com.typinggame.dict.service.DictionaryService;
import com.typinggame.dict.support.dictionary.DictionaryFileStore;
import com.typinggame.dto.dictionary.DictionaryCreateDTO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 词库公开 API：出站视图映射、按登录用户隔离自定义词库、文件下载头按扩展名给 MIME。
 */
class DictionaryControllerTest {

    private DictionaryService dictionaryService;
    private DictionaryFileStore fileStore;
    private DictionaryController controller;

    @BeforeEach
    void setUp() {
        dictionaryService = mock(DictionaryService.class);
        fileStore = mock(DictionaryFileStore.class);
        controller = new DictionaryController(dictionaryService, fileStore);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("7", null, List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void systemDictionariesAreMappedToView() {
        SystemDictionary entity = new SystemDictionary();
        entity.setDictId(1);
        entity.setName("basic");
        when(dictionaryService.getSystemDictionaries()).thenReturn(List.of(entity));

        assertEquals("basic", controller.getSystemDictionaries().getBody().getData().get(0).name());
    }

    @Test
    void customDictionariesAreScopedToCurrentUser() {
        CustomDictionary entity = new CustomDictionary();
        entity.setDictId(2);
        when(dictionaryService.getUserDictionaries(7)).thenReturn(List.of(entity));

        assertEquals(2, controller.getUserDictionaries().getBody().getData().get(0).dictId());
    }

    @Test
    void createPassesFormFieldsAndFile() {
        MockMultipartFile file = new MockMultipartFile("file", "a.json", "application/json", new byte[]{1});
        CustomDictionary created = new CustomDictionary();
        created.setDictId(3);
        when(dictionaryService.createCustomDictionary(eq(7), any(DictionaryCreateDTO.class), eq(file)))
                .thenReturn(created);

        assertEquals(3, controller.createCustomDictionary("mine", "desc", true, file)
                .getBody().getData().dictId());

        verify(dictionaryService).createCustomDictionary(eq(7), any(DictionaryCreateDTO.class), eq(file));
    }

    @Test
    void deleteReturnsServiceResult() {
        when(dictionaryService.deleteCustomDictionary(7, 3)).thenReturn(true);
        assertTrue(controller.deleteCustomDictionary(3).getBody().getData());
    }

    @Test
    void fileDownloadSetsInlineHeaderAndMime() {
        when(fileStore.resolve("words.csv")).thenReturn(Path.of("target/words.csv"));

        ResponseEntity<org.springframework.core.io.Resource> response = controller.file("words.csv");

        assertTrue(response.getHeaders().getContentDisposition().isInline());
        assertTrue(response.getHeaders().getContentType().toString().contains("csv"));
        assertSame(FileSystemResource.class, response.getBody().getClass());
    }
}
