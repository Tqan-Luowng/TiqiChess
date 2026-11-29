package com.tiqi.tiqichess.ui;

import com.tiqi.tiqichess.coach.CoachAdvice;
import com.tiqi.tiqichess.core.Square;

import java.util.List;

/**
 * Gói dữ liệu minh họa trực quan trên bàn cờ {@link BoardView} do Gia sư AI cung cấp:
 * mũi tên nước chủ đạo (#1 xanh lá), mũi tên đối thủ chặn/phản công (nét đứt cam đỏ),
 * mũi tên bước kế tiếp trong kế hoạch (#2 xanh lam), cùng 3 nhóm ô màu (chiếm thêm, bỏ lại, đe dọa).
 */
public record CoachBoardOverlay(
        Square primaryFrom,
        Square primaryTo,
        Square followUpFrom,
        Square followUpTo,
        Square opponentReplyFrom,
        Square opponentReplyTo,
        List<Square> gainedSquares,
        List<Square> vacatedSquares,
        List<Square> threatenedSquares
) {
    public CoachBoardOverlay(
            Square primaryFrom,
            Square primaryTo,
            Square followUpFrom,
            Square followUpTo,
            List<Square> gainedSquares,
            List<Square> vacatedSquares,
            List<Square> threatenedSquares
    ) {
        this(primaryFrom, primaryTo, followUpFrom, followUpTo, null, null,
                gainedSquares, vacatedSquares, threatenedSquares);
    }

    public CoachBoardOverlay {
        gainedSquares = gainedSquares != null ? List.copyOf(gainedSquares) : List.of();
        vacatedSquares = vacatedSquares != null ? List.copyOf(vacatedSquares) : List.of();
        threatenedSquares = threatenedSquares != null ? List.copyOf(threatenedSquares) : List.of();
    }

    public static CoachBoardOverlay fromAdvice(CoachAdvice advice) {
        if (advice == null) {
            return null;
        }
        return new CoachBoardOverlay(
                advice.primaryFrom(),
                advice.primaryTo(),
                advice.followUpFrom(),
                advice.followUpTo(),
                advice.opponentReplyFrom(),
                advice.opponentReplyTo(),
                advice.gainedSquares(),
                advice.vacatedSquares(),
                advice.threatenedSquares()
        );
    }
}
