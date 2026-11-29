package com.tiqi.tiqichess.coach;

import com.tiqi.tiqichess.analysis.OpeningBook;
import com.tiqi.tiqichess.core.Square;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Kế hoạch tác chiến & bài giảng đa nhánh của Gia sư Cờ vua AI (V2):
 * bao gồm loại kế hoạch (Tấn công / Phòng thủ / Giăng bẫy / Chiến lược), mặt trận trọng tâm,
 * phân tích vị trí chiếm thêm / bỏ lại, kịch bản đối phó nếu đối thủ chặn đường hoặc phản công,
 * hướng dẫn khai cuộc (kèm cách đổi khai cuộc) và tọa độ mũi tên / ô màu trên {@code BoardView}.
 */
public record CoachAdvice(
        String requestFen,
        String recommendedMoveUci,
        String recommendedMoveSan,
        Square primaryFrom,
        Square primaryTo,
        Square followUpFrom,
        Square followUpTo,
        Square opponentReplyFrom,
        Square opponentReplyTo,
        String evalBadge,
        String planType,
        String targetZone,
        String headline,
        String whyGood,
        String gainedPositions,
        String leftBehindPositions,
        String followUpPlan,
        String opponentCounterResponses,
        String openingGuidance,
        List<Square> gainedSquares,
        List<Square> vacatedSquares,
        List<Square> threatenedSquares,
        boolean fromFallback,
        String warningBanner,
        List<String> pvUci
) {
    public static final int MAX_HIGHLIGHTS_PER_GROUP = 4;

    public CoachAdvice {
        pvUci = pvUci != null ? List.copyOf(pvUci) : List.of();
    }

    /**
     * Constructor 24 tham số giữ tương thích với các caller/test không truyền PV đầy đủ.
     */
    public CoachAdvice(
            String requestFen,
            String recommendedMoveUci,
            String recommendedMoveSan,
            Square primaryFrom,
            Square primaryTo,
            Square followUpFrom,
            Square followUpTo,
            Square opponentReplyFrom,
            Square opponentReplyTo,
            String evalBadge,
            String planType,
            String targetZone,
            String headline,
            String whyGood,
            String gainedPositions,
            String leftBehindPositions,
            String followUpPlan,
            String opponentCounterResponses,
            String openingGuidance,
            List<Square> gainedSquares,
            List<Square> vacatedSquares,
            List<Square> threatenedSquares,
            boolean fromFallback,
            String warningBanner
    ) {
        this(
                requestFen, recommendedMoveUci, recommendedMoveSan,
                primaryFrom, primaryTo, followUpFrom, followUpTo, opponentReplyFrom, opponentReplyTo,
                evalBadge, planType, targetZone, headline, whyGood,
                gainedPositions, leftBehindPositions, followUpPlan, opponentCounterResponses, openingGuidance,
                gainedSquares, vacatedSquares, threatenedSquares, fromFallback, warningBanner,
                List.of()
        );
    }

    /**
     * Constructor 18 tham số giữ tương thích với các unit test cơ bản.
     */
    public CoachAdvice(
            String requestFen,
            String recommendedMoveUci,
            String recommendedMoveSan,
            Square primaryFrom,
            Square primaryTo,
            Square followUpFrom,
            Square followUpTo,
            String evalBadge,
            String headline,
            String whyGood,
            String gainedPositions,
            String leftBehindPositions,
            String followUpPlan,
            List<Square> gainedSquares,
            List<Square> vacatedSquares,
            List<Square> threatenedSquares,
            boolean fromFallback,
            String warningBanner
    ) {
        this(
                requestFen, recommendedMoveUci, recommendedMoveSan,
                primaryFrom, primaryTo, followUpFrom, followUpTo, null, null,
                evalBadge, "CHIẾN LƯỢC VỊ TRÍ", "Khu vực trung tâm",
                headline, whyGood, gainedPositions, leftBehindPositions,
                followUpPlan, "", "",
                gainedSquares, vacatedSquares, threatenedSquares,
                fromFallback, warningBanner,
                List.of()
        );
    }

    /**
     * Danh sách nước UCI để trình chiếu hoạt ảnh (▶ Xem biến) trực tiếp trên bàn cờ.
     */
    public List<String> playbackUciMoves() {
        if (!pvUci.isEmpty()) {
            return pvUci;
        }
        List<String> list = new ArrayList<>(3);
        if (recommendedMoveUci != null && !recommendedMoveUci.isBlank()) {
            list.add(recommendedMoveUci);
        } else if (primaryFrom != null && primaryTo != null) {
            list.add(primaryFrom.toAlgebraic() + primaryTo.toAlgebraic());
        }
        if (opponentReplyFrom != null && opponentReplyTo != null) {
            list.add(opponentReplyFrom.toAlgebraic() + opponentReplyTo.toAlgebraic());
        }
        if (followUpFrom != null && followUpTo != null) {
            list.add(followUpFrom.toAlgebraic() + followUpTo.toAlgebraic());
        }
        return List.copyOf(list);
    }

    public boolean isApplicableToFen(String currentFen) {
        return currentFen != null && currentFen.equals(requestFen);
    }

    public static CoachAdvice fallbackFromDelta(PositionDelta delta, String warningBanner) {
        String sourceName = delta.usedStockfish() ? "Stockfish 19" : "bộ chiến lược nội bộ";
        String planType = delta.suggestedPlanType() != null ? delta.suggestedPlanType() : "CHIẾN LƯỢC VỊ TRÍ";
        String targetZone = delta.suggestedTargetZone() != null ? delta.suggestedTargetZone() : "Khu vực trung tâm";

        String headline = "[" + planType + "] Khởi phát bằng " + delta.recommendedMoveSan()
                + " nhắm vào " + targetZone;

        StringBuilder why = new StringBuilder();
        if (delta.lastOpponentMoveSan() != null && !delta.lastOpponentMoveSan().isBlank()) {
            why.append("Sau nước ").append(delta.lastOpponentMoveSan()).append(" vừa rồi của đối phương, ");
        }
        why.append("theo phân tích của ").append(sourceName).append(", nước ").append(delta.recommendedMoveSan())
                .append(" điều động quân từ ").append(delta.vacatedOrigin().toAlgebraic())
                .append(" tới ").append(delta.recommendedMove().to().toAlgebraic())
                .append(" để tập trung sức mạnh tại ").append(targetZone)
                .append(" (đánh giá thế cờ: ").append(delta.evalSummary()).append(").");

        String gainedText;
        if (!delta.newlyControlledSquares().isEmpty() || !delta.newlyThreatenedEnemyPieces().isEmpty()) {
            StringBuilder g = new StringBuilder();
            if (!delta.newlyControlledSquares().isEmpty()) {
                String sqs = delta.newlyControlledSquares().stream()
                        .limit(6)
                        .map(Square::toAlgebraic)
                        .collect(Collectors.joining(", "));
                g.append("Chiếm thêm quyền khống chế các ô: ").append(sqs).append(". ");
            }
            if (!delta.newlyThreatenedEnemyPieces().isEmpty()) {
                g.append("Gây áp lực trực tiếp lên: ")
                        .append(String.join(", ", delta.newlyThreatenedEnemyPieces())).append(".");
            }
            gainedText = g.toString().trim();
        } else {
            String direct = delta.directControlledSquares().stream()
                    .limit(5)
                    .map(Square::toAlgebraic)
                    .collect(Collectors.joining(", "));
            gainedText = direct.isEmpty()
                    ? "Củng cố đội hình chắc chắn trước khi mở đợt tấn công tiếp theo."
                    : "Quân tại " + delta.recommendedMove().to().toAlgebraic() + " khống chế các ô: " + direct + ".";
        }

        String vacatedText;
        if (!delta.undefendedFriendlyPieces().isEmpty()) {
            vacatedText = "Rời ô " + delta.vacatedOrigin().toAlgebraic()
                    + " làm mỏng bảo vệ tại: " + String.join(", ", delta.undefendedFriendlyPieces())
                    + " — hãy sẵn sàng bọc lót nếu đối thủ phản kích.";
        } else if (!delta.lostControlSquares().isEmpty()) {
            String lost = delta.lostControlSquares().stream()
                    .limit(5)
                    .map(Square::toAlgebraic)
                    .collect(Collectors.joining(", "));
            vacatedText = "Nhả kiểm soát tại " + lost
                    + " khi rời " + delta.vacatedOrigin().toAlgebraic()
                    + ", nhưng cấu trúc phòng thủ vẫn kín kẽ.";
        } else {
            vacatedText = "Rời ô " + delta.vacatedOrigin().toAlgebraic()
                    + " hoàn toàn an toàn, không để hở mục tiêu nào.";
        }

        String planText = delta.pvSan().size() > 1
                ? "Lộ trình triển khai chủ đạo: " + String.join(" → ", delta.pvSan()) + "."
                : "Hoàn thiện phát triển lực lượng rồi gia tăng sức ép vào " + targetZone + ".";

        String counterText = delta.opponentCounterBranches() != null && !delta.opponentCounterBranches().isEmpty()
                ? String.join("\n• ", delta.opponentCounterBranches())
                : "Nếu đối thủ co cụm phòng thủ, hãy đưa thêm Xe ra cột mở; nếu đối thủ phản công vội vàng vào trung tâm, ưu tiên giữ an toàn Vua trước khi phản đòn.";
        if (delta.opponentCounterBranches() != null && !delta.opponentCounterBranches().isEmpty()) {
            counterText = "• " + counterText;
        }

        String openingText = formatOpeningFallback(delta.openingContext());

        Square followFrom = parseFrom(delta.playerFollowUpUci());
        Square followTo = parseTo(delta.playerFollowUpUci());
        Square oppFrom = parseFrom(delta.opponentBestReplyUci());
        Square oppTo = parseTo(delta.opponentBestReplyUci());

        List<Square> gainedHighlights = capSquares(delta.newlyControlledSquares().isEmpty()
                ? delta.directControlledSquares()
                : delta.newlyControlledSquares());

        Set<Square> vacatedSet = new LinkedHashSet<>(delta.weakenedFriendlySquares());
        vacatedSet.addAll(delta.lostControlSquares());
        List<Square> vacatedHighlights = capSquares(new ArrayList<>(vacatedSet));
        List<Square> threatenedHighlights = capSquares(delta.newlyThreatenedSquares());

        return new CoachAdvice(
                delta.fenBefore(),
                delta.recommendedMoveUci(),
                delta.recommendedMoveSan(),
                delta.recommendedMove().from(),
                delta.recommendedMove().to(),
                followFrom,
                followTo,
                oppFrom,
                oppTo,
                delta.evalSummary(),
                planType,
                targetZone,
                headline,
                why.toString(),
                gainedText,
                vacatedText,
                planText,
                counterText,
                openingText,
                gainedHighlights,
                vacatedHighlights,
                threatenedHighlights,
                true,
                warningBanner,
                delta.pvUci()
        );
    }

    public static String formatOpeningFallback(OpeningBook.OpeningContext ctx) {
        if (ctx == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        sb.append("Khai cuộc: ").append(ctx.currentOpeningName())
                .append(ctx.inTheoryNow() ? " (đang trong lý thuyết). " : " (đã sang trung cuộc tự do). ")
                .append(ctx.strategicSummary());
        if (!ctx.nextTheoryMoves().isEmpty()) {
            OpeningBook.OpeningContinuation main = ctx.nextTheoryMoves().getFirst();
            sb.append("\n• Triển khai tiếp: ").append(main.moveSan())
                    .append(" (").append(main.resultingOpeningName()).append(")");
            if (!main.sampleFollowUp().isBlank()) {
                sb.append(" → ").append(main.sampleFollowUp());
            }
            sb.append(".");
        }
        if (!ctx.switchOptions().isEmpty()) {
            String switches = ctx.switchOptions().stream()
                    .map(s -> s.moveSan() + " sang " + s.resultingOpeningName())
                    .collect(Collectors.joining("; hoặc "));
            sb.append("\n• Đổi hướng khai cuộc: ").append(switches).append(".");
        }
        return sb.toString();
    }

    static Square parseFrom(String uci) {
        if (uci == null || uci.trim().length() < 4) return null;
        try {
            Square f = Square.fromAlgebraic(uci.trim().substring(0, 2));
            Square t = Square.fromAlgebraic(uci.trim().substring(2, 4));
            return f.equals(t) ? null : f;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    static Square parseTo(String uci) {
        if (uci == null || uci.trim().length() < 4) return null;
        try {
            Square f = Square.fromAlgebraic(uci.trim().substring(0, 2));
            Square t = Square.fromAlgebraic(uci.trim().substring(2, 4));
            return f.equals(t) ? null : t;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    static List<Square> capSquares(List<Square> input) {
        if (input == null || input.isEmpty()) {
            return List.of();
        }
        List<Square> out = new ArrayList<>(MAX_HIGHLIGHTS_PER_GROUP);
        Set<Square> seen = new LinkedHashSet<>();
        for (Square sq : input) {
            if (sq != null && seen.add(sq)) {
                out.add(sq);
                if (out.size() >= MAX_HIGHLIGHTS_PER_GROUP) {
                    break;
                }
            }
        }
        return List.copyOf(out);
    }
}
