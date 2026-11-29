package com.tiqi.tiqichess.analysis;

import com.tiqi.tiqichess.core.Color;
import com.tiqi.tiqichess.core.Move;
import com.tiqi.tiqichess.core.MoveGenerator;
import com.tiqi.tiqichess.core.Piece;
import com.tiqi.tiqichess.core.PieceType;
import com.tiqi.tiqichess.core.Position;
import com.tiqi.tiqichess.core.Square;

import java.util.List;

/**
 * Bộ phát hiện **thí quân chiến thuật thực sự (Material Sacrifice)** cho nhãn {@link MoveClassification#BRILLIANT} ({@code !!}):
 * kiểm tra liệu nước đi có chủ động dâng/bỏ mặc một quân giá trị (Mã, Tượng, Xe hoặc Hậu)
 * mà đối phương có thể ăn hợp lệ để lãi vật chất ngay ở nước kế tiếp, nhưng về mặt thế cờ nước đó lại cực mạnh.
 */
public final class SacrificeDetector {
    private SacrificeDetector() {
    }

    /**
     * Trả về {@code true} nếu nước {@code move} thực sự thí vật chất (bên đi sẵn sàng chịu lỗ vật chất ngắn hạn).
     */
    public static boolean isMaterialSacrifice(Position posBefore, Move move, Position posAfter) {
        Piece movingPiece = posBefore.getPiece(move.from());
        if (movingPiece == null || movingPiece.getType() == PieceType.KING) {
            return false;
        }
        Color mover = movingPiece.getColor();
        Color opponent = mover.opposite();

        int immediateGain = 0;
        if (move.isEnPassant()) {
            immediateGain = PieceType.PAWN.getMaterialValue();
        } else {
            Piece captured = posBefore.getPiece(move.to());
            if (captured != null) {
                immediateGain = captured.getType().getMaterialValue();
            }
        }

        List<Move> opponentReplies = MoveGenerator.generateLegalMoves(posAfter);
        if (opponentReplies.isEmpty()) {
            return false; // Nước chiếu hết trực tiếp không phải thí quân (trừ khi đã thí ở nước trước)
        }

        // Trường hợp 1: Chính quân vừa đi (giá trị >= 3, hoặc tốt phong cấp) đứng vào ô mà đối phương ăn lại lãi vật chất
        Piece landedPiece = posAfter.getPiece(move.to());
        if (landedPiece != null && landedPiece.getType().getMaterialValue() >= 3) {
            int maxOpponentMaterialSwing = maxImmediateCaptureGain(posAfter, move.to(), opponentReplies, opponent);
            if (maxOpponentMaterialSwing - immediateGain >= 2) {
                return true;
            }
        }

        // Trường hợp 2: Bỏ mặc một quân lớn khác của mình (>= 3 điểm) đang bị treo mà trước đó không thể ăn miễn phí giống vậy,
        // hoặc sau nước đi đối phương có thể ăn một quân lớn lãi >= 2 điểm vật chất ròng
        for (int sqIdx = 0; sqIdx < 64; sqIdx++) {
            Square sq = Square.of(sqIdx);
            if (sq.equals(move.to())) {
                continue;
            }
            Piece ally = posAfter.getPiece(sq);
            if (ally == null || ally.getColor() != mover || ally.getType().getMaterialValue() < 3) {
                continue;
            }
            int swingAfter = maxImmediateCaptureGain(posAfter, sq, opponentReplies, opponent);
            if (swingAfter - immediateGain >= 3) {
                // Kiểm tra xem quân này trước đó có đang bị treo tương tự không (tránh gắn Brilliant khi đi bừa để quên quân)
                boolean alreadyAttackedBefore = posBefore.isSquareAttacked(sqIdx, opponent);
                boolean defendedBefore = posBefore.isSquareAttacked(sqIdx, mover);
                if (!alreadyAttackedBefore || defendedBefore) {
                    return true;
                }
            }
        }

        return false;
    }

    /**
     * Ước lượng mức lãi vật chất tối đa của đối phương khi ăn quân tại {@code targetSq}
     * (tính cả khả năng bên đi ăn lại quân vừa ăn bằng Static Exchange 1 bậc).
     */
    private static int maxImmediateCaptureGain(
            Position posAfter,
            Square targetSq,
            List<Move> opponentReplies,
            Color opponent
    ) {
        Piece victim = posAfter.getPiece(targetSq);
        if (victim == null) {
            return 0;
        }
        int victimVal = victim.getType().getMaterialValue();
        int bestGain = 0;

        Position scratch = posAfter.copy();
        for (Move reply : opponentReplies) {
            if (!reply.to().equals(targetSq)) {
                continue;
            }
            Piece attacker = posAfter.getPiece(reply.from());
            if (attacker == null) {
                continue;
            }
            int attackerVal = attacker.getType().getMaterialValue();

            scratch.makeMove(reply);
            // Kiểm tra sau khi đối phương ăn tại targetSq, bên mình có ăn lại được không
            boolean canRecapture = scratch.isSquareAttacked(targetSq.index(), opponent.opposite());
            scratch.unmakeMove(reply);

            int netGain = canRecapture ? (victimVal - attackerVal) : victimVal;
            if (netGain > bestGain) {
                bestGain = netGain;
            }
        }
        return bestGain;
    }
}
