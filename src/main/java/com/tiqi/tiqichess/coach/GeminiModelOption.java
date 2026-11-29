package com.tiqi.tiqichess.coach;

import java.util.Locale;

/**
 * Danh mục các model Gemini hiện hành được hỗ trợ cho Gia sư Cờ vua AI (Interactions API v1).
 * Tự động nâng cấp mọi cấu hình model cũ đã ngừng hỗ trợ ({@code gemini-1.5-*}, {@code gemini-2.0-*}, {@code gemini-2.5-*})
 * lên {@link #GEMINI_4_HYDROGEN}.
 */
public enum GeminiModelOption {
    GEMINI_4_HYDROGEN("gemini-4-hydrogen", "Gemini 4 Hydrogen — Cân bằng & Nhanh (Khuyên dùng)"),
    GEMINI_3_5_FLASH_LITE("gemini-3.5-flash-lite", "Gemini 3.5 Flash-Lite — Phản hồi siêu tốc, tiết kiệm quota"),
    GEMINI_4_ARGON("gemini-4-argon", "Gemini 4 Argon — Phân tích chiến lược chuyên sâu");

    private final String id;
    private final String displayLabel;

    GeminiModelOption(String id, String displayLabel) {
        this.id = id;
        this.displayLabel = displayLabel;
    }

    public String id() {
        return id;
    }

    public String displayLabel() {
        return displayLabel;
    }

    public static String normalizeId(String rawId) {
        if (rawId == null || rawId.isBlank()) {
            return GEMINI_4_HYDROGEN.id;
        }
        String cleaned = rawId.trim().toLowerCase(Locale.ROOT);
        if (cleaned.startsWith("gemini-1.") || cleaned.startsWith("gemini-2.")) {
            return GEMINI_4_HYDROGEN.id;
        }
        for (GeminiModelOption opt : values()) {
            if (opt.id.equalsIgnoreCase(cleaned)) {
                return opt.id;
            }
        }
        return GEMINI_4_HYDROGEN.id;
    }

    public static GeminiModelOption fromId(String rawId) {
        String normalized = normalizeId(rawId);
        for (GeminiModelOption opt : values()) {
            if (opt.id.equalsIgnoreCase(normalized)) {
                return opt;
            }
        }
        return GEMINI_4_HYDROGEN;
    }

    @Override
    public String toString() {
        return displayLabel;
    }
}
