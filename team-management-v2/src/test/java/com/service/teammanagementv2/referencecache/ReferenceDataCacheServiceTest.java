package com.service.teammanagementv2.referencecache;

import tools.jackson.databind.ObjectMapper;
import com.service.teammanagementv2.schedule.dto.ShiftResponse;
import com.service.teammanagementv2.team.dto.TeamResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ReferenceDataCacheServiceTest {

    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final ValueOperations<String, String> values = mock(ValueOperations.class);
    private final ReferenceCacheGenerationRepository generations = mock(ReferenceCacheGenerationRepository.class);
    private final Map<String, String> storedValues = new ConcurrentHashMap<>();

    @BeforeEach
    void setUp() {
        when(redis.opsForValue()).thenReturn(values);
        when(values.get(anyString())).thenAnswer(invocation -> storedValues.get(invocation.getArgument(0)));
        doAnswer(invocation -> {
            storedValues.put(invocation.getArgument(0), invocation.getArgument(1));
            return null;
        }).when(values).set(anyString(), anyString(), any(Duration.class));
    }

    @Test
    void usesRedisUntilTheDatabaseGenerationChanges() {
        AtomicLong generation = new AtomicLong(4L);
        when(generations.getGeneration("TEAM_OPTIONS")).thenAnswer(invocation -> generation.get());
        ReferenceDataCacheService cache = cache();
        AtomicInteger databaseReads = new AtomicInteger();

        List<TeamResponse> first = cache.teamOptions(() -> {
            databaseReads.incrementAndGet();
            return List.of(team("Old name"));
        });
        List<TeamResponse> cached = cache.teamOptions(() -> {
            databaseReads.incrementAndGet();
            return List.of(team("unexpected"));
        });

        assertThat(first.getFirst().getName()).isEqualTo("Old name");
        assertThat(cached.getFirst().getName()).isEqualTo("Old name");
        assertThat(databaseReads).hasValue(1);

        generation.incrementAndGet();
        List<TeamResponse> refreshed = cache.teamOptions(() -> {
            databaseReads.incrementAndGet();
            return List.of(team("Current name"));
        });

        assertThat(refreshed.getFirst().getName()).isEqualTo("Current name");
        assertThat(databaseReads).hasValue(2);
        assertThat(storedValues).hasSize(2);
    }

    @Test
    void preservesBusinessLocalShiftTimesWhenReadingFromRedis() {
        when(generations.getGeneration("SHIFT_DEFINITIONS")).thenReturn(9L, 9L);
        ReferenceDataCacheService cache = cache();

        cache.shiftDefinitions(() -> List.of(new ShiftResponse(1L, "MORNING", "Buổi sáng", "10:00:00", "13:00:00")));
        List<ShiftResponse> cached = cache.shiftDefinitions(List::of);

        assertThat(cached).singleElement().satisfies(shift -> {
            assertThat(shift.getStartTime()).isEqualTo("10:00:00");
            assertThat(shift.getEndTime()).isEqualTo("13:00:00");
        });
    }

    @Test
    void fallsBackToPostgresIfRedisCannotBeRead() {
        when(generations.getGeneration("TEAM_OPTIONS")).thenReturn(1L);
        when(values.get(anyString())).thenThrow(new RedisConnectionFailureException("Redis unavailable"));
        ReferenceDataCacheService cache = cache();

        List<TeamResponse> result = cache.teamOptions(() -> List.of(team("Database value")));

        assertThat(result).singleElement().extracting(TeamResponse::getName).isEqualTo("Database value");
    }

    private ReferenceDataCacheService cache() {
        return new ReferenceDataCacheService(redis, new ObjectMapper(), generations, true, "tm:test:cache:v1",
                Duration.ofMinutes(15), Duration.ofHours(1));
    }

    private TeamResponse team(String name) {
        return new TeamResponse(1L, "T1", name, null, "ACTIVE", 1L, null);
    }
}
