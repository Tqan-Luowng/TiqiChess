package com.tiqi.tiqichess.engine;

import java.util.List;

/**
 * Cấu hình mức độ khó của Bot (ánh xạ trực tiếp với bảng {@code BotLevels} trong SQL Server),
 * hỗ trợ song song cả 2 nhóm:
 * <ul>
 *   <li><strong>Cổ điển (1–6):</strong> Stockfish trực tiếp theo {@code Skill Level} / {@code UCI_Elo}.</li>
 *   <li><strong>Nâng cấp (11–16 &amp; 7):</strong> MultiPV + Khai cuộc ECO + chống lỗi máy hỏng và tùy chọn Maia Neural (Lc0).</li>
 * </ul>
 */
public record BotLevel(
        int levelId,
        String name,
        int approxElo,
        String engineOptions,
        int moveTimeMs,
        int depthLimit
) {
    public boolean isRandomFallback() {
        return levelId == 0;
    }

    public boolean isClassicStockfish() {
        return levelId >= 1 && levelId <= 6;
    }

    public boolean isUpgradedMultiPv() {
        return levelId >= 11 && levelId <= 16;
    }

    public boolean isMaiaLevel() {
        return levelId == 7;
    }

    public AdvancedBotProfile advancedProfile() {
        return AdvancedBotProfile.fromLevelId(levelId);
    }

    public BotLevel withApproxElo(int updatedElo) {
        return new BotLevel(levelId, name, updatedElo, engineOptions, moveTimeMs, depthLimit);
    }

    public static List<BotLevel> defaults() {
        return List.of(
                new BotLevel(0, "Ngẫu nhiên", 400, "", 50, 1),
                // Nhóm Cổ điển (Stockfish trực tiếp)
                new BotLevel(1, "Người mới", 800, "Skill Level=0", 0, 1),
                new BotLevel(2, "Dễ", 1100, "Skill Level=3", 100, 0),
                new BotLevel(3, "Trung bình", 1400, "UCI_LimitStrength=true;UCI_Elo=1400", 300, 0),
                new BotLevel(4, "Khá", 1800, "UCI_LimitStrength=true;UCI_Elo=1800", 500, 0),
                new BotLevel(5, "Khó", 2200, "UCI_LimitStrength=true;UCI_Elo=2200", 800, 0),
                new BotLevel(6, "Bậc thầy", 2700, "UCI_LimitStrength=false;Skill Level=20", 1500, 0),
                // Nhóm Nâng cấp (MultiPV + Khai cuộc ECO + Anti-Glitch)
                new BotLevel(11, AdvancedBotProfile.NOVICE.displayName(), 650, "UCI_LimitStrength=false;Skill Level=20", 0, 2),
                new BotLevel(12, AdvancedBotProfile.ATTACKER.displayName(), 1100, "UCI_LimitStrength=false;Skill Level=20", 0, 3),
                new BotLevel(13, AdvancedBotProfile.CLUB.displayName(), 1450, "UCI_LimitStrength=false;Skill Level=20", 0, 5),
                new BotLevel(14, AdvancedBotProfile.TACTICAL.displayName(), 1800, "UCI_LimitStrength=false;Skill Level=20", 0, 10),
                new BotLevel(15, AdvancedBotProfile.MASTER.displayName(), 2200, "UCI_LimitStrength=false;Skill Level=20", 0, 14),
                new BotLevel(16, AdvancedBotProfile.GRANDMASTER.displayName(), 2750, "UCI_LimitStrength=false;Skill Level=20", 1400, 0),
                // Tùy chọn mạng nơ-ron Maia (Lc0)
                new BotLevel(7, "Maia (Lc0 Neural)", 1500, "MAIA_LC0_NODES_1", 0, 1)
        );
    }

    @Override
    public String toString() {
        return levelId == 0
                ? name + " (Dự phòng)"
                : name + " (~" + approxElo + " Elo)";
    }
}
