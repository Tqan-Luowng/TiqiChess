package com.tiqi.tiqichess.engine;

/**
 * Giới hạn tìm kiếm truyền cho {@link Engine} (theo độ sâu, thời gian suy nghĩ, và số dòng MultiPV).
 */
public record SearchLimit(int depth, int moveTimeMs, int multiPv) {

    public static SearchLimit byDepth(int depth) {
        return new SearchLimit(Math.max(1, depth), 0, 1);
    }

    public static SearchLimit byMoveTime(int moveTimeMs) {
        return new SearchLimit(0, Math.max(20, moveTimeMs), 1);
    }

    public static SearchLimit forAnalysis(int depth, int moveTimeMs, int multiPv) {
        return new SearchLimit(Math.max(0, depth), Math.max(0, moveTimeMs), Math.max(1, multiPv));
    }

    public static SearchLimit fromBotLevel(BotLevel level) {
        if (level.depthLimit() > 0) {
            return byDepth(level.depthLimit());
        }
        return byMoveTime(level.moveTimeMs() > 0 ? level.moveTimeMs() : 250);
    }
}
