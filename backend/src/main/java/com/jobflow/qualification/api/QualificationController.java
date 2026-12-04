package com.jobflow.qualification.api;

import java.util.List;

import com.jobflow.common.web.ApiResponse;
import com.jobflow.common.web.PageResponse;
import com.jobflow.qualification.api.dto.QualificationIdResponse;
import com.jobflow.qualification.api.dto.QualificationRequest;
import com.jobflow.qualification.api.dto.QualificationResponse;
import com.jobflow.qualification.application.QualificationService;
import com.jobflow.qualification.domain.Qualification;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@RequestMapping("/api/v1/qualifications")
public class QualificationController {

    private final QualificationService qualificationService;

    public QualificationController(QualificationService qualificationService) {
        this.qualificationService = qualificationService;
    }

    @GetMapping
    public ApiResponse<PageResponse<QualificationResponse>> list(
            @RequestParam(defaultValue = "1")
            @Min(value = 1, message = "页码从 1 开始") int page,
            @RequestParam(defaultValue = "20")
            @Min(value = 1, message = "每页条数至少为 1")
            @Max(value = 100, message = "每页条数最多为 100") int pageSize) {
        Page<Qualification> result = qualificationService.list(page, pageSize);
        List<QualificationResponse> items = result.getContent().stream()
                .map(this::toResponse)
                .toList();
        return ApiResponse.ok(PageResponse.of(items, page, pageSize, result.getTotalElements()));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<QualificationResponse>> create(
            @Valid @RequestBody QualificationRequest request) {
        Qualification qualification = qualificationService.create(request.name(),
                request.acquiredDate(), request.score());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(toResponse(qualification)));
    }

    @GetMapping("/{qualificationId}")
    public ApiResponse<QualificationResponse> get(@PathVariable long qualificationId) {
        return ApiResponse.ok(toResponse(qualificationService.get(qualificationId)));
    }

    @PutMapping("/{qualificationId}")
    public ApiResponse<QualificationResponse> update(@PathVariable long qualificationId,
            @Valid @RequestBody QualificationRequest request) {
        return ApiResponse.ok(toResponse(qualificationService.update(qualificationId,
                request.name(), request.acquiredDate(), request.score())));
    }

    @DeleteMapping("/{qualificationId}")
    public ApiResponse<QualificationIdResponse> delete(@PathVariable long qualificationId) {
        return ApiResponse.ok(new QualificationIdResponse(
                qualificationService.delete(qualificationId)));
    }

    private QualificationResponse toResponse(Qualification qualification) {
        return new QualificationResponse(qualification.getId(), qualification.getName(),
                qualification.getAcquiredDate(), qualification.getScore(),
                qualification.getCreatedAt(), qualification.getUpdatedAt());
    }
}
