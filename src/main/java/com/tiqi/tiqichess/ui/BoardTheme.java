package com.tiqi.tiqichess.ui;

import javafx.scene.paint.Color;

/**
 * Các bảng màu bàn cờ có thể chuyển đổi trong mục Cài đặt.
 */
public enum BoardTheme {
    WOOD("WOOD", "Gỗ Cổ Điển", "#eed6b0", "#b58863"),
    EMERALD("EMERALD", "Xanh Giải Đấu", "#eeeed2", "#769656"),
    SAKURA("SAKURA", "Hồng Anh Đào", "#fce7f0", "#c47499"),
    SLATE("SLATE", "Xám Đá Đêm", "#dce2e8", "#65798c");

    private final String id;
    private final String displayName;
    private final Color lightSquare;
    private final Color darkSquare;

    BoardTheme(String id, String displayName, String lightHex, String darkHex) {
        this.id = id;
        this.displayName = displayName;
        this.lightSquare = Color.web(lightHex);
        this.darkSquare = Color.web(darkHex);
    }

    public String getId() {
        return id;
    }

    public String getDisplayName() {
        return displayName;
    }

    public Color getLightSquare() {
        return lightSquare;
    }

    public Color getDarkSquare() {
        return darkSquare;
    }

    public static BoardTheme fromId(String id) {
        if (id != null) {
            for (BoardTheme t : values()) {
                if (t.id.equalsIgnoreCase(id.trim())) {
                    return t;
                }
            }
        }
        return WOOD;
    }

    @Override
    public String toString() {
        return displayName;
    }
}
