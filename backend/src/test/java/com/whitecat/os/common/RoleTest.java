package com.whitecat.os.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;

class RoleTest {

    private static List<String> names(Role role) {
        return role.authorities().stream().map(GrantedAuthority::getAuthority).toList();
    }

    @Test
    void roleImpliesAllLowerRoles() {
        assertThat(names(Role.VIEWER)).containsExactlyInAnyOrder("ROLE_VIEWER");
        assertThat(names(Role.MEMBER)).containsExactlyInAnyOrder("ROLE_VIEWER", "ROLE_MEMBER");
        assertThat(names(Role.ADMIN)).containsExactlyInAnyOrder("ROLE_VIEWER", "ROLE_MEMBER", "ROLE_ADMIN");
        assertThat(names(Role.OWNER)).hasSize(4);
    }

    @Test
    void atLeastFollowsPrivilegeOrder() {
        assertThat(Role.OWNER.atLeast(Role.ADMIN)).isTrue();
        assertThat(Role.ADMIN.atLeast(Role.ADMIN)).isTrue();
        assertThat(Role.MEMBER.atLeast(Role.ADMIN)).isFalse();
        assertThat(Role.VIEWER.atLeast(Role.MEMBER)).isFalse();
    }
}
