package com.tiqi.tiqichess.ui;

import javafx.scene.text.Font;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Nạp và quản lý bộ font nội bộ hỗ trợ trọn vẹn dấu tiếng Việt (stacked diacritics U+1EA0–U+1EF9)
 * trước khi nạp {@code app.css}, chấm dứt hoàn toàn lỗi vỡ/nhảy font hệ thống khi hiển thị tiếng Việt.
 *
 * <ul>
 *   <li><strong>Display Serif:</strong> {@code Source Serif 4} (Regular, Semibold, Bold) — tiêu đề biên bản & thương hiệu.</li>
 *   <li><strong>Body / UI Sans:</strong> {@code Be Vietnam Pro} (Regular, Medium, SemiBold, Bold, Italic) — thiết kế chuyên biệt cho tiếng Việt.</li>
 *   <li><strong>Notation Monospace:</strong> {@code JetBrains Mono} (Regular, Medium, Bold) — ký hiệu nước đi SAN, tọa độ, ELO & EvalBar.</li>
 * </ul>
 */
public final class AppTypography {
    public static final String DISPLAY_FAMILY = "Source Serif 4";
    public static final String DISPLAY_SEMIBOLD_FAMILY = "Source Serif 4 Semibold";
    public static final String BODY_FAMILY = "Be Vietnam Pro";
    public static final String BODY_MEDIUM_FAMILY = "Be Vietnam Pro Medium";
    public static final String BODY_SEMIBOLD_FAMILY = "Be Vietnam Pro SemiBold";
    public static final String MONO_FAMILY = "JetBrains Mono";
    public static final String MONO_MEDIUM_FAMILY = "JetBrains Mono Medium";

    public static final List<String> BUNDLED_FONT_RESOURCES = List.of(
            "/com/tiqi/tiqichess/fonts/BeVietnamPro-Regular.ttf",
            "/com/tiqi/tiqichess/fonts/BeVietnamPro-Medium.ttf",
            "/com/tiqi/tiqichess/fonts/BeVietnamPro-SemiBold.ttf",
            "/com/tiqi/tiqichess/fonts/BeVietnamPro-Bold.ttf",
            "/com/tiqi/tiqichess/fonts/BeVietnamPro-Italic.ttf",
            "/com/tiqi/tiqichess/fonts/SourceSerif4-Regular.ttf",
            "/com/tiqi/tiqichess/fonts/SourceSerif4-Semibold.ttf",
            "/com/tiqi/tiqichess/fonts/SourceSerif4-Bold.ttf",
            "/com/tiqi/tiqichess/fonts/JetBrainsMono-Regular.ttf",
            "/com/tiqi/tiqichess/fonts/JetBrainsMono-Medium.ttf",
            "/com/tiqi/tiqichess/fonts/JetBrainsMono-Bold.ttf"
    );

    private static final AtomicBoolean LOADED = new AtomicBoolean(false);
    private static volatile List<String> loadedFamilies = List.of();

    private AppTypography() {
    }

    /**
     * Nạp toàn bộ tệp {@code .ttf} nhúng sẵn vào runtime JavaFX.
     * An toàn khi gọi lặp lại nhiều lần (idempotent).
     *
     * @return danh sách tên family đã nạp thành công
     */
    public static List<String> loadBundledFonts() {
        if (!LOADED.compareAndSet(false, true)) {
            return loadedFamilies;
        }
        List<String> families = new ArrayList<>(BUNDLED_FONT_RESOURCES.size());
        for (String resourcePath : BUNDLED_FONT_RESOURCES) {
            try (InputStream in = AppTypography.class.getResourceAsStream(resourcePath)) {
                if (in == null) {
                    System.err.println("[AppTypography] Không tìm thấy tài nguyên font: " + resourcePath);
                    continue;
                }
                Font font = Font.loadFont(in, 14.0);
                if (font != null) {
                    families.add(font.getFamily());
                } else {
                    System.err.println("[AppTypography] JavaFX không thể nạp font: " + resourcePath);
                }
            } catch (Exception ex) {
                System.err.println("[AppTypography] Lỗi nạp font " + resourcePath + ": " + ex.getMessage());
            }
        }
        loadedFamilies = Collections.unmodifiableList(families);
        return loadedFamilies;
    }

    public static List<String> getLoadedFamilies() {
        return loadedFamilies;
    }
}
