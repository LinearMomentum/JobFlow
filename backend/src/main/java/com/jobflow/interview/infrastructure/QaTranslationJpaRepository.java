package com.jobflow.interview.infrastructure;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import com.jobflow.interview.domain.QaTranslation;
import org.springframework.data.jpa.repository.JpaRepository;

public interface QaTranslationJpaRepository extends JpaRepository<QaTranslation, Long> {

    Optional<QaTranslation> findByQaItemId(Long qaItemId);

    List<QaTranslation> findByQaItemIdIn(Collection<Long> qaItemIds);

    void deleteByQaItemId(Long qaItemId);

    void deleteByQaItemIdIn(Collection<Long> qaItemIds);
}
