package com.tiqi.tiqichess.engine;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Dò tìm bộ thực thi {@code lc0.exe} và file trọng số mạng thần kinh Maia ({@code .pb.gz} / {@code .onnx})
 * từ cấu hình người dùng hoặc thư mục {@code engines/lc0/}, đồng thời trích xuất mốc Elo từ tên file.
 */
public final class MaiaLocator {

    private static final Pattern ELO_IN_NAME = Pattern.compile("(?<!\\d)([6-9]00|1[0-9]00|2[0-6]00)(?!\\d)");
    private static final List<String> LC0_CANDIDATES = List.of("lc0.exe", "lc0.exe.exe", "lc0");

    public record ResolvedMaia(Path lc0Executable, Path weightsFile, int detectedElo) {
    }

    private MaiaLocator() {
    }

    public static int detectEloFromWeightsName(String pathOrFilename) {
        if (pathOrFilename == null || pathOrFilename.isBlank()) {
            return 1500;
        }
        String normalized = pathOrFilename.replace('\\', '/');
        int slash = normalized.lastIndexOf('/');
        String fileName = slash >= 0 ? normalized.substring(slash + 1) : normalized;
        Matcher m = ELO_IN_NAME.matcher(fileName);
        if (m.find()) {
            try {
                return Integer.parseInt(m.group(1));
            } catch (NumberFormatException ignored) {
            }
        }
        return 1500;
    }

    public static Optional<ResolvedMaia> resolve(String customLc0Path, String customWeightsPath) {
        Optional<Path> lc0Opt = resolveLc0Executable(customLc0Path);
        Optional<Path> weightsOpt = resolveWeightsFile(customWeightsPath, lc0Opt.orElse(null));
        if (lc0Opt.isEmpty() || weightsOpt.isEmpty()) {
            return Optional.empty();
        }
        Path weights = weightsOpt.get();
        int elo = detectEloFromWeightsName(weights.getFileName().toString());
        return Optional.of(new ResolvedMaia(lc0Opt.get(), weights, elo));
    }

    public static Optional<Path> resolveLc0Executable(String customLc0Path) {
        if (customLc0Path != null && !customLc0Path.isBlank()) {
            try {
                Path direct = Path.of(customLc0Path.trim());
                if (Files.isRegularFile(direct)) {
                    return Optional.of(direct.toAbsolutePath().normalize());
                }
            } catch (Exception ignored) {
            }
            return Optional.empty();
        }

        for (Path dir : candidateSearchDirs()) {
            for (String exe : LC0_CANDIDATES) {
                Path p = dir.resolve(exe);
                if (Files.isRegularFile(p)) {
                    return Optional.of(p.toAbsolutePath().normalize());
                }
            }
        }
        return Optional.empty();
    }

    public static Optional<Path> resolveWeightsFile(String customWeightsPath, Path resolvedLc0) {
        if (customWeightsPath != null && !customWeightsPath.isBlank()) {
            try {
                Path direct = Path.of(customWeightsPath.trim());
                if (Files.isRegularFile(direct)) {
                    return Optional.of(direct.toAbsolutePath().normalize());
                }
            } catch (Exception ignored) {
            }
            return Optional.empty();
        }

        List<Path> dirs = new ArrayList<>();
        if (resolvedLc0 != null && resolvedLc0.getParent() != null) {
            dirs.add(resolvedLc0.getParent());
        }
        dirs.addAll(candidateSearchDirs());

        for (Path dir : dirs) {
            if (!Files.isDirectory(dir)) {
                continue;
            }
            try (Stream<Path> stream = Files.list(dir)) {
                List<Path> files = stream.filter(Files::isRegularFile).toList();
                // Ưu tiên file có chữ "maia" và đuôi .pb.gz / .onnx
                for (Path f : files) {
                    String lower = f.getFileName().toString().toLowerCase(Locale.ROOT);
                    if (lower.contains("maia") && (lower.endsWith(".pb.gz") || lower.endsWith(".onnx"))) {
                        return Optional.of(f.toAbsolutePath().normalize());
                    }
                }
                for (Path f : files) {
                    String lower = f.getFileName().toString().toLowerCase(Locale.ROOT);
                    if (lower.endsWith(".pb.gz")) {
                        return Optional.of(f.toAbsolutePath().normalize());
                    }
                }
            } catch (IOException ignored) {
            }
        }
        return Optional.empty();
    }

    private static List<Path> candidateSearchDirs() {
        Path cwd = Path.of("").toAbsolutePath().normalize();
        List<Path> dirs = new ArrayList<>();
        dirs.add(cwd.resolve("engines").resolve("lc0"));
        dirs.add(cwd.resolve("engines"));
        if (cwd.getParent() != null) {
            dirs.add(cwd.getParent().resolve("engines").resolve("lc0"));
            dirs.add(cwd.getParent().resolve("engines"));
        }
        return dirs;
    }
}
