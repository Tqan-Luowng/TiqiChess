package com.tiqi.tiqichess.ui;

import com.tiqi.tiqichess.app.AppSettings;
import com.tiqi.tiqichess.app.GameService;
import com.tiqi.tiqichess.coach.GeminiModelOption;
import com.tiqi.tiqichess.core.Color;
import com.tiqi.tiqichess.core.PieceType;
import com.tiqi.tiqichess.data.PlayerProfile;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.image.ImageView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

import java.io.File;
import java.sql.SQLException;
import java.util.List;

/**
 * Màn hình Options (Cài đặt & Quản lý hồ sơ):
 * quản lý hồ sơ người chơi, đường dẫn Stockfish, cấu hình Gia sư AI (Gemini API Key & Model)
 * và tùy chọn giao diện / Reduced Motion.
 */
public final class SettingsScreen extends BorderPane {
    private final GameService gameService;
    private final AppSettings settings;
    private final Runnable onPreferencesChanged;
    private final Runnable onBack;

    private final ComboBox<PlayerProfile> profileCombo = new ComboBox<>();
    private final TextField newProfileField = new TextField();
    private final Label profileFeedbackLbl = new Label();

    private final TextField stockfishPathField = new TextField();
    private final Label stockfishStatusLbl = new Label();

    private final TextField maiaLc0PathField = new TextField();
    private final TextField maiaWeightsPathField = new TextField();
    private final Label maiaStatusLbl = new Label();

    private final PasswordField geminiKeyMaskedField = new PasswordField();
    private final TextField geminiKeyPlainField = new TextField();
    private final Button toggleKeyVisibleBtn = new Button("Hiện");
    private final ComboBox<GeminiModelOption> geminiModelCombo = new ComboBox<>();
    private final Button saveAndTestGeminiBtn = new Button("Lưu & Kiểm tra kết nối");
    private final Label geminiStatusLbl = new Label();
    private boolean showingPlainApiKey = false;

    private final ComboBox<PieceSpriteSet.ThemeOption> spriteCombo = new ComboBox<>();
    private final HBox spritePreviewBox = new HBox(UiMetrics.GAP_MD);
    private final ComboBox<BoardTheme> boardThemeCombo = new ComboBox<>();

    private final CheckBox soundCheck = new CheckBox("Bật hiệu ứng âm thanh khi đi quân, ăn quân và chiếu tướng");
    private final CheckBox reducedMotionCheck = new CheckBox("Giảm chuyển động (Reduced Motion — tắt hoạt ảnh nền, lướt quân và hiệu ứng stagger)");
    private final CheckBox devTwoPlayerCheck = new CheckBox("Hiện chế độ 'Thử luật 2 người cùng máy (Dev)' ở Home Screen (không lưu DB)");

    public SettingsScreen(
            GameService gameService,
            AppSettings settings,
            Runnable onPreferencesChanged,
            Runnable onBack
    ) {
        this.gameService = gameService;
        this.settings = settings;
        this.onPreferencesChanged = onPreferencesChanged;
        this.onBack = onBack;

        buildUi();
        refreshState();
    }

