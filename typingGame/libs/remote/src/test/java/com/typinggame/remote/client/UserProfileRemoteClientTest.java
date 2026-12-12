package com.typinggame.remote.client;

import com.typinggame.common.exception.BusinessException;
import com.typinggame.dto.user.DailyStatsUpdateDTO;
import com.typinggame.dto.user.UserGameSummaryDTO;
import com.typinggame.dto.user.UserProfileDTO;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestTemplate;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 跨服务用户客户端契约：读接口 fail-open、身份查证与建用户 fail-closed、旁路写失败只告警。
 */
@SuppressWarnings({"unchecked", "rawtypes"})
class UserProfileRemoteClientTest {

    private static final String BASE = "http://user-svc/api/v1/internal/users";

    private final RestTemplate restTemplate = mock(RestTemplate.class);
    private final UserProfileRemoteClient client = new UserProfileRemoteClient(restTemplate, "http://user-svc/");

    @Test
    void normalizesBaseUrlAndAcceptsFullPath() {
        client.fetchProfile(1);
        new UserProfileRemoteClient(restTemplate, BASE).fetchProfile(2);

        verify(restTemplate).getForObject(BASE + "/1", UserProfileDTO.class);
        verify(restTemplate).getForObject(BASE + "/2", UserProfileDTO.class);
    }

    @Test
    void fetchProfileFailsOpen() {
        assertThat(client.fetchProfile(null)).isNull();

        when(restTemplate.getForObject(anyString(), eq(UserProfileDTO.class)))
                .thenThrow(notFound());
        assertThat(client.fetchProfile(1)).isNull();

        when(restTemplate.getForObject(anyString(), eq(UserProfileDTO.class)))
                .thenThrow(new RuntimeException("down"));
        assertThat(client.fetchProfile(1)).isNull();

        UserProfileDTO profile = profile(1);
        when(restTemplate.getForObject(anyString(), eq(UserProfileDTO.class))).thenReturn(profile);
        assertThat(client.fetchProfile(1)).isSameAs(profile);
    }

    @Test
    void fetchProfilesFiltersNullIdsAndNullProfiles() {
        assertThat(client.fetchProfiles(null)).isEmpty();
        assertThat(client.fetchProfiles(List.of())).isEmpty();
        assertThat(client.fetchProfiles(Arrays.asList(null, null))).isEmpty();

        UserProfileDTO withoutId = new UserProfileDTO();
        when(restTemplate.postForObject(anyString(), any(), eq(UserProfileDTO[].class)))
                .thenReturn(new UserProfileDTO[]{profile(1), null, withoutId});
        assertThat(client.fetchProfiles(Arrays.asList(1, 1, null))).containsOnlyKeys(1);

        when(restTemplate.postForObject(anyString(), any(), eq(UserProfileDTO[].class))).thenReturn(null);
        assertThat(client.fetchProfiles(List.of(1))).isEmpty();

        when(restTemplate.postForObject(anyString(), any(), eq(UserProfileDTO[].class)))
                .thenThrow(new RuntimeException("down"));
        assertThat(client.fetchProfiles(List.of(1))).isEmpty();
    }

    @Test
    void allUserIdsFailsOpen() {
        when(restTemplate.getForObject(anyString(), eq(Integer[].class))).thenReturn(new Integer[]{1, 2});
        assertThat(client.allUserIds()).containsExactly(1, 2);

        when(restTemplate.getForObject(anyString(), eq(Integer[].class))).thenReturn(null);
        assertThat(client.allUserIds()).isEmpty();

        when(restTemplate.getForObject(anyString(), eq(Integer[].class))).thenThrow(new RuntimeException("down"));
        assertThat(client.allUserIds()).isEmpty();
    }

    @Test
    void existsFailsOpenWithFalse() {
        assertThat(client.exists(null)).isFalse();

        when(restTemplate.getForObject(anyString(), eq(Map.class))).thenReturn(Map.of("exists", true));
        assertThat(client.exists(1)).isTrue();

        when(restTemplate.getForObject(anyString(), eq(Map.class))).thenReturn(Map.of());
        assertThat(client.exists(1)).isFalse();

        when(restTemplate.getForObject(anyString(), eq(Map.class))).thenReturn(null);
        assertThat(client.exists(1)).isFalse();

        when(restTemplate.getForObject(anyString(), eq(Map.class))).thenThrow(new RuntimeException("down"));
        assertThat(client.exists(1)).isFalse();
    }

    @Test
    void getByUsernameReadsBodyAndMaps404ToNull() {
        UserProfileDTO profile = profile(1);
        when(restTemplate.getForEntity(anyString(), eq(UserProfileDTO.class)))
                .thenReturn(ResponseEntity.ok(profile));
        assertThat(client.getByUsername("ann")).isSameAs(profile);

        when(restTemplate.getForEntity(anyString(), eq(UserProfileDTO.class)))
                .thenThrow(notFound());
        assertThat(client.getByUsername("ann")).isNull();
    }

