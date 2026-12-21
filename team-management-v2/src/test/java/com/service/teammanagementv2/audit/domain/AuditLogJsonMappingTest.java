package com.service.teammanagementv2.audit.domain;

import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.StandardServiceRegistry;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.hibernate.type.BasicType;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.Collections;
import java.util.Map;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class AuditLogJsonMappingTest {

    private static StandardServiceRegistry registry;
    private static SessionFactoryImplementor factory;

    @BeforeAll
    static void createIsolatedMappingWithoutADatabase() {
        registry = new StandardServiceRegistryBuilder()
                .applySetting("hibernate.dialect", "org.hibernate.dialect.PostgreSQLDialect")
                .applySetting("hibernate.boot.allow_jdbc_metadata_access", false)
                .applySetting("hibernate.connection.provider_class",
                        "org.hibernate.engine.jdbc.connections.internal.UserSuppliedConnectionProviderImpl")
                .applySetting("hibernate.hbm2ddl.auto", "none")
                .build();
        factory = (SessionFactoryImplementor) new MetadataSources(registry)
                .addAnnotatedClass(AuditLog.class).buildMetadata().buildSessionFactory();
    }

    @AfterAll
    static void closeMapping() {
        if (factory != null) factory.close();
        if (registry != null) StandardServiceRegistryBuilder.destroy(registry);
    }

    static Stream<Arguments> auditPayloads() {
        return Stream.of("oldData", "newData").flatMap(property -> Stream.of(
                Arguments.of(property, Map.of("note", "hẹn ngày 15\nGọi lại trước khi đến")),
                Arguments.of(property, Collections.singletonMap("note", null)),
                Arguments.of(property, Map.of("commissionCollected", true)),
                Arguments.of(property, Map.of("commissionCollected", false)),
                Arguments.of(property, null)
        ));
    }

    @ParameterizedTest
    @MethodSource("auditPayloads")
    @SuppressWarnings("unchecked")
    void auditPayloadCanBeSnapshottedByTheActualHibernateMapping(String property, Map<String, Object> payload) {
        BasicType<Object> type = (BasicType<Object>) factory.getMappingMetamodel()
                .getEntityDescriptor(AuditLog.class).getPropertyType(property);

        Object snapshot = type.getJavaTypeDescriptor().getMutabilityPlan().deepCopy(payload);

        assertThat(snapshot).isEqualTo(payload);
    }
}