    private void buildUi() {
        Button backBtn = new Button("Quay lại");
        backBtn.getStyleClass().add("btn-secondary");
        backBtn.setGraphic(GameIcons.of(GameIcons.Name.ARROW_LEFT, 15, "#c8c0b2"));
        backBtn.setGraphicTextGap(6);
        TactileMotion.installButtonPhysics(backBtn, settings);
        backBtn.setOnAction(e -> {
            flushPendingEdits();
            if (onBack != null) onBack.run();
        });

        HBox titleBox = new HBox(8, GameIcons.of(GameIcons.Name.SETTINGS, 20, "#d49b38"), new Label("Options & Hồ sơ"));
        titleBox.setAlignment(Pos.CENTER_LEFT);
        titleBox.getChildren().get(1).getStyleClass().add("section-heading");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        HBox topHud = new HBox(UiMetrics.GAP_MD, backBtn, titleBox, spacer);
        topHud.setAlignment(Pos.CENTER_LEFT);
        topHud.getStyleClass().add("hud-bar");
        setTop(topHud);

        // 1. Hồ sơ người chơi local
        HBox profHead = sectionHead(GameIcons.Name.USER, "Hồ sơ người chơi (Local)");

        profileCombo.setPrefWidth(230);
        profileCombo.setOnAction(e -> {
            PlayerProfile selected = profileCombo.getValue();
            if (selected != null && selected.playerId() != gameService.getActivePlayer().playerId()) {
                gameService.setActivePlayer(selected);
                profileFeedbackLbl.setText("Đã chuyển sang hồ sơ: " + selected.displayName());
                if (onPreferencesChanged != null) onPreferencesChanged.run();
            }
        });

        newProfileField.setPromptText("Nhập tên hồ sơ mới...");
        newProfileField.setPrefWidth(220);
        Button createProfileBtn = new Button("Tạo hồ sơ");
        createProfileBtn.getStyleClass().add("btn-primary");
        TactileMotion.installButtonPhysics(createProfileBtn, settings);
        createProfileBtn.setOnAction(e -> handleCreateProfile());

        profileFeedbackLbl.getStyleClass().add("muted-text");

        HBox profRow = new HBox(UiMetrics.GAP_MD, new Label("Đang chọn:"), profileCombo, newProfileField, createProfileBtn);
        profRow.setAlignment(Pos.CENTER_LEFT);
        VBox profileCard = new VBox(UiMetrics.GAP_SM, profHead, profRow, profileFeedbackLbl);
        profileCard.getStyleClass().add("surface-panel");

        // 2. Stockfish UCI Engine
        HBox sfHead = sectionHead(GameIcons.Name.CPU, "Cấu hình Stockfish UCI Engine");

        stockfishPathField.setPromptText("Để trống để tự động dò trong thư mục engines/stockfish.exe");
        stockfishPathField.setPrefWidth(450);

        Button browseBtn = new Button("Chọn file...");
        browseBtn.getStyleClass().add("btn-secondary");
        TactileMotion.installButtonPhysics(browseBtn, settings);
        browseBtn.setOnAction(e -> {
            FileChooser fc = new FileChooser();
            fc.setTitle("Chọn file thực thi Stockfish (stockfish.exe)");
            fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Executable (*.exe)", "*.exe"));
            File chosen = fc.showOpenDialog(getScene() != null ? getScene().getWindow() : null);
            if (chosen != null) {
                stockfishPathField.setText(chosen.getAbsolutePath());
            }
        });

        Button applySfBtn = new Button("Kiểm tra & Nạp lại");
        applySfBtn.getStyleClass().add("btn-cta");
        applySfBtn.setPadding(new Insets(7, 16, 7, 16));
        TactileMotion.installButtonPhysics(applySfBtn, settings);
        applySfBtn.setOnAction(e -> {
            settings.setStockfishPath(stockfishPathField.getText());
            settings.save();
            gameService.reloadStockfishEngines();
            stockfishStatusLbl.setText(gameService.getStockfishStatusMessage());
            if (onPreferencesChanged != null) onPreferencesChanged.run();
        });

        stockfishStatusLbl.getStyleClass().add("muted-text");
        HBox sfRow = new HBox(UiMetrics.GAP_MD, stockfishPathField, browseBtn, applySfBtn);
        sfRow.setAlignment(Pos.CENTER_LEFT);
        VBox sfCard = new VBox(UiMetrics.GAP_SM, sfHead, sfRow, stockfishStatusLbl);
        sfCard.getStyleClass().add("surface-panel");

        // 3. Đối thủ Mạng thần kinh Maia Chess (Lc0 Tùy chọn)
        VBox maiaCard = buildMaiaEngineCard();

        // 4. Gia sư Cờ vua AI (Gemini API)
        VBox geminiCard = buildGeminiCoachCard();

        // 4. Hình ảnh, âm thanh & trợ năng
        HBox uiHead = sectionHead(GameIcons.Name.CROWN, "Bộ quân Pixel-Art, Màu bàn cờ & Tùy chọn");

        spriteCombo.setItems(FXCollections.observableArrayList(PieceSpriteSet.AVAILABLE_SETS));
        spriteCombo.setOnAction(e -> {
            if (spriteCombo.getValue() != null) {
                settings.setSpriteSetId(spriteCombo.getValue().id());
                settings.save();
                updateSpritePreview();
                if (onPreferencesChanged != null) onPreferencesChanged.run();
            }
        });

        boardThemeCombo.setItems(FXCollections.observableArrayList(BoardTheme.values()));
        boardThemeCombo.setOnAction(e -> {
            if (boardThemeCombo.getValue() != null) {
                settings.setBoardThemeId(boardThemeCombo.getValue().getId());
                settings.save();
                if (onPreferencesChanged != null) onPreferencesChanged.run();
            }
        });

        spritePreviewBox.setAlignment(Pos.CENTER_LEFT);
        spritePreviewBox.getStyleClass().add("surface-inset");

        soundCheck.setOnAction(e -> {
            settings.setSoundEnabled(soundCheck.isSelected());
            settings.save();
            if (onPreferencesChanged != null) onPreferencesChanged.run();
        });

        reducedMotionCheck.setOnAction(e -> {
            settings.setReducedMotion(reducedMotionCheck.isSelected());
            settings.save();
            if (onPreferencesChanged != null) onPreferencesChanged.run();
        });

        devTwoPlayerCheck.setOnAction(e -> {
            settings.setDevTwoPlayerEnabled(devTwoPlayerCheck.isSelected());
            settings.save();
            if (onPreferencesChanged != null) onPreferencesChanged.run();
        });

        Label creditLbl = new Label("Nguồn đồ họa quân cờ: Pixel Art Chess bởi Devil's Work.shop (Giấy phép CC BY 4.0).");
        creditLbl.getStyleClass().add("muted-text");

        HBox themeRow = new HBox(UiMetrics.GAP_LG,
                new Label("Bộ quân:"), spriteCombo,
                new Label("Màu bàn cờ:"), boardThemeCombo
        );
        themeRow.setAlignment(Pos.CENTER_LEFT);

        VBox visualCard = new VBox(UiMetrics.GAP_MD,
                uiHead, themeRow, spritePreviewBox, soundCheck, reducedMotionCheck, devTwoPlayerCheck, creditLbl
        );
        visualCard.getStyleClass().add("surface-panel");

        VBox allCards = new VBox(UiMetrics.GAP_MD, profileCard, sfCard, maiaCard, geminiCard, visualCard);
        allCards.setMaxWidth(980);
        allCards.setPadding(UiMetrics.PAD_PAGE);

        ScrollPane scroll = new ScrollPane(allCards);
        scroll.setFitToWidth(true);
        setCenter(scroll);
    }

