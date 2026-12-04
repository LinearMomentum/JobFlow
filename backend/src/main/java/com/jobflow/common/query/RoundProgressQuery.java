package com.jobflow.common.query;

import java.util.Collection;
import java.util.Map;

/**
 * 跨模块只读端口：轮次进度（问答数、是否已复盘）。
 *
 * <p>由 M4 提供实现；在 M4 实现之前，M1 读取时使用默认值。</p>
 */
public interface RoundProgressQuery {

    Map<Long, RoundProgress> findProgress(Collection<Long> roundIds);

    record RoundProgress(int qaCount, boolean hasReview) {

        public static final RoundProgress NONE = new RoundProgress(0, false);
    }
}
