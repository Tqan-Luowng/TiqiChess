package com.tiqi.tiqichess.ui;

import com.tiqi.tiqichess.app.AppSettings;
import com.tiqi.tiqichess.core.PieceType;
import com.tiqi.tiqichess.core.Square;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.ParallelTransition;
import javafx.animation.ScaleTransition;
import javafx.animation.TranslateTransition;
import javafx.scene.Node;
import javafx.util.Duration;

import java.util.List;
import java.util.Optional;

/**
 * Hệ thống chuyển động xúc giác & biên đạo đồng nhất cho toàn ứng dụng
 * (áp dụng {@code motion-design} & {@code tactile-ui-physics}):
 * <ul>
 *   <li>Đường cong easing phi tuyến (MD3 Emphasized / Ease-Out-Back), không dùng linear cho dịch chuyển không gian.</li>
 *   <li>Không dùng opacity-only fade: kết hợp dịch chuyển trục Y và tỉ lệ scale.</li>
 *   <li>Hiệu ứng nhấn-nhả xúc giác (anticipation -> settle) cho nút và thẻ đối thủ.</li>
 *   <li>Tôn trọng tuyệt đối cờ {@link AppSettings#isReducedMotion()}.</li>
 * </ul>
 */
public final class TactileMotion {
    public static final Interpolator EASE_OUT_EMPHASIZED = Interpolator.SPLINE(0.05, 0.7, 0.1, 1.0);
    public static final Interpolator EASE_OUT_SNAPPY = Interpolator.SPLINE(0.2, 0.0, 0.0, 1.0);
    /**
     * Đường cong Ease-In-Out chuẩn Elegance {@code cubic-bezier(0.4, 0.0, 0.2, 1.0)} dành cho quân cờ lướt trên bàn:
     * khởi hành êm để mắt kịp nhận diện quân nào vừa nhấc lên, giữ tốc độ đều ở giữa quãng đường và hạ cánh mượt.
     */
    public static final Interpolator EASE_IN_OUT_GLIDE = Interpolator.SPLINE(0.4, 0.0, 0.2, 1.0);

    public record GlideSegment(Square from, Square to) {
    }

    /**
     * Tính thời lượng lướt quân cờ theo khoảng cách Euclid trên bàn cờ (từ ~393ms cho bước 1 ô đến tối đa 650ms
     * cho đường chéo dài), đủ chậm rãi và rõ ràng để người chơi kịp nhìn quân nào vừa di chuyển.
     */
    public static long computePieceGlideDurationMs(Square from, Square to) {
        if (from == null || to == null || from.equals(to)) {
            return 0L;
        }
        double dist = Math.hypot(to.file() - from.file(), to.rank() - from.rank());
        return Math.clamp(Math.round(355.0 + dist * 38.0), 390L, 650L);
    }

    /**
     * Trả về đoạn lướt đồng thời của quân Xe khi Vua nhập thành (cả chiều tiến {@code e1->g1/c1}
     * lẫn chiều hoàn tác {@code g1/c1->e1}).
     */
    public static Optional<GlideSegment> castlingRookGlide(PieceType movedType, Square from, Square to) {
        if (movedType != PieceType.KING || from == null || to == null || from.rank() != to.rank()) {
            return Optional.empty();
        }
        int rank = from.rank();
        if (rank != 0 && rank != 7) {
            return Optional.empty();
        }
        // Chiều tiến nhập thành
        if (from.file() == 4 && to.file() == 6) {
            return Optional.of(new GlideSegment(Square.of(7, rank), Square.of(5, rank)));
        }
        if (from.file() == 4 && to.file() == 2) {
            return Optional.of(new GlideSegment(Square.of(0, rank), Square.of(3, rank)));
        }
        // Chiều lùi (Undo) nhập thành
        if (from.file() == 6 && to.file() == 4) {
            return Optional.of(new GlideSegment(Square.of(5, rank), Square.of(7, rank)));
        }
        if (from.file() == 2 && to.file() == 4) {
            return Optional.of(new GlideSegment(Square.of(3, rank), Square.of(0, rank)));
        }
        return Optional.empty();
    }
    /**
     * Đường cong Ease-Out-Back chuẩn (overshoot nhẹ ~10%) — tự cài đặt {@link Interpolator}
     * vì {@code Interpolator.SPLINE} của JavaFX giới hạn tọa độ trong đoạn [0, 1].
     */
    public static final Interpolator EASE_OUT_BACK = new Interpolator() {
        private static final double C1 = 1.35;
        private static final double C3 = C1 + 1.0;

        @Override
        protected double curve(double t) {
            double x = t - 1.0;
            return 1.0 + C3 * x * x * x + C1 * x * x;
        }
    };