    private VBox buildMaiaEngineCard() {
        HBox head = sectionHead(GameIcons.Name.USERS, "Đối thủ Mạng thần kinh Maia Chess (Lc0 Tùy chọn)");

        Label desc = new Label("Tùy chọn mở rộng trong tab Bot Nâng cấp: chọn file thực thi lc0.exe và file trọng số Maia (maia-1100.pb.gz .. maia-1900.pb.gz) hoặc đặt vào thư mục engines/lc0/.");
        desc.getStyleClass().add("muted-text");
        desc.setWrapText(true);

        maiaLc0PathField.setPromptText("Đường dẫn tới lc0.exe (để trống để tự dò trong engines/lc0/lc0.exe)...");
        HBox.setHgrow(maiaLc0PathField, Priority.ALWAYS);

        Button browseLc0Btn = new Button("Chọn lc0.exe...");
        browseLc0Btn.getStyleClass().add("btn-secondary");
        TactileMotion.installButtonPhysics(browseLc0Btn, settings);
        browseLc0Btn.setOnAction(e -> {
            FileChooser fc = new FileChooser();
            fc.setTitle("Chọn file thực thi Leela Chess Zero (lc0.exe)");
            fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Executable (*.exe)", "*.exe"));
            File chosen = fc.showOpenDialog(getScene() != null ? getScene().getWindow() : null);
            if (chosen != null) {
                maiaLc0PathField.setText(chosen.getAbsolutePath());
            }
        });

        Label lc0Lbl = new Label("File Lc0:");
        lc0Lbl.setMinWidth(74);
        HBox lc0Row = new HBox(UiMetrics.GAP_SM, lc0Lbl, maiaLc0PathField, browseLc0Btn);
        lc0Row.setAlignment(Pos.CENTER_LEFT);

        maiaWeightsPathField.setPromptText("Đường dẫn file trọng số Maia (ví dụ maia-1500.pb.gz)...");
        HBox.setHgrow(maiaWeightsPathField, Priority.ALWAYS);

        Button browseWeightsBtn = new Button("Chọn trọng số...");
        browseWeightsBtn.getStyleClass().add("btn-secondary");
        TactileMotion.installButtonPhysics(browseWeightsBtn, settings);
        browseWeightsBtn.setOnAction(e -> {
            FileChooser fc = new FileChooser();
            fc.setTitle("Chọn file trọng số mạng Maia (.pb.gz / .onnx)");
            fc.getExtensionFilters().addAll(
                    new FileChooser.ExtensionFilter("Maia Weights (*.gz, *.onnx)", "*.gz", "*.onnx"),
                    new FileChooser.ExtensionFilter("Tất cả tệp (*.*)", "*.*")
            );
            File chosen = fc.showOpenDialog(getScene() != null ? getScene().getWindow() : null);
            if (chosen != null) {
                maiaWeightsPathField.setText(chosen.getAbsolutePath());
            }
        });

        Button applyMaiaBtn = new Button("Kiểm tra & Kích hoạt Maia");
        applyMaiaBtn.getStyleClass().add("btn-cta");
        applyMaiaBtn.setPadding(new Insets(7, 16, 7, 16));
        TactileMotion.installButtonPhysics(applyMaiaBtn, settings);
        applyMaiaBtn.setOnAction(e -> {
            settings.setMaiaLc0Path(maiaLc0PathField.getText());
            settings.setMaiaWeightsPath(maiaWeightsPathField.getText());
            settings.save();
            applyMaiaBtn.setDisable(true);
            maiaStatusLbl.setStyle("-fx-text-fill: #c8c0b2; -fx-font-size: 12.5px;");
            maiaStatusLbl.setText("Đang khởi chạy Lc0 & nạp file trọng số Maia trên luồng nền...");
            gameService.reloadMaiaEngineAsync().whenComplete((v, err) -> Platform.runLater(() -> {
                applyMaiaBtn.setDisable(false);
                updateMaiaStatusVisual();
                if (onPreferencesChanged != null) {
                    onPreferencesChanged.run();
                }
            }));
        });

        Label weightsLbl = new Label("Trọng số:");
        weightsLbl.setMinWidth(74);
        HBox weightsRow = new HBox(UiMetrics.GAP_SM, weightsLbl, maiaWeightsPathField, browseWeightsBtn, applyMaiaBtn);
        weightsRow.setAlignment(Pos.CENTER_LEFT);

        maiaStatusLbl.getStyleClass().add("muted-text");
        maiaStatusLbl.setWrapText(true);

        VBox card = new VBox(UiMetrics.GAP_SM, head, desc, lc0Row, weightsRow, maiaStatusLbl);
        card.getStyleClass().add("surface-panel");
        return card;
    }

