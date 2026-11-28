package com.rebuild.phoebe.domain.repository;

import com.rebuild.phoebe.domain.entity.User;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** User 仓储（Spring Data JPA）。 */
public interface UserRepository extends JpaRepository<User, Long>, JpaSpecificationExecutor<User> {
    Optional<User> findByUsername(String username);

    boolean existsByUsername(String username);

    List<User> findByPasswordHashStartingWith(String prefix);

    List<User> findAllByOrderByIdAsc();
}