    private TactileMotion() {
    }

    /**
     * Phản hồi xúc giác cho nút bấm: nhấn nén 0.965 trong 90ms, nhả bật về 1.0 trong 180ms.
     */
    public static void installButtonPhysics(Node button, AppSettings settings) {
        button.setOnMouseEntered(e -> {
            if (settings.isReducedMotion() || button.isDisabled()) return;
            animateTransform(button, 0, -1.5, 1.015, 110, EASE_OUT_SNAPPY);
        });
        button.setOnMouseExited(e -> {
            if (settings.isReducedMotion()) {
                resetTransform(button);
                return;
            }
            animateTransform(button, 0, 0, 1.0, 140, EASE_OUT_SNAPPY);
        });
        button.setOnMousePressed(e -> {
            if (settings.isReducedMotion() || button.isDisabled()) return;
            animateTransform(button, 0, 1.5, 0.965, 80, EASE_OUT_SNAPPY);
        });
        button.setOnMouseReleased(e -> {
            if (settings.isReducedMotion()) {
                resetTransform(button);
                return;
            }
            double hoverY = button.isHover() ? -1.5 : 0.0;
            double hoverScale = button.isHover() ? 1.015 : 1.0;
            animateTransform(button, 0, hoverY, hoverScale, 180, EASE_OUT_BACK);
        });
    }

    /**
     * Phản hồi xúc giác cho thẻ chọn Bot: nâng nhẹ 3px khi trỏ chuột, nén nhẹ khi bấm.
     */
    public static void installCardPhysics(Node card, AppSettings settings) {
        card.setOnMouseEntered(e -> {
            if (settings.isReducedMotion()) return;
            animateTransform(card, 0, -3.0, 1.012, 140, EASE_OUT_SNAPPY);
        });
        card.setOnMouseExited(e -> {
            if (settings.isReducedMotion()) {
                resetTransform(card);
                return;
            }
            animateTransform(card, 0, 0, 1.0, 160, EASE_OUT_SNAPPY);
        });
        card.setOnMousePressed(e -> {
            if (settings.isReducedMotion()) return;
            animateTransform(card, 0, 0.5, 0.98, 75, EASE_OUT_SNAPPY);
        });
        card.setOnMouseReleased(e -> {
            if (settings.isReducedMotion()) {
                resetTransform(card);
                return;
            }
            double targetY = card.isHover() ? -3.0 : 0.0;
            double targetS = card.isHover() ? 1.012 : 1.0;
            animateTransform(card, 0, targetY, targetS, 190, EASE_OUT_BACK);
        });
    }

    /**
     * Chuyển màn hình không gian (spatial reveal: trượt lên 16px + scale 0.988 -> 1.0 + opacity).
     */
    public static void playScreenReveal(Node screen, AppSettings settings) {
        if (settings.isReducedMotion()) {
            screen.setOpacity(1.0);
            resetTransform(screen);
            return;
        }
        screen.setOpacity(0.0);
        screen.setTranslateY(16.0);
        screen.setScaleX(0.988);
        screen.setScaleY(0.988);

        TranslateTransition tt = new TranslateTransition(Duration.millis(230), screen);
        tt.setToY(0.0);
        tt.setInterpolator(EASE_OUT_EMPHASIZED);

        ScaleTransition st = new ScaleTransition(Duration.millis(230), screen);
        st.setToX(1.0);
        st.setToY(1.0);
        st.setInterpolator(EASE_OUT_EMPHASIZED);

        FadeTransition ft = new FadeTransition(Duration.millis(190), screen);
        ft.setToValue(1.0);
        ft.setInterpolator(EASE_OUT_SNAPPY);

        new ParallelTransition(tt, st, ft).play();
    }

