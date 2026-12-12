package com.typinggame.game.domain.stats.service.impl;

import com.typinggame.dto.stats.CharacterStatsBatchUpdateDTO;
import com.typinggame.dto.stats.CharacterStatsUpdateDTO;
import com.typinggame.game.domain.stats.entity.CharacterStats;
import com.typinggame.game.domain.stats.repository.CharacterStatsRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 字符统计累加契约：空值/空字符跳过、正确与错误计数、准确率换算、
 * 新字符的类型推断，以及查询方法的 limit 下限保护。
 */
@ExtendWith(MockitoExtension.class)
class CharacterStatsServiceImplTest {

    @Mock
    private CharacterStatsRepository characterStatsRepository;

    @InjectMocks
    private CharacterStatsServiceImpl service;

    @Test
    void batchUpdateIgnoresNullPayloadAndNullUpdates() {
        service.batchUpdate(7, null);
        service.batchUpdate(7, new CharacterStatsBatchUpdateDTO());

        verifyNoInteractions(characterStatsRepository);
    }

    @Test
    void batchUpdateSkipsInvalidEntriesAndSavesValidOne() {
        CharacterStatsBatchUpdateDTO dto = batch(
                update(null, null, true),
                update("   ", "lower", true),
                update(" a ", "special", true));
        when(characterStatsRepository.findByUserIdAndCharValue(7, "a")).thenReturn(Optional.empty());

        service.batchUpdate(7, dto);

        ArgumentCaptor<CharacterStats> captor = ArgumentCaptor.forClass(CharacterStats.class);
        verify(characterStatsRepository).saveAndFlush(captor.capture());
        CharacterStats saved = captor.getValue();
        assertThat(saved.getUserId()).isEqualTo(7);
        assertThat(saved.getCharValue()).isEqualTo("a");
        assertThat(saved.getCharType()).isEqualTo("special");
        assertThat(saved.getTotalAttempts()).isEqualTo(1);
        assertThat(saved.getCorrectAttempts()).isEqualTo(1);
        assertThat(saved.getErrorCount()).isZero();
        assertThat(saved.getAverageAccuracy()).isEqualByComparingTo("100");
        assertThat(saved.getRecentAccuracy()).isEqualByComparingTo("100");
        assertThat(saved.getUpdateTime()).isNotNull();
    }

    @Test
    void existingStatsAccumulatesAndTreatsNullCountersAsZero() {
        CharacterStats existing = new CharacterStats();
        existing.setUserId(7);
        existing.setCharValue("q");
        when(characterStatsRepository.findByUserIdAndCharValue(7, "q")).thenReturn(Optional.of(existing));

        service.batchUpdate(7, batch(update("q", null, true), update("q", null, false)));

        verify(characterStatsRepository, times(2)).saveAndFlush(existing);
        assertThat(existing.getTotalAttempts()).isEqualTo(2);
        assertThat(existing.getCorrectAttempts()).isEqualTo(1);
        assertThat(existing.getErrorCount()).isEqualTo(1);
        assertThat(existing.getAverageAccuracy()).isEqualByComparingTo("50");
        assertThat(existing.getRecentAccuracy()).isEqualByComparingTo("50");
        assertThat(existing.getUpdateTime()).isNotNull();
    }

    @Test
    void newStatsInferCharTypeWhenMissingOrBlank() {
        when(characterStatsRepository.findByUserIdAndCharValue(eq(7), anyString())).thenReturn(Optional.empty());

        service.batchUpdate(7, batch(
                update("a", null, true),
                update("A", " ", true),
                update("1", null, true),
                update("汉", null, true),
                update(",", null, true),
                update("ab", null, true)));

        ArgumentCaptor<CharacterStats> captor = ArgumentCaptor.forClass(CharacterStats.class);
        verify(characterStatsRepository, times(6)).saveAndFlush(captor.capture());
        assertThat(captor.getAllValues()).extracting(CharacterStats::getCharType)
                .containsExactly("lower", "upper", "number", "chinese", "punct", "unknown");
    }

    @Test
    void queryMethodsDelegateAndClampNonPositiveLimits() {
        when(characterStatsRepository.findByUserId(7)).thenReturn(List.of(new CharacterStats()));
        when(characterStatsRepository.findByUserIdOrderByErrorCountDesc(eq(7), any(Pageable.class)))
                .thenReturn(List.of());
        when(characterStatsRepository.findByUserIdOrderByAverageAccuracyAsc(eq(7), any(Pageable.class)))
                .thenReturn(List.of());

        assertThat(service.getUserStats(7)).hasSize(1);
        assertThat(service.getWeakChars(7, 0)).isEmpty();
        assertThat(service.getLowAccuracyChars(7, -5)).isEmpty();

        ArgumentCaptor<Pageable> weaknessPage = ArgumentCaptor.forClass(Pageable.class);
        ArgumentCaptor<Pageable> accuracyPage = ArgumentCaptor.forClass(Pageable.class);
        verify(characterStatsRepository).findByUserIdOrderByErrorCountDesc(eq(7), weaknessPage.capture());
        verify(characterStatsRepository).findByUserIdOrderByAverageAccuracyAsc(eq(7), accuracyPage.capture());
        assertThat(weaknessPage.getValue().getPageSize()).isEqualTo(1);
        assertThat(accuracyPage.getValue().getPageSize()).isEqualTo(1);
    }

    @Test
    void findAllAndDeleteDelegate() {
        Specification<CharacterStats> specification = (root, query, criteriaBuilder) -> null;
        Pageable pageable = PageRequest.of(0, 10);
        Page<CharacterStats> page = new PageImpl<>(List.of(new CharacterStats()));
        when(characterStatsRepository.findAll(specification, pageable)).thenReturn(page);

        assertThat(service.findAll(specification, pageable)).isSameAs(page);
        service.deleteByUserId(7);

        verify(characterStatsRepository).deleteByUserId(7);
        verify(characterStatsRepository, never()).saveAndFlush(any());
    }

    private static CharacterStatsBatchUpdateDTO batch(CharacterStatsUpdateDTO... updates) {
        CharacterStatsBatchUpdateDTO dto = new CharacterStatsBatchUpdateDTO();
        // 允许包含 null 元素，用于验证服务端逐条跳过
        dto.setUpdates(java.util.Arrays.asList(updates));
        return dto;
    }

    private static CharacterStatsUpdateDTO update(String charValue, String charType, Boolean correct) {
        CharacterStatsUpdateDTO dto = new CharacterStatsUpdateDTO();
        dto.setCharValue(charValue);
        dto.setCharType(charType);
        dto.setIsCorrect(correct);
        return dto;
    }
}
