package com.whitecat.os.common;

import java.util.Arrays;
import java.util.List;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/**
 * Organization roles, ordered by privilege. A role implies every lower role, so
 * {@code hasRole('MEMBER')} is true for MEMBER, ADMIN and OWNER.
 *
 * VIEWER: read-only. MEMBER: create/edit business data. ADMIN: manage people and delete data.
 * OWNER: everything, including other owners.
 */
public enum Role {
    VIEWER(0),
    MEMBER(1),
    ADMIN(2),
    OWNER(3);

    private final int rank;

    Role(int rank) {
        this.rank = rank;
    }

    public boolean atLeast(Role other) {
        return rank >= other.rank;
    }

    public List<GrantedAuthority> authorities() {
        return Arrays.stream(values())
                .filter(r -> r.rank <= rank)
                .map(r -> (GrantedAuthority) new SimpleGrantedAuthority("ROLE_" + r.name()))
                .toList();
    }
}
