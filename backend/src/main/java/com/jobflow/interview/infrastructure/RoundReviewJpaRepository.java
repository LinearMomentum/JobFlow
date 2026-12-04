package com.jobflow.interview.infrastructure;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import com.jobflow.interview.domain.RoundReview;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface RoundReviewJpaRepository extends JpaRepository<RoundReview, Long> {

    Optional<RoundReview> findByRoundId(Long roundId);

    boolean existsByRoundId(Long roundId);

    List<RoundReview> findByRoundIdIn(Collection<Long> roundIds);

    void deleteByRoundId(Long roundId);

    @Query("select r from RoundReview r order by r.updatedAt desc")
    List<RoundReview> findRecent(Pageable pageable);
}
