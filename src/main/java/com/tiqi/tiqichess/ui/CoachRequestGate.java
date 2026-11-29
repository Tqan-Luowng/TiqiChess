package com.tiqi.tiqichess.ui;

/**
 * Bộ quản lý trạng thái chế độ Gia sư AI liên tục ({@code continuousMode}) và thứ tự request bất đồng bộ:
 * <ul>
 *   <li>Khi người chơi bật Gia sư AI, {@code continuousMode = true} được giữ nguyên xuyên suốt các nước đi
 *       để tự động phân tích lượt kế tiếp ngay sau khi đối thủ đi xong.</li>
 *   <li>Chỉ khi người chơi chủ động bấm Tắt (hoặc kết thúc / đổi ván mới) thì {@code disableContinuousMode()} mới tắt hẳn.</li>
 * </ul>
 */
public final class CoachRequestGate {
    private long sequence = 0L;
    private long activeSequence = 0L;
    private String activeFen = null;
    private boolean loading = false;
    private boolean continuousMode = false;

    public void enableContinuousMode() {
        this.continuousMode = true;
    }

    public void disableContinuousMode() {
        this.continuousMode = false;
        invalidateActive();
    }

    public boolean isContinuousMode() {
        return continuousMode;
    }

    /**
     * Gọi khi bàn cờ vừa sang nước mới (người chơi vừa đi quân): hủy request mạng cũ đang bay (nếu có)
     * nhưng GIỮ NGUYÊN {@code continuousMode = true} để lượt kế tiếp tự động phân tích tiếp.
     */
    public void onTurnAdvanced() {
        invalidateActive();
    }

    public boolean shouldAutoTriggerOnTurn(boolean isHumanTurn, boolean botThinking, boolean gameOver) {
        return continuousMode && isHumanTurn && !botThinking && !gameOver && !loading;
    }

    public long beginRequest(String fen) {
        long next = ++sequence;
        this.activeSequence = next;
        this.activeFen = fen;
        this.loading = true;
        return next;
    }

    public void invalidateActive() {
        this.activeSequence = ++sequence;
        this.activeFen = null;
        this.loading = false;
    }

    public boolean completeAndCheckApplicable(long requestSeq, String liveFen, boolean gameOver) {
        if (requestSeq != this.activeSequence) {
            return false;
        }
        this.loading = false;
        if (gameOver || liveFen == null || !liveFen.equals(this.activeFen)) {
            this.activeFen = null;
            return false;
        }
        return true;
    }

    public boolean isLoading() {
        return loading;
    }
}
