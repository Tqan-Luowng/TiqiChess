package com.tiqi.tiqichess.ui;

import com.tiqi.tiqichess.app.AppSettings;
import com.tiqi.tiqichess.app.GameService;
import com.tiqi.tiqichess.app.ReviewService;
import com.tiqi.tiqichess.core.Color;
import com.tiqi.tiqichess.core.Fen;
import com.tiqi.tiqichess.core.Game;
import com.tiqi.tiqichess.core.Pgn;
import com.tiqi.tiqichess.core.PlayedMove;
import com.tiqi.tiqichess.core.Position;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.Tooltip;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.List;

/**
 * Màn hình Xem lại biên bản ván đấu (Move History Replay Viewer):
 * duyệt lại từng nước đi SAN, nhận diện khai cuộc ECO, sao chép PGN sạch sẽ (đã gỡ bỏ phần chấm % Accuracy cũ,
 * sẵn sàng làm nền tảng cho Giai đoạn 2: Phân tích lại ván đấu bằng Gemini).
 */
public final class ReviewScreen extends BorderPane {
    private final GameService gameService;
    private final AppSettings settings;
    private final Runnable onBackHome;
    private final Runnable onOpenHistory;

    private final BoardView boardView;

    private final Label headerTitleLbl = new Label("Xem lại biên bản ván đấu");
    private final Label openingBadgeLbl = new Label();
    private final Label moveCommentLbl = new Label("Chọn một ván từ Sảnh chính hoặc Lịch sử để duyệt lại biên bản nước đi.");

    private final Label matchPlayersLbl = new Label("—");
    private final Label matchMetaLbl = new Label("—");
    private final ListView<Integer> plyListView = new ListView<>();

    private ReviewService.ReviewSessionData currentData;
    private int currentPlyIndex = 0;
    private boolean suppressStepAudio = false;

    public ReviewScreen(
            GameService gameService,
            ReviewService reviewService,
            AppSettings settings,
            Runnable onBackHome,
            Runnable onOpenHistory
    ) {
        this.gameService = gameService;
        this.settings = settings;
        this.onBackHome = onBackHome;
        this.onOpenHistory = onOpenHistory;
        this.boardView = new BoardView(settings);

        boardView.setInteractive(false, null);
        buildUi();
        applyVisualPreferences();
    }

