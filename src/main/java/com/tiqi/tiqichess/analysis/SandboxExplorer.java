package com.tiqi.tiqichess.analysis;

import com.tiqi.tiqichess.core.Color;
import com.tiqi.tiqichess.core.Fen;
import com.tiqi.tiqichess.core.Move;
import com.tiqi.tiqichess.core.MoveGenerator;
import com.tiqi.tiqichess.core.Position;
import com.tiqi.tiqichess.core.San;

import java.util.ArrayList;
import java.util.List;

/**
 * Bộ điều phối nhánh "Thử biến / Giả định" (What-If Sandbox) hoàn toàn tách biệt khỏi ván đấu thật:
 * <ul>
 *   <li>Cho phép người chơi tự do cầm cả quân mình lẫn quân Bot để kiểm chứng "nếu đi nước này thì sao?"
 *       hoặc lùi về ngay trước nước Bot vừa đi để thử "tại sao Bot không ăn quân của mình?".</li>
 *   <li>Hỗ trợ lùi ({@code stepBack}), tiến ({@code stepForward}), nhảy mốc và quay về gốc mà
 *       tuyệt đối không làm thay đổi {@code Game} hay cơ sở dữ liệu.</li>
 * </ul>
 */
public final class SandboxExplorer {

    public record SandboxStep(
            Move move,
            String san,
            Color mover,
            String fenBefore,
            String fenAfter,
            int legalMovesBefore
    ) {
    }

    private String anchorFen;
    private String anchorLabel;
    private final List<SandboxStep> steps = new ArrayList<>();
    private int cursor = 0; // 0 = đang đứng ở anchorFen, k = sau steps.get(k - 1)

    public SandboxExplorer(Position anchorPosition, String anchorLabel) {
        resetAnchor(anchorPosition, anchorLabel);
    }

    public void resetAnchor(Position anchorPosition, String label) {
        this.anchorFen = anchorPosition != null ? anchorPosition.toFen() : Fen.START_FEN;
        this.anchorLabel = label != null ? label : "Thế cờ hiện tại";
        this.steps.clear();
        this.cursor = 0;
    }

    public String getAnchorFen() {
        return anchorFen;
    }

    public String getAnchorLabel() {
        return anchorLabel;
    }

    public Position getCurrentPosition() {
        return Fen.parse(getCurrentFen());
    }

    public String getCurrentFen() {
        if (cursor <= 0 || steps.isEmpty()) {
            return anchorFen;
        }
        return steps.get(cursor - 1).fenAfter();
    }

    public SandboxStep getLastPlayedStep() {
        if (cursor <= 0 || steps.isEmpty()) {
            return null;
        }
        return steps.get(cursor - 1);
    }

    public List<SandboxStep> getSteps() {
        return List.copyOf(steps);
    }

    public int getCursor() {
        return cursor;
    }

    public boolean canStepBack() {
        return cursor > 0;
    }

    public boolean canStepForward() {
        return cursor < steps.size();
    }

    public SandboxStep playMove(Move requested) {
        if (requested == null) {
            return null;
        }
        Position pos = getCurrentPosition();
        List<Move> legal = MoveGenerator.generateLegalMoves(pos);
        Move matched = null;
        for (Move candidate : legal) {
            if (candidate.toUci().equalsIgnoreCase(requested.toUci())) {
                matched = candidate;
                break;
            }
        }
        if (matched == null) {
            return null;
        }

        // Nếu đang đứng giữa nhánh thử cũ rồi đi nước mới -> cắt phần đuôi redo cũ
        while (steps.size() > cursor) {
            steps.removeLast();
        }

        String fenBefore = pos.toFen();
        String san = San.toSan(pos, matched);
        Color mover = pos.getSideToMove();
        pos.makeMove(matched);
        String fenAfter = pos.toFen();

        SandboxStep step = new SandboxStep(matched, san, mover, fenBefore, fenAfter, legal.size());
        steps.add(step);
        cursor = steps.size();
        return step;
    }

    public SandboxStep playUci(String uci) {
        if (uci == null || uci.isBlank()) {
            return null;
        }
        Position pos = getCurrentPosition();
        Move m = MoveGenerator.findLegalMoveByUci(pos, uci.trim());
        return m != null ? playMove(m) : null;
    }

    public SandboxStep stepBack() {
        if (!canStepBack()) {
            return null;
        }
        SandboxStep undone = steps.get(cursor - 1);
        cursor--;
        return undone;
    }

    public SandboxStep stepForward() {
        if (!canStepForward()) {
            return null;
        }
        SandboxStep redone = steps.get(cursor);
        cursor++;
        return redone;
    }

    public void resetToAnchor() {
        cursor = 0;
    }

    public void jumpTo(int targetCursor) {
        cursor = Math.clamp(targetCursor, 0, steps.size());
    }

    public String formatBranchNotation() {
        if (steps.isEmpty()) {
            return "Chưa đi nước thử nào — kéo quân bất kỳ (Trắng hoặc Đen) trên bàn cờ để thử biến.";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < steps.size(); i++) {
            SandboxStep s = steps.get(i);
            if (i > 0) {
                sb.append(" → ");
            }
            if (i == cursor - 1) {
                sb.append("[").append(s.san()).append("]");
            } else {
                sb.append(s.san());
            }
        }
        return sb.toString();
    }
}
