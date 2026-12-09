package com.whitecat.os.identity;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, UUID> {

    /** Emails are stored lowercase; callers must normalize first. */
    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);
}
