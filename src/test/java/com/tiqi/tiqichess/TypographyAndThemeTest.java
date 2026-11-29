package com.tiqi.tiqichess;

import com.tiqi.tiqichess.ui.AppTypography;
import org.junit.jupiter.api.Test;

import java.awt.Font;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Xác minh toàn bộ font nhúng hỗ trợ đầy đủ tiếng Việt (dấu ghép U+1EA0–U+1EF9)
 * và không còn tàn dư font Georgia/Consolas gây vỡ dấu trong CSS hay mã UI.
 */
class TypographyAndThemeTest {

    private static final String VIETNAMESE_PANGRAM =
            "Đấu trường TiqiChess — Chiến lược, Khai cuộc & Bẫy chiến thuật! "
                    + "ĂÂĐÊÔƠƯăâđêôơư ảạằắẳẵặầấẩẫậềếểễệồốổỗộờớởỡợừứửữựỳýỷỹỵ "
                    + "0123456789 O-O-O Nf3+ Qxe7#";

    @Test
    void allBundledFontsExistLoadIntoJavaFxAndCoverFullVietnameseDiacritics() throws Exception {
        List<String> loaded = AppTypography.loadBundledFonts();
        assertEquals(AppTypography.BUNDLED_FONT_RESOURCES.size(), loaded.size(),
                "Mọi tệp TTF nhúng phải nạp thành công vào JavaFX Font");
        assertTrue(loaded.contains(AppTypography.BODY_FAMILY), "Thiếu family Be Vietnam Pro");
        assertTrue(loaded.contains(AppTypography.DISPLAY_FAMILY), "Thiếu family Source Serif 4");
        assertTrue(loaded.contains(AppTypography.MONO_FAMILY), "Thiếu family JetBrains Mono");

        for (String resourcePath : AppTypography.BUNDLED_FONT_RESOURCES) {
            try (InputStream in = AppTypography.class.getResourceAsStream(resourcePath)) {
                assertNotNull(in, "Không tìm thấy font resource: " + resourcePath);
                Font awtFont = Font.createFont(Font.TRUETYPE_FONT, in);
                int missingIdx = awtFont.canDisplayUpTo(VIETNAMESE_PANGRAM);
                assertEquals(-1, missingIdx,
                        () -> "Font " + resourcePath + " thiếu ký tự tiếng Việt tại vị trí " + missingIdx
                                + " ('" + VIETNAMESE_PANGRAM.charAt(missingIdx) + "')");
            }
        }
    }

    @Test
    void stylesheetAndUiSourcesContainNoGeorgiaOrLegacyColdNavyOverrides() throws Exception {
        Path cssPath = Path.of("src/main/resources/com/tiqi/tiqichess/styles/app.css");
        String css = Files.readString(cssPath, StandardCharsets.UTF_8);
        assertFalse(css.contains("Georgia"), "app.css không được còn tham chiếu Georgia (vỡ dấu tiếng Việt)");
        assertFalse(css.contains("Consolas"), "app.css nên dùng JetBrains Mono thay vì Consolas");
        assertTrue(css.contains("Be Vietnam Pro"), "app.css phải khai báo Be Vietnam Pro làm font UI chính");
        assertTrue(css.contains("Source Serif 4"), "app.css phải khai báo Source Serif 4 làm font Display");
        assertTrue(css.contains("JetBrains Mono"), "app.css phải khai báo JetBrains Mono cho ký hiệu cờ");

        Path uiDir = Path.of("src/main/java/com/tiqi/tiqichess/ui");
        try (Stream<Path> files = Files.list(uiDir)) {
            for (Path javaFile : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                String src = Files.readString(javaFile, StandardCharsets.UTF_8);
                assertFalse(src.contains("Georgia"),
                        "Tệp UI " + javaFile.getFileName() + " vẫn còn hardcode Georgia");
                assertFalse(src.contains("Consolas"),
                        "Tệp UI " + javaFile.getFileName() + " vẫn còn hardcode Consolas");
            }
        }
    }
}