    @Test
    void getByUsernameFailsClosedOnServerErrors() {
        when(restTemplate.getForEntity(anyString(), eq(UserProfileDTO.class)))
                .thenThrow(new HttpServerErrorException(HttpStatus.INTERNAL_SERVER_ERROR));
        assertThatThrownBy(() -> client.getByUsername("ann"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("按用户名查询用户失败")
                .extracting("code").isEqualTo(500);

        when(restTemplate.getForEntity(anyString(), eq(UserProfileDTO.class)))
                .thenThrow(new RuntimeException("down"));
        assertThatThrownBy(() -> client.getByUsername("ann")).isInstanceOf(BusinessException.class);
    }

    @Test
    void getByIdFailsClosedOnServerErrors() {
        UserProfileDTO profile = profile(2);
        when(restTemplate.getForEntity(anyString(), eq(UserProfileDTO.class)))
                .thenReturn(ResponseEntity.ok(profile));
        assertThat(client.getById(2)).isSameAs(profile);

        when(restTemplate.getForEntity(anyString(), eq(UserProfileDTO.class)))
                .thenThrow(notFound());
        assertThat(client.getById(2)).isNull();

        when(restTemplate.getForEntity(anyString(), eq(UserProfileDTO.class)))
                .thenThrow(new HttpServerErrorException(HttpStatus.BAD_GATEWAY));
        assertThatThrownBy(() -> client.getById(2))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("查询用户档案失败");

        when(restTemplate.getForEntity(anyString(), eq(UserProfileDTO.class)))
                .thenThrow(new RuntimeException("down"));
        assertThatThrownBy(() -> client.getById(2)).isInstanceOf(BusinessException.class);
    }

    @Test
    void createUserMapsConflictAndServerErrors() {
        UserProfileDTO profile = profile(3);
        when(restTemplate.exchange(anyString(), eq(HttpMethod.POST), any(HttpEntity.class), eq(UserProfileDTO.class)))
                .thenReturn(ResponseEntity.ok(profile));
        assertThat(client.createUser("ann", "小安")).isSameAs(profile);

        when(restTemplate.exchange(anyString(), eq(HttpMethod.POST), any(HttpEntity.class), eq(UserProfileDTO.class)))
                .thenThrow(new HttpClientErrorException(HttpStatus.CONFLICT));
        assertThatThrownBy(() -> client.createUser("ann", "小安"))
                .isInstanceOf(BusinessException.class)
                .hasMessage("用户名已存在")
                .extracting("code").isEqualTo(400);

        when(restTemplate.exchange(anyString(), eq(HttpMethod.POST), any(HttpEntity.class), eq(UserProfileDTO.class)))
                .thenThrow(new HttpServerErrorException(HttpStatus.BAD_GATEWAY));
        assertThatThrownBy(() -> client.createUser("ann", "小安"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("创建用户失败");

        when(restTemplate.exchange(anyString(), eq(HttpMethod.POST), any(HttpEntity.class), eq(UserProfileDTO.class)))
                .thenThrow(new RuntimeException("down"));
        assertThatThrownBy(() -> client.createUser("ann", "小安")).isInstanceOf(BusinessException.class);
    }

    @Test
    void sideEffectWritesSwallowFailuresAndSkipNullArguments() {
        when(restTemplate.exchange(anyString(), eq(HttpMethod.DELETE), isNull(), eq(Map.class)))
                .thenThrow(new RuntimeException("down"));
        when(restTemplate.exchange(anyString(), eq(HttpMethod.POST), isNull(), eq(Map.class)))
                .thenThrow(new RuntimeException("down"));
        when(restTemplate.postForEntity(anyString(), any(), eq(UserProfileDTO.class)))
                .thenThrow(new RuntimeException("down"));
        when(restTemplate.postForEntity(anyString(), any(), eq(Map.class)))
                .thenThrow(new RuntimeException("down"));

        client.deleteUser(1);
        client.touchLastLogin(1);
        client.applyGameSummary(1, new UserGameSummaryDTO());
        client.upsertDailyStats(1, new DailyStatsUpdateDTO());

        client.applyGameSummary(null, null);
        client.upsertDailyStats(null, null);
        verify(restTemplate, never()).postForEntity(anyString(), isNull(), eq(UserProfileDTO.class));
    }

    private static HttpClientErrorException notFound() {
        return HttpClientErrorException.create(
                HttpStatus.NOT_FOUND, "Not Found", HttpHeaders.EMPTY, null, null);
    }

    private static UserProfileDTO profile(int userId) {
        UserProfileDTO profile = new UserProfileDTO();
        profile.setUserId(userId);
        return profile;
    }
}
