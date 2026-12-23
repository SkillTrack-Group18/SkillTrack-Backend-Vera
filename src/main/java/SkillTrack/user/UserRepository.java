package SkillTrack.user;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/** Database access for users. Emails are stored in lower case: lower-case them before calling. */
@Repository
public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    // Same check as trigger trg_users_validate_timezone, made early to return a clear 400.
    @Query(value = "SELECT EXISTS (SELECT 1 FROM pg_timezone_names WHERE name = :name)", nativeQuery = true)
    boolean databaseKnowsTimezone(@Param("name") String name);
}
