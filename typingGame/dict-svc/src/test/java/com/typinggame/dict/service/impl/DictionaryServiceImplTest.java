package com.typinggame.dict.service.impl;

import com.typinggame.dict.entity.CustomDictionary;
import com.typinggame.dict.entity.DictionaryWord;
import com.typinggame.dict.entity.SystemDictionary;
import com.typinggame.dict.entity.SystemDictionaryWord;
import com.typinggame.dict.repository.CustomDictionaryRepository;
import com.typinggame.dict.repository.DictionaryWordRepository;
import com.typinggame.dict.repository.SystemDictionaryRepository;
import com.typinggame.dict.support.dictionary.DictionaryFileStore;
import com.typinggame.dto.dictionary.DictionaryCreateDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 自定义词库主流程：上传解析、落库计数与归属校验删除。 */
@ExtendWith(MockitoExtension.class)
class DictionaryServiceImplTest {

    @Mock
    private CustomDictionaryRepository customDictionaryRepository;
    @Mock
    private DictionaryWordRepository dictionaryWordRepository;
    @Mock
    private SystemDictionaryRepository systemDictionaryRepository;
    @Mock
    private DictionaryFileStore dictionaryFileStore;

    private DictionaryServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new DictionaryServiceImpl(customDictionaryRepository, dictionaryWordRepository,
                systemDictionaryRepository, dictionaryFileStore);
    }

    @Test
    void createRejectsMissingOrEmptyFile() {
        DictionaryCreateDTO dto = new DictionaryCreateDTO();
        dto.setName("我的词库");

        assertThatThrownBy(() -> service.createCustomDictionary(7, dto, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("请上传");

        MultipartFile empty = mock(MultipartFile.class);
        when(empty.isEmpty()).thenReturn(true);
        assertThatThrownBy(() -> service.createCustomDictionary(7, dto, empty))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("请上传");
    }

    @Test
    void createParsesWordsStoresFileAndCountsThem() {
        DictionaryCreateDTO dto = new DictionaryCreateDTO();
        dto.setName("我的词库");
        dto.setDescription("练习用");
        dto.setIsPublic(true);
        MockMultipartFile file = new MockMultipartFile("file", "words.txt", "text/plain",
                "a\nb\nc".getBytes(StandardCharsets.UTF_8));
        when(dictionaryFileStore.save(eq("words.txt"), any(byte[].class)))
                .thenReturn(new DictionaryFileStore.Stored("saved.txt", "/api/v1/dictionaries/files/saved.txt"));
        when(customDictionaryRepository.save(any(CustomDictionary.class))).thenAnswer(invocation -> {
            CustomDictionary dictionary = invocation.getArgument(0);
            if (dictionary.getDictId() == null) {
                dictionary.setDictId(11);
            }
            return dictionary;
        });

        CustomDictionary created = service.createCustomDictionary(7, dto, file);

        assertThat(created.getDictId()).isEqualTo(11);
        assertThat(created.getUserId()).isEqualTo(7);
        assertThat(created.getName()).isEqualTo("我的词库");
        assertThat(created.getIsPublic()).isTrue();
        assertThat(created.getWordCount()).isEqualTo(3);
        assertThat(created.getFileName()).isEqualTo("saved.txt");
        assertThat(created.getFileUrl()).isEqualTo("/api/v1/dictionaries/files/saved.txt");
        verify(dictionaryWordRepository, times(3)).save(any(DictionaryWord.class));
    }

    @Test
    void createFallsBackToDefaultFilenameWhenOriginalNameMissing() throws IOException {
        DictionaryCreateDTO dto = new DictionaryCreateDTO();
        dto.setName("无文件名");
        MultipartFile file = mock(MultipartFile.class);
        when(file.isEmpty()).thenReturn(false);
        when(file.getOriginalFilename()).thenReturn(null);
        when(file.getBytes()).thenReturn("x".getBytes(StandardCharsets.UTF_8));
        when(dictionaryFileStore.save(eq("words.txt"), any(byte[].class)))
                .thenReturn(new DictionaryFileStore.Stored("saved.txt", "/files/saved.txt"));
        when(customDictionaryRepository.save(any(CustomDictionary.class))).thenAnswer(invocation -> {
            CustomDictionary dictionary = invocation.getArgument(0);
            dictionary.setDictId(12);
            return dictionary;
        });

        CustomDictionary created = service.createCustomDictionary(7, dto, file);

        assertThat(created.getWordCount()).isEqualTo(1);
        verify(dictionaryFileStore).save(eq("words.txt"), any(byte[].class));
    }

    @Test
    void createWrapsFileReadFailure() throws IOException {
        DictionaryCreateDTO dto = new DictionaryCreateDTO();
        dto.setName("坏文件");
        MultipartFile file = mock(MultipartFile.class);
        when(file.isEmpty()).thenReturn(false);
        when(file.getOriginalFilename()).thenReturn("words.txt");
        when(file.getBytes()).thenThrow(new IOException("boom"));

        assertThatThrownBy(() -> service.createCustomDictionary(7, dto, file))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("读取词库文件失败");
        verify(dictionaryFileStore, never()).save(anyString(), any(byte[].class));
    }

    @Test
    void deleteRemovesOnlyOwnedDictionary() {
        CustomDictionary owned = new CustomDictionary();
        owned.setDictId(3);
        owned.setUserId(7);
        when(customDictionaryRepository.findById(3)).thenReturn(Optional.of(owned));

        assertThat(service.deleteCustomDictionary(7, 3)).isTrue();
        verify(dictionaryWordRepository).deleteByDictId(3);
        verify(customDictionaryRepository).delete(owned);
    }

    @Test
    void deleteRejectsOtherUsersDictionaryAndMissingOne() {
        CustomDictionary other = new CustomDictionary();
        other.setDictId(3);
        other.setUserId(8);
        when(customDictionaryRepository.findById(3)).thenReturn(Optional.of(other));
        when(customDictionaryRepository.findById(4)).thenReturn(Optional.empty());

        assertThat(service.deleteCustomDictionary(7, 3)).isFalse();
        assertThat(service.deleteCustomDictionary(7, 4)).isFalse();
        verify(dictionaryWordRepository, never()).deleteByDictId(anyInt());
        verify(customDictionaryRepository, never()).delete(any(CustomDictionary.class));
    }

    @Test
    void listDelegatesToRepositories() {
        service.getSystemDictionaries();
        service.getUserDictionaries(7);

        verify(systemDictionaryRepository).findByIsActiveTrue();
        verify(customDictionaryRepository).findByUserId(7);
    }
}
