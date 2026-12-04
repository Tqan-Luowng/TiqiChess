package com.tiqi.tiqichess.ui;

import com.tiqi.tiqichess.analysis.MoveClassification;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.effect.DropShadow;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.SVGPath;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;

/**
 * Bộ biểu tượng huy hiệu phân loại nước đi chuẩn <strong>Chess.com</strong> (thuần vector JavaFX trên lưới 24×24):
 * <ul>
 *   <li>{@code Brilliant} (ngọc lam + {@code !!}), {@code Great} (xanh thép + {@code !}),
 *       {@code Best} (xanh lá + Ngôi sao), {@code Excellent} (xanh nõn + Ngón cái),
 *       {@code Good} (xanh rêu + Dấu tích), {@code Book} (nâu ấm + Cuốn sách mở),
 *       {@code Forced} (xám xanh + Mũi tên phải), {@code Inaccuracy} (vàng hổ phách + {@code ?!}),
 *       {@code Mistake} (cam + {@code ?}), {@code Miss} (đỏ san hô + Dấu {@code ✕}),
 *       {@code Blunder} (đỏ thẫm + {@code ??}).</li>
 *   <li>Tất cả node đều đặt {@code mouseTransparent = true} để không cản thao tác kéo-thả trên {@link BoardView}.</li>
 * </ul>
 */
public final class ChessComClassificationIcons {

    private ChessComClassificationIcons() {
    }

    /**
     * Tạo huy hiệu tròn nổi kiểu Chess.com gắn góc trên-phải ô cờ trên {@link BoardView}.
     */
    public static StackPane createBoardBadge(MoveClassification cls, double diameter) {
        return buildCircularBadge(cls, diameter, true);
    }

    /**
     * Tạo biểu tượng tròn kiểu Chess.com kích thước nhỏ gọn để gắn cạnh chữ trong bảng biên bản,
     * thanh nhận xét trực tiếp và tổng kết độ chính xác.
     */
    public static StackPane createInlineBadge(MoveClassification cls, double diameter) {
        return buildCircularBadge(cls, diameter, false);
    }

    public static String badgeFillHex(MoveClassification cls) {
        if (cls == null) {
            return "#8b949e";
        }
        return switch (cls) {
            case BRILLIANT -> "#26c2a3";
            case GREAT -> "#5c8bb0";
            case BEST -> "#81b64c";
            case EXCELLENT -> "#96bc4b";
            case GOOD -> "#95b776";
            case BOOK -> "#c5986b";
            case FORCED -> "#8c99a6";
            case INACCURACY -> "#f7c631";
            case MISTAKE -> "#e6912c";
            case MISS -> "#ff7769";
            case BLUNDER -> "#fa412d";
        };
    }

    private static String badgeRimHex(MoveClassification cls) {
        if (cls == null) {
            return "#596068";
        }
        return switch (cls) {
            case BRILLIANT -> "#158f78";
            case GREAT -> "#3d6687";
            case BEST -> "#5b8531";
            case EXCELLENT -> "#6e8e30";
            case GOOD -> "#6c8c50";
            case BOOK -> "#936c45";
            case FORCED -> "#626d78";
            case INACCURACY -> "#c69912";
            case MISTAKE -> "#b36916";
            case MISS -> "#cc4d41";
            case BLUNDER -> "#b82012";
        };
    }

    private static StackPane buildCircularBadge(MoveClassification cls, double diameter, boolean elevated) {
        double r = diameter / 2.0;
        Color fill = Color.web(badgeFillHex(cls));
        Color rim = Color.web(badgeRimHex(cls));

        // Đế tròn tạo độ dày kiểu huy hiệu Chess.com (vòng viền đáy tối nhẹ)
        Circle baseDisc = new Circle(r, fill);
        baseDisc.setStroke(rim);
        baseDisc.setStrokeWidth(Math.max(1.1, diameter * 0.065));

        if (elevated) {
            baseDisc.setEffect(new DropShadow(6.0, 0, 2.0, Color.rgb(0, 0, 0, 0.58)));
        }

        // Lớp glyph 24×24 màu trắng sắc nét căn giữa tuyệt đối
        Pane glyphPane = buildGlyph24(cls);
        double scale = (diameter * 0.78) / 24.0;
        Group scaledGlyph = new Group(glyphPane);
        scaledGlyph.setScaleX(scale);
        scaledGlyph.setScaleY(scale);

        StackPane badge = new StackPane(baseDisc, scaledGlyph);
        badge.setMinSize(diameter, diameter);
        badge.setPrefSize(diameter, diameter);
        badge.setMaxSize(diameter, diameter);
        badge.setMouseTransparent(true);
        return badge;
    }

