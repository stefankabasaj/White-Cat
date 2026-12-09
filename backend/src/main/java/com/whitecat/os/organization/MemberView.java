package com.whitecat.os.organization;

import com.whitecat.os.common.Role;
import java.time.Instant;
import java.util.UUID;

/** Read model for the members list (joins membership with the user). */
public record MemberView(UUID userId, String email, String fullName, Role role, Instant joinedAt) {
}
