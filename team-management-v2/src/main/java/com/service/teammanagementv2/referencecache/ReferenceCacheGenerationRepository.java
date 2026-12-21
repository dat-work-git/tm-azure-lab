package com.service.teammanagementv2.referencecache;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ReferenceCacheGenerationRepository {

    private final JdbcTemplate jdbcTemplate;

    public ReferenceCacheGenerationRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public long getGeneration(String cacheName) {
        Long generation = jdbcTemplate.queryForObject(
                "SELECT generation FROM app.reference_cache_generation WHERE cache_name = ?",
                Long.class,
                cacheName
        );
        if (generation == null) {
            throw new IllegalStateException("No generation configured for reference cache " + cacheName);
        }
        return generation;
    }
}
