package com.jobflow.interview.infrastructure;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import com.jobflow.interview.domain.QaItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface QaItemJpaRepository extends JpaRepository<QaItem, Long> {

    List<QaItem> findByRoundIdOrderBySortOrderAscIdAsc(Long roundId);

    Optional<QaItem> findByIdAndRoundId(Long id, Long roundId);

    long countByRoundId(Long roundId);

    Optional<QaItem> findTopByRoundIdOrderBySortOrderDesc(Long roundId);

    void deleteByRoundId(Long roundId);

    @Query("""
            select q.roundId as roundId, count(q) as total
            from QaItem q
            where q.roundId in :roundIds
            group by q.roundId
            """)
    List<RoundQaCount> countByRoundIds(@Param("roundIds") Collection<Long> roundIds);

    interface RoundQaCount {

        Long getRoundId();

        Long getTotal();
    }
}
