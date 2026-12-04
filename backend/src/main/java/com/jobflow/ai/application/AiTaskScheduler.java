package com.jobflow.ai.application;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 在当前事务提交后提交异步任务，避免工作线程读到未提交的项目数据。
 */
@Component
public class AiTaskScheduler {

    private final ObjectProvider<AiTaskExecutor> executorProvider;

    public AiTaskScheduler(ObjectProvider<AiTaskExecutor> executorProvider) {
        this.executorProvider = executorProvider;
    }

    public void scheduleAfterCommit(long taskId) {
        Runnable submit = () -> executorProvider.getObject().run(taskId);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    submit.run();
                }
            });
        }
        else {
            submit.run();
        }
    }
}
