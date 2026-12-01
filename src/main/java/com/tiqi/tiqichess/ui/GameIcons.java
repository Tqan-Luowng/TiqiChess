package com.tiqi.tiqichess.ui;

import javafx.scene.Node;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.SVGPath;

/**
 * Thư viện biểu tượng vector SVG thuần JavaFX ({@link SVGPath}, lưới 24×24 kiểu Lucide)
 * thay thế hoàn toàn emoji trong toàn bộ UI chrome theo chuẩn {@code ui-ux-pro-max} & {@code design-taste-frontend}.
 */
public final class GameIcons {

    public enum Name {
        PLAY("M6 4l14 8-14 8V4z", true),
        SWORDS("M14.5 17.5L3 6V3h3l11.5 11.5M13 19l6-6M16 16l4 4M19 21l2-2M14.5 6.5L18 3h3v3l-3.5 3.5M5 14l4 4M7 17l-3 3M3 19l2 2", false),
        CROWN("M3 18h18v2H3v-2zm0-2l2-9 5 4 2-6 2 6 5-4 2 9H3z", true),
        SEARCH("M11 4a7 7 0 1 0 0 14 7 7 0 0 0 0-14zm10 17l-4.35-4.35", false),
        HISTORY("M3 12a9 9 0 1 0 3-6.7L3 8m0-5v5h5m4-1v5l3 2", false),
        CHART("M4 20V10m6 10V4m6 16v-7m6 7H2", false),
        SETTINGS("M12 8.5a3.5 3.5 0 1 0 0 7 3.5 3.5 0 0 0 0-7zm8.94 2.5l-1.6-.4a6.9 6.9 0 0 0-.7-1.68l.84-1.42-1.84-1.84-1.42.84a6.9 6.9 0 0 0-1.68-.7l-.4-1.6h-2.6l-.4 1.6a6.9 6.9 0 0 0-1.68.7l-1.42-.84-1.84 1.84.84 1.42a6.9 6.9 0 0 0-.7 1.68l-1.6.4v2.6l1.6.4c.16.59.4 1.15.7 1.68l-.84 1.42 1.84 1.84 1.42-.84c.53.3 1.09.54 1.68.7l.4 1.6h2.6l.4-1.6c.59-.16 1.15-.4 1.68-.7l1.42.84 1.84-1.84-.84-1.42c.3-.53.54-1.09.7-1.68l1.6-.4v-2.6z", false),
        POWER("M12 2v10m6.36-6.64a9 9 0 1 1-12.73 0", false),
        ARROW_LEFT("M19 12H5m6 7l-7-7 7-7", false),
        HOME("M3 10.5L12 3l9 7.5V20a1 1 0 0 1-1 1h-5v-6H9v6H4a1 1 0 0 1-1-1v-9.5z", false),
        USER("M20 21v-2a4 4 0 0 0-4-4H8a4 4 0 0 0-4 4v2M12 3a4 4 0 1 0 0 8 4 4 0 0 0 0-8z", false),
        CPU("M7 7h10v10H7V7zm3 3h4v4h-4v-4zM9 2v3m6-3v3M9 19v3m6-3v3M2 9h3m-3 6h3M19 9h3m-3 6h3", false),
        DATABASE("M12 3C7.58 3 4 4.34 4 6v12c0 1.66 3.58 3 8 3s8-1.34 8-3V6c0-1.66-3.58-3-8-3zm0 6c-4.42 0-8-1.34-8-3m16 6c0 1.66-3.58 3-8 3s-8-1.34-8-3", false),
        VOLUME_ON("M11 5L6 9H2v6h4l5 4V5zm4.54 3.46a5 5 0 0 1 0 7.07m2.83-9.9a9 9 0 0 1 0 12.73", false),
        VOLUME_OFF("M11 5L6 9H2v6h4l5 4V5zm11 4l-6 6m0-6l6 6", false),
        FLIP("M7 16V4m0 0L3 8m4-4l4 4m6 0v12m0 0l4-4m-4 4l-4-4", false),
        UNDO("M9 14L4 9l5-5M4 9h10.5a5.5 5.5 0 0 1 0 11H11", false),
        REDO("M15 14l5-5-5-5M20 9H9.5a5.5 5.5 0 0 0 0 11H13", false),
        FLAG("M5 3v18M5 4h11l-2 4 2 4H5", false),
        HANDSHAKE("M4 12l4-4 4 4 4-4 4 4m-12 4l4 4 4-4", false),
        REFRESH("M21 12a9 9 0 1 1-2.64-6.36L21 8m0-5v5h-5", false),
        COPY("M9 9h11v11H9V9zM5 15H4a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1h10a1 1 0 0 1 1 1v1", false),
        SKIP_BACK("M19 20L9 12l10-8v16zM5 19V5", false),
        CHEVRON_LEFT("M15 18l-6-6 6-6", false),
        CHEVRON_RIGHT("M9 18l6-6-6-6", false),
        SKIP_FORWARD("M5 4l10 8-10 8V4zm14 1v14", false),
        USERS("M17 21v-2a4 4 0 0 0-4-4H5a4 4 0 0 0-4 4v2M9 3a4 4 0 1 0 0 8 4 4 0 0 0 0-8zm14 18v-2a4 4 0 0 0-3-3.87M16 3.13a4 4 0 0 1 0 7.75", false),
        SHUFFLE("M16 3h5v5M4 20L21 3M21 16v5h-5M15 15l6 6M4 4l5 5", false),
        BOLT("M13 2L4 14h7l-1 8 9-12h-7l1-8z", true),
        SPARKLES("M12 2l2.1 5.9L20 10l-5.9 2.1L12 18l-2.1-5.9L4 10l5.9-2.1L12 2zm7 13l.9 2.1L22 18l-2.1.9L19 21l-.9-2.1L16 18l2.1-.9L19 15zM5 16l.7 1.8L7.5 18.5l-1.8.7L5 21l-.7-1.8L2.5 18.5l1.8-.7L5 16z", true),
        EYE("M2 12s3.8-7 10-7 10 7 10 7-3.8 7-10 7-10-7-10-7zm10 3a3 3 0 1 0 0-6 3 3 0 0 0 0 6z", false),
        EYE_OFF("M17.94 17.94A10.1 10.1 0 0 1 12 19c-6.2 0-10-7-10-7a18.4 18.4 0 0 1 5.06-5.94M9.9 4.24A9.8 9.8 0 0 1 12 4c6.2 0 10 8 10 8a18.5 18.5 0 0 1-2.16 3.19m-6.72-1.07a3 3 0 1 1-4.24-4.24M2 2l20 20", false),
        KEY("M21 2l-2 2m-7.61 7.61a5.5 5.5 0 1 1-7.78 7.78 5.5 5.5 0 0 1 7.78-7.78zm0 0L15.5 7.5m0 0l3 3L22 7l-3-3m-3.5 3.5L19 4", false),
        BOOK("M2 4h6a4 4 0 0 1 4 4v12a3 3 0 0 0-3-3H2V4zm20 0h-6a4 4 0 0 0-4 4v12a3 3 0 0 1 3-3h7V4z", false),
        COMPASS("M12 2a10 10 0 1 0 0 20 10 10 0 0 0 0-20zm4.24 5.76l-2.12 6.36-6.36 2.12 2.12-6.36 6.36-2.12z", false),
        CHECK("M20 6L9 17l-5-5", false),
        ALERT("M12 9v4m0 4h.01M10.29 3.86L1.82 18a2 2 0 0 0 1.71 3h16.94a2 2 0 0 0 1.71-3L13.71 3.86a2 2 0 0 0-3.42 0z", false),
        BRANCH("M6 3v12M18 9a3 3 0 1 0 0-6 3 3 0 0 0 0 6zM6 21a3 3 0 1 0 0-6 3 3 0 0 0 0 6zm12-12a9 9 0 0 1-9 9", false),
        STOP("M6 6h12v12H6z", true);

        final String pathData;
        final boolean filled;

        Name(String pathData, boolean filled) {
            this.pathData = pathData;
            this.filled = filled;
        }
    }

    private GameIcons() {
    }

    public static Node of(Name name, double size, String hexColor) {
        SVGPath svg = new SVGPath();
        svg.setContent(name.pathData);
        Color color = Color.web(hexColor);
        if (name.filled) {
            svg.setFill(color);
            svg.setStroke(Color.TRANSPARENT);
        } else {
            svg.setFill(Color.TRANSPARENT);
            svg.setStroke(color);
            svg.setStrokeWidth(1.9);
            svg.setStrokeLineCap(javafx.scene.shape.StrokeLineCap.ROUND);
            svg.setStrokeLineJoin(javafx.scene.shape.StrokeLineJoin.ROUND);
        }
        double scale = size / 24.0;
        svg.setScaleX(scale);
        svg.setScaleY(scale);

        StackPane box = new StackPane(svg);
        box.setMinSize(size, size);
        box.setPrefSize(size, size);
        box.setMaxSize(size, size);
        box.setMouseTransparent(true);
        return box;
    }
}
