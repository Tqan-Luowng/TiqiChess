package com.tiqi.tiqichess.engine;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Tự động dò tìm file thực thi Stockfish từ đường dẫn cấu hình của người dùng,
 * thư mục cài đặt của {@code TiqiChess.exe} ({@code jpackage.app-path} / vị trí JAR)
 * hoặc thư mục {@code engines/} của dự án (hỗ trợ cả trường hợp trùng đuôi {@code stockfish.exe.exe}).
 */
public final class StockfishLocator {
    private static final List<String> CANDIDATE_NAMES = List.of(
            "stockfish.exe",
            "stockfish.exe.exe",
            "stockfish"
    );

    private StockfishLocator() {
    }

    public static Optional<Path> resolve(String configuredPath) {
        if (configuredPath != null && !configuredPath.isBlank()) {
            try {
                Path direct = Path.of(configuredPath.trim());
                if (Files.isRegularFile(direct)) {
                    return Optional.of(direct.toAbsolutePath().normalize());
                }
            } catch (Exception ignored) {
            }
        }

        for (Path base : candidateBaseDirs()) {
            Path enginesDir = base.resolve("engines");
            for (String name : CANDIDATE_NAMES) {
                Path candidate = enginesDir.resolve(name);
                if (Files.isRegularFile(candidate)) {
                    return Optional.of(candidate.toAbsolutePath().normalize());
                }
            }
        }
        return Optional.empty();
    }

    static List<Path> candidateBaseDirs() {
        Set<Path> dirs = new LinkedHashSet<>();

        // 1. Thư mục chứa file TiqiChess.exe khi đóng gói bằng jpackage
        String appPath = System.getProperty("jpackage.app-path");
        if (appPath != null && !appPath.isBlank()) {
            try {
                Path exeDir = Path.of(appPath).toAbsolutePath().normalize().getParent();
                if (exeDir != null) {
                    dirs.add(exeDir);
                }
            } catch (Exception ignored) {
            }
        }

        // 2. Thư mục chứa JAR (ví dụ TiqiChess/app/Chess.jar -> kiểm tra cả app/ và TiqiChess/)
        try {
            URI uri = StockfishLocator.class.getProtectionDomain().getCodeSource().getLocation().toURI();
            Path codePath = Path.of(uri).toAbsolutePath().normalize();
            Path codeDir = Files.isRegularFile(codePath) ? codePath.getParent() : codePath;
            if (codeDir != null) {
                dirs.add(codeDir);
                if (codeDir.getParent() != null) {
                    dirs.add(codeDir.getParent());
                }
            }
        } catch (Exception ignored) {
        }

        // 3. Thư mục làm việc hiện tại và thư mục cha (chạy từ IDE / Maven)
        Path cwd = Path.of("").toAbsolutePath().normalize();
        dirs.add(cwd);
        if (cwd.getParent() != null) {
            dirs.add(cwd.getParent());
        }

        return new ArrayList<>(dirs);
    }
}