    private static Pane buildGlyph24(MoveClassification cls) {
        Pane pane = new Pane();
        pane.setMinSize(24, 24);
        pane.setPrefSize(24, 24);
        pane.setMaxSize(24, 24);
        pane.setMouseTransparent(true);

        if (cls == null) {
            return pane;
        }

        Color fg = Color.WHITE;
        switch (cls) {
            case BRILLIANT -> {
                // Hai dấu chấm than đậm (!!)
                pane.getChildren().addAll(
                        filledPath("M7.3 4.2 H10.5 L10.0 14.0 H7.8 Z", fg),
                        new Circle(8.9, 17.9, 1.75, fg),
                        filledPath("M13.5 4.2 H16.7 L16.2 14.0 H14.0 Z", fg),
                        new Circle(15.1, 17.9, 1.75, fg)
                );
            }
            case GREAT -> {
                // Một dấu chấm than đậm (!)
                pane.getChildren().addAll(
                        filledPath("M10.1 4.0 H13.9 L13.3 14.2 H10.7 Z", fg),
                        new Circle(12.0, 18.2, 2.0, fg)
                );
            }
            case BEST -> {
                // Ngôi sao 5 cánh đặc chuẩn Chess.com
                pane.getChildren().add(
                        filledPath("M12 3.4 L14.65 8.78 L20.58 9.64 L16.29 13.82 L17.30 19.72 L12 16.93 L6.70 19.72 L7.71 13.82 L3.42 9.64 L9.35 8.78 Z", fg)
                );
            }
            case EXCELLENT -> {
                // Ngón cái (Thumbs Up) chuẩn Chess.com Excellent
                pane.getChildren().addAll(
                        filledPath("M4.8 11.2 H8.0 V19.0 H4.8 C4.5 19.0 4.3 18.8 4.3 18.5 V11.7 C4.3 11.4 4.5 11.2 4.8 11.2 Z", fg),
                        filledPath("M9.4 11.2 L12.3 5.3 C12.7 4.5 13.8 4.3 14.5 4.9 C15.0 5.4 15.1 6.1 14.9 6.8 L14.1 9.6 H18.0 C19.2 9.6 20.0 10.7 19.7 11.9 L18.5 16.8 C18.2 18.1 17.1 19.0 15.8 19.0 H9.4 Z", fg)
                );
            }
            case GOOD -> {
                // Dấu tích đậm chuẩn Chess.com Good
                pane.getChildren().add(
                        strokedPath("M5.8 12.6 L10.2 17.0 L18.4 7.4", fg, 3.1)
                );
            }
            case BOOK -> {
                // Cuốn sách mở chuẩn Chess.com Book
                pane.getChildren().add(
                        filledPath(
                                "M11.2 7.0 C9.2 5.9 6.5 5.8 4.2 6.7 V17.6 C6.5 16.7 9.2 16.8 11.2 17.9 V7.0 Z "
                                        + "M12.8 7.0 C14.8 5.9 17.5 5.8 19.8 6.7 V17.6 C17.5 16.7 14.8 16.8 12.8 17.9 V7.0 Z",
                                fg
                        )
                );
            }
            case FORCED -> {
                // Mũi tên phải chuẩn Chess.com Forced
                pane.getChildren().add(
                        strokedPath("M5.2 12.0 H18.0 M13.0 6.8 L18.4 12.0 L13.0 17.2", fg, 2.8)
                );
            }
            case INACCURACY -> {
                // Tổ hợp ?! chuẩn Chess.com Inaccuracy
                pane.getChildren().addAll(
                        strokedPath("M5.5 8.8 C5.5 6.8 6.9 5.5 8.8 5.5 C10.6 5.5 11.9 6.7 11.9 8.3 C11.9 9.7 11.0 10.5 9.9 11.2 C9.1 11.7 8.8 12.3 8.8 13.6", fg, 2.45),
                        new Circle(8.8, 17.8, 1.5, fg),
                        filledPath("M14.7 4.6 H17.7 L17.2 13.8 H15.2 Z", fg),
                        new Circle(16.2, 17.8, 1.55, fg)
                );
            }
            case MISTAKE -> {
                // Dấu hỏi đậm (?) chuẩn Chess.com Mistake
                pane.getChildren().addAll(
                        strokedPath("M8.2 9.0 C8.2 6.5 9.9 4.9 12.1 4.9 C14.4 4.9 16.0 6.4 16.0 8.5 C16.0 10.2 14.9 11.2 13.4 12.1 C12.4 12.7 12.0 13.4 12.0 14.7", fg, 2.95),
                        new Circle(12.0, 18.6, 1.85, fg)
                );
            }
            case MISS -> {
                // Dấu chéo đậm (✕) chuẩn Chess.com Miss
                pane.getChildren().add(
                        strokedPath("M7.0 7.0 L17.0 17.0 M17.0 7.0 L7.0 17.0", fg, 3.2)
                );
            }
            case BLUNDER -> {
                // Hai dấu hỏi đậm (??) chuẩn Chess.com Blunder
                pane.getChildren().addAll(
                        strokedPath("M4.6 8.8 C4.6 6.8 6.0 5.5 7.8 5.5 C9.6 5.5 10.8 6.7 10.8 8.3 C10.8 9.6 10.0 10.4 8.9 11.1 C8.1 11.6 7.8 12.2 7.8 13.6", fg, 2.45),
                        new Circle(7.8, 17.8, 1.5, fg),
                        strokedPath("M13.2 8.8 C13.2 6.8 14.6 5.5 16.4 5.5 C18.2 5.5 19.4 6.7 19.4 8.3 C19.4 9.6 18.6 10.4 17.5 11.1 C16.7 11.6 16.4 12.2 16.4 13.6", fg, 2.45),
                        new Circle(16.4, 17.8, 1.5, fg)
                );
            }
        }
        return pane;
    }

    private static SVGPath filledPath(String data, Color fill) {
        SVGPath svg = new SVGPath();
        svg.setContent(data);
        svg.setFill(fill);
        svg.setStroke(Color.TRANSPARENT);
        svg.setMouseTransparent(true);
        return svg;
    }

    private static SVGPath strokedPath(String data, Color stroke, double width) {
        SVGPath svg = new SVGPath();
        svg.setContent(data);
        svg.setFill(Color.TRANSPARENT);
        svg.setStroke(stroke);
        svg.setStrokeWidth(width);
        svg.setStrokeLineCap(StrokeLineCap.ROUND);
        svg.setStrokeLineJoin(StrokeLineJoin.ROUND);
        svg.setMouseTransparent(true);
        return svg;
    }
}
