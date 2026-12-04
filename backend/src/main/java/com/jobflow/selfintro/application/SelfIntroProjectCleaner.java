package com.jobflow.selfintro.application;

import java.util.List;

import com.jobflow.common.query.ProjectScopedDataCleaner;
import com.jobflow.platform.file.LocalFileStorage;
import com.jobflow.selfintro.domain.ProjectAttachment;
import com.jobflow.selfintro.infrastructure.ProjectAttachmentJpaRepository;
import com.jobflow.selfintro.infrastructure.ProjectSelfIntroJpaRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Component
public class SelfIntroProjectCleaner implements ProjectScopedDataCleaner {

    private final ProjectSelfIntroJpaRepository introRepository;
    private final ProjectAttachmentJpaRepository attachmentRepository;
    private final LocalFileStorage fileStorage;

    public SelfIntroProjectCleaner(ProjectSelfIntroJpaRepository introRepository,
            ProjectAttachmentJpaRepository attachmentRepository, LocalFileStorage fileStorage) {
        this.introRepository = introRepository;
        this.attachmentRepository = attachmentRepository;
        this.fileStorage = fileStorage;
    }

    @Override
    public void deleteByProjectId(long projectId) {
        List<ProjectAttachment> attachments =
                attachmentRepository.findByProjectIdOrderByCreatedAtDesc(projectId);
        for (ProjectAttachment attachment : attachments) {
            deleteFileAfterCommit(attachment.getRelativePath());
        }
        attachmentRepository.deleteByProjectId(projectId);
        introRepository.deleteByProjectId(projectId);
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
}