    private void updateMaiaStatusVisual() {
        maiaStatusLbl.setText(gameService.getMaiaStatusMessage());
        maiaStatusLbl.setStyle(gameService.isMaiaAvailable()
                ? "-fx-text-fill: #8de4b5; -fx-font-size: 12.5px;"
                : "-fx-text-fill: #9b9384; -fx-font-size: 12.5px;");
    }

    private VBox buildGeminiCoachCard() {
        HBox head = sectionHead(GameIcons.Name.SPARKLES, "Gia sư Cờ vua AI (Gemini API)");

        Label desc = new Label("Gắn khóa API từ Google AI Studio để bấm Gợi ý trong trận: Stockfish tìm biến tối ưu, còn Gemini giảng giải vị trí chiếm thêm / bỏ lại và vẽ minh họa lên bàn cờ.");
        desc.getStyleClass().add("muted-text");
        desc.setWrapText(true);

        geminiKeyMaskedField.setPromptText("Dán Gemini API Key (lưu cục bộ tại ~/.tiqichess/settings.properties)...");
        geminiKeyPlainField.setPromptText("Dán Gemini API Key (lưu cục bộ tại ~/.tiqichess/settings.properties)...");
        geminiKeyPlainField.textProperty().bindBidirectional(geminiKeyMaskedField.textProperty());
        geminiKeyMaskedField.setOnAction(e -> flushPendingEdits());
        geminiKeyPlainField.setOnAction(e -> flushPendingEdits());
        geminiKeyMaskedField.focusedProperty().addListener((obs, wasFocused, isFocused) -> {
            if (!isFocused) flushPendingEdits();
        });
        geminiKeyPlainField.focusedProperty().addListener((obs, wasFocused, isFocused) -> {
            if (!isFocused) flushPendingEdits();
        });
        geminiKeyPlainField.setVisible(false);
        geminiKeyPlainField.setManaged(false);

        StackPane keyInputStack = new StackPane(geminiKeyMaskedField, geminiKeyPlainField);
        keyInputStack.setPrefWidth(430);
        HBox.setHgrow(keyInputStack, Priority.ALWAYS);

        toggleKeyVisibleBtn.getStyleClass().add("btn-secondary");
        toggleKeyVisibleBtn.setGraphic(GameIcons.of(GameIcons.Name.EYE, 14, "#c8c0b2"));
        toggleKeyVisibleBtn.setGraphicTextGap(6);
        TactileMotion.installButtonPhysics(toggleKeyVisibleBtn, settings);
        toggleKeyVisibleBtn.setOnAction(e -> {
            showingPlainApiKey = !showingPlainApiKey;
            geminiKeyPlainField.setVisible(showingPlainApiKey);
            geminiKeyPlainField.setManaged(showingPlainApiKey);
            geminiKeyMaskedField.setVisible(!showingPlainApiKey);
            geminiKeyMaskedField.setManaged(!showingPlainApiKey);
            toggleKeyVisibleBtn.setText(showingPlainApiKey ? "Ẩn" : "Hiện");
            toggleKeyVisibleBtn.setGraphic(GameIcons.of(
                    showingPlainApiKey ? GameIcons.Name.EYE_OFF : GameIcons.Name.EYE, 14, "#c8c0b2"
            ));
        });

        Button clearKeyBtn = new Button("Xóa Key");
        clearKeyBtn.getStyleClass().add("btn-secondary");
        TactileMotion.installButtonPhysics(clearKeyBtn, settings);
        clearKeyBtn.setOnAction(e -> {
            geminiKeyMaskedField.clear();
            persistGeminiPreferences();
            geminiStatusLbl.setStyle("-fx-text-fill: #9b9384; -fx-font-size: 12.5px;");
            geminiStatusLbl.setText("Đã xóa Gemini API Key khỏi máy.");
        });

        HBox keyRow = new HBox(UiMetrics.GAP_SM, new Label("API Key:"), keyInputStack, toggleKeyVisibleBtn, clearKeyBtn);
        keyRow.setAlignment(Pos.CENTER_LEFT);

        geminiModelCombo.setItems(FXCollections.observableArrayList(GeminiModelOption.values()));
        geminiModelCombo.setPrefWidth(430);
        geminiModelCombo.setOnAction(e -> persistGeminiPreferences());

        saveAndTestGeminiBtn.getStyleClass().add("btn-cta");
        saveAndTestGeminiBtn.setGraphic(GameIcons.of(GameIcons.Name.CHECK, 14, "#12110f"));
        saveAndTestGeminiBtn.setGraphicTextGap(6);
        saveAndTestGeminiBtn.setPadding(new Insets(7, 16, 7, 16));
        TactileMotion.installButtonPhysics(saveAndTestGeminiBtn, settings);
        saveAndTestGeminiBtn.setOnAction(e -> handleSaveAndTestGemini());

        HBox modelRow = new HBox(UiMetrics.GAP_MD, new Label("Model:"), geminiModelCombo, saveAndTestGeminiBtn);
        modelRow.setAlignment(Pos.CENTER_LEFT);

        geminiStatusLbl.getStyleClass().add("muted-text");
        geminiStatusLbl.setWrapText(true);

        VBox card = new VBox(UiMetrics.GAP_SM, head, desc, keyRow, modelRow, geminiStatusLbl);
        card.getStyleClass().add("surface-panel");
        return card;
    }

