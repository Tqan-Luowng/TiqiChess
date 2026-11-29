package com.tiqi.tiqichess.ui;

import com.tiqi.tiqichess.app.AppSettings;
import javafx.animation.AnimationTimer;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;

/**
 * Nền chiến thuật "Grandmaster Salon": lưới bàn cờ siêu mờ tông Ngà Ấm trên nền
 * Obsidian Walnut ({@code #12110F}) với chuyển động cực chậm, tự động dừng hoàn toàn khi bật {@code reducedMotion}.
 */
public final class GameBackdropPane extends Pane {
    private static final Color CANVAS_GROUND = Color.web("#12110f");
    private static final Color CHECKER_TINT = Color.rgb(243, 239, 230, 0.015);
    private static final Color HAIRLINE_TINT = Color.rgb(212, 155, 56, 0.035);

    private final AppSettings settings;
    private final Canvas canvas = new Canvas();
    private final AnimationTimer timer;

    private double drift = 0.0;
    private long lastNanos = 0L;

    public GameBackdropPane(AppSettings settings) {
        this.settings = settings;
        setMouseTransparent(true);
        getChildren().add(canvas);
        canvas.widthProperty().bind(widthProperty());
        canvas.heightProperty().bind(heightProperty());
        widthProperty().addListener((o, a, b) -> draw());
        heightProperty().addListener((o, a, b) -> draw());

        timer = new AnimationTimer() {
            @Override
            public void handle(long now) {
                if (settings.isReducedMotion()) {
                    return;
                }
                if (lastNanos == 0L) {
                    lastNanos = now;
                    return;
                }
                double dt = Math.min(0.05, (now - lastNanos) / 1_000_000_000.0);
                lastNanos = now;
                drift = (drift + dt * 4.0) % 120.0;
                draw();
            }
        };
        timer.start();
    }

    public void syncMotionPreference() {
        if (settings.isReducedMotion()) {
            drift = 0.0;
            draw();
        } else {
            lastNanos = 0L;
        }
    }

    private void draw() {
        double w = canvas.getWidth();
        double h = canvas.getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        GraphicsContext gc = canvas.getGraphicsContext2D();
        gc.setFill(CANVAS_GROUND);
        gc.fillRect(0, 0, w, h);

        // Lưới ca-rô rất nhẹ tông ngà ấm gợi không gian câu lạc bộ cờ vua cổ điển
        double tile = 60.0;
        gc.setFill(CHECKER_TINT);
        int cols = (int) Math.ceil(w / tile) + 3;
        int rows = (int) Math.ceil(h / tile) + 3;
        for (int r = -2; r < rows; r++) {
            for (int c = -2; c < cols; c++) {
                if (((r + c) & 1) == 0) {
                    gc.fillRect(c * tile + drift * 0.5, r * tile + drift * 0.5, tile, tile);
                }
            }
        }

        // Hai đường kẻ viền kiến trúc cực mảnh ở cạnh trên/dưới
        gc.setStroke(HAIRLINE_TINT);
        gc.setLineWidth(1.0);
        gc.strokeLine(24, 16, w - 24, 16);
        gc.strokeLine(24, h - 16, w - 24, h - 16);
    }

    public void stopAnimation() {
        timer.stop();
    }
}
