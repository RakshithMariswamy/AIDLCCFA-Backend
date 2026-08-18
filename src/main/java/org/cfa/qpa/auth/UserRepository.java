package org.cfa.qpa.auth;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, UUID> {

  /** Email is stored already normalised to lowercase, so this is a case-insensitive lookup. */
  Optional<User> findByEmail(String email);

  boolean existsByEmail(String email);
}
