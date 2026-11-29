package com.tiqi.tiqichess.app;

import com.tiqi.tiqichess.coach.GeminiModelOption;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Lưu trữ cấu hình cá nhân của người dùng tại {@code ~/.tiqichess/settings.properties}
 * (đường dẫn Stockfish, Gemini API Key & Model, bộ quân sprite, màu bàn cờ, âm thanh, cờ thử nghiệm 2 người chơi).
 */
public final class AppSettings {
    private static final Path SETTINGS_FILE = Path.of(
            System.getProperty("user.home"), ".tiqichess", "settings.properties"
    );

    private String stockfishPath = "";
    private String maiaLc0Path = "";
    private String maiaWeightsPath = "";
    private String geminiApiKey = "";
    private String geminiModel = GeminiModelOption.GEMINI_4_HYDROGEN.id();
    private String spriteSetId = "chess";
    private String boardThemeId = "WOOD";
    private boolean soundEnabled = true;
    private boolean reducedMotion = false;
    private boolean devTwoPlayerEnabled = false;
    private int lastPlayerId = 1;

    public static AppSettings load() {
        AppSettings s = new AppSettings();
        if (!Files.isRegularFile(SETTINGS_FILE)) {
            return s;
        }
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(SETTINGS_FILE)) {
            p.load(in);
            s.stockfishPath = p.getProperty("stockfish.path", "");
            s.setMaiaLc0Path(p.getProperty("maia.lc0Path", ""));
            s.setMaiaWeightsPath(p.getProperty("maia.weightsPath", ""));
            s.setGeminiApiKey(p.getProperty("gemini.apiKey", ""));
            s.setGeminiModel(p.getProperty("gemini.model", GeminiModelOption.GEMINI_4_HYDROGEN.id()));
            s.spriteSetId = p.getProperty("ui.spriteSet", "chess");
            s.boardThemeId = p.getProperty("ui.boardTheme", "WOOD");
            s.soundEnabled = Boolean.parseBoolean(p.getProperty("audio.enabled", "true"));
            s.reducedMotion = Boolean.parseBoolean(p.getProperty("ui.reducedMotion", "false"));
            s.devTwoPlayerEnabled = Boolean.parseBoolean(p.getProperty("dev.twoPlayer", "false"));
            s.lastPlayerId = Integer.parseInt(p.getProperty("profile.lastPlayerId", "1"));
        } catch (Exception ignored) {
        }
        return s;
    }

    public void save() {
        Properties p = new Properties();
        p.setProperty("stockfish.path", stockfishPath != null ? stockfishPath : "");
        p.setProperty("maia.lc0Path", maiaLc0Path != null ? maiaLc0Path : "");
        p.setProperty("maia.weightsPath", maiaWeightsPath != null ? maiaWeightsPath : "");
        p.setProperty("gemini.apiKey", geminiApiKey != null ? geminiApiKey : "");
        p.setProperty("gemini.model", GeminiModelOption.normalizeId(geminiModel));
        p.setProperty("ui.spriteSet", spriteSetId != null ? spriteSetId : "chess");
        p.setProperty("ui.boardTheme", boardThemeId != null ? boardThemeId : "WOOD");
        p.setProperty("audio.enabled", Boolean.toString(soundEnabled));
        p.setProperty("ui.reducedMotion", Boolean.toString(reducedMotion));
        p.setProperty("dev.twoPlayer", Boolean.toString(devTwoPlayerEnabled));
        p.setProperty("profile.lastPlayerId", Integer.toString(lastPlayerId));

        try {
            Files.createDirectories(SETTINGS_FILE.getParent());
            try (OutputStream out = Files.newOutputStream(SETTINGS_FILE)) {
                p.store(out, "TiqiChess User Settings");
            }
        } catch (IOException ignored) {
        }
    }

    public String getStockfishPath() {
        return stockfishPath;
    }

    public void setStockfishPath(String stockfishPath) {
        this.stockfishPath = stockfishPath != null ? stockfishPath.trim() : "";
    }

    public String getMaiaLc0Path() {
        return maiaLc0Path;
    }

    public void setMaiaLc0Path(String maiaLc0Path) {
        this.maiaLc0Path = maiaLc0Path != null ? maiaLc0Path.trim() : "";
    }

    public String getMaiaWeightsPath() {
        return maiaWeightsPath;
    }

    public void setMaiaWeightsPath(String maiaWeightsPath) {
        this.maiaWeightsPath = maiaWeightsPath != null ? maiaWeightsPath.trim() : "";
    }

    /**
     * Đồng bộ bản nháp đường dẫn Lc0 & trọng số Maia nếu người dùng sửa trong Options rồi bấm Quay lại / Esc.
     */
    public boolean applyMaiaDraftIfChanged(String lc0Draft, String weightsDraft) {
        String normLc0 = lc0Draft != null ? lc0Draft.trim() : "";
        String normWeights = weightsDraft != null ? weightsDraft.trim() : "";
        boolean changed = !normLc0.equals(this.maiaLc0Path) || !normWeights.equals(this.maiaWeightsPath);
        if (changed) {
            this.maiaLc0Path = normLc0;
            this.maiaWeightsPath = normWeights;
        }
        return changed;
    }

    public String getGeminiApiKey() {
        return geminiApiKey;
    }

    public void setGeminiApiKey(String geminiApiKey) {
        this.geminiApiKey = geminiApiKey != null ? geminiApiKey.trim() : "";
    }

    public boolean hasGeminiApiKey() {
        return geminiApiKey != null && !geminiApiKey.isBlank();
    }

    public String getGeminiModel() {
        return GeminiModelOption.normalizeId(geminiModel);
    }

    public void setGeminiModel(String geminiModel) {
        this.geminiModel = GeminiModelOption.normalizeId(geminiModel);
    }

    /**
     * Đồng bộ bản nháp API Key / Model từ giao diện cài đặt nếu người dùng vừa sửa mà bấm Quay lại / Esc.
     * Trả về {@code true} nếu có giá trị thực sự thay đổi.
     */
    public boolean applyGeminiDraftIfChanged(String draftKey, String draftModelId) {
        String normKey = draftKey != null ? draftKey.trim() : "";
        String normModel = GeminiModelOption.normalizeId(draftModelId);
        boolean changed = !normKey.equals(this.geminiApiKey) || !normModel.equals(getGeminiModel());
        if (changed) {
            this.geminiApiKey = normKey;
            this.geminiModel = normModel;
        }
        return changed;
    }

    public String getSpriteSetId() {
        return spriteSetId;
    }

    public void setSpriteSetId(String spriteSetId) {
        this.spriteSetId = spriteSetId;
    }

    public String getBoardThemeId() {
        return boardThemeId;
    }

    public void setBoardThemeId(String boardThemeId) {
        this.boardThemeId = boardThemeId;
    }

    public boolean isSoundEnabled() {
        return soundEnabled;
    }

    public void setSoundEnabled(boolean soundEnabled) {
        this.soundEnabled = soundEnabled;
    }

    public boolean isReducedMotion() {
        return reducedMotion;
    }

    public void setReducedMotion(boolean reducedMotion) {
        this.reducedMotion = reducedMotion;
    }

    public boolean isDevTwoPlayerEnabled() {
        return devTwoPlayerEnabled;
    }

    public void setDevTwoPlayerEnabled(boolean devTwoPlayerEnabled) {
        this.devTwoPlayerEnabled = devTwoPlayerEnabled;
    }

    public int getLastPlayerId() {
        return lastPlayerId;
    }

    public void setLastPlayerId(int lastPlayerId) {
        this.lastPlayerId = lastPlayerId;
    }
}
