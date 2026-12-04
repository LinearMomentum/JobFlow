package com.jobflow.mock.application;

import java.util.ArrayList;
import java.util.List;

import com.jobflow.ai.context.MockInterviewContextBuilder.MockQa;
import com.jobflow.mock.domain.MockMessage;
import com.jobflow.mock.infrastructure.MockMessageJpaRepository;
import org.springframework.stereotype.Component;

/**
 * 读取模拟面试已作答的问答对；末尾未回答的问题不纳入。
 */
@Component
public class MockConversationSupport {

    private final MockMessageJpaRepository messageRepository;

    public MockConversationSupport(MockMessageJpaRepository messageRepository) {
        this.messageRepository = messageRepository;
    }

    public List<MockQa> answeredPairs(long sessionId) {
        List<MockMessage> messages = messageRepository
                .findByMockSessionIdOrderBySortOrderAscIdAsc(sessionId);
        List<MockQa> pairs = new ArrayList<>();
        int index = 0;
        while (index + 1 < messages.size()) {
            MockMessage question = messages.get(index);
            MockMessage answer = messages.get(index + 1);
            if (question.isQuestion() && answer.isAnswer()) {
                pairs.add(new MockQa(question.getContent(), answer.getContent()));
                index += 2;
            }
            else {
                index++;
            }
        }
        return pairs;
    }
}
