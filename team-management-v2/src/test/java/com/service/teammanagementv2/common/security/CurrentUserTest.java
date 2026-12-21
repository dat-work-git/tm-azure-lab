package com.service.teammanagementv2.common.security;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CurrentUserTest {

    @Test
    void exposesPrincipalNameAndScope() {
        CurrentUser user = new CurrentUser(7L, "alice", UserRole.LEADER, 3L);

        assertThat(user.getName()).isEqualTo("alice");
        assertThat(user.getUserId()).isEqualTo(7L);
        assertThat(user.getRole()).isEqualTo(UserRole.LEADER);
        assertThat(user.getTeamId()).isEqualTo(3L);
    }

    @Test
    void keepsAuthVersionInSessionPrincipal() {
        CurrentUser user = new CurrentUser(7L, "alice", UserRole.LEADER, 3L, 4L);

        assertThat(user.getAuthVersion()).isEqualTo(4L);
        assertThat(user.getEmail()).isNull();
    }

    @Test
    void normalizesVerifiedEmailInSessionPrincipal() {
        CurrentUser user = new CurrentUser(7L, "alice", UserRole.LEADER, 3L, 4L, " LvTD2311@GMAIL.COM ");

        assertThat(user.getEmail()).isEqualTo("lvtd2311@gmail.com");
    }
}