    /**
     * Biên đạo stagger kiểu sóng cho lưới thẻ Bot (trễ 48ms mỗi thẻ, tổng dưới 380ms theo ngân sách motion-design).
     */
    public static void playStaggeredWave(List<? extends Node> nodes, AppSettings settings) {
        if (settings.isReducedMotion()) {
            for (Node n : nodes) {
                n.setOpacity(1.0);
                resetTransform(n);
            }
            return;
        }
        for (int i = 0; i < nodes.size(); i++) {
            Node node = nodes.get(i);
            node.setOpacity(0.0);
            node.setTranslateY(14.0);
            node.setScaleX(0.95);
            node.setScaleY(0.95);

            Duration delay = Duration.millis(Math.min(280, i * 48));
            TranslateTransition tt = new TranslateTransition(Duration.millis(260), node);
            tt.setDelay(delay);
            tt.setToY(0.0);
            tt.setInterpolator(EASE_OUT_BACK);

            ScaleTransition st = new ScaleTransition(Duration.millis(260), node);
            st.setDelay(delay);
            st.setToX(1.0);
            st.setToY(1.0);
            st.setInterpolator(EASE_OUT_BACK);

            FadeTransition ft = new FadeTransition(Duration.millis(200), node);
            ft.setDelay(delay);
            ft.setToValue(1.0);
            ft.setInterpolator(EASE_OUT_SNAPPY);

            new ParallelTransition(tt, st, ft).play();
        }
    }

    private static void animateTransform(Node node, double tx, double ty, double scale, double ms, Interpolator interp) {
        TranslateTransition tt = new TranslateTransition(Duration.millis(ms), node);
        tt.setToX(tx);
        tt.setToY(ty);
        tt.setInterpolator(interp);

        ScaleTransition st = new ScaleTransition(Duration.millis(ms), node);
        st.setToX(scale);
        st.setToY(scale);
        st.setInterpolator(interp);

        new ParallelTransition(tt, st).play();
    }

    private static void resetTransform(Node node) {
        node.setTranslateX(0);
        node.setTranslateY(0);
        node.setScaleX(1.0);
        node.setScaleY(1.0);
    }

    /**
     * Rung nhẹ viền bàn cờ khi Vua bị chiếu tướng (3 nhịp tắt dần trong 210ms, tôn trọng {@code reducedMotion}).
     */
    public static void playCheckMicroShake(Node boardFrame, AppSettings settings) {
        if (boardFrame == null || settings.isReducedMotion()) {
            return;
        }
        javafx.animation.Timeline shake = new javafx.animation.Timeline(
                new javafx.animation.KeyFrame(Duration.ZERO, new javafx.animation.KeyValue(boardFrame.translateXProperty(), 0)),
                new javafx.animation.KeyFrame(Duration.millis(40), new javafx.animation.KeyValue(boardFrame.translateXProperty(), -4.5)),
                new javafx.animation.KeyFrame(Duration.millis(85), new javafx.animation.KeyValue(boardFrame.translateXProperty(), 4.5)),
                new javafx.animation.KeyFrame(Duration.millis(130), new javafx.animation.KeyValue(boardFrame.translateXProperty(), -2.5)),
                new javafx.animation.KeyFrame(Duration.millis(170), new javafx.animation.KeyValue(boardFrame.translateXProperty(), 2.0)),
                new javafx.animation.KeyFrame(Duration.millis(210), new javafx.animation.KeyValue(boardFrame.translateXProperty(), 0))
        );
        shake.play();
    }
}