    public void flushPendingEdits() {
        String modelId = geminiModelCombo.getValue() != null
                ? geminiModelCombo.getValue().id()
                : settings.getGeminiModel();
        boolean geminiChanged = settings.applyGeminiDraftIfChanged(geminiKeyMaskedField.getText(), modelId);
        boolean maiaChanged = settings.applyMaiaDraftIfChanged(
                maiaLc0PathField.getText(),
                maiaWeightsPathField.getText()
        );
        if (geminiChanged || maiaChanged) {
            settings.save();
            if (geminiChanged) {
                gameService.getCoachService().clearCache();
            }
            if (maiaChanged) {
                gameService.reloadMaiaEngineAsync().whenComplete((v, err) -> Platform.runLater(() -> {
                    updateMaiaStatusVisual();
                    if (onPreferencesChanged != null) {
                        onPreferencesChanged.run();
                    }
                }));
            }
            if (onPreferencesChanged != null) {
                onPreferencesChanged.run();
            }
        }
    }

    private void persistGeminiPreferences() {
        settings.setGeminiApiKey(geminiKeyMaskedField.getText());
        if (geminiModelCombo.getValue() != null) {
            settings.setGeminiModel(geminiModelCombo.getValue().id());
        }
        settings.save();
        gameService.getCoachService().clearCache();
        if (onPreferencesChanged != null) {
            onPreferencesChanged.run();
        }
    }

