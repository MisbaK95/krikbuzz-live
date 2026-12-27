package com.krikbuzz.repository;

import com.krikbuzz.entity.Prediction;
import java.util.List;
import org.springframework.data.jpa.repository.*;

public interface PredictionRepository extends JpaRepository<Prediction, Long> {
    boolean existsByUserIdAndMatchIdAndGameAndInningsAndOverNo(Long userId, String matchId, int game, int innings, int overNo);
    List<Prediction> findByMatchIdAndGameAndInningsAndOverNoAndPointsIsNull(String matchId, int game, int innings, int overNo);
    List<Prediction> findTop20ByUserIdAndMatchIdOrderByIdDesc(Long userId, String matchId);

    @Query("""
        select p.user.id, p.user.name, coalesce(sum(p.points), 0), count(p),
               sum(case when p.points = 10 then 1 else 0 end)
        from Prediction p where p.match.id = ?1
        group by p.user.id, p.user.name
        order by coalesce(sum(p.points), 0) desc, p.user.id""")
    List<Object[]> leaderboard(String matchId);
}
