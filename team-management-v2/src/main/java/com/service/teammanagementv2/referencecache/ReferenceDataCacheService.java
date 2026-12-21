package com.service.teammanagementv2.referencecache;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import com.service.teammanagementv2.schedule.dto.ShiftResponse;
import com.service.teammanagementv2.team.dto.TeamResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.function.Supplier;

@Service
public class ReferenceDataCacheService {

    private static final Logger log = LoggerFactory.getLogger(ReferenceDataCacheService.class);
    private static final String TEAM_OPTIONS = "TEAM_OPTIONS";
    private static final String SHIFT_DEFINITIONS = "SHIFT_DEFINITIONS";
    private static final TypeReference<List<TeamResponse>> TEAM_LIST = new TypeReference<>() { };
    private static final TypeReference<List<ShiftResponse>> SHIFT_LIST = new TypeReference<>() { };

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final ReferenceCacheGenerationRepository generationRepository;
    private final boolean enabled;
    private final String keyPrefix;
    private final Duration teamOptionsTtl;
    private final Duration shiftDefinitionsTtl;

    public ReferenceDataCacheService(
            StringRedisTemplate redisTemplate,
            ObjectMapper objectMapper,
            ReferenceCacheGenerationRepository generationRepository,
            @Value("${app.reference-cache.enabled:true}") boolean enabled,
            @Value("${app.reference-cache.key-prefix:tm:v2:local:reference-cache:v1}") String keyPrefix,
            @Value("${app.reference-cache.team-options-ttl:15m}") Duration teamOptionsTtl,
            @Value("${app.reference-cache.shift-definitions-ttl:1h}") Duration shiftDefinitionsTtl
    ) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.generationRepository = generationRepository;
        this.enabled = enabled;
        this.keyPrefix = keyPrefix;
        this.teamOptionsTtl = teamOptionsTtl;
        this.shiftDefinitionsTtl = shiftDefinitionsTtl;
    }

    public List<TeamResponse> teamOptions(Supplier<List<TeamResponse>> databaseLoader) {
        return getList(TEAM_OPTIONS, teamOptionsTtl, TEAM_LIST, databaseLoader);
    }

    public List<ShiftResponse> shiftDefinitions(Supplier<List<ShiftResponse>> databaseLoader) {
        return getList(SHIFT_DEFINITIONS, shiftDefinitionsTtl, SHIFT_LIST, databaseLoader);
    }

    private <T> List<T> getList(
            String region,
            Duration ttl,
            TypeReference<List<T>> valueType,
            Supplier<List<T>> databaseLoader
    ) {
        if (!enabled) {
            return databaseLoader.get();
        }

        // This PostgreSQL generation is the consistency check. If it cannot be
        // read, do not serve an unverified Redis value.
        long generation = generationRepository.getGeneration(region);
        String key = keyPrefix + ":" + region.toLowerCase(java.util.Locale.ROOT) + ":" + generation;

        String json;
        try {
            json = redisTemplate.opsForValue().get(key);
        } catch (DataAccessException ex) {
            log.warn("Reference cache read failed for {}: {}; loading from PostgreSQL", region, ex.getMessage());
            return databaseLoader.get();
        }

        if (json != null) {
            try {
                List<T> cachedValues = objectMapper.readValue(json, valueType);
                if (cachedValues != null) return cachedValues;
                log.warn("Reference cache value is null for {}; loading from PostgreSQL", region);
            } catch (RuntimeException ex) {
                log.warn("Reference cache value is invalid for {}: {}; loading from PostgreSQL", region, ex.getMessage());
            }
            deleteQuietly(key, region);
        }

        List<T> values = databaseLoader.get();
        try {
            redisTemplate.opsForValue().set(key, objectMapper.writeValueAsString(values), ttl);
        } catch (RuntimeException ex) {
            log.warn("Reference cache write failed for {}: {}; returning PostgreSQL result", region, ex.getMessage());
        }
        return values;
    }

    private void deleteQuietly(String key, String region) {
        try {
            redisTemplate.delete(key);
        } catch (DataAccessException ex) {
            log.warn("Could not delete invalid reference cache value for {}: {}", region, ex.getMessage());
        }
    }
}
