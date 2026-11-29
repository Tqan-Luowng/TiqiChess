package com.tiqi.tiqichess.ui;

import javafx.geometry.Insets;

/**
 * Hệ thống hằng số khoảng cách & nhịp lưới thống nhất toàn ứng dụng
 * (tuân thủ nguyên tắc nhất quán gutter của {@code ui-ux-pro-max} và {@code design-taste-frontend}).
 */
public final class UiMetrics {
    public static final double GAP_XS = 6.0;
    public static final double GAP_SM = 8.0;
    public static final double GAP_MD = 12.0;
    public static final double GAP_LG = 16.0;
    public static final double GAP_XL = 24.0;

    public static final Insets PAD_PAGE = new Insets(20, 28, 20, 28);
    public static final Insets PAD_PANEL = new Insets(16);
    public static final Insets PAD_HUD = new Insets(10, 24, 10, 24);

    private UiMetrics() {
    }
}
