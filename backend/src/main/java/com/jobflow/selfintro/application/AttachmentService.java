package com.jobflow.selfintro.application;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.UUID;

import com.jobflow.common.error.BusinessException;
import com.jobflow.common.error.ErrorCode;
import com.jobflow.common.query.ProjectQueryPort;
import com.jobflow.platform.file.LocalFileStorage;
import com.jobflow.selfintro.api.SelfIntroApiMapper;
import com.jobflow.selfintro.api.dto.AttachmentResponse;
import com.jobflow.selfintro.domain.ProjectAttachment;
import com.jobflow.selfintro.infrastructure.ProjectAttachmentJpaRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

@Service
public class AttachmentService {

    private static final int MAX_ORIGINAL_NAME_LENGTH = 255;
    private static final int MAX_CONTENT_TYPE_LENGTH = 100;

    private final ProjectAttachmentJpaRepository attachmentRepository;
    private final ProjectQueryPort projectQueryPort;
    private final LocalFileStorage fileStorage;

    public AttachmentService(ProjectAttachmentJpaRepository attachmentRepository,
            ProjectQueryPort projectQueryPort, LocalFileStorage fileStorage) {
        this.attachmentRepository = attachmentRepository;
        this.projectQueryPort = projectQueryPort;
        this.fileStorage = fileStorage;
    }

    @Transactional
    public AttachmentResponse upload(long projectId, MultipartFile file) {
        requireProject(projectId);
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "文件不能为空");
        }
        String originalName = file.getOriginalFilename();
        if (originalName == null || originalName.isBlank()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "文件名不能为空");
        }
        if (originalName.length() > MAX_ORIGINAL_NAME_LENGTH) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "文件名过长");
        }
        String extension = extensionOf(originalName);
        if (!fileStorage.allowedExtensions().contains(extension)) {
            throw new BusinessException(ErrorCode.UNSUPPORTED_FILE_TYPE);
        }
        if (file.getSize() > fileStorage.maxSizeBytes()) {
            throw new BusinessException(ErrorCode.FILE_TOO_LARGE);
        }

        String storedName = UUID.randomUUID() + "." + extension;
        String relativePath = "projects/" + projectId + "/" + storedName;
        try (InputStream input = file.getInputStream()) {
            fileStorage.store(relativePath, input);
        }
        catch (IOException ex) {
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "保存附件失败");
        }

        ProjectAttachment attachment;
        try {
            attachment = attachmentRepository.save(ProjectAttachment.create(
                    projectId,
                    originalName,
                    storedName,
                    relativePath,
                    truncate(file.getContentType(), MAX_CONTENT_TYPE_LENGTH),
                    file.getSize()));
        }
        catch (RuntimeException ex) {
            fileStorage.delete(relativePath);
            throw ex;
        }
        projectQueryPort.touch(projectId);
        return SelfIntroApiMapper.toAttachment(projectId, attachment);
    }

    @Transactional(readOnly = true)
    public AttachmentDownload download(long projectId, long attachmentId) {
        ProjectAttachment attachment = attachmentRepository
                .findByIdAndProjectId(attachmentId, projectId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ATTACHMENT_NOT_FOUND));
        Path path;
        try {
            path = fileStorage.resolve(attachment.getRelativePath());
        }
        catch (IllegalArgumentException ex) {
            throw new BusinessException(ErrorCode.ATTACHMENT_NOT_FOUND);
        }
        if (!Files.isRegularFile(path)) {
            throw new BusinessException(ErrorCode.ATTACHMENT_NOT_FOUND);
        }
        String contentType = attachment.getContentType() == null
                || attachment.getContentType().isBlank()
                        ? "application/octet-stream"
                        : attachment.getContentType();
        return new AttachmentDownload(attachment.getOriginalName(), contentType, path);
    }

    @Transactional
    public long delete(long projectId, long attachmentId) {
        ProjectAttachment attachment = attachmentRepository
                .findByIdAndProjectId(attachmentId, projectId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ATTACHMENT_NOT_FOUND));
        attachmentRepository.delete(attachment);
        projectQueryPort.touch(projectId);
        deleteFileAfterCommit(attachment.getRelativePath());
        return attachmentId;
    }

    private void requireProject(long projectId) {
        if (!projectQueryPort.exists(projectId)) {
            throw new BusinessException(ErrorCode.PROJECT_NOT_FOUND);
        }
    }

    private String extensionOf(String fileName) {
        int index = fileName.lastIndexOf('.');
        if (index < 0 || index == fileName.length() - 1) {
            return "";
        }
        return fileName.substring(index + 1).toLowerCase(Locale.ROOT);
    }

    private String truncate(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }

    private void deleteFileAfterCommit(String relativePath) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(
                    new TransactionSynchronization() {
                        @Override
                        public void afterCommit() {
                            fileStorage.delete(relativePath);
                        }
                    });
        }
        else {
            fileStorage.delete(relativePath);
        }
    }

    public record AttachmentDownload(String originalName, String contentType, Path path) {
    }
}
