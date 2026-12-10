package com.lfae.api.repositories;

import com.lfae.api.models.entities.Role;
import com.lfae.api.models.entities.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Reads and writes dashboard users; the two lookups are the ones the Google login uses. */
public interface UserRepository extends JpaRepository<User, UUID> {
    Optional<User> findByGoogleSubject(String googleSubject);

    Optional<User> findByEmail(String email);

    /** Whether any user has this role; used at startup to know if the first owner must be created. */
    boolean existsByRole(Role role);

    /** Whether the email is taken; pass it already lowercase, as User.setEmail stores it. */
    boolean existsByEmail(String email);

    /** Every user, active first (true sorts after false, so descending), then by name. */
    List<User> findAllByOrderByActiveDescDisplayNameAsc();
}
