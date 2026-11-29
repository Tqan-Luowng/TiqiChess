package com.tiqi.tiqichess.ui;

import com.tiqi.tiqichess.analysis.AccuracyCalculator;
import com.tiqi.tiqichess.app.AppSettings;
import javafx.animation.AnimationTimer;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;

import java.util.Locale;

/**
 * Thanh đánh giá thế cờ dọc (Eval Bar) cho màn Review, sử dụng phương trình
 * giảm chấn mũ độc lập tần số quét ({@code tactile-ui-physics}: {@code ds = (T - s) * (1 - e^(-k*dt))})
 * để thanh ưu thế trượt mượt như vật thể thật.
 */
public final class EvalBar extends StackPane {
    private static final double BAR_WIDTH = 30.0;
    private static final double DAMPING_K = 9.5;

    private final AppSettings settings;
    private final Rectangle blackRect = new Rectangle();
    private final Rectangle whiteRect = new Rectangle();
    private final Rectangle midline = new Rectangle();
    private final Pane barLayer = new Pane(blackRect, whiteRect, midline);
    private final Label scoreLabel = new Label("0.0");

    private double currentWhitePct = 50.0;
    private double targetWhitePct = 50.0;
    private long lastNanos = 0L;
    private final AnimationTimer physicsLoop;

    public EvalBar(double height, AppSettings settings) {
        this.settings = settings;
        setPrefSize(BAR_WIDTH, height);
        setMinSize(BAR_WIDTH, height);
        setMaxSize(BAR_WIDTH, height);

        blackRect.setWidth(BAR_WIDTH);
        blackRect.setHeight(height);
        blackRect.setFill(Color.web("#201d19"));

        whiteRect.setWidth(BAR_WIDTH);
        whiteRect.setFill(Color.web("#f3efe6"));

        midline.setWidth(BAR_WIDTH);
        midline.setHeight(1.0);
        midline.setLayoutY(height / 2.0);
        midline.setFill(Color.web("#d49b38", 0.65));

        scoreLabel.setStyle("-fx-font-family: '" + AppTypography.MONO_FAMILY + "', monospace; -fx-font-size: 10px; -fx-font-weight: bold;");
        StackPane.setMargin(scoreLabel, new Insets(5, 0, 5, 0));

        getChildren().addAll(barLayer, scoreLabel);
        setStyle("-fx-border-color: rgba(243,239,230,0.14); -fx-border-width: 1;");

        physicsLoop = new AnimationTimer() {
            @Override
            public void handle(long now) {
                if (lastNanos == 0L) {
                    lastNanos = now;
                    return;
                }
                double dt = Math.min(0.05, (now - lastNanos) / 1_000_000_000.0);
                lastNanos = now;

                if (settings.isReducedMotion() || Math.abs(targetWhitePct - currentWhitePct) < 0.08) {
                    currentWhitePct = targetWhitePct;
                    applyBarHeight(currentWhitePct);
                    stop();
                    return;
                }
                double factor = 1.0 - Math.exp(-DAMPING_K * dt);
                currentWhitePct += (targetWhitePct - currentWhitePct) * factor;
                applyBarHeight(currentWhitePct);
            }
        };

        applyBarHeight(50.0);
    }

    public void updateEvaluation(int whiteCp, Integer whiteMateIn) {
        double nextTarget;
        String text;

        if (whiteMateIn != null) {
            nextTarget = whiteMateIn >= 0 ? 100.0 : 0.0;
            text = "M" + Math.abs(whiteMateIn);
        } else {
            nextTarget = AccuracyCalculator.winPercentFromCp(whiteCp);
            text = String.format(Locale.US, "%.1f", Math.abs(whiteCp) / 100.0);
        }

        this.targetWhitePct = nextTarget;
        scoreLabel.setText(text);
        if (nextTarget >= 50.0) {
            StackPane.setAlignment(scoreLabel, Pos.BOTTOM_CENTER);
            scoreLabel.setTextFill(Color.web("#12110f"));
        } else {
            StackPane.setAlignment(scoreLabel, Pos.TOP_CENTER);
            scoreLabel.setTextFill(Color.web("#f3efe6"));
        }

        if (settings.isReducedMotion()) {
            currentWhitePct = targetWhitePct;
            applyBarHeight(currentWhitePct);
        } else {
            lastNanos = 0L;
            physicsLoop.start();
        }
    }

    private void applyBarHeight(double pct) {
        double totalH = getPrefHeight();
        double whiteH = Math.clamp((pct / 100.0) * totalH, 4.0, totalH - 4.0);
        whiteRect.setHeight(whiteH);
        whiteRect.setLayoutY(totalH - whiteH);
    }
}
