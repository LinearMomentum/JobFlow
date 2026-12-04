package com.jobflow.common.query;

import java.util.List;

/**
 * 跨模块只读端口：轮次逆质问。由 M3 实现，供 M4 组装复盘上下文。
 */
public interface ReverseQuestionQuery {

    List<ReverseQuestionView> findByRoundId(long roundId);

    record ReverseQuestionView(long id, String content, String note, int sortOrder) {
    }
}
