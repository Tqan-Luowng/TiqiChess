package com.tiqi.tiqichess.engine;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Tự động dò tìm file thực thi Stockfish từ đường dẫn cấu hình của người dùng
 * hoặc trong thư mục {@code engines/} của dự án (hỗ trợ cả trường hợp bị trùng đuôi {@code stockfish.exe.exe}).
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
            Path direct = Path.of(configuredPath.trim());
            if (Files.isRegularFile(direct)) {
                return Optional.of(direct.toAbsolutePath().normalize());
            }
        }

        Path cwd = Path.of("").toAbsolutePath().normalize();
        List<Path> baseDirs = new ArrayList<>();
        baseDirs.add(cwd);
        if (cwd.getParent() != null) {
            baseDirs.add(cwd.getParent());
        }

        for (Path base : baseDirs) {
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
}
