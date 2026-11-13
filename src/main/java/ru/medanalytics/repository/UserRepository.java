package ru.medanalytics.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import ru.medanalytics.domain.User;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    boolean existsByEmailAndIdNot(String email, Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        select u from User u
        where u.role = ru.medanalytics.domain.Role.ADMIN
        order by u.id
        """)
    List<User> lockAdministrators();
}