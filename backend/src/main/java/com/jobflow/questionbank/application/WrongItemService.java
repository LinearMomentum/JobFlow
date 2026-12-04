package com.jobflow.questionbank.application;

import com.jobflow.common.error.BusinessException;
import com.jobflow.common.error.ErrorCode;
import com.jobflow.common.web.PageResponse;
import com.jobflow.questionbank.api.QuestionBankApiMapper;
import com.jobflow.questionbank.api.dto.WrongItemResponse;
import com.jobflow.questionbank.domain.ExamCode;
import com.jobflow.questionbank.domain.WrongItem;
import com.jobflow.questionbank.infrastructure.WrongItemJpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WrongItemService {

    private final WrongItemJpaRepository wrongItemRepository;

    public WrongItemService(WrongItemJpaRepository wrongItemRepository) {
        this.wrongItemRepository = wrongItemRepository;
    }

    @Transactional(readOnly = true)
    public PageResponse<WrongItemResponse> list(String examCode, int page, int pageSize) {
        String normalizedExamCode = normalizeExamCode(examCode);
        Pageable pageable = PageRequest.of(page - 1, pageSize);
        Page<WrongItemJpaRepository.WrongItemView> result =
                wrongItemRepository.findPage(normalizedExamCode, pageable);
        return PageResponse.of(result.getContent().stream()
                .map(QuestionBankApiMapper::toWrongItem)
                .toList(), page, pageSize, result.getTotalElements());
    }

    @Transactional
    public long delete(long wrongItemId) {
        WrongItem wrongItem = wrongItemRepository.findById(wrongItemId)
                .orElseThrow(() -> new BusinessException(ErrorCode.WRONG_ITEM_NOT_FOUND));
        wrongItemRepository.delete(wrongItem);
        return wrongItemId;
    }

    private String normalizeExamCode(String examCode) {
        if (examCode == null || examCode.isBlank()) {
            return null;
        }
        if (!ExamCode.isValid(examCode)) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR,
                    "examCode 必须为 ap / fe / toeic / spi / jlpt_n1");
        }
        return examCode;
    }
}
