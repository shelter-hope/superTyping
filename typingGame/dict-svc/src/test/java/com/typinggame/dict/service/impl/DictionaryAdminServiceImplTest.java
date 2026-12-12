package com.typinggame.dict.service.impl;

import com.typinggame.dict.entity.CustomDictionary;
import com.typinggame.dict.entity.SystemDictionary;
import com.typinggame.dict.entity.SystemDictionaryWord;
import com.typinggame.dict.repository.CustomDictionaryRepository;
import com.typinggame.dict.repository.SystemDictionaryRepository;
import com.typinggame.dict.repository.SystemDictionaryWordRepository;
import com.typinggame.dict.support.dictionary.DictionaryFileStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 系统词库后台管理：默认值、部分更新、导入计数、难度收敛与 CSV 转义。 */
@ExtendWith(MockitoExtension.class)
class DictionaryAdminServiceImplTest {

    @Mock
    private SystemDictionaryRepository systemDictionaryRepository;
    @Mock
    private SystemDictionaryWordRepository systemDictionaryWordRepository;
    @Mock
    private CustomDictionaryRepository customDictionaryRepository;
    @Mock
    private DictionaryFileStore fileStore;

    private DictionaryAdminServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new DictionaryAdminServiceImpl(systemDictionaryRepository, systemDictionaryWordRepository,
                customDictionaryRepository, fileStore);
    }

    @Test
    void createRequiresNameAndDefaultsToActiveWithZeroCount() {
        assertThatThrownBy(() -> service.createSystemDictionary(Map.of("description", "x")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("name 不能为空");
        when(systemDictionaryRepository.save(any(SystemDictionary.class))).thenAnswer(invocation -> {
            SystemDictionary dictionary = invocation.getArgument(0);
            dictionary.setDictId(5);
            return dictionary;
        });

        SystemDictionary created = service.createSystemDictionary(Map.of("name", "基础词库", "category", "基础"));

        assertThat(created.getDictId()).isEqualTo(5);
        assertThat(created.getWordCount()).isZero();
        assertThat(created.getIsActive()).isTrue();
        assertThat(created.getCreateTime()).isNotNull();
    }

    @Test
    void updateOnlyTouchesProvidedFields() {
        SystemDictionary existing = dictionary(1, "旧名称", true);
        existing.setDescription("旧描述");
        when(systemDictionaryRepository.findById(1)).thenReturn(Optional.of(existing));
        when(systemDictionaryRepository.save(any(SystemDictionary.class))).thenAnswer(inv -> inv.getArgument(0));

        SystemDictionary updated = service.updateSystemDictionary(1,
                Map.of("name", "新名称", "isActive", "false", "category", "进阶"));

        assertThat(updated.getName()).isEqualTo("新名称");
        assertThat(updated.getIsActive()).isFalse();
        assertThat(updated.getCategory()).isEqualTo("进阶");
        assertThat(updated.getDescription()).isEqualTo("旧描述");
    }

    @Test
    void updateMissingDictionaryThrows() {
        when(systemDictionaryRepository.findById(9)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.updateSystemDictionary(9, Map.of("name", "x")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("词库不存在");
    }

    @Test
    void setActiveTogglesFlag() {
        SystemDictionary existing = dictionary(1, "库", true);
        when(systemDictionaryRepository.findById(1)).thenReturn(Optional.of(existing));
        when(systemDictionaryRepository.save(any(SystemDictionary.class))).thenAnswer(inv -> inv.getArgument(0));

        SystemDictionary updated = service.setSystemDictionaryActive(1, false);

        assertThat(updated.getIsActive()).isFalse();
    }

    @Test
    void deleteRemovesWordsThenDictionary() {
        when(systemDictionaryRepository.findById(1)).thenReturn(Optional.of(dictionary(1, "库", true)));

        service.deleteSystemDictionary(1);

        verify(systemDictionaryWordRepository).deleteByDictId(1);
        verify(systemDictionaryRepository).deleteById(1);
    }

    @Test
    void deleteMissingDictionaryThrows() {
        when(systemDictionaryRepository.findById(2)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.deleteSystemDictionary(2))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("词库不存在");
        verify(systemDictionaryWordRepository, never()).deleteByDictId(anyInt());
    }

    @Test
    void importCreatesDictionaryAndCountsPersistedWords() {
        when(fileStore.save(eq("w.txt"), any(byte[].class)))
                .thenReturn(new DictionaryFileStore.Stored("saved.txt", "/files/saved.txt"));
        when(systemDictionaryRepository.save(any(SystemDictionary.class))).thenAnswer(invocation -> {
            SystemDictionary dictionary = invocation.getArgument(0);
            if (dictionary.getDictId() == null) {
                dictionary.setDictId(9);
            }
            return dictionary;
        });
        when(systemDictionaryWordRepository.countByDictId(9)).thenReturn(2);

        Map<String, Object> result = service.importSystemDictionary(
                Map.of("filename", "w.txt", "text", "a\nb", "name", "导入库"));

        assertThat(result.get("imported")).isEqualTo(2);
        assertThat(result.get("fileUrl")).isEqualTo("/files/saved.txt");
        SystemDictionary dictionary = (SystemDictionary) result.get("dictionary");
        assertThat(dictionary.getDictId()).isEqualTo(9);
        assertThat(dictionary.getWordCount()).isEqualTo(2);
        assertThat(dictionary.getFileName()).isEqualTo("saved.txt");
        verify(systemDictionaryWordRepository, times(2)).save(any(SystemDictionaryWord.class));
    }

    @Test
    void importIntoExistingDictionaryKeepsItsName() {
        SystemDictionary existing = dictionary(3, "原库", true);
        when(systemDictionaryRepository.findById(3)).thenReturn(Optional.of(existing));
        when(fileStore.save(eq("w.txt"), any(byte[].class)))
                .thenReturn(new DictionaryFileStore.Stored("saved.txt", "/files/saved.txt"));
        when(systemDictionaryRepository.save(any(SystemDictionary.class))).thenAnswer(inv -> inv.getArgument(0));
        when(systemDictionaryWordRepository.countByDictId(3)).thenReturn(1);

        Map<String, Object> result = service.importSystemDictionary(Map.of(
                "filename", "w.txt", "text", "a", "name", "覆盖名", "dictId", 3));

        SystemDictionary dictionary = (SystemDictionary) result.get("dictionary");
        assertThat(dictionary.getDictId()).isEqualTo(3);
        assertThat(dictionary.getName()).isEqualTo("原库");
        assertThat(dictionary.getWordCount()).isEqualTo(1);
        verify(systemDictionaryRepository, times(1)).save(any(SystemDictionary.class));
    }

    @Test
    void importRequiresFilenameAndText() {
        assertThatThrownBy(() -> service.importSystemDictionary(Map.of("text", "a")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("filename");
        assertThatThrownBy(() -> service.importSystemDictionary(Map.of("filename", "w.txt")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("text");
    }

    @Test
    void createWordClampsDifficultyAndRefreshesCount() {
        SystemDictionary dictionary = dictionary(3, "库", true);
        when(systemDictionaryRepository.findById(3)).thenReturn(Optional.of(dictionary));
        when(systemDictionaryWordRepository.save(any(SystemDictionaryWord.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(systemDictionaryWordRepository.countByDictId(3)).thenReturn(7);

        SystemDictionaryWord saved = service.createWord(Map.of(
                "dictId", 3, "word", "abc", "difficultyLevel", 9));

        assertThat(saved.getDifficultyLevel()).isEqualTo(5);
        assertThat(dictionary.getWordCount()).isEqualTo(7);
        verify(systemDictionaryRepository).save(dictionary);
    }

    @Test
    void createWordRejectsBlankWordAndMissingDictionary() {
        when(systemDictionaryRepository.findById(3)).thenReturn(Optional.of(dictionary(3, "库", true)));
        when(systemDictionaryRepository.findById(99)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.createWord(Map.of("dictId", 3, "word", " ")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("word 不能为空");
        assertThatThrownBy(() -> service.createWord(Map.of("dictId", 99, "word", "abc")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("词库不存在");
        verify(systemDictionaryWordRepository, never()).save(any(SystemDictionaryWord.class));
    }

    @Test
    void updateWordMissingThrows() {
        when(systemDictionaryWordRepository.findById(5)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.updateWord(5, Map.of("word", "x")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("单词不存在");
    }

    @Test
    void updateWordUpdatesTextAndClampsDifficulty() {
        SystemDictionaryWord existing = word("old", 3);
        when(systemDictionaryWordRepository.findById(5)).thenReturn(Optional.of(existing));
        when(systemDictionaryWordRepository.save(any(SystemDictionaryWord.class))).thenAnswer(inv -> inv.getArgument(0));

        SystemDictionaryWord updated = service.updateWord(5, Map.of("word", "新词", "difficultyLevel", 0));

        assertThat(updated.getWord()).isEqualTo("新词");
        assertThat(updated.getDifficultyLevel()).isEqualTo(1);
    }

    @Test
    void deleteWordRemovesRowAndRefreshesCount() {
        SystemDictionaryWord existing = word("abc", 1);
        existing.setWordId(5);
        existing.setDictId(3);
        SystemDictionary dictionary = dictionary(3, "库", true);
        when(systemDictionaryWordRepository.findById(5)).thenReturn(Optional.of(existing));
        when(systemDictionaryWordRepository.countByDictId(3)).thenReturn(2);
        when(systemDictionaryRepository.findById(3)).thenReturn(Optional.of(dictionary));
        when(systemDictionaryRepository.save(any(SystemDictionary.class))).thenAnswer(inv -> inv.getArgument(0));

        service.deleteWord(5);

        verify(systemDictionaryWordRepository).delete(existing);
        assertThat(dictionary.getWordCount()).isEqualTo(2);
    }

    @Test
    void deleteMissingWordThrows() {
        when(systemDictionaryWordRepository.findById(6)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.deleteWord(6))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("单词不存在");
    }

    @Test
    void exportBuildsEscapedCsvWithDefaultDifficulty() {
        when(systemDictionaryRepository.findById(1)).thenReturn(Optional.of(dictionary(1, "库", true)));
        SystemDictionaryWord plain = word("plain", null);
        SystemDictionaryWord comma = word("a,b", 2);
        SystemDictionaryWord quote = word("say\"hi", 3);
        when(systemDictionaryWordRepository.findByDictId(eq(1), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(plain, comma, quote)));

        String csv = service.exportWords(1);

        assertThat(csv).isEqualTo("word,difficultyLevel\nplain,1\n\"a,b\",2\n\"say\"\"hi\",3\n");
    }

    @Test
    void exportMissingDictionaryThrows() {
        when(systemDictionaryRepository.findById(8)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.exportWords(8))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("词库不存在");
    }

    @Test
    void setCustomVisibilityTogglesAndRejectsMissing() {
        CustomDictionary existing = new CustomDictionary();
        existing.setDictId(4);
        existing.setIsPublic(false);
        when(customDictionaryRepository.findById(4)).thenReturn(Optional.of(existing));
        when(customDictionaryRepository.findById(5)).thenReturn(Optional.empty());
        when(customDictionaryRepository.save(any(CustomDictionary.class))).thenAnswer(inv -> inv.getArgument(0));

        CustomDictionary updated = service.setCustomVisibility(4, true);

        assertThat(updated.getIsPublic()).isTrue();
        assertThatThrownBy(() -> service.setCustomVisibility(5, true))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("自定义词库不存在");
    }

    @Test
    void updateCanClearDescriptionAndNullBodyIsRejected() {
        SystemDictionary existing = dictionary(1, "库", true);
        existing.setDescription("旧描述");
        when(systemDictionaryRepository.findById(1)).thenReturn(Optional.of(existing));
        when(systemDictionaryRepository.save(any(SystemDictionary.class))).thenAnswer(inv -> inv.getArgument(0));

        SystemDictionary updated = service.updateSystemDictionary(1,
                new java.util.HashMap<String, Object>(Map.of("description", "新描述")));

        assertThat(updated.getDescription()).isEqualTo("新描述");
        assertThatThrownBy(() -> service.createSystemDictionary(null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("name 不能为空");
    }

    @Test
    void createFallsBackToActiveWhenFlagIsNotBooleanOrString() {
        when(systemDictionaryRepository.save(any(SystemDictionary.class))).thenAnswer(inv -> inv.getArgument(0));

        SystemDictionary created = service.createSystemDictionary(Map.of("name", "库", "isActive", 1));

        assertThat(created.getIsActive()).isTrue();
    }

    @Test
    void importWithoutNameUsesFilename() {
        when(fileStore.save(eq("w.txt"), any(byte[].class)))
                .thenReturn(new DictionaryFileStore.Stored("saved.txt", "/files/saved.txt"));
        when(systemDictionaryRepository.save(any(SystemDictionary.class))).thenAnswer(invocation -> {
            SystemDictionary dictionary = invocation.getArgument(0);
            if (dictionary.getDictId() == null) {
                dictionary.setDictId(9);
            }
            return dictionary;
        });
        when(systemDictionaryWordRepository.countByDictId(9)).thenReturn(1);

        Map<String, Object> result = service.importSystemDictionary(Map.of("filename", "w.txt", "text", "a"));

        assertThat(((SystemDictionary) result.get("dictionary")).getName()).isEqualTo("w.txt");
    }

    @Test
    void createWordRejectsMissingDictIdAndNonNumericDifficulty() {
        assertThatThrownBy(() -> service.createWord(Map.of("word", "abc")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("词库不存在");

        SystemDictionary dictionary = dictionary(3, "库", true);
        when(systemDictionaryRepository.findById(3)).thenReturn(Optional.of(dictionary));
        when(systemDictionaryWordRepository.save(any(SystemDictionaryWord.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(systemDictionaryWordRepository.countByDictId(3)).thenReturn(1);

        SystemDictionaryWord saved = service.createWord(Map.of(
                "dictId", 3, "word", "abc", "difficultyLevel", "hard"));

        assertThat(saved.getDifficultyLevel()).isEqualTo(1);
    }

    @Test
    void exportRendersNullWordAsEmptyCell() {
        when(systemDictionaryRepository.findById(1)).thenReturn(Optional.of(dictionary(1, "库", true)));
        when(systemDictionaryWordRepository.findByDictId(eq(1), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(word(null, null))));

        assertThat(service.exportWords(1)).isEqualTo("word,difficultyLevel\n,1\n");
    }

    private static SystemDictionary dictionary(Integer id, String name, boolean active) {
        SystemDictionary dictionary = new SystemDictionary();
        dictionary.setDictId(id);
        dictionary.setName(name);
        dictionary.setIsActive(active);
        dictionary.setWordCount(0);
        return dictionary;
    }

    private static SystemDictionaryWord word(String text, Integer difficulty) {
        SystemDictionaryWord word = new SystemDictionaryWord();
        word.setWord(text);
        word.setDifficultyLevel(difficulty);
        return word;
    }
}
