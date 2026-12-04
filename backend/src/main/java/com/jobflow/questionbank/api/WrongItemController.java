package com.jobflow.questionbank.api;

import com.jobflow.common.web.ApiResponse;
import com.jobflow.common.web.PageResponse;
import com.jobflow.questionbank.api.dto.WrongItemIdResponse;
import com.jobflow.questionbank.api.dto.WrongItemResponse;
import com.jobflow.questionbank.application.WrongItemService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@RequestMapping("/api/v1/wrong-items")
public class WrongItemController {

    private final WrongItemService wrongItemService;

    public WrongItemController(WrongItemService wrongItemService) {
        this.wrongItemService = wrongItemService;
    }

    @GetMapping
    public ApiResponse<PageResponse<WrongItemResponse>> list(
            @RequestParam(required = false) String examCode,
            @RequestParam(defaultValue = "1")
            @Min(value = 1, message = "页码从 1 开始") int page,
            @RequestParam(defaultValue = "20")
            @Min(value = 1, message = "每页条数至少为 1")
            @Max(value = 100, message = "每页条数最多为 100") int pageSize) {
        return ApiResponse.ok(wrongItemService.list(examCode, page, pageSize));
    }

    @DeleteMapping("/{wrongItemId}")
    public ApiResponse<WrongItemIdResponse> delete(@PathVariable long wrongItemId) {
        return ApiResponse.ok(new WrongItemIdResponse(wrongItemService.delete(wrongItemId)));
    }
}
