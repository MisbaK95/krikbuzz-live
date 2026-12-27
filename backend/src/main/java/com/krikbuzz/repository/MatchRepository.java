package com.krikbuzz.repository;

import com.krikbuzz.entity.Match;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.*;

public interface MatchRepository extends JpaRepository<Match, String> {
    /** Row lock that serialises ball production and prediction submission across all instances. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from Match m where m.id = ?1")
    Optional<Match> lockById(String id);
}
