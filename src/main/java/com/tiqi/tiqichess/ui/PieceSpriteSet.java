package com.tiqi.tiqichess.ui;

import com.tiqi.tiqichess.core.Color;
import com.tiqi.tiqichess.core.Piece;
import com.tiqi.tiqichess.core.PieceType;
import javafx.scene.image.Image;
import javafx.scene.image.PixelReader;
import javafx.scene.image.PixelWriter;
import javafx.scene.image.WritableImage;

import java.io.InputStream;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Quản lý và nạp hình ảnh quân cờ từ gói tài nguyên Pixel Art Chess (Devil's Work.shop, CC BY 4.0).
 * Sử dụng thuật toán phóng đại Nearest-Neighbor x4 để giữ các cạnh pixel sắc nét tuyệt đối trên màn hình lớn.
 */
public final class PieceSpriteSet {
    private static final String BASE_PATH = "/com/tiqi/tiqichess/pieces/Pixel_Art_Chess_DevilsWorkshop_V04/";
    private static final int PIXEL_UPSCALE = 4;

    public record ThemeOption(String id, String displayName) {
        @Override
        public String toString() {
            return displayName;
        }
    }

    public static final List<ThemeOption> AVAILABLE_SETS = List.of(
            new ThemeOption("chess", "Pixel Art – Cổ Điển"),
            new ThemeOption("chess_green", "Pixel Art – Ngọc Lục Bảo"),
            new ThemeOption("chess_pink", "Pixel Art – Hồng Sakura")
    );

    private final String setId;
    private final Map<Piece, Image> images = new EnumMap<>(Piece.class);

    public PieceSpriteSet(String setId) {
        String validFolder = AVAILABLE_SETS.stream()
                .map(ThemeOption::id)
                .filter(id -> id.equalsIgnoreCase(setId))
                .findFirst()
                .orElse("chess");
        this.setId = validFolder;
        loadAll(validFolder);
    }

    private void loadAll(String folder) {
        for (Piece piece : Piece.values()) {
            String colorPrefix = piece.getColor() == Color.WHITE ? "white_" : "black_";
            String typeName = switch (piece.getType()) {
                case PAWN -> "pawn";
                case KNIGHT -> "knight";
                case BISHOP -> "bishop";
                case ROOK -> "rook";
                case QUEEN -> "queen";
                case KING -> "king";
            };
            String resourcePath = BASE_PATH + folder + "/" + colorPrefix + typeName + ".png";
            try (InputStream in = PieceSpriteSet.class.getResourceAsStream(resourcePath)) {
                if (in != null) {
                    Image raw = new Image(in);
                    images.put(piece, upscaleNearestNeighbor(raw, PIXEL_UPSCALE));
                }
            } catch (Exception ignored) {
            }
        }
    }

    public String getSetId() {
        return setId;
    }

    public Image getImage(Piece piece) {
        return images.get(piece);
    }

    public Image getImage(Color color, PieceType type) {
        return images.get(Piece.of(color, type));
    }

    /**
     * Phóng đại ảnh pixel-art theo bội số nguyên bằng Nearest-Neighbor (không làm nhòe biên).
     */
    private static Image upscaleNearestNeighbor(Image src, int scale) {
        int w = (int) src.getWidth();
        int h = (int) src.getHeight();
        PixelReader reader = src.getPixelReader();
        if (w <= 0 || h <= 0 || reader == null) {
            return src;
        }
        WritableImage dst = new WritableImage(w * scale, h * scale);
        PixelWriter writer = dst.getPixelWriter();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int argb = reader.getArgb(x, y);
                int baseX = x * scale;
                int baseY = y * scale;
                for (int dy = 0; dy < scale; dy++) {
                    for (int dx = 0; dx < scale; dx++) {
                        writer.setArgb(baseX + dx, baseY + dy, argb);
                    }
                }
            }
        }
        return dst;
    }
}
