package com.krikbuzz.repository;

import com.krikbuzz.entity.Ball;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.*;
import org.springframework.transaction.annotation.Transactional;

public interface BallRepository extends JpaRepository<Ball, Long> {
    Optional<Ball> findTopByMatchIdOrderBySeqDesc(String matchId);
    List<Ball> findByMatchIdAndSeqGreaterThanOrderBySeq(String matchId, long seq);
    Optional<Ball> findTopByMatchIdAndInningsEndTrueOrderBySeqDesc(String matchId);
    List<Ball> findByMatchIdAndGameOrderBySeq(String matchId, int game);
    List<Ball> findByMatchIdAndGameAndInningsAndOverNo(String matchId, int game, int innings, int overNo);

    @Transactional @Modifying
    @Query("update Ball b set b.commentary = ?2 where b.id = ?1")
    void setCommentary(Long id, String text);
}
