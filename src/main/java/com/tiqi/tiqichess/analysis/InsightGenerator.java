package com.tiqi.tiqichess.analysis;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Hệ thống luật suy diễn (if-then) sinh các câu nhận xét lối chơi bằng tiếng Việt
 * từ số liệu thống kê tích lũy của người chơi (mục 9.3 Spec).
 */
public final class InsightGenerator {
    public static final int MIN_GAMES_FOR_INSIGHTS = 5;

    private InsightGenerator() {
    }

    public record AggregateSnapshot(
            int totalGames,
            int wins,
            int draws,
            int losses,
            int whiteGames,
            int whiteWins,
            int blackGames,
            int blackWins,
            double castledRatePct,
            double avgCastleMoveNumber,
            double avgChecksGiven,
            double avgChecksReceived,
            double queenLostRatePct,
            double queenLostInLossesRatePct,
            double queenTradedRatePct,
            int analyzedGames,
            double avgAccuracy,
            double avgBlunders,
            double avgMistakes,
            Double avgFirstBlunderPly
    ) {
    }

    public static List<String> generateInsights(AggregateSnapshot s) {
        List<String> insights = new ArrayList<>();
        if (s == null || s.totalGames() < MIN_GAMES_FOR_INSIGHTS) {
            int current = s != null ? s.totalGames() : 0;
            insights.add("Cần hoàn thành tối thiểu " + MIN_GAMES_FOR_INSIGHTS
                    + " ván đấu tính điểm (hiện có " + current
                    + " ván) để mở khóa báo cáo nhận xét lối chơi cá nhân hóa.");
            return insights;
        }

        // 1. Thói quen nhập thành & an toàn Vua
        if (s.castledRatePct() < 45.0) {
            insights.add(String.format(Locale.US,
                    "Bạn chỉ nhập thành trong %.0f%% số ván — Vua thường bị kẹt ở trung tâm và dễ chịu đòn tấn công trực diện.",
                    s.castledRatePct()));
        } else if (s.castledRatePct() >= 75.0 && s.avgCastleMoveNumber() <= 10.5) {
            insights.add(String.format(Locale.US,
                    "Kỷ luật khai cuộc tốt: bạn nhập thành trong %.0f%% số ván (trung bình ở nước thứ %.1f), giúp Vua an toàn từ sớm.",
                    s.castledRatePct(), s.avgCastleMoveNumber()));
        } else if (s.avgCastleMoveNumber() > 13.0) {
            insights.add(String.format(Locale.US,
                    "Bạn thường nhập thành khá muộn (trung bình nước thứ %.1f). Hãy ưu tiên phát triển Mã/Tượng cánh vua sớm hơn.",
                    s.avgCastleMoveNumber()));
        }

        // 2. Quản lý Hậu (mất Hậu vs đổi Hậu)
        if (s.losses() >= 2 && s.queenLostInLossesRatePct() >= 25.0) {
            insights.add(String.format(Locale.US,
                    "Bạn mất Hậu không bù đắp trong %.0f%% số ván thua — hãy cẩn trọng các đòn bắt đôi của Mã và đòn ghim trên cột/đường chéo mở.",
                    s.queenLostInLossesRatePct()));
        } else if (s.queenLostRatePct() <= 10.0) {
            insights.add(String.format(Locale.US,
                    "Khả năng bảo toàn Hậu rất chắc chắn (chỉ mất Hậu trong %.0f%% số ván; chủ động đổi Hậu %.0f%% số ván).",
                    s.queenLostRatePct(), s.queenTradedRatePct()));
        }

        // 3. Áp lực tấn công vs phòng thủ (chiếu / bị chiếu)
        if (s.avgChecksReceived() > s.avgChecksGiven() * 1.4 && s.avgChecksReceived() >= 2.0) {
            insights.add(String.format(Locale.US,
                    "Bạn bị đối phương chiếu trung bình %.1f lần/ván (trong khi chỉ chiếu lại %.1f lần/ván) — thế trận thường rơi vào thế bị động phòng thủ.",
                    s.avgChecksReceived(), s.avgChecksGiven()));
        } else if (s.avgChecksGiven() >= s.avgChecksReceived() * 1.3 && s.avgChecksGiven() >= 2.0) {
            insights.add(String.format(Locale.US,
                    "Lối đánh giàu tính chủ động: bạn tung ra trung bình %.1f đòn chiếu/ván so với %.1f lần bị chiếu.",
                    s.avgChecksGiven(), s.avgChecksReceived()));
        }

        // 4. Hiệu suất theo màu quân
        if (s.whiteGames() >= 2 && s.blackGames() >= 2) {
            double whiteWinPct = (s.whiteWins() * 100.0) / s.whiteGames();
            double blackWinPct = (s.blackWins() * 100.0) / s.blackGames();
            if (whiteWinPct - blackWinPct >= 25.0) {
                insights.add(String.format(Locale.US,
                        "Tỉ lệ thắng khi cầm Trắng (%.0f%%) cao hơn hẳn khi cầm Đen (%.0f%%) — bạn nên củng cố thêm 1–2 hệ thống phòng thủ cố định cho quân Đen.",
                        whiteWinPct, blackWinPct));
            } else if (blackWinPct - whiteWinPct >= 25.0) {
                insights.add(String.format(Locale.US,
                        "Bạn phản công bằng quân Đen rất hiệu quả (thắng %.0f%% so với %.0f%% khi cầm Trắng).",
                        blackWinPct, whiteWinPct));
            }
        }

        if (insights.isEmpty()) {
            insights.add("Phong độ của bạn đang khá cân bằng trên các chỉ số an toàn Vua, giữ Hậu và kiểm soát thế trận.");
        }
        return insights;
    }
}