    private void handleSaveAndTestGemini() {
        persistGeminiPreferences();
        if (!settings.hasGeminiApiKey()) {
            geminiStatusLbl.setStyle("-fx-text-fill: #e8be6c; -fx-font-size: 12.5px;");
            geminiStatusLbl.setText("Đã lưu cài đặt (chưa nhập API Key). Hãy dán khóa từ Google AI Studio để kiểm tra kết nối.");
            return;
        }
        saveAndTestGeminiBtn.setDisable(true);
        geminiStatusLbl.setStyle("-fx-text-fill: #c8c0b2; -fx-font-size: 12.5px;");
        geminiStatusLbl.setText("Đang kiểm tra kết nối tới " + settings.getGeminiModel() + "...");

        gameService.getCoachService()
                .testApiKeyAsync(settings.getGeminiApiKey(), settings.getGeminiModel())
                .whenComplete((okMsg, err) -> Platform.runLater(() -> {
                    saveAndTestGeminiBtn.setDisable(false);
                    if (err != null) {
                        Throwable cause = err.getCause() != null ? err.getCause() : err;
                        geminiStatusLbl.setStyle("-fx-text-fill: #fca5a5; -fx-font-size: 12.5px;");
                        geminiStatusLbl.setText("Lỗi kết nối: " + cause.getMessage());
                    } else {
                        geminiStatusLbl.setStyle("-fx-text-fill: #8de4b5; -fx-font-size: 12.5px;");
                        geminiStatusLbl.setText(okMsg);
                    }
                }));
    }

