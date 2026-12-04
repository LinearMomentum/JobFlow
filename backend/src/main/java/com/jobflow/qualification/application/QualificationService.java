package com.jobflow.qualification.application;

import java.time.LocalDate;

import com.jobflow.common.error.BusinessException;
import com.jobflow.common.error.ErrorCode;
import com.jobflow.qualification.domain.Qualification;
import com.jobflow.qualification.infrastructure.QualificationJpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class QualificationService {

    private static final int MAX_NAME_LENGTH = 100;
    private static final int MAX_SCORE_LENGTH = 64;

    private final QualificationJpaRepository qualificationRepository;

    public QualificationService(QualificationJpaRepository qualificationRepository) {
        this.qualificationRepository = qualificationRepository;
    }

    @Transactional(readOnly = true)
    public Page<Qualification> list(int page, int pageSize) {
        return qualificationRepository.findAll(PageRequest.of(page - 1, pageSize,
                Sort.by(Sort.Order.desc("acquiredDate"), Sort.Order.desc("id"))));
    }

    @Transactional(readOnly = true)
    public Qualification get(long qualificationId) {
        return requireQualification(qualificationId);
    }

    @Transactional
    public Qualification create(String name, LocalDate acquiredDate, String score) {
        validate(name, score);
        return qualificationRepository.save(
                Qualification.create(name.trim(), acquiredDate, trimToNull(score)));
    }

    @Transactional
    public Qualification update(long qualificationId, String name, LocalDate acquiredDate,
            String score) {
        Qualification qualification = requireQualification(qualificationId);
        validate(name, score);
        qualification.update(name.trim(), acquiredDate, trimToNull(score));
        return qualificationRepository.save(qualification);
    }

    @Transactional
    public long delete(long qualificationId) {
        Qualification qualification = requireQualification(qualificationId);
        qualificationRepository.delete(qualification);
        return qualificationId;
    }

    private Qualification requireQualification(long qualificationId) {
        return qualificationRepository.findById(qualificationId)
                .orElseThrow(() -> new BusinessException(ErrorCode.QUALIFICATION_NOT_FOUND));
    }

    private void validate(String name, String score) {
        if (name == null || name.isBlank()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "资格名不能为空");
        }
        if (name.trim().length() > MAX_NAME_LENGTH) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR,
                    "资格名长度不能超过 " + MAX_NAME_LENGTH + " 个字符");
        }
        if (score != null && score.length() > MAX_SCORE_LENGTH) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR,
                    "分数长度不能超过 " + MAX_SCORE_LENGTH + " 个字符");
        }
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
