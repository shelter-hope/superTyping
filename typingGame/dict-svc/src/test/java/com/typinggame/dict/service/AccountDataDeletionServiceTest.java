package com.typinggame.dict.service;

import com.typinggame.dict.entity.CustomDictionary;
import com.typinggame.dict.repository.CustomDictionaryRepository;
import com.typinggame.dict.repository.DictionaryWordRepository;
import com.typinggame.dict.support.dictionary.DictionaryFileStore;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 账号注销清理：逐词库删词条与文件、最后删词库行；文件删除失败不影响数据库清理。
 */
class AccountDataDeletionServiceTest {

    @Test
    void nullUserIdIsNoop() {
        CustomDictionaryRepository dictionaryRepository = mock(CustomDictionaryRepository.class);
        DictionaryWordRepository wordRepository = mock(DictionaryWordRepository.class);
        DictionaryFileStore fileStore = mock(DictionaryFileStore.class);
        AccountDataDeletionService service =
                new AccountDataDeletionService(dictionaryRepository, wordRepository, fileStore);

        assertFalse(service.deleteUserData(null));
        verify(dictionaryRepository, never()).findByUserId(anyInt());
    }

    @Test
    void deletesWordsFilesAndDictionaries() {
        CustomDictionaryRepository dictionaryRepository = mock(CustomDictionaryRepository.class);
        DictionaryWordRepository wordRepository = mock(DictionaryWordRepository.class);
        DictionaryFileStore fileStore = mock(DictionaryFileStore.class);
        AccountDataDeletionService service =
                new AccountDataDeletionService(dictionaryRepository, wordRepository, fileStore);
        CustomDictionary first = dictionary(1, "a.json");
        CustomDictionary second = dictionary(2, "b.json");
        when(dictionaryRepository.findByUserId(7)).thenReturn(List.of(first, second));

        assertTrue(service.deleteUserData(7));

        verify(wordRepository).deleteByDictId(1);
        verify(wordRepository).deleteByDictId(2);
        verify(fileStore).deleteQuietly("a.json");
        verify(fileStore).deleteQuietly("b.json");
        verify(dictionaryRepository).deleteByUserId(7);
    }

    @Test
    void emptyDictionariesStillDeletesUserRows() {
        CustomDictionaryRepository dictionaryRepository = mock(CustomDictionaryRepository.class);
        DictionaryWordRepository wordRepository = mock(DictionaryWordRepository.class);
        DictionaryFileStore fileStore = mock(DictionaryFileStore.class);
        AccountDataDeletionService service =
                new AccountDataDeletionService(dictionaryRepository, wordRepository, fileStore);
        when(dictionaryRepository.findByUserId(7)).thenReturn(List.of());

        assertTrue(service.deleteUserData(7));

        verify(wordRepository, never()).deleteByDictId(anyInt());
        verify(dictionaryRepository).deleteByUserId(7);
    }

    private static CustomDictionary dictionary(int id, String fileName) {
        CustomDictionary dictionary = new CustomDictionary();
        dictionary.setDictId(id);
        dictionary.setFileName(fileName);
        return dictionary;
    }
}