    private HBox sectionHead(GameIcons.Name icon, String text) {
        Label lbl = new Label(text);
        lbl.getStyleClass().add("panel-heading");
        HBox box = new HBox(8, GameIcons.of(icon, 16, "#d49b38"), lbl);
        box.setAlignment(Pos.CENTER_LEFT);
        return box;
    }

    public void refreshState() {
        List<PlayerProfile> profiles = gameService.loadProfiles();
        profileCombo.setItems(FXCollections.observableArrayList(profiles));
        profileCombo.setValue(gameService.getActivePlayer());

        stockfishPathField.setText(settings.getStockfishPath());
        stockfishStatusLbl.setText(gameService.getStockfishStatusMessage());

        maiaLc0PathField.setText(settings.getMaiaLc0Path());
        maiaWeightsPathField.setText(settings.getMaiaWeightsPath());
        updateMaiaStatusVisual();

        geminiKeyMaskedField.setText(settings.getGeminiApiKey());
        geminiModelCombo.setValue(GeminiModelOption.fromId(settings.getGeminiModel()));
        geminiStatusLbl.setStyle("-fx-text-fill: #9b9384; -fx-font-size: 12.5px;");
        geminiStatusLbl.setText(settings.hasGeminiApiKey()
                ? "Đã lưu Gemini API Key · Model hiện tại: " + settings.getGeminiModel()
                : "Chưa gắn Gemini API Key — ứng dụng sẽ dùng gợi ý cơ bản của Stockfish cho tới khi bạn nhập khóa.");

        PieceSpriteSet.ThemeOption selectedSet = PieceSpriteSet.AVAILABLE_SETS.stream()
                .filter(o -> o.id().equalsIgnoreCase(settings.getSpriteSetId()))
                .findFirst()
                .orElse(PieceSpriteSet.AVAILABLE_SETS.getFirst());
        spriteCombo.setValue(selectedSet);
        boardThemeCombo.setValue(BoardTheme.fromId(settings.getBoardThemeId()));

        soundCheck.setSelected(settings.isSoundEnabled());
        reducedMotionCheck.setSelected(settings.isReducedMotion());
        devTwoPlayerCheck.setSelected(settings.isDevTwoPlayerEnabled());
        updateSpritePreview();
    }

    private void updateSpritePreview() {
        spritePreviewBox.getChildren().clear();
        PieceSpriteSet previewSet = new PieceSpriteSet(settings.getSpriteSetId());
        for (PieceType pt : PieceType.values()) {
            ImageView iv = new ImageView(previewSet.getImage(Color.WHITE, pt));
            iv.setFitWidth(36);
            iv.setFitHeight(36);
            iv.setPreserveRatio(true);
            iv.setSmooth(false);
            spritePreviewBox.getChildren().add(iv);
        }
        for (PieceType pt : PieceType.values()) {
            ImageView iv = new ImageView(previewSet.getImage(Color.BLACK, pt));
            iv.setFitWidth(36);
            iv.setFitHeight(36);
            iv.setPreserveRatio(true);
            iv.setSmooth(false);
            spritePreviewBox.getChildren().add(iv);
        }
    }

    private void handleCreateProfile() {
        if (!gameService.isDbAvailable()) {
            profileFeedbackLbl.setText("Cần kết nối SQL Server để tạo thêm hồ sơ mới.");
            return;
        }
        String name = newProfileField.getText();
        if (name == null || name.isBlank()) {
            profileFeedbackLbl.setText("Vui lòng nhập tên hồ sơ trước khi tạo.");
            return;
        }
        try {
            PlayerProfile created = gameService.createProfile(name);
            newProfileField.clear();
            refreshState();
            profileFeedbackLbl.setText("Đã tạo và kích hoạt hồ sơ: " + created.displayName());
            if (onPreferencesChanged != null) onPreferencesChanged.run();
        } catch (SQLException ex) {
            profileFeedbackLbl.setText("Lỗi tạo hồ sơ: " + ex.getMessage());
        }
    }
}