    private void buildUi() {
        Button backBtn = new Button("Về Home");
        backBtn.getStyleClass().add("btn-secondary");
        backBtn.setGraphic(GameIcons.of(GameIcons.Name.ARROW_LEFT, 15, "#c8c0b2"));
        backBtn.setGraphicTextGap(6);
        TactileMotion.installButtonPhysics(backBtn, settings);
        backBtn.setOnAction(e -> {
            if (onBackHome != null) onBackHome.run();
        });

        Button copyPgnBtn = new Button("Sao chép PGN");
        copyPgnBtn.getStyleClass().add("btn-secondary");
        copyPgnBtn.setGraphic(GameIcons.of(GameIcons.Name.COPY, 14, "#c8c0b2"));
        copyPgnBtn.setGraphicTextGap(6);
        TactileMotion.installButtonPhysics(copyPgnBtn, settings);
        copyPgnBtn.setOnAction(e -> copyCurrentPgn());

        Button historyBtn = new Button("Chọn từ Lịch sử");
        historyBtn.getStyleClass().add("btn-secondary");
        historyBtn.setGraphic(GameIcons.of(GameIcons.Name.HISTORY, 15, "#c8c0b2"));
        historyBtn.setGraphicTextGap(6);
        TactileMotion.installButtonPhysics(historyBtn, settings);
        historyBtn.setOnAction(e -> {
            if (onOpenHistory != null) onOpenHistory.run();
        });

        headerTitleLbl.getStyleClass().add("match-banner-title");
        openingBadgeLbl.getStyleClass().add("elo-tag");
        openingBadgeLbl.setVisible(false);
        openingBadgeLbl.setManaged(false);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        HBox topHud = new HBox(UiMetrics.GAP_MD, backBtn, headerTitleLbl, openingBadgeLbl, spacer, copyPgnBtn, historyBtn);
        topHud.setAlignment(Pos.CENTER_LEFT);
        topHud.getStyleClass().add("hud-bar");
        setTop(topHud);

        moveCommentLbl.getStyleClass().add("player-name-lbl");
        moveCommentLbl.setWrapText(true);

        VBox commentCard = new VBox(UiMetrics.GAP_XS, moveCommentLbl);
        commentCard.getStyleClass().add("surface-panel");
        commentCard.setPadding(new Insets(10, 14, 10, 14));

        StackPane framedBoard = new StackPane(boardView);
        framedBoard.getStyleClass().add("board-frame");

        Button firstBtn = iconNavButton(GameIcons.Name.SKIP_BACK, "Thế khởi đầu (Home)", () -> jumpToPly(0));
        Button prevBtn = iconNavButton(GameIcons.Name.CHEVRON_LEFT, "Nước trước (Mũi tên Trái)", () -> jumpToPly(currentPlyIndex - 1));
        Button nextBtn = iconNavButton(GameIcons.Name.CHEVRON_RIGHT, "Nước sau (Mũi tên Phải)", () -> jumpToPly(currentPlyIndex + 1));
        Button lastBtn = iconNavButton(GameIcons.Name.SKIP_FORWARD, "Nước cuối (End)", () -> jumpToPly(currentData != null ? currentData.moves().size() : 0));

        Button flipBtn = new Button("Xoay bàn");
        flipBtn.getStyleClass().add("btn-secondary");
        flipBtn.setGraphic(GameIcons.of(GameIcons.Name.FLIP, 14, "#c8c0b2"));
        flipBtn.setGraphicTextGap(6);
        TactileMotion.installButtonPhysics(flipBtn, settings);
        flipBtn.setOnAction(e -> boardView.toggleFlipped());

        HBox navBar = new HBox(UiMetrics.GAP_SM, firstBtn, prevBtn, nextBtn, lastBtn, flipBtn);
        navBar.setAlignment(Pos.CENTER);

        VBox leftCol = new VBox(UiMetrics.GAP_MD, framedBoard, navBar);
        leftCol.setAlignment(Pos.CENTER);

        matchPlayersLbl.getStyleClass().add("panel-heading");
        matchMetaLbl.getStyleClass().add("muted-text");
        matchMetaLbl.setWrapText(true);
        VBox infoCard = new VBox(4, matchPlayersLbl, matchMetaLbl);
        infoCard.getStyleClass().add("surface-panel");
        infoCard.setPadding(new Insets(12, 14, 12, 14));

        setupMoveListView();
        VBox.setVgrow(plyListView, Priority.ALWAYS);

        VBox rightCol = new VBox(UiMetrics.GAP_MD, infoCard, plyListView);
        rightCol.setPrefWidth(420);

        HBox splitBody = new HBox(UiMetrics.GAP_XL, leftCol, rightCol);
        splitBody.setAlignment(Pos.CENTER);
        VBox.setVgrow(splitBody, Priority.ALWAYS);

        VBox mainCenter = new VBox(UiMetrics.GAP_MD, commentCard, splitBody);
        mainCenter.setPadding(new Insets(12, 24, 16, 24));
        setCenter(mainCenter);

        setFocusTraversable(true);
        setOnKeyPressed(ev -> {
            if (ev.getCode() == KeyCode.LEFT) {
                jumpToPly(currentPlyIndex - 1);
                ev.consume();
            } else if (ev.getCode() == KeyCode.RIGHT) {
                jumpToPly(currentPlyIndex + 1);
                ev.consume();
            } else if (ev.getCode() == KeyCode.HOME) {
                jumpToPly(0);
                ev.consume();
            } else if (ev.getCode() == KeyCode.END && currentData != null) {
                jumpToPly(currentData.moves().size());
                ev.consume();
            }
        });
    }

    private Button iconNavButton(GameIcons.Name icon, String tip, Runnable action) {
        Button b = new Button();
        b.getStyleClass().add("btn-secondary");
        b.setGraphic(GameIcons.of(icon, 16, "#e7e1d5"));
        b.setTooltip(new Tooltip(tip));
        b.setPrefWidth(48);
        TactileMotion.installButtonPhysics(b, settings);
        b.setOnAction(e -> action.run());
        return b;
    }

