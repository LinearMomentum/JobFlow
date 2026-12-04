package com.jobflow.selfintro.api;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import com.jobflow.common.web.ApiResponse;
import com.jobflow.selfintro.api.dto.AttachmentIdResponse;
import com.jobflow.selfintro.api.dto.AttachmentResponse;
import com.jobflow.selfintro.application.AttachmentService;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/projects/{projectId}/attachments")
public class ProjectAttachmentController {

    private final AttachmentService attachmentService;

    public ProjectAttachmentController(AttachmentService attachmentService) {
        this.attachmentService = attachmentService;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<AttachmentResponse>> upload(@PathVariable long projectId,
            @RequestParam("file") MultipartFile file) {
        AttachmentResponse response = attachmentService.upload(projectId, file);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(response));
    }

    @GetMapping("/{attachmentId}/download")
    public ResponseEntity<Resource> download(@PathVariable long projectId,
            @PathVariable long attachmentId) throws IOException {
        AttachmentService.AttachmentDownload download =
                attachmentService.download(projectId, attachmentId);
        Path path = download.path();
        Resource resource = new FileSystemResource(path);
        String contentDisposition = ContentDisposition.attachment()
                .filename(download.originalName(), StandardCharsets.UTF_8)
                .build()
                .toString();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, contentDisposition)
                .contentType(mediaType(download.contentType()))
                .contentLength(Files.size(path))
                .body(resource);
    }

    @DeleteMapping("/{attachmentId}")
    public ApiResponse<AttachmentIdResponse> delete(@PathVariable long projectId,
            @PathVariable long attachmentId) {
        return ApiResponse.ok(new AttachmentIdResponse(
                attachmentService.delete(projectId, attachmentId)));
    }

    private MediaType mediaType(String contentType) {
        try {
            return MediaType.parseMediaType(contentType);
        }
        catch (RuntimeException ex) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
    }
}
