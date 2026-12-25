package com.jobflow.project.api;

import java.util.List;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.jobflow.common.web.ApiResponse;
import com.jobflow.project.api.dto.IdResponse;
import com.jobflow.project.api.dto.RoundCreateRequest;
import com.jobflow.project.api.dto.RoundResponse;
import com.jobflow.project.application.RoundCommand;
import com.jobflow.project.application.RoundPatch;
import com.jobflow.project.application.RoundService;
import com.jobflow.project.application.RoundView;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/projects/{projectId}/rounds")
public class RoundController {

    private final RoundService roundService;

    public RoundController(RoundService roundService) {
        this.roundService = roundService;
    }

    @GetMapping
    public ApiResponse<List<RoundResponse>> list(@PathVariable long projectId) {
        List<RoundResponse> rounds = roundService.list(projectId).stream()
                .map(ProjectApiMapper::toRound)
                .toList();
        return ApiResponse.ok(rounds);
    }

    @PostMapping
    public ResponseEntity<ApiResponse<RoundResponse>> create(@PathVariable long projectId,
            @Valid @RequestBody RoundCreateRequest request) {
        RoundCommand command = new RoundCommand(
                request.name(), request.interviewDate(), ProjectApiMapper.parseTime(request.interviewTime()),
                ProjectApiMapper.parseInterviewUrl(request.interviewUrl()), request.plannedDurationMinutes());
        RoundView view = roundService.create(projectId, command);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(ProjectApiMapper.toRound(view)));
    }

    @GetMapping("/{roundId}")
    public ApiResponse<RoundResponse> get(@PathVariable long projectId, @PathVariable long roundId) {
        RoundView view = roundService.get(projectId, roundId);
        return ApiResponse.ok(ProjectApiMapper.toRound(view));
    }

    @PatchMapping("/{roundId}")
    public ApiResponse<RoundResponse> update(@PathVariable long projectId,
            @PathVariable long roundId, @RequestBody ObjectNode body) {
        RoundPatch patch = ProjectApiMapper.parseRoundPatch(body);
        RoundView view = roundService.update(projectId, roundId, patch);
        return ApiResponse.ok(ProjectApiMapper.toRound(view));
    }

    @DeleteMapping("/{roundId}")
    public ApiResponse<IdResponse> delete(@PathVariable long projectId,
            @PathVariable long roundId) {
        return ApiResponse.ok(new IdResponse(roundService.delete(projectId, roundId)));
    }
}