    private void setupMoveListView() {
        plyListView.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(Integer plyIdx, boolean empty) {
                super.updateItem(plyIdx, empty);
                if (empty || plyIdx == null || currentData == null || plyIdx < 1 || plyIdx > currentData.moves().size()) {
                    setText(null);
                    setGraphic(null);
                    return;
                }
                PlayedMove pm = currentData.moves().get(plyIdx - 1);
                int moveNo = ((plyIdx - 1) / 2) + 1;
                String prefix = pm.side() == Color.WHITE ? (moveNo + ". ") : (moveNo + "... ");

                Label moveLbl = new Label(prefix + pm.san());
                moveLbl.getStyleClass().add("move-san-lbl");
                moveLbl.setPrefWidth(120);

                List<String> tags = new ArrayList<>(2);
                if (pm.mate()) tags.add("Chiếu hết");
                else if (pm.check()) tags.add("Chiếu");
                if (pm.castleSide() != null) tags.add("Nhập thành");
                else if (pm.capturedPiece() != null) tags.add("Ăn " + pm.capturedPiece().getType().getVietnameseName());
                if (pm.move().promotion() != null) tags.add("Phong " + pm.move().promotion().getVietnameseName());

                Label detailLbl = new Label(String.join(" · ", tags));
                detailLbl.getStyleClass().add("muted-text");

                Region sp = new Region();
                HBox.setHgrow(sp, Priority.ALWAYS);

                Label timeLbl = new Label(pm.thinkTimeMs() > 0
                        ? String.format("%.1fs", pm.thinkTimeMs() / 1000.0)
                        : "");
                timeLbl.getStyleClass().addAll("muted-text", "notation-mono");

                HBox row = new HBox(UiMetrics.GAP_SM, moveLbl, detailLbl, sp, timeLbl);
                row.setAlignment(Pos.CENTER_LEFT);
                setGraphic(row);
            }
        });

        plyListView.getSelectionModel().selectedItemProperty().addListener((obs, oldV, newV) -> {
            if (newV != null && newV != currentPlyIndex) {
                jumpToPly(newV);
            }
        });
    }

    public boolean hasLoadedData() {
        return currentData != null;
    }

    public void applyVisualPreferences() {
        boardView.setSpriteSet(new PieceSpriteSet(settings.getSpriteSetId()));
        boardView.setBoardTheme(BoardTheme.fromId(settings.getBoardThemeId()));
    }

    public void openMatchSessionReplay(GameService.MatchSession session) {
        String resText = session.game().getResult().getPgnToken()
                + (session.game().getTermination() != null ? " (" + session.game().getTermination().name() + ")" : "");
        String opening = ReviewService.detectOpeningName(session.game().getStartFen(), session.game().getMoves());
        loadReviewData(new ReviewService.ReviewSessionData(
                session.dbGameId(),
                session.whiteDisplayName(),
                session.blackDisplayName(),
                session.playerColor(),
                session.game().getStartFen(),
                resText,
                opening,
                session.game().getMoves(),
                null
        ));
    }

    public void loadReviewData(ReviewService.ReviewSessionData data) {
        this.currentData = data;
        boardView.clearCoachOverlay();
        boardView.setFlipped(data.playerColor() == Color.BLACK);

        headerTitleLbl.setText(data.whiteName() + " vs " + data.blackName() + "  [" + data.resultText() + "]");
        if (data.openingName() != null && !data.openingName().isBlank()) {
            openingBadgeLbl.setText(data.openingName());
            openingBadgeLbl.setVisible(true);
            openingBadgeLbl.setManaged(true);
        } else {
            openingBadgeLbl.setVisible(false);
            openingBadgeLbl.setManaged(false);
        }

        matchPlayersLbl.setText(data.whiteName() + " (Trắng)  vs  " + data.blackName() + " (Đen)");
        int fullMoves = (data.moves().size() + 1) / 2;
        matchMetaLbl.setText("Kết quả: " + data.resultText() + "  ·  Tổng cộng " + fullMoves + " nước (" + data.moves().size() + " ply)");

        List<Integer> plies = new ArrayList<>(data.moves().size());
        for (int i = 1; i <= data.moves().size(); i++) {
            plies.add(i);
        }
        plyListView.getItems().setAll(plies);

        this.currentPlyIndex = 0;
        this.suppressStepAudio = true;
        try {
            jumpToPly(data.moves().isEmpty() ? 0 : 1);
        } finally {
            this.suppressStepAudio = false;
        }
    }

    public void jumpToPly(int plyIndex) {
        if (currentData == null) {
            return;
        }
        int previousPly = this.currentPlyIndex;
        int clamped = Math.clamp(plyIndex, 0, currentData.moves().size());
        this.currentPlyIndex = clamped;

        if (clamped == 0) {
            Position startPos = Fen.parse(currentData.startFen());
            if (previousPly == 1 && !currentData.moves().isEmpty()) {
                PlayedMove undoneFirst = currentData.moves().getFirst();
                boardView.setPositionStateWithReverseGlides(
                        startPos,
                        null,
                        null,
                        List.of(new TactileMotion.GlideSegment(undoneFirst.move().to(), undoneFirst.move().from()))
                );
                if (!suppressStepAudio && gameService != null) {
                    gameService.getSoundEffects().playMoveSelf();
                }
            } else {
                boardView.setPositionState(startPos, null, null, false);
            }
            boardView.clearCoachOverlay();
            moveCommentLbl.setText("Thế cờ khởi đầu — dùng phím mũi tên Trái / Phải hoặc chọn dòng bên phải để xem từng nước.");
            plyListView.getSelectionModel().clearSelection();
            return;
        }

        PlayedMove pm = currentData.moves().get(clamped - 1);
        Position posAfter = Fen.parse(pm.fenAfter());
        if (clamped == previousPly + 1) {
            boardView.setPositionState(posAfter, pm.move().from(), pm.move().to(), true);
            if (!suppressStepAudio && gameService != null) {
                boolean isSelf = pm.side() == currentData.playerColor();
                boolean isFinalMate = clamped == currentData.moves().size() && pm.mate();
                gameService.getSoundEffects().playPlayedMove(pm, isSelf, isFinalMate);
            }
        } else if (clamped == previousPly - 1 && previousPly <= currentData.moves().size()) {
            PlayedMove undonePm = currentData.moves().get(previousPly - 1);
            boardView.setPositionStateWithReverseGlides(
                    posAfter,
                    pm.move().from(),
                    pm.move().to(),
                    List.of(new TactileMotion.GlideSegment(undonePm.move().to(), undonePm.move().from()))
            );
            if (!suppressStepAudio && gameService != null) {
                gameService.getSoundEffects().playMoveSelf();
            }
        } else {
            boardView.setPositionState(posAfter, pm.move().from(), pm.move().to(), false);
        }
        plyListView.getSelectionModel().select(Integer.valueOf(clamped));
        plyListView.scrollTo(Math.max(0, clamped - 3));

        int moveNo = ((pm.ply() - 1) / 2) + 1;
        String prefix = pm.side() == Color.WHITE ? (moveNo + ". ") : (moveNo + "... ");
        moveCommentLbl.setText("Nước " + prefix + pm.san() + " (" + pm.side().getVietnameseName() + ")");
    }

    private void copyCurrentPgn() {
        if (currentData == null || currentData.moves().isEmpty()) {
            return;
        }
        Game g = new Game(currentData.startFen());
        for (PlayedMove pm : currentData.moves()) {
            g.playUci(pm.uci(), pm.thinkTimeMs());
        }
        String pgn = Pgn.export(g, currentData.whiteName(), currentData.blackName(), "TiqiChess Replay");
        ClipboardContent content = new ClipboardContent();
        content.putString(pgn);
        Clipboard.getSystemClipboard().setContent(content);
        moveCommentLbl.setText("Đã sao chép biên bản PGN vào bộ nhớ tạm.");
    }
}
