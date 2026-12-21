package com.service.teammanagementv2.audit.domain;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.assertj.core.api.Assertions.assertThat;

class IpAddressMappingTest {

    @Test
    void auditLogIpAddressUsesPostgresqlInetJdbcType() throws NoSuchFieldException {
        assertInetMapping(AuditLog.class);
    }

    @Test
    void authEventIpAddressUsesPostgresqlInetJdbcType() throws NoSuchFieldException {
        assertInetMapping(AuthEvent.class);
    }

    private void assertInetMapping(Class<?> entityType) throws NoSuchFieldException {
        Field field = entityType.getDeclaredField("ipAddress");
        JdbcTypeCode mapping = field.getAnnotation(JdbcTypeCode.class);

        assertThat(mapping)
                .as("%s.ipAddress must bind as PostgreSQL INET", entityType.getSimpleName())
                .isNotNull();
        assertThat(mapping.value()).isEqualTo(SqlTypes.INET);
    }
}
