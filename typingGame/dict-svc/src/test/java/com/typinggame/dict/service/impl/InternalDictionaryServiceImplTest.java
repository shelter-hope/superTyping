package com.typinggame.dict.service.impl;

import com.typinggame.dict.entity.CustomDictionary;
import com.typinggame.dict.entity.DictionaryWord;
import com.typinggame.dict.entity.SystemDictionary;
import com.typinggame.dict.entity.SystemDictionaryWord;
import com.typinggame.dict.repository.CustomDictionaryRepository;
import com.typinggame.dict.repository.DictionaryWordRepository;
import com.typinggame.dict.repository.SystemDictionaryRepository;
import com.typinggame.dict.repository.SystemDictionaryWordRepository;
import com.typinggame.dto.dictionary.DictionaryPracticeUpdateDTO;
import com.typinggame.dto.dictionary.DictionaryWordItemDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 内部词库接口护栏：词库归属过滤、取词来源分流与分页上限、
 * 练习统计累计时的熟练度/难度分档与异常入参归零。
 */
class InternalDictionaryServiceImplTest {

    private final CustomDictionaryRepository customDictionaryRepository = mock(CustomDictionaryRepository.class);
    private final SystemDictionaryRepository systemDictionaryRepository = mock(SystemDictionaryRepository.class);
    private final DictionaryWordRepository dictionaryWordRepository = mock(DictionaryWordRepository.class);
    private final SystemDictionaryWordRepository systemDictionaryWordRepository = mock(SystemDictionaryWordRepository.class);
    private InternalDictionaryServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new InternalDictionaryServiceImpl(customDictionaryRepository, systemDictionaryRepository,
                dictionaryWordRepository, systemDictionaryWordRepository);
    }

    @Test
    void allowedCustomDictIdsRequiresDictsAndUser() {
        assertTrue(service.allowedCustomDictIds(null, 7).isEmpty());
        assertTrue(service.allowedCustomDictIds(List.of(), 7).isEmpty());
        assertTrue(service.allowedCustomDictIds(List.of(1), null).isEmpty());

        CustomDictionary dictionary = new CustomDictionary();
        dictionary.setDictId(3);
        when(customDictionaryRepository.findByDictIdInAndUserId(List.of(1, 3), 7)).thenReturn(List.of(dictionary));
        assertEquals(List.of(3), service.allowedCustomDictIds(List.of(1, 3), 7));
    }

    @Test
    void activeSystemDictIdsFiltersInactiveRows() {
        assertTrue(service.activeSystemDictIds(null).isEmpty());
        assertTrue(service.activeSystemDictIds(List.of()).isEmpty());

        SystemDictionary dictionary = new SystemDictionary();
        dictionary.setDictId(5);
        when(systemDictionaryRepository.findByDictIdInAndIsActiveTrue(List.of(5, 6))).thenReturn(List.of(dictionary));
        assertEquals(List.of(5), service.activeSystemDictIds(List.of(5, 6)));
    }

    @Test
    void wordsReturnsEmptyWithoutDictIds() {
        assertTrue(service.words("SYSTEM", null, null, null).isEmpty());
        assertTrue(service.words("CUSTOM", List.of(), null, null).isEmpty());
        verify(systemDictionaryWordRepository, never()).findByDictIdIn(any(), any());
    }

    @Test
    void wordsReadsSystemSourceWithCappedPage() {
        SystemDictionaryWord word = new SystemDictionaryWord();
        word.setWord("apple");
        word.setDifficultyLevel(2);
        when(systemDictionaryWordRepository.findByDictIdIn(eq(List.of(5)), eq(PageRequest.of(0, 2000))))
                .thenReturn(List.of(word));

        List<DictionaryWordItemDTO> items = service.words("system", List.of(5), List.of("ignored"), 99_999);

        assertEquals(1, items.size());
        assertEquals("apple", items.get(0).getWord());
        assertEquals(2, items.get(0).getDifficultyLevel());
    }

    @Test
    void wordsReadsCustomSourceWithDefaultAndExplicitPageSize() {
        DictionaryWord word = new DictionaryWord();
        word.setWord("banana");
        word.setDifficultyLevel(3);
        when(dictionaryWordRepository.findByDictIdIn(eq(List.of(9)), eq(PageRequest.of(0, 500))))
                .thenReturn(List.of(word));
        when(dictionaryWordRepository.findByDictIdIn(eq(List.of(9)), eq(PageRequest.of(0, 20))))
                .thenReturn(List.of(word));

        assertEquals(1, service.words("CUSTOM", List.of(9), null, 0).size());
        assertEquals(1, service.words("CUSTOM", List.of(9), null, 20).size());
    }

    @Test
    void wordsFiltersCustomSourceByRequestedWordsWhenProvided() {
        DictionaryWord word = new DictionaryWord();
        word.setWord("apple");
        word.setDifficultyLevel(4);
        when(dictionaryWordRepository.findByDictIdInAndWordIn(List.of(9), List.of("apple"))).thenReturn(List.of(word));

        List<DictionaryWordItemDTO> items = service.words("CUSTOM", List.of(9), List.of("apple"), 100);

        assertEquals(1, items.size());
        assertEquals(4, items.get(0).getDifficultyLevel());
    }

    @Test
    void updatePracticeReturnsZeroForMissingPayloadParts() {
        assertEquals(0, service.updatePractice(null));

        DictionaryPracticeUpdateDTO noDict = new DictionaryPracticeUpdateDTO();
        noDict.setItems(List.of(item("a", 1, 0)));
        assertEquals(0, service.updatePractice(noDict));

        DictionaryPracticeUpdateDTO noItems = new DictionaryPracticeUpdateDTO();
        noItems.setDictIds(List.of(1));
        noItems.setItems(List.of());
        assertEquals(0, service.updatePractice(noItems));

        DictionaryPracticeUpdateDTO blankWords = new DictionaryPracticeUpdateDTO();
        blankWords.setDictIds(List.of(1));
        blankWords.setItems(List.of(item(" ", 1, 0), item(null, 1, 0)));
        assertEquals(0, service.updatePractice(blankWords));
        verify(dictionaryWordRepository, never()).saveAll(any());
    }

    @Test
    void updatePracticeReturnsZeroWhenNoWordMatches() {
        DictionaryPracticeUpdateDTO update = update(List.of(1), List.of(item("ghost", 1, 0)));
        when(dictionaryWordRepository.findByDictIdInAndWordIn(eq(List.of(1)), any())).thenReturn(List.of());

        assertEquals(0, service.updatePractice(update));
        verify(dictionaryWordRepository, never()).saveAll(any());
    }

    @Test
    void updatePracticeReturnsZeroWhenRepositoryOnlyReturnsStrayWords() {
        DictionaryPracticeUpdateDTO update = update(List.of(1), List.of(item("known", 1, 0)));
        when(dictionaryWordRepository.findByDictIdInAndWordIn(eq(List.of(1)), any()))
                .thenReturn(List.of(word("stray", 5, 0, 0)));

        assertEquals(0, service.updatePractice(update));
        verify(dictionaryWordRepository, never()).saveAll(any());
    }

    @Test
    void updatePracticeCoversProficiencyAndDifficultyBands() {
        DictionaryWord elite = word("elite", 100, 0, 10);
        DictionaryWord steady = word("steady", 0, 0, 6);
        DictionaryWord learning = word("learning", 0, 0, 3);
        DictionaryWord struggling = word("struggling", 0, 0, 0);
        DictionaryWord bumpy = word("bumpy", 0, 0, 0);
        DictionaryPracticeUpdateDTO update = update(List.of(1), List.of(
                item("elite", 0, 0),
                item("steady", 0, 0),
                item("learning", 0, 0),
                item("struggling", 5, 3),
                item("bumpy", 10, 4)));
        when(dictionaryWordRepository.findByDictIdInAndWordIn(eq(List.of(1)), any()))
                .thenReturn(List.of(elite, steady, learning, struggling, bumpy));

        int updated = service.updatePractice(update);

        assertEquals(5, updated);
        // 零错误：连胜累加，错误率 0，熟练度 5 / 难度 2
        assertEquals(10, elite.getUserContinuousCorrect());
        assertEquals(5, elite.getProficiencyLevel());
        assertEquals(2, elite.getDifficultyLevel());
        // 连胜 6 且零错误：熟练度 4
        assertEquals(new BigDecimal("0.00"), steady.getUserErrorRate());
        assertEquals(4, steady.getProficiencyLevel());
        // 连胜 3 且零错误：熟练度 3
        assertEquals(3, learning.getProficiencyLevel());
        // 60%：熟练度 1、难度 5，连胜被清零
        assertEquals(1, struggling.getProficiencyLevel());
        assertEquals(5, struggling.getDifficultyLevel());
        assertEquals(0, struggling.getUserContinuousCorrect());
        // 40%：难度 4
        assertEquals(4, bumpy.getDifficultyLevel());
        verify(dictionaryWordRepository).saveAll(any());
    }

    @Test
    void updatePracticeMergesDuplicatesClampsNegativeAndSkipsStrayRows() {
        DictionaryWord dup = word("dup", 10, 3, 2);
        DictionaryWord stray = word("stray", 5, 0, 0);
        DictionaryPracticeUpdateDTO update = update(List.of(2), List.of(
                item("dup", 2, 0),
                item("dup", 3, 1),
                item("neg", -5, -2)));
        DictionaryWord neg = word("neg", 10, 3, 2);
        when(dictionaryWordRepository.findByDictIdInAndWordIn(eq(List.of(2)), any()))
                .thenReturn(List.of(dup, stray, neg));

        int updated = service.updatePractice(update);

        assertEquals(2, updated);
        // 重复词条合并：练习 2+3=5、错误 0+1=1；仓库多返回的 stray 不参与更新
        assertEquals(15, dup.getTotalPracticeCount());
        assertEquals(4, dup.getErrorPracticeCount());
        assertEquals(0, dup.getUserContinuousCorrect());
        assertEquals(5, stray.getTotalPracticeCount());
        // 负数被夹到 0，累计值不变，错误率为既有 30%
        assertEquals(10, neg.getTotalPracticeCount());
        assertEquals(3, neg.getErrorPracticeCount());
        assertEquals(new BigDecimal("30.00"), neg.getUserErrorRate());
        assertEquals(2, neg.getProficiencyLevel());
        assertEquals(3, neg.getDifficultyLevel());
        assertTrue(dup.getLastPracticeTime() != null);
    }

    @Test
    void updatePracticeTreatsNullHistoryAsZero() {
        DictionaryWord fresh = word("fresh", 0, 0, null);
        fresh.setUserContinuousCorrect(null);
        DictionaryPracticeUpdateDTO update = update(List.of(1), List.of(item("fresh", 1, 0)));
        when(dictionaryWordRepository.findByDictIdInAndWordIn(eq(List.of(1)), any()))
                .thenReturn(List.of(fresh));

        assertEquals(1, service.updatePractice(update));

        // 历史错误率与连胜为空按 0 处理：本次零错误后连胜 1，熟练度/难度均落在基础档
        assertEquals(new BigDecimal("0.00"), fresh.getUserErrorRate());
        assertEquals(1, fresh.getUserContinuousCorrect());
        assertEquals(2, fresh.getProficiencyLevel());
        assertEquals(2, fresh.getDifficultyLevel());
    }

    private DictionaryPracticeUpdateDTO update(List<Integer> dictIds,
                                               List<DictionaryPracticeUpdateDTO.PracticeItem> items) {
        DictionaryPracticeUpdateDTO update = new DictionaryPracticeUpdateDTO();
        update.setDictIds(dictIds);
        update.setItems(items);
        return update;
    }

    private DictionaryPracticeUpdateDTO.PracticeItem item(String word, Integer practiceCount, Integer errorCount) {
        DictionaryPracticeUpdateDTO.PracticeItem item = new DictionaryPracticeUpdateDTO.PracticeItem();
        item.setWord(word);
        item.setPracticeCount(practiceCount);
        item.setErrorCount(errorCount);
        return item;
    }

    private DictionaryWord word(String text, int total, int errors, Integer streak) {
        DictionaryWord word = new DictionaryWord();
        word.setDictId(1);
        word.setWord(text);
        word.setTotalPracticeCount(total);
        word.setErrorPracticeCount(errors);
        word.setUserContinuousCorrect(streak);
        return word;
    }
}
