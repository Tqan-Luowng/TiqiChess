package com.tiqi.tiqichess.ui;

import com.tiqi.tiqichess.analysis.MoveClassification;
import com.tiqi.tiqichess.app.AppSettings;
import com.tiqi.tiqichess.app.SoundEffects;
import com.tiqi.tiqichess.core.Move;
import com.tiqi.tiqichess.core.MoveGenerator;
import com.tiqi.tiqichess.core.Piece;
import com.tiqi.tiqichess.core.PieceType;
import com.tiqi.tiqichess.core.Position;
import com.tiqi.tiqichess.core.Square;
import javafx.animation.Animation;
import javafx.animation.FadeTransition;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.ParallelTransition;
import javafx.animation.RotateTransition;
import javafx.animation.ScaleTransition;
import javafx.animation.Timeline;
import javafx.animation.TranslateTransition;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.effect.DropShadow;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Bàn cờ tương tác 8×8 chú trọng tối đa cảm giác chơi (Game Feel / Tactile Juice):
 * <ul>
 *   <li><strong>Chấm nước đi hợp lệ sống động:</strong> nở bung theo sóng hướng tâm từ quân đang chọn
 *       ({@code Ease-Out-Back}), phản hồi phóng nhẹ khi rê chuột qua ô hợp lệ.</li>
 *   <li><strong>Kéo-thả 60fps siêu mượt:</strong> dịch chuyển thuần GPU {@code translateX/Y} không kích hoạt layout lại 64 ô,
 *       quân cờ nâng nổi {@code 1.18x} kèm nghiêng nhẹ theo vận tốc tay, thả sai ô tự đàn hồi bay về chỗ cũ.</li>
 *   <li><strong>Phản hồi va chạm & Huy hiệu trực tiếp:</strong> vòng xung kích khi ăn quân, độ nảy khi đáp quân,
 *       rung viền nhẹ khi chiếu tướng và huy hiệu đánh giá nước đi kiểu Chess.com nảy lên ngay góc ô đích.</li>
 * </ul>
 */
public final class BoardView extends StackPane {
    public static final double TILE_SIZE = 66.0;
    public static final double BOARD_PX = TILE_SIZE * 8;
    private static final double DRAG_START_THRESHOLD_PX = 2.0;

    private final AppSettings settings;
    private SoundEffects soundEffects;

    private final GridPane grid = new GridPane();
    private final StackPane[] cells = new StackPane[64];
    private final ImageView[] pieceViews = new ImageView[64];

    public record UserArrow(Square from, Square to, Color color) {
    }

    private static final Color ARROW_AMBER = Color.web("#e8a838", 0.86);
    private static final Color ARROW_GREEN = Color.web("#27c278", 0.86);
    private static final Color ARROW_RED = Color.web("#e54d4d", 0.86);
    private static final Color ARROW_BLUE = Color.web("#4da6e8", 0.86);

    private final Canvas coachCanvas = new Canvas(BOARD_PX, BOARD_PX);
    private final Canvas userAnnotationCanvas = new Canvas(BOARD_PX, BOARD_PX);
    private final Pane indicatorsLayer = new Pane();
    private final Pane fxLayer = new Pane();
    private final Pane motionLayer = new Pane();

    private final Rectangle dragHoverHighlight = new Rectangle(TILE_SIZE - 4, TILE_SIZE - 4);
    private final ImageView dragGhost = new ImageView();
    private final ImageView capturedGhostView = new ImageView();
    private final ImageView secondaryGlidePieceView = new ImageView();
    private final ImageView glidePieceView = new ImageView();
    private final StackPane liveBadgeNode = new StackPane();

    private final Map<Square, Node> activeIndicatorNodes = new HashMap<>();

    private BoardTheme boardTheme = BoardTheme.WOOD;
    private PieceSpriteSet spriteSet = new PieceSpriteSet("chess");

    private Position position = Position.initial();
    private boolean flipped = false;
    private boolean interactive = true;
    private com.tiqi.tiqichess.core.Color allowedHumanColor = null;

    private Square selectedSquare = null;
    private List<Move> selectedLegalMoves = List.of();
    private Square hoveredLegalSquare = null;

    private Square lastMoveFrom = null;
    private Square lastMoveTo = null;
    private final Set<Square> glidingDestinations = new HashSet<>();
    private Animation activeGlide;
    private ParallelTransition activeSpringBack;

    private CoachBoardOverlay coachOverlay = null;
    private Square liveBadgeSquare = null;
    private MoveClassification liveBadgeClassification = null;

    // Lớp mũi tên & tô ô do người chơi vẽ bằng chuột phải (kiểu Chess.com)
    private final List<UserArrow> userArrows = new ArrayList<>();
    private final Map<Square, Color> userHighlightedSquares = new LinkedHashMap<>();
    private Square rightDragOrigin = null;
    private Square rightDragHover = null;
    private Color rightDragColor = ARROW_AMBER;

    private boolean dragging = false;
    private boolean lastMoveWasDragged = false;
    private double dragReleaseCenterX = 0;
    private double dragReleaseCenterY = 0;
    private Square dragOrigin = null;
    private double pressStartX = 0;
    private double pressStartY = 0;
    private double prevDragX = 0;
    private double currentTiltDeg = 0;

    private Consumer<Move> onMoveChosen;

    public BoardView(AppSettings settings) {
        this.settings = settings;
        setPickOnBounds(true);
        setPrefSize(BOARD_PX, BOARD_PX);
        setMinSize(BOARD_PX, BOARD_PX);
        setMaxSize(BOARD_PX, BOARD_PX);

        for (int sq = 0; sq < 64; sq++) {
            StackPane cell = new StackPane();
            cell.setPrefSize(TILE_SIZE, TILE_SIZE);
            cell.setMinSize(TILE_SIZE, TILE_SIZE);
            cell.setMaxSize(TILE_SIZE, TILE_SIZE);
            cells[sq] = cell;
        }

        // Đặt grid mouseTransparent để mọi chuỗi nhấn-kéo-thả bám cố định vào chính BoardView,
        // không bao giờ bị đứt đoạn khi render() làm mới ImageView của quân cờ ngay lúc bắt đầu nhấn chuột.
        grid.setMouseTransparent(true);
        coachCanvas.setMouseTransparent(true);
        userAnnotationCanvas.setMouseTransparent(true);

        indicatorsLayer.setMouseTransparent(true);
        indicatorsLayer.setPrefSize(BOARD_PX, BOARD_PX);
        indicatorsLayer.setMinSize(BOARD_PX, BOARD_PX);
        indicatorsLayer.setMaxSize(BOARD_PX, BOARD_PX);

        fxLayer.setMouseTransparent(true);
        fxLayer.setPrefSize(BOARD_PX, BOARD_PX);
        fxLayer.setMinSize(BOARD_PX, BOARD_PX);
        fxLayer.setMaxSize(BOARD_PX, BOARD_PX);

        motionLayer.setMouseTransparent(true);
        motionLayer.setPrefSize(BOARD_PX, BOARD_PX);
        motionLayer.setMinSize(BOARD_PX, BOARD_PX);
        motionLayer.setMaxSize(BOARD_PX, BOARD_PX);

        dragHoverHighlight.setArcWidth(8);
        dragHoverHighlight.setArcHeight(8);
        dragHoverHighlight.setFill(Color.rgb(34, 197, 94, 0.18));
        dragHoverHighlight.setStroke(Color.web("#4ade80"));
        dragHoverHighlight.setStrokeWidth(2.5);
        dragHoverHighlight.setVisible(false);

        dragGhost.setFitWidth(TILE_SIZE * 0.80);
        dragGhost.setFitHeight(TILE_SIZE * 0.80);
        dragGhost.setPreserveRatio(true);
        dragGhost.setSmooth(false);
        dragGhost.setManaged(false);
        dragGhost.setEffect(new DropShadow(16, 0, 8, Color.rgb(0, 0, 0, 0.68)));
        dragGhost.setVisible(false);

        capturedGhostView.setFitWidth(TILE_SIZE * 0.76);
        capturedGhostView.setFitHeight(TILE_SIZE * 0.76);
        capturedGhostView.setPreserveRatio(true);
        capturedGhostView.setSmooth(false);
        capturedGhostView.setManaged(false);
        capturedGhostView.setVisible(false);

        secondaryGlidePieceView.setFitWidth(TILE_SIZE * 0.76);
        secondaryGlidePieceView.setFitHeight(TILE_SIZE * 0.76);
        secondaryGlidePieceView.setPreserveRatio(true);
        secondaryGlidePieceView.setSmooth(false);
        secondaryGlidePieceView.setManaged(false);
        secondaryGlidePieceView.setEffect(new DropShadow(12, 0, 5, Color.rgb(0, 0, 0, 0.52)));
        secondaryGlidePieceView.setVisible(false);

        glidePieceView.setFitWidth(TILE_SIZE * 0.76);
        glidePieceView.setFitHeight(TILE_SIZE * 0.76);
        glidePieceView.setPreserveRatio(true);
        glidePieceView.setSmooth(false);
        glidePieceView.setManaged(false);
        glidePieceView.setEffect(new DropShadow(14, 0, 6, Color.rgb(0, 0, 0, 0.58)));
        glidePieceView.setVisible(false);

        liveBadgeNode.setManaged(false);
        liveBadgeNode.setVisible(false);

        motionLayer.getChildren().addAll(
                dragHoverHighlight,
                capturedGhostView,
                secondaryGlidePieceView,
                glidePieceView,
                liveBadgeNode,
                dragGhost
        );
        getChildren().addAll(grid, coachCanvas, userAnnotationCanvas, indicatorsLayer, fxLayer, motionLayer);

        installMouseHandlers();
        rebuildGridPlacement();
        render();
    }

    public void setSoundEffects(SoundEffects soundEffects) {
        this.soundEffects = soundEffects;
    }

    public void setOnMoveChosen(Consumer<Move> onMoveChosen) {
        this.onMoveChosen = onMoveChosen;
    }

    public void setBoardTheme(BoardTheme theme) {
        if (theme != null) {
            this.boardTheme = theme;
            render();
        }
    }

    public void setSpriteSet(PieceSpriteSet spriteSet) {
        if (spriteSet != null) {
            this.spriteSet = spriteSet;
            render();
        }
    }

    public boolean isFlipped() {
        return flipped;
    }

    public void setFlipped(boolean flipped) {
        if (this.flipped != flipped) {
            this.flipped = flipped;
            cancelActiveMotions();
            rebuildGridPlacement();
            render();
            drawUserAnnotations();
            rebuildLegalMoveIndicators(false);
            repositionLiveBadge(false);
        }
    }

    public void toggleFlipped() {
        setFlipped(!this.flipped);
    }

    public void setInteractive(boolean interactive, com.tiqi.tiqichess.core.Color allowedHumanColor) {
        this.interactive = interactive;
        this.allowedHumanColor = allowedHumanColor;
        if (!interactive) {
            clearSelection();
        }
    }

    public void setPositionState(Position pos, Square lastFrom, Square lastTo) {
        setPositionState(pos, lastFrom, lastTo, false);
    }

    public void setPositionState(Position pos, Square lastFrom, Square lastTo, boolean animateGlide) {
        Position previousPos = this.position;
        Piece directVictim = (lastFrom != null && lastTo != null && !lastFrom.equals(lastTo))
                ? previousPos.getPiece(lastTo)
                : null;
        Square victimSquare = lastTo;
        if (directVictim == null
                && lastFrom != null && lastTo != null
                && previousPos.getPiece(lastFrom) != null
                && previousPos.getPiece(lastFrom).getType() == PieceType.PAWN
                && lastFrom.file() != lastTo.file()
                && pos.getPiece(lastTo) != null) {
            // Bắt tốt qua đường (En Passant): quân tốt bị ăn nằm ở hàng của lastFrom và cột của lastTo
            victimSquare = Square.of(lastTo.file(), lastFrom.rank());
            directVictim = previousPos.getPiece(victimSquare);
        }
        boolean wasCapture = directVictim != null;

        cancelActiveMotions();
        this.position = pos.copy();
        this.lastMoveFrom = lastFrom;
        this.lastMoveTo = lastTo;
        this.selectedSquare = null;
        this.selectedLegalMoves = List.of();
        this.hoveredLegalSquare = null;
        indicatorsLayer.getChildren().clear();
        activeIndicatorNodes.clear();

        boolean wasDraggedByUser = this.lastMoveWasDragged;
        double releaseX = this.dragReleaseCenterX;
        double releaseY = this.dragReleaseCenterY;
        this.lastMoveWasDragged = false;

        boolean isCheckNow = position.isInCheck(com.tiqi.tiqichess.core.Color.WHITE)
                || position.isInCheck(com.tiqi.tiqichess.core.Color.BLACK);

        boolean canAnimate = animateGlide
                && !settings.isReducedMotion()
                && lastFrom != null
                && lastTo != null
                && !lastFrom.equals(lastTo)
                && position.getPiece(lastTo) != null;

        if (canAnimate) {
            Piece movedPiece = position.getPiece(lastTo);
            if (wasDraggedByUser) {
                startDragReleaseSettleGlide(releaseX, releaseY, lastFrom, lastTo, movedPiece, wasCapture, isCheckNow);
            } else {
                startPieceGlide(lastFrom, lastTo, movedPiece, directVictim, victimSquare, wasCapture, isCheckNow);
            }
        } else {
            render();
            if (animateGlide && lastTo != null) {
                playLandingJuice(lastTo, wasCapture, isCheckNow);
            }
        }
        repositionLiveBadge(false);
    }

    /**
     * Cập nhật thế cờ kèm danh sách các đoạn lướt ngược chiều (dùng cho chức năng Lùi 1 bước / Xem lại nước trước)
     * để các quân cờ vừa thu hồi lướt mượt về lại ô xuất phát thay vì nhảy tức thời.
     */
    public void setPositionStateWithReverseGlides(
            Position pos,
            Square highlightFrom,
            Square highlightTo,
            List<TactileMotion.GlideSegment> reverseGlides
    ) {
        cancelActiveMotions();
        this.position = pos.copy();
        this.lastMoveFrom = highlightFrom;
        this.lastMoveTo = highlightTo;
        this.selectedSquare = null;
        this.selectedLegalMoves = List.of();
        this.hoveredLegalSquare = null;
        this.lastMoveWasDragged = false;
        indicatorsLayer.getChildren().clear();
        activeIndicatorNodes.clear();

        if (settings.isReducedMotion() || reverseGlides == null || reverseGlides.isEmpty()) {
            render();
            repositionLiveBadge(false);
            return;
        }

        TactileMotion.GlideSegment primary = reverseGlides.getFirst();
        Piece primaryPiece = (primary != null && primary.to() != null) ? position.getPiece(primary.to()) : null;
        if (primary == null || primaryPiece == null || primary.from() == null || primary.from().equals(primary.to())) {
            render();
            repositionLiveBadge(false);
            return;
        }

        TactileMotion.GlideSegment secondary = null;
        if (reverseGlides.size() >= 2) {
            TactileMotion.GlideSegment cand = reverseGlides.get(1);
            if (cand != null && cand.from() != null && cand.to() != null
                    && !cand.from().equals(cand.to())
                    && !cand.to().equals(primary.to())
                    && position.getPiece(cand.to()) != null) {
                secondary = cand;
            }
        } else {
            secondary = TactileMotion.castlingRookGlide(primaryPiece.getType(), primary.from(), primary.to())
                    .orElse(null);
        }

        startDualSegmentGlide(primary, primaryPiece, secondary, null, null, false, false);
        repositionLiveBadge(false);
    }

    /**
     * Hiển thị huy hiệu chấm nước đi trực tiếp kiểu Chess.com (Brilliant !!, Great !, Best ★, Blunder ??...)
     * nảy lên góc trên bên phải của ô đích vừa đi.
     */
    public void showMoveClassificationBadge(Square targetSquare, MoveClassification classification) {
        this.liveBadgeSquare = targetSquare;
        this.liveBadgeClassification = classification;
        if (targetSquare == null || classification == null) {
            liveBadgeNode.setVisible(false);
            return;
        }

        Circle bg = new Circle(12.0, Color.web(classification.getBadgeColorHex()));
        bg.setStroke(Color.web("#12110f"));
        bg.setStrokeWidth(2.0);

        Label sym = new Label(classification.getSymbol());
        sym.setStyle("-fx-text-fill: #12110f; -fx-font-family: '" + AppTypography.BODY_FAMILY + "', sans-serif; "
                + "-fx-font-weight: 900; -fx-font-size: " + (classification.getSymbol().length() > 1 ? "10.5px;" : "12px;"));

        liveBadgeNode.getChildren().setAll(bg, sym);
        repositionLiveBadge(true);
    }

    public void clearMoveClassificationBadge() {
        this.liveBadgeSquare = null;
        this.liveBadgeClassification = null;
        liveBadgeNode.setVisible(false);
    }

    private void repositionLiveBadge(boolean animatePop) {
        if (liveBadgeSquare == null || liveBadgeClassification == null) {
            liveBadgeNode.setVisible(false);
            return;
        }
        Point2D center = centerOfSquare(liveBadgeSquare);
        double bx = center.getX() + TILE_SIZE * 0.30 - 12.0;
        double by = center.getY() - TILE_SIZE * 0.30 - 12.0;
        liveBadgeNode.setTranslateX(bx);
        liveBadgeNode.setTranslateY(by);
        liveBadgeNode.setVisible(true);

        if (animatePop && !settings.isReducedMotion()) {
            liveBadgeNode.setScaleX(0.2);
            liveBadgeNode.setScaleY(0.2);
            liveBadgeNode.setOpacity(0.0);

            ScaleTransition st = new ScaleTransition(Duration.millis(230), liveBadgeNode);
            st.setToX(1.0);
            st.setToY(1.0);
            st.setInterpolator(TactileMotion.EASE_OUT_BACK);

            FadeTransition ft = new FadeTransition(Duration.millis(140), liveBadgeNode);
            ft.setToValue(1.0);

            new ParallelTransition(st, ft).play();
        } else {
            liveBadgeNode.setScaleX(1.0);
            liveBadgeNode.setScaleY(1.0);
            liveBadgeNode.setOpacity(1.0);
        }
    }

    private void startPieceGlide(
            Square from,
            Square to,
            Piece movedPiece,
            Piece capturedVictim,
            Square victimSquare,
            boolean wasCapture,
            boolean isCheckNow
    ) {
        TactileMotion.GlideSegment rookSeg = TactileMotion.castlingRookGlide(movedPiece.getType(), from, to)
                .orElse(null);
        startDualSegmentGlide(
                new TactileMotion.GlideSegment(from, to),
                movedPiece,
                rookSeg,
                capturedVictim,
                victimSquare,
                wasCapture,
                isCheckNow
        );
    }

    private void startDualSegmentGlide(
            TactileMotion.GlideSegment primarySeg,
            Piece primaryPiece,
            TactileMotion.GlideSegment secondarySeg,
            Piece capturedVictim,
            Square victimSquare,
            boolean wasCapture,
            boolean isCheckNow
    ) {
        Image primaryImg = spriteSet.getImage(primaryPiece);
        if (primaryImg == null) {
            glidingDestinations.clear();
            render();
            return;
        }

        glidingDestinations.clear();
        glidingDestinations.add(primarySeg.to());

        Piece secondaryPiece = (secondarySeg != null) ? position.getPiece(secondarySeg.to()) : null;
        Image secondaryImg = (secondaryPiece != null) ? spriteSet.getImage(secondaryPiece) : null;
        if (secondarySeg != null && secondaryImg != null) {
            glidingDestinations.add(secondarySeg.to());
        }
        render();

        // Hiệu ứng vòng sáng rời ô xuất phát để người chơi nhận ra ngay quân nào vừa bắt đầu di chuyển
        spawnDeparturePulse(primarySeg.from());
        if (secondarySeg != null && secondaryImg != null) {
            spawnDeparturePulse(secondarySeg.from());
        }

        long durationMs = TactileMotion.computePieceGlideDurationMs(primarySeg.from(), primarySeg.to());
        Duration dur = Duration.millis(durationMs);

        Point2D startCenter = centerOfSquare(primarySeg.from());
        Point2D endCenter = centerOfSquare(primarySeg.to());
        double halfW = glidePieceView.getFitWidth() / 2.0;
        double halfH = glidePieceView.getFitHeight() / 2.0;

        glidePieceView.setImage(primaryImg);
        glidePieceView.setTranslateX(startCenter.getX() - halfW);
        glidePieceView.setTranslateY(startCenter.getY() - halfH);
        glidePieceView.setScaleX(1.0);
        glidePieceView.setScaleY(1.0);
        glidePieceView.setOpacity(1.0);
        glidePieceView.setVisible(true);

        TranslateTransition primaryMove = new TranslateTransition(dur, glidePieceView);
        primaryMove.setToX(endCenter.getX() - halfW);
        primaryMove.setToY(endCenter.getY() - halfH);
        primaryMove.setInterpolator(TactileMotion.EASE_IN_OUT_GLIDE);

        // Nâng nổi quân cờ thành đường vòng cung nhẹ ở giữa hành trình để tách bạch khỏi các quân đứng yên
        Timeline primaryArc = new Timeline(
                new KeyFrame(Duration.ZERO,
                        new KeyValue(glidePieceView.scaleXProperty(), 1.0),
                        new KeyValue(glidePieceView.scaleYProperty(), 1.0)),
                new KeyFrame(Duration.millis(durationMs * 0.42),
                        new KeyValue(glidePieceView.scaleXProperty(), 1.15, TactileMotion.EASE_OUT_SNAPPY),
                        new KeyValue(glidePieceView.scaleYProperty(), 1.15, TactileMotion.EASE_OUT_SNAPPY)),
                new KeyFrame(dur,
                        new KeyValue(glidePieceView.scaleXProperty(), 1.03, TactileMotion.EASE_IN_OUT_GLIDE),
                        new KeyValue(glidePieceView.scaleYProperty(), 1.03, TactileMotion.EASE_IN_OUT_GLIDE))
        );

        ParallelTransition master = new ParallelTransition(primaryMove, primaryArc);

        // Giữ hình quân bị ăn trên ô đích cho tới sát lúc quân tấn công lướt tới chạm đích
        if (capturedVictim != null && victimSquare != null) {
            Image victimImg = spriteSet.getImage(capturedVictim);
            if (victimImg != null) {
                Point2D vicCenter = centerOfSquare(victimSquare);
                capturedGhostView.setImage(victimImg);
                capturedGhostView.setTranslateX(vicCenter.getX() - halfW);
                capturedGhostView.setTranslateY(vicCenter.getY() - halfH);
                capturedGhostView.setScaleX(1.0);
                capturedGhostView.setScaleY(1.0);
                capturedGhostView.setOpacity(1.0);
                capturedGhostView.setVisible(true);

                Timeline victimFade = new Timeline(
                        new KeyFrame(Duration.ZERO,
                                new KeyValue(capturedGhostView.opacityProperty(), 1.0),
                                new KeyValue(capturedGhostView.scaleXProperty(), 1.0),
                                new KeyValue(capturedGhostView.scaleYProperty(), 1.0)),
                        new KeyFrame(Duration.millis(durationMs * 0.65),
                                new KeyValue(capturedGhostView.opacityProperty(), 0.88),
                                new KeyValue(capturedGhostView.scaleXProperty(), 0.98),
                                new KeyValue(capturedGhostView.scaleYProperty(), 0.98)),
                        new KeyFrame(dur,
                                new KeyValue(capturedGhostView.opacityProperty(), 0.0, TactileMotion.EASE_OUT_SNAPPY),
                                new KeyValue(capturedGhostView.scaleXProperty(), 0.68, TactileMotion.EASE_OUT_SNAPPY),
                                new KeyValue(capturedGhostView.scaleYProperty(), 0.68, TactileMotion.EASE_OUT_SNAPPY))
                );
                master.getChildren().add(victimFade);
            }
        }

        // Lướt đồng thời quân thứ hai (Xe khi nhập thành hoặc quân thứ hai khi Lùi 1 bước)
        if (secondarySeg != null && secondaryImg != null) {
            Point2D secStart = centerOfSquare(secondarySeg.from());
            Point2D secEnd = centerOfSquare(secondarySeg.to());
            secondaryGlidePieceView.setImage(secondaryImg);
            secondaryGlidePieceView.setTranslateX(secStart.getX() - halfW);
            secondaryGlidePieceView.setTranslateY(secStart.getY() - halfH);
            secondaryGlidePieceView.setScaleX(1.04);
            secondaryGlidePieceView.setScaleY(1.04);
            secondaryGlidePieceView.setVisible(true);

            TranslateTransition secMove = new TranslateTransition(dur, secondaryGlidePieceView);
            secMove.setToX(secEnd.getX() - halfW);
            secMove.setToY(secEnd.getY() - halfH);
            secMove.setInterpolator(TactileMotion.EASE_IN_OUT_GLIDE);
            master.getChildren().add(secMove);
        }

        master.setOnFinished(e -> {
            glidePieceView.setVisible(false);
            secondaryGlidePieceView.setVisible(false);
            capturedGhostView.setVisible(false);
            glidingDestinations.clear();
            activeGlide = null;
            render();
            playLandingJuice(primarySeg.to(), wasCapture, isCheckNow);
        });
        this.activeGlide = master;
        master.play();
    }

    private void startDragReleaseSettleGlide(
            double releaseCenterX,
            double releaseCenterY,
            Square from,
            Square to,
            Piece movedPiece,
            boolean wasCapture,
            boolean isCheckNow
    ) {
        Image img = spriteSet.getImage(movedPiece);
        if (img == null) {
            render();
            playLandingJuice(to, wasCapture, isCheckNow);
            return;
        }

        TactileMotion.GlideSegment rookSeg = TactileMotion.castlingRookGlide(movedPiece.getType(), from, to)
                .orElse(null);
        Piece rookPiece = (rookSeg != null) ? position.getPiece(rookSeg.to()) : null;
        Image rookImg = (rookPiece != null) ? spriteSet.getImage(rookPiece) : null;

        glidingDestinations.clear();
        glidingDestinations.add(to);
        if (rookSeg != null && rookImg != null) {
            glidingDestinations.add(rookSeg.to());
        }
        render();

        Point2D endCenter = centerOfSquare(to);
        double halfW = glidePieceView.getFitWidth() / 2.0;
        double halfH = glidePieceView.getFitHeight() / 2.0;

        glidePieceView.setImage(img);
        glidePieceView.setTranslateX(releaseCenterX - halfW);
        glidePieceView.setTranslateY(releaseCenterY - halfH);
        glidePieceView.setScaleX(1.16);
        glidePieceView.setScaleY(1.16);
        glidePieceView.setVisible(true);

        Duration settleDur = Duration.millis(rookSeg != null ? 360 : 210);
        TranslateTransition tt = new TranslateTransition(settleDur, glidePieceView);
        tt.setToX(endCenter.getX() - halfW);
        tt.setToY(endCenter.getY() - halfH);
        tt.setInterpolator(TactileMotion.EASE_OUT_SNAPPY);

        ScaleTransition st = new ScaleTransition(settleDur, glidePieceView);
        st.setToX(1.02);
        st.setToY(1.02);
        st.setInterpolator(TactileMotion.EASE_OUT_SNAPPY);

        ParallelTransition master = new ParallelTransition(tt, st);

        if (rookSeg != null && rookImg != null) {
            Point2D rStart = centerOfSquare(rookSeg.from());
            Point2D rEnd = centerOfSquare(rookSeg.to());
            secondaryGlidePieceView.setImage(rookImg);
            secondaryGlidePieceView.setTranslateX(rStart.getX() - halfW);
            secondaryGlidePieceView.setTranslateY(rStart.getY() - halfH);
            secondaryGlidePieceView.setScaleX(1.05);
            secondaryGlidePieceView.setScaleY(1.05);
            secondaryGlidePieceView.setVisible(true);

            TranslateTransition rMove = new TranslateTransition(settleDur, secondaryGlidePieceView);
            rMove.setToX(rEnd.getX() - halfW);
            rMove.setToY(rEnd.getY() - halfH);
            rMove.setInterpolator(TactileMotion.EASE_IN_OUT_GLIDE);
            master.getChildren().add(rMove);
        }

        master.setOnFinished(e -> {
            glidePieceView.setVisible(false);
            secondaryGlidePieceView.setVisible(false);
            glidingDestinations.clear();
            activeGlide = null;
            render();
            playLandingJuice(to, wasCapture, isCheckNow);
        });
        this.activeGlide = master;
        master.play();
    }

    private void spawnDeparturePulse(Square fromSq) {
        if (fromSq == null || settings.isReducedMotion()) {
            return;
        }
        Point2D center = centerOfSquare(fromSq);
        Circle pulse = new Circle(center.getX(), center.getY(), TILE_SIZE * 0.18, Color.rgb(251, 191, 36, 0.22));
        pulse.setStroke(Color.web("#fbbf24"));
        pulse.setStrokeWidth(2.6);
        pulse.setOpacity(0.86);
        fxLayer.getChildren().add(pulse);

        Timeline anim = new Timeline(
                new KeyFrame(Duration.millis(430),
                        new KeyValue(pulse.radiusProperty(), TILE_SIZE * 0.43, TactileMotion.EASE_OUT_SNAPPY),
                        new KeyValue(pulse.opacityProperty(), 0.0, TactileMotion.EASE_OUT_SNAPPY))
        );
        anim.setOnFinished(e -> fxLayer.getChildren().remove(pulse));
        anim.play();
    }

    private void playLandingJuice(Square landedSq, boolean wasCapture, boolean isCheckNow) {
        if (settings.isReducedMotion()) {
            return;
        }
        // 1. Độ nảy xúc giác nhẹ của quân cờ vừa hạ cánh xuống mặt gỗ
        ImageView landedView = pieceViews[landedSq.index()];
        if (landedView != null) {
            Timeline settle = new Timeline(
                    new KeyFrame(Duration.ZERO,
                            new KeyValue(landedView.scaleXProperty(), 1.15),
                            new KeyValue(landedView.scaleYProperty(), 0.90)),
                    new KeyFrame(Duration.millis(75),
                            new KeyValue(landedView.scaleXProperty(), 0.96, TactileMotion.EASE_OUT_SNAPPY),
                            new KeyValue(landedView.scaleYProperty(), 1.04, TactileMotion.EASE_OUT_SNAPPY)),
                    new KeyFrame(Duration.millis(145),
                            new KeyValue(landedView.scaleXProperty(), 1.0, TactileMotion.EASE_OUT_BACK),
                            new KeyValue(landedView.scaleYProperty(), 1.0, TactileMotion.EASE_OUT_BACK))
            );
            settle.play();
        }

        // 2. Vòng xung kích tỏa ra khi ăn quân (Capture Shockwave Ring)
        if (wasCapture) {
            spawnImpactRing(landedSq, Color.web("#f59e0b"), 31.0, 240);
        }

        // 3. Vòng cảnh báo đỏ + rung nhẹ bàn cờ khi chiếu tướng
        if (isCheckNow) {
            Square checkedKing = position.isInCheck(com.tiqi.tiqichess.core.Color.WHITE)
                    ? position.getKingSquare(com.tiqi.tiqichess.core.Color.WHITE)
                    : position.getKingSquare(com.tiqi.tiqichess.core.Color.BLACK);
            if (checkedKing != null) {
                spawnImpactRing(checkedKing, Color.web("#ef4444"), 34.0, 310);
            }
            Node frame = getParent() != null ? getParent() : this;
            TactileMotion.playCheckMicroShake(frame, settings);
        }
    }

    private void spawnImpactRing(Square sq, Color strokeColor, double endRadius, int durationMs) {
        Point2D center = centerOfSquare(sq);
        Circle ring = new Circle(center.getX(), center.getY(), 8.0, Color.TRANSPARENT);
        ring.setStroke(strokeColor);
        ring.setStrokeWidth(3.6);
        ring.setOpacity(0.92);
        fxLayer.getChildren().add(ring);

        Timeline burst = new Timeline(
                new KeyFrame(Duration.millis(durationMs),
                        new KeyValue(ring.radiusProperty(), endRadius, TactileMotion.EASE_OUT_EMPHASIZED),
                        new KeyValue(ring.strokeWidthProperty(), 1.0, TactileMotion.EASE_OUT_SNAPPY),
                        new KeyValue(ring.opacityProperty(), 0.0, TactileMotion.EASE_OUT_SNAPPY))
        );
        burst.setOnFinished(e -> fxLayer.getChildren().remove(ring));
        burst.play();
    }

    private void cancelActiveMotions() {
        if (activeGlide != null) {
            activeGlide.stop();
            activeGlide = null;
        }
        if (activeSpringBack != null) {
            activeSpringBack.stop();
            activeSpringBack = null;
        }
        glidePieceView.setVisible(false);
        secondaryGlidePieceView.setVisible(false);
        capturedGhostView.setVisible(false);
        dragGhost.setVisible(false);
        dragHoverHighlight.setVisible(false);
        glidingDestinations.clear();
        dragging = false;
    }

    public void setCoachOverlay(CoachBoardOverlay overlay) {
        this.coachOverlay = overlay;
        drawCoachOverlay();
    }

    public void clearCoachOverlay() {
        setCoachOverlay(null);
    }

    public boolean hasCoachOverlay() {
        return coachOverlay != null;
    }

    public void clearUserAnnotations() {
        if (userArrows.isEmpty() && userHighlightedSquares.isEmpty() && rightDragOrigin == null) {
            return;
        }
        userArrows.clear();
        userHighlightedSquares.clear();
        rightDragOrigin = null;
        rightDragHover = null;
        drawUserAnnotations();
    }

    public void toggleUserArrow(Square from, Square to, Color color) {
        if (from == null || to == null || from.equals(to)) {
            return;
        }
        Color effectiveColor = color != null ? color : ARROW_AMBER;
        for (int i = 0; i < userArrows.size(); i++) {
            UserArrow existing = userArrows.get(i);
            if (existing.from().equals(from) && existing.to().equals(to)) {
                userArrows.remove(i);
                drawUserAnnotations();
                return;
            }
        }
        userArrows.add(new UserArrow(from, to, effectiveColor));
        drawUserAnnotations();
    }

    public void toggleUserHighlight(Square sq, Color color) {
        if (sq == null) {
            return;
        }
        Color effectiveColor = color != null ? color : ARROW_AMBER;
        Color existing = userHighlightedSquares.get(sq);
        if (existing != null && existing.equals(effectiveColor)) {
            userHighlightedSquares.remove(sq);
        } else {
            userHighlightedSquares.put(sq, effectiveColor);
        }
        drawUserAnnotations();
    }

    public int getUserArrowCount() {
        return userArrows.size();
    }

    public int getUserHighlightCount() {
        return userHighlightedSquares.size();
    }

    private void clearSelection() {
        this.selectedSquare = null;
        this.selectedLegalMoves = List.of();
        this.hoveredLegalSquare = null;
        dragHoverHighlight.setVisible(false);
        indicatorsLayer.getChildren().clear();
        activeIndicatorNodes.clear();
        render();
    }

    /**
     * Biên đạo nở sóng hướng tâm (Radial Staggered Pop-in) cho các chấm tròn nước đi hợp lệ
     * và vòng tròn bắt quân khi người chơi chọn một quân cờ.
     */
    private void rebuildLegalMoveIndicators(boolean animateWave) {
        indicatorsLayer.getChildren().clear();
        activeIndicatorNodes.clear();
        if (selectedSquare == null || selectedLegalMoves.isEmpty()) {
            return;
        }

        Map<Square, Boolean> uniqueTargets = new HashMap<>();
        for (Move m : selectedLegalMoves) {
            uniqueTargets.merge(m.to(), m.isCapture(), Boolean::logicalOr);
        }

        for (Map.Entry<Square, Boolean> entry : uniqueTargets.entrySet()) {
            Square target = entry.getKey();
            boolean isCapture = entry.getValue();
            Point2D center = centerOfSquare(target);

            Node indicator;
            if (isCapture) {
                Circle outer = new Circle(TILE_SIZE * 0.41, Color.rgb(34, 197, 94, 0.10));
                outer.setStroke(Color.rgb(34, 197, 94, 0.82));
                outer.setStrokeWidth(4.2);
                StackPane wrap = new StackPane(outer);
                wrap.setManaged(false);
                double r = TILE_SIZE * 0.45;
                wrap.resizeRelocate(center.getX() - r, center.getY() - r, r * 2, r * 2);
                indicator = wrap;
            } else {
                Circle core = new Circle(TILE_SIZE * 0.155, Color.rgb(15, 23, 42, 0.46));
                core.setStroke(Color.rgb(34, 197, 94, 0.72));
                core.setStrokeWidth(2.0);
                StackPane wrap = new StackPane(core);
                wrap.setManaged(false);
                double r = TILE_SIZE * 0.24;
                wrap.resizeRelocate(center.getX() - r, center.getY() - r, r * 2, r * 2);
                indicator = wrap;
            }

            indicatorsLayer.getChildren().add(indicator);
            activeIndicatorNodes.put(target, indicator);

            if (animateWave && !settings.isReducedMotion()) {
                int dist = Math.max(
                        Math.abs(target.file() - selectedSquare.file()),
                        Math.abs(target.rank() - selectedSquare.rank())
                );
                Duration delay = Duration.millis(Math.min(115, (dist - 1) * 22L));

                indicator.setScaleX(0.18);
                indicator.setScaleY(0.18);
                indicator.setOpacity(0.0);

                ScaleTransition st = new ScaleTransition(Duration.millis(175), indicator);
                st.setDelay(delay);
                st.setToX(1.0);
                st.setToY(1.0);
                st.setInterpolator(TactileMotion.EASE_OUT_BACK);

                FadeTransition ft = new FadeTransition(Duration.millis(120), indicator);
                ft.setDelay(delay);
                ft.setToValue(1.0);
                ft.setInterpolator(TactileMotion.EASE_OUT_SNAPPY);

                new ParallelTransition(st, ft).play();
            }
        }
    }

    private void updateHoveredLegalTarget(Square cursorSq) {
        Square legalSq = (cursorSq != null && activeIndicatorNodes.containsKey(cursorSq)) ? cursorSq : null;
        if (legalSq == hoveredLegalSquare) {
            return;
        }

        if (hoveredLegalSquare != null) {
            Node prev = activeIndicatorNodes.get(hoveredLegalSquare);
            if (prev != null && !settings.isReducedMotion()) {
                ScaleTransition shrink = new ScaleTransition(Duration.millis(110), prev);
                shrink.setToX(1.0);
                shrink.setToY(1.0);
                shrink.setInterpolator(TactileMotion.EASE_OUT_SNAPPY);
                shrink.play();
            }
        }

        hoveredLegalSquare = legalSq;

        if (legalSq != null) {
            Point2D tl = topLeftOfSquare(legalSq);
            dragHoverHighlight.setTranslateX(tl.getX() + 2);
            dragHoverHighlight.setTranslateY(tl.getY() + 2);
            dragHoverHighlight.setVisible(true);

            Node curr = activeIndicatorNodes.get(legalSq);
            if (curr != null && !settings.isReducedMotion()) {
                boolean isCap = findMatchingMovesTo(legalSq).stream().anyMatch(Move::isCapture);
                double targetScale = isCap ? 1.09 : 1.36;
                ScaleTransition grow = new ScaleTransition(Duration.millis(115), curr);
                grow.setToX(targetScale);
                grow.setToY(targetScale);
                grow.setInterpolator(TactileMotion.EASE_OUT_BACK);
                grow.play();
            }
        } else {
            dragHoverHighlight.setVisible(false);
        }
    }

    private void rebuildGridPlacement() {
        grid.getChildren().clear();
        for (int sq = 0; sq < 64; sq++) {
            Square s = Square.of(sq);
            int col = flipped ? (7 - s.file()) : s.file();
            int row = flipped ? s.rank() : (7 - s.rank());
            grid.add(cells[sq], col, row);
        }
    }

    private Square squareAtLocalCoords(double x, double y) {
        if (x < 0 || y < 0 || x >= BOARD_PX || y >= BOARD_PX) {
            return null;
        }
        int col = Math.clamp((int) (x / TILE_SIZE), 0, 7);
        int row = Math.clamp((int) (y / TILE_SIZE), 0, 7);
        int file = flipped ? (7 - col) : col;
        int rank = flipped ? row : (7 - row);
        return Square.of(file, rank);
    }

    private Point2D centerOfSquare(Square sq) {
        int col = flipped ? (7 - sq.file()) : sq.file();
        int row = flipped ? sq.rank() : (7 - sq.rank());
        return new Point2D((col + 0.5) * TILE_SIZE, (row + 0.5) * TILE_SIZE);
    }

    private boolean canControlCurrentTurn() {
        if (!interactive) {
            return false;
        }
        return allowedHumanColor == null || position.getSideToMove() == allowedHumanColor;
    }

    private void installMouseHandlers() {
        setOnMouseMoved(e -> {
            if (!canControlCurrentTurn()) {
                setCursor(Cursor.DEFAULT);
                updateHoveredLegalTarget(null);
                return;
            }
            Square sq = squareAtLocalCoords(e.getX(), e.getY());
            updateHoveredLegalTarget(sq);
            if (sq != null) {
                Piece p = position.getPiece(sq);
                boolean friendly = p != null && p.getColor() == position.getSideToMove();
                boolean legalTarget = activeIndicatorNodes.containsKey(sq);
                setCursor((friendly || legalTarget) ? Cursor.HAND : Cursor.DEFAULT);
            } else {
                setCursor(Cursor.DEFAULT);
            }
        });

        setOnMouseExited(e -> {
            if (!dragging) {
                setCursor(Cursor.DEFAULT);
                updateHoveredLegalTarget(null);
            }
        });

        setOnMousePressed(e -> {
            if (e.getButton() == MouseButton.SECONDARY) {
                Square clicked = squareAtLocalCoords(e.getX(), e.getY());
                if (clicked != null) {
                    rightDragOrigin = clicked;
                    rightDragHover = clicked;
                    rightDragColor = resolveAnnotationColor(e);
                    drawUserAnnotations();
                }
                e.consume();
                return;
            }
            if (e.getButton() != MouseButton.PRIMARY) {
                return;
            }
            // Chuột trái xóa sạch các mũi tên & ô tự vẽ kiểu Chess.com
            clearUserAnnotations();
            if (!canControlCurrentTurn()) {
                return;
            }
            if (activeGlide != null) {
                activeGlide.stop();
                activeGlide = null;
                glidePieceView.setVisible(false);
                secondaryGlidePieceView.setVisible(false);
                capturedGhostView.setVisible(false);
                glidingDestinations.clear();
            }
            if (activeSpringBack != null) {
                activeSpringBack.stop();
                activeSpringBack = null;
                dragGhost.setVisible(false);
            }

            Square clicked = squareAtLocalCoords(e.getX(), e.getY());
            if (clicked == null) {
                return;
            }

            if (selectedSquare != null) {
                List<Move> matching = findMatchingMovesTo(clicked);
                if (!matching.isEmpty()) {
                    dragOrigin = null;
                    lastMoveWasDragged = false;
                    completeUserMoveCandidates(matching);
                    return;
                }
            }

            Piece p = position.getPiece(clicked);
            if (p != null && p.getColor() == position.getSideToMove()) {
                boolean changedPiece = !clicked.equals(selectedSquare);
                selectedSquare = clicked;
                selectedLegalMoves = MoveGenerator.generateLegalMovesFrom(position, clicked);
                dragOrigin = clicked;
                dragging = false;
                pressStartX = e.getX();
                pressStartY = e.getY();
                prevDragX = e.getX();
                currentTiltDeg = 0.0;

                if (changedPiece && soundEffects != null) {
                    soundEffects.playSelect();
                }
                render();
                rebuildLegalMoveIndicators(changedPiece);
            } else {
                clearSelection();
            }
        });

        setOnMouseDragged(e -> {
            if (e.getButton() == MouseButton.SECONDARY || rightDragOrigin != null) {
                if (rightDragOrigin != null) {
                    rightDragHover = squareAtLocalCoords(e.getX(), e.getY());
                    rightDragColor = resolveAnnotationColor(e);
                    drawUserAnnotations();
                }
                e.consume();
                return;
            }
            if (!canControlCurrentTurn() || dragOrigin == null) {
                return;
            }
            Piece moving = position.getPiece(dragOrigin);
            if (moving == null) {
                return;
            }

            double clampedX = Math.clamp(e.getX(), 0.0, BOARD_PX);
            double clampedY = Math.clamp(e.getY(), 0.0, BOARD_PX);

            if (!dragging) {
                if (Math.hypot(clampedX - pressStartX, clampedY - pressStartY) < DRAG_START_THRESHOLD_PX) {
                    return;
                }
                dragging = true;
                // Ẩn quân gốc tại ô xuất phát mà không cần rebuild cả 64 ô
                ImageView originIv = pieceViews[dragOrigin.index()];
                if (originIv != null) {
                    originIv.setVisible(false);
                }

                dragGhost.setImage(spriteSet.getImage(moving));
                dragGhost.setRotate(0);
                dragGhost.setVisible(true);
                setCursor(Cursor.CLOSED_HAND);

                if (!settings.isReducedMotion()) {
                    dragGhost.setScaleX(1.0);
                    dragGhost.setScaleY(1.0);
                    ScaleTransition lift = new ScaleTransition(Duration.millis(95), dragGhost);
                    lift.setToX(1.18);
                    lift.setToY(1.18);
                    lift.setInterpolator(TactileMotion.EASE_OUT_BACK);
                    lift.play();
                } else {
                    dragGhost.setScaleX(1.10);
                    dragGhost.setScaleY(1.10);
                }
            }

            // Dịch chuyển thuần GPU qua translateX/Y (mượt 60fps tuyệt đối, 0 lần gọi render())
            double halfW = dragGhost.getFitWidth() / 2.0;
            double halfH = dragGhost.getFitHeight() / 2.0;
            dragGhost.setTranslateX(clampedX - halfW);
            dragGhost.setTranslateY(clampedY - halfH);

            if (!settings.isReducedMotion()) {
                double vx = clampedX - prevDragX;
                double targetTilt = Math.clamp(vx * 0.72, -11.0, 11.0);
                currentTiltDeg += (targetTilt - currentTiltDeg) * 0.40;
                dragGhost.setRotate(currentTiltDeg);
            }
            prevDragX = clampedX;

            updateHoveredLegalTarget(squareAtLocalCoords(e.getX(), e.getY()));
        });

        setOnMouseReleased(e -> {
            if (e.getButton() == MouseButton.SECONDARY && rightDragOrigin != null) {
                Square origin = rightDragOrigin;
                Square target = squareAtLocalCoords(e.getX(), e.getY());
                Color chosenColor = resolveAnnotationColor(e);
                rightDragOrigin = null;
                rightDragHover = null;
                if (target != null) {
                    if (target.equals(origin)) {
                        toggleUserHighlight(origin, chosenColor);
                    } else {
                        toggleUserArrow(origin, target, chosenColor);
                    }
                } else {
                    drawUserAnnotations();
                }
                e.consume();
                return;
            }
            if (dragging) {
                dragging = false;
                setCursor(Cursor.DEFAULT);
                dragHoverHighlight.setVisible(false);

                Square dropTarget = squareAtLocalCoords(e.getX(), e.getY());
                Square origin = dragOrigin;
                dragOrigin = null;

                if (dropTarget != null && selectedSquare != null && !dropTarget.equals(selectedSquare)) {
                    List<Move> matching = findMatchingMovesTo(dropTarget);
                    if (!matching.isEmpty()) {
                        this.dragReleaseCenterX = dragGhost.getTranslateX() + dragGhost.getFitWidth() / 2.0;
                        this.dragReleaseCenterY = dragGhost.getTranslateY() + dragGhost.getFitHeight() / 2.0;
                        dragGhost.setVisible(false);
                        dragGhost.setRotate(0);
                        lastMoveWasDragged = true;
                        completeUserMoveCandidates(matching);
                        return;
                    }
                }

                // Thả ra ngoài hoặc vào ô không hợp lệ -> đàn hồi mượt về ô gốc (không phát âm báo lỗi)
                animateDragSpringBack(origin);
            } else {
                dragOrigin = null;
            }
        });
    }

    private void animateDragSpringBack(Square origin) {
        if (origin == null || settings.isReducedMotion()) {
            dragGhost.setVisible(false);
            dragGhost.setRotate(0);
            if (origin != null && pieceViews[origin.index()] != null) {
                pieceViews[origin.index()].setVisible(true);
            }
            return;
        }

        Point2D originCenter = centerOfSquare(origin);
        double halfW = dragGhost.getFitWidth() / 2.0;
        double halfH = dragGhost.getFitHeight() / 2.0;

        TranslateTransition tt = new TranslateTransition(Duration.millis(145), dragGhost);
        tt.setToX(originCenter.getX() - halfW);
        tt.setToY(originCenter.getY() - halfH);
        tt.setInterpolator(TactileMotion.EASE_OUT_SNAPPY);

        ScaleTransition st = new ScaleTransition(Duration.millis(145), dragGhost);
        st.setToX(0.95);
        st.setToY(0.95);
        st.setInterpolator(TactileMotion.EASE_OUT_SNAPPY);

        RotateTransition rt = new RotateTransition(Duration.millis(120), dragGhost);
        rt.setToAngle(0.0);

        ParallelTransition spring = new ParallelTransition(tt, st, rt);
        spring.setOnFinished(ev -> {
            activeSpringBack = null;
            dragGhost.setVisible(false);
            dragGhost.setRotate(0);
            if (pieceViews[origin.index()] != null) {
                pieceViews[origin.index()].setVisible(true);
            }
        });
        this.activeSpringBack = spring;
        spring.play();
    }

    private List<Move> findMatchingMovesTo(Square target) {
        List<Move> matches = new ArrayList<>(4);
        for (Move m : selectedLegalMoves) {
            if (m.to().equals(target)) {
                matches.add(m);
            }
        }
        return matches;
    }

    private void completeUserMoveCandidates(List<Move> candidates) {
        Move chosen;
        if (candidates.size() == 1) {
            chosen = candidates.getFirst();
        } else {
            Optional<PieceType> promoOpt = showPromotionDialog(position.getSideToMove());
            if (promoOpt.isEmpty()) {
                clearSelection();
                return;
            }
            PieceType wanted = promoOpt.get();
            chosen = candidates.stream()
                    .filter(m -> m.promotion() == wanted)
                    .findFirst()
                    .orElse(candidates.getFirst());
        }

        this.selectedSquare = null;
        this.selectedLegalMoves = List.of();
        this.hoveredLegalSquare = null;
        indicatorsLayer.getChildren().clear();
        activeIndicatorNodes.clear();

        if (onMoveChosen != null) {
            onMoveChosen.accept(chosen);
        }
    }

    private Optional<PieceType> showPromotionDialog(com.tiqi.tiqichess.core.Color side) {
        final PieceType[] resultHolder = new PieceType[1];

        Stage dialog = new Stage(StageStyle.UTILITY);
        dialog.initModality(Modality.APPLICATION_MODAL);
        if (getScene() != null && getScene().getWindow() != null) {
            dialog.initOwner(getScene().getWindow());
        }
        dialog.setTitle("Phong cấp tốt");
        dialog.setResizable(false);

        Label prompt = new Label("Chọn quân phong cấp");
        prompt.setStyle("-fx-text-fill: #f8fafc; -fx-font-size: 14.5px; -fx-font-weight: bold;");

        HBox buttons = new HBox(UiMetrics.GAP_MD);
        buttons.setAlignment(Pos.CENTER);

        for (PieceType type : PieceType.PROMOTION_TYPES) {
            ImageView iv = new ImageView(spriteSet.getImage(side, type));
            iv.setFitWidth(44);
            iv.setFitHeight(44);
            iv.setPreserveRatio(true);
            iv.setSmooth(false);

            Label name = new Label(type.getVietnameseName());
            name.getStyleClass().add("body-text");

            VBox box = new VBox(4, iv, name);
            box.setAlignment(Pos.CENTER);

            Button btn = new Button();
            btn.setGraphic(box);
            btn.getStyleClass().add("promotion-choice-btn");
            TactileMotion.installButtonPhysics(btn, settings);
            btn.setOnAction(ev -> {
                resultHolder[0] = type;
                dialog.close();
            });
            buttons.getChildren().add(btn);
        }

        VBox root = new VBox(UiMetrics.GAP_LG, prompt, buttons);
        root.setAlignment(Pos.CENTER);
        root.setPadding(new Insets(18));
        root.getStyleClass().add("dialog-surface");

        Scene dialogScene = new Scene(root);
        if (getScene() != null) {
            dialogScene.getStylesheets().addAll(getScene().getStylesheets());
        }
        dialog.setScene(dialogScene);
        dialog.showAndWait();
        return Optional.ofNullable(resultHolder[0]);
    }

    public void render() {
        Square checkedKingSq = null;
        if (position.isInCheck(com.tiqi.tiqichess.core.Color.WHITE)) {
            checkedKingSq = position.getKingSquare(com.tiqi.tiqichess.core.Color.WHITE);
        } else if (position.isInCheck(com.tiqi.tiqichess.core.Color.BLACK)) {
            checkedKingSq = position.getKingSquare(com.tiqi.tiqichess.core.Color.BLACK);
        }

        for (int idx = 0; idx < 64; idx++) {
            Square sq = Square.of(idx);
            StackPane cell = cells[idx];
            cell.getChildren().clear();
            pieceViews[idx] = null;

            Color base = sq.isLightSquare() ? boardTheme.getLightSquare() : boardTheme.getDarkSquare();
            String bgHex = toHex(base);

            if (sq.equals(selectedSquare)) {
                bgHex = toHex(base.interpolate(Color.web("#2c9b68"), 0.48));
            } else if (sq.equals(lastMoveFrom) || sq.equals(lastMoveTo)) {
                bgHex = toHex(base.interpolate(Color.web("#d49b38"), 0.38));
            }
            if (sq.equals(checkedKingSq)) {
                bgHex = toHex(base.interpolate(Color.web("#c94040"), 0.68));
            }
            cell.setStyle("-fx-background-color: " + bgHex + ";");

            int displayCol = flipped ? (7 - sq.file()) : sq.file();
            int displayRow = flipped ? sq.rank() : (7 - sq.rank());
            Color coordColor = sq.isLightSquare() ? boardTheme.getDarkSquare() : boardTheme.getLightSquare();
            if (displayCol == 0) {
                Label rankLbl = new Label(String.valueOf(sq.rankChar()));
                rankLbl.setTextFill(coordColor);
                rankLbl.setStyle("-fx-font-family: '" + AppTypography.MONO_FAMILY + "', monospace; -fx-font-size: 10px; -fx-font-weight: bold;");
                StackPane.setAlignment(rankLbl, Pos.TOP_LEFT);
                StackPane.setMargin(rankLbl, new Insets(2, 0, 0, 3));
                cell.getChildren().add(rankLbl);
            }
            if (displayRow == 7) {
                Label fileLbl = new Label(String.valueOf(sq.fileChar()));
                fileLbl.setTextFill(coordColor);
                fileLbl.setStyle("-fx-font-family: '" + AppTypography.MONO_FAMILY + "', monospace; -fx-font-size: 10px; -fx-font-weight: bold;");
                StackPane.setAlignment(fileLbl, Pos.BOTTOM_RIGHT);
                StackPane.setMargin(fileLbl, new Insets(0, 3, 1, 0));
                cell.getChildren().add(fileLbl);
            }

            Piece piece = position.getPiece(sq);
            boolean hideForDrag = dragging && sq.equals(dragOrigin);
            boolean hideForGlide = glidingDestinations.contains(sq);
            if (piece != null && !hideForGlide) {
                Image img = spriteSet.getImage(piece);
                if (img != null) {
                    ImageView iv = new ImageView(img);
                    iv.setFitWidth(TILE_SIZE * 0.76);
                    iv.setFitHeight(TILE_SIZE * 0.76);
                    iv.setPreserveRatio(true);
                    iv.setSmooth(false);
                    iv.setVisible(!hideForDrag);
                    pieceViews[idx] = iv;
                    cell.getChildren().add(iv);
                }
            }
        }

        drawCoachOverlay();
    }

    private Point2D topLeftOfSquare(Square sq) {
        int col = flipped ? (7 - sq.file()) : sq.file();
        int row = flipped ? sq.rank() : (7 - sq.rank());
        return new Point2D(col * TILE_SIZE, row * TILE_SIZE);
    }

    private void drawCoachOverlay() {
        GraphicsContext gc = coachCanvas.getGraphicsContext2D();
        gc.clearRect(0, 0, BOARD_PX, BOARD_PX);
        if (coachOverlay == null) {
            return;
        }

        // 1. Ô chiếm thêm quyền kiểm soát: nền xanh ngọc + viền liền nét
        for (Square sq : coachOverlay.gainedSquares()) {
            Point2D tl = topLeftOfSquare(sq);
            gc.setFill(Color.rgb(34, 197, 94, 0.22));
            gc.fillRect(tl.getX() + 2, tl.getY() + 2, TILE_SIZE - 4, TILE_SIZE - 4);
            gc.setLineDashes();
            gc.setStroke(Color.web("#22c55e"));
            gc.setLineWidth(2.0);
            gc.strokeRect(tl.getX() + 3, tl.getY() + 3, TILE_SIZE - 6, TILE_SIZE - 6);
        }

        // 2. Ô bỏ lại / điểm cần cảnh giác: nền hổ phách + viền nét đứt
        for (Square sq : coachOverlay.vacatedSquares()) {
            Point2D tl = topLeftOfSquare(sq);
            gc.setFill(Color.rgb(245, 158, 11, 0.20));
            gc.fillRect(tl.getX() + 2, tl.getY() + 2, TILE_SIZE - 4, TILE_SIZE - 4);
            gc.setLineDashes(6.0, 4.0);
            gc.setStroke(Color.web("#f59e0b"));
            gc.setLineWidth(2.0);
            gc.strokeRect(tl.getX() + 3, tl.getY() + 3, TILE_SIZE - 6, TILE_SIZE - 6);
        }
        gc.setLineDashes();

        // 3. Mục tiêu đối phương bị đe dọa: khung góc ngắm chiến thuật đỏ
        for (Square sq : coachOverlay.threatenedSquares()) {
            Point2D tl = topLeftOfSquare(sq);
            gc.setFill(Color.rgb(239, 68, 68, 0.20));
            gc.fillRect(tl.getX() + 2, tl.getY() + 2, TILE_SIZE - 4, TILE_SIZE - 4);
            drawTargetCorners(gc, tl.getX() + 4, tl.getY() + 4, TILE_SIZE - 8, Color.web("#ef4444"));
        }

        // 4. Mũi tên đối thủ chặn / phản công dự kiến (nét đứt cam san hô)
        if (coachOverlay.opponentReplyFrom() != null
                && coachOverlay.opponentReplyTo() != null
                && !coachOverlay.opponentReplyFrom().equals(coachOverlay.opponentReplyTo())) {
            Point2D p1 = centerOfSquare(coachOverlay.opponentReplyFrom());
            Point2D p2 = centerOfSquare(coachOverlay.opponentReplyTo());
            drawStyledArrow(gc, p1.getX(), p1.getY(), p2.getX(), p2.getY(),
                    Color.rgb(251, 113, 133, 0.80), 5.0, 14.5, 10.5, true);
        }

        // 5. Mũi tên bước tiếp theo trong kế hoạch của bạn (nét đứt xanh lam sáng)
        if (coachOverlay.followUpFrom() != null
                && coachOverlay.followUpTo() != null
                && !coachOverlay.followUpFrom().equals(coachOverlay.followUpTo())) {
            Point2D p1 = centerOfSquare(coachOverlay.followUpFrom());
            Point2D p2 = centerOfSquare(coachOverlay.followUpTo());
            drawStyledArrow(gc, p1.getX(), p1.getY(), p2.getX(), p2.getY(),
                    Color.rgb(56, 189, 248, 0.86), 5.8, 15.5, 11.5, true);
        }

        // 6. Mũi tên nước chủ đạo ngay bây giờ (xanh ngọc đậm)
        if (coachOverlay.primaryFrom() != null
                && coachOverlay.primaryTo() != null
                && !coachOverlay.primaryFrom().equals(coachOverlay.primaryTo())) {
            Point2D p1 = centerOfSquare(coachOverlay.primaryFrom());
            Point2D p2 = centerOfSquare(coachOverlay.primaryTo());
            drawStyledArrow(gc, p1.getX(), p1.getY(), p2.getX(), p2.getY(),
                    Color.rgb(34, 197, 94, 0.90), 8.5, 19.0, 14.0, false);
        }
    }

    private static void drawTargetCorners(GraphicsContext gc, double x, double y, double size, Color color) {
        double arm = 11.0;
        gc.setLineDashes();
        gc.setStroke(color);
        gc.setLineWidth(2.6);
        gc.strokeLine(x, y, x + arm, y);
        gc.strokeLine(x, y, x, y + arm);
        gc.strokeLine(x + size - arm, y, x + size, y);
        gc.strokeLine(x + size, y, x + size, y + arm);
        gc.strokeLine(x, y + size - arm, x, y + size);
        gc.strokeLine(x, y + size, x + arm, y + size);
        gc.strokeLine(x + size - arm, y + size, x + size, y + size);
        gc.strokeLine(x + size, y + size - arm, x + size, y + size);
    }

    private static Color resolveAnnotationColor(javafx.scene.input.MouseEvent e) {
        if (e.isControlDown()) {
            return ARROW_GREEN;
        }
        if (e.isShiftDown()) {
            return ARROW_RED;
        }
        if (e.isAltDown()) {
            return ARROW_BLUE;
        }
        return ARROW_AMBER;
    }

    private void drawUserAnnotations() {
        GraphicsContext gc = userAnnotationCanvas.getGraphicsContext2D();
        gc.clearRect(0, 0, BOARD_PX, BOARD_PX);

        // 1. Tô các ô được nhấp chuột phải đánh dấu
        for (Map.Entry<Square, Color> entry : userHighlightedSquares.entrySet()) {
            Point2D tl = topLeftOfSquare(entry.getKey());
            Color base = entry.getValue();
            gc.setFill(Color.color(base.getRed(), base.getGreen(), base.getBlue(), 0.42));
            gc.fillRect(tl.getX(), tl.getY(), TILE_SIZE, TILE_SIZE);
            gc.setStroke(Color.color(base.getRed(), base.getGreen(), base.getBlue(), 0.88));
            gc.setLineWidth(2.4);
            gc.strokeRect(tl.getX() + 1.5, tl.getY() + 1.5, TILE_SIZE - 3.0, TILE_SIZE - 3.0);
        }

        // 2. Vẽ các mũi tên chuột phải đã chốt
        for (UserArrow arrow : userArrows) {
            drawChessVectorArrow(gc, arrow.from(), arrow.to(), arrow.color(), 9.2, 20.0, 14.5, false);
        }

        // 3. Vẽ mũi tên xem trước trực tiếp khi đang giữ-kéo chuột phải
        if (rightDragOrigin != null && rightDragHover != null) {
            if (rightDragHover.equals(rightDragOrigin)) {
                Point2D tl = topLeftOfSquare(rightDragOrigin);
                gc.setFill(Color.color(rightDragColor.getRed(), rightDragColor.getGreen(), rightDragColor.getBlue(), 0.30));
                gc.fillRect(tl.getX(), tl.getY(), TILE_SIZE, TILE_SIZE);
            } else {
                Color previewColor = Color.color(
                        rightDragColor.getRed(), rightDragColor.getGreen(), rightDragColor.getBlue(), 0.62
                );
                drawChessVectorArrow(gc, rightDragOrigin, rightDragHover, previewColor, 9.2, 20.0, 14.5, false);
            }
        }
    }

    /**
     * Vẽ mũi tên chuẩn Chess.com: tự động gập vuông góc chữ L khi khoảng cách là nước đi của quân Mã
     * ({@code (1,2)} hoặc {@code (2,1)}), còn lại vẽ mũi tên thẳng/chéo sắc nét.
     */
    private void drawChessVectorArrow(
            GraphicsContext gc,
            Square from,
            Square to,
            Color arrowColor,
            double shaftWidth,
            double headLen,
            double headWidth,
            boolean dashed
    ) {
        if (from == null || to == null || from.equals(to)) {
            return;
        }
        Point2D p1 = centerOfSquare(from);
        Point2D p2 = centerOfSquare(to);
        int df = Math.abs(to.file() - from.file());
        int dr = Math.abs(to.rank() - from.rank());

        if ((df == 1 && dr == 2) || (df == 2 && dr == 1)) {
            // Mũi tên chữ L kiểu Chess.com: đi theo cạnh dài 2 ô trước rồi bẻ góc 90 độ vào ô đích
            double elbowX = (dr == 2) ? p1.getX() : p2.getX();
            double elbowY = (dr == 2) ? p2.getY() : p1.getY();

            double seg2Dx = p2.getX() - elbowX;
            double seg2Dy = p2.getY() - elbowY;
            double seg2Len = Math.hypot(seg2Dx, seg2Dy);
            if (seg2Len < 1.0) return;
            double ux = seg2Dx / seg2Len;
            double uy = seg2Dy / seg2Len;

            double lineEndX = p2.getX() - ux * (headLen * 0.72);
            double lineEndY = p2.getY() - uy * (headLen * 0.72);

            if (dashed) {
                gc.setLineDashes(8.0, 5.5);
            } else {
                gc.setLineDashes();
            }
            gc.setStroke(arrowColor);
            gc.setLineWidth(shaftWidth);
            gc.setLineJoin(javafx.scene.shape.StrokeLineJoin.ROUND);
            gc.setLineCap(javafx.scene.shape.StrokeLineCap.ROUND);
            gc.strokePolyline(
                    new double[]{p1.getX(), elbowX, lineEndX},
                    new double[]{p1.getY(), elbowY, lineEndY},
                    3
            );
            gc.setLineDashes();

            double px = -uy;
            double py = ux;
            double baseX = p2.getX() - ux * headLen;
            double baseY = p2.getY() - uy * headLen;
            double[] xs = {p2.getX(), baseX + px * headWidth, baseX - px * headWidth};
            double[] ys = {p2.getY(), baseY + py * headWidth, baseY - py * headWidth};
            gc.setFill(arrowColor);
            gc.fillPolygon(xs, ys, 3);
            return;
        }

        drawStyledArrow(gc, p1.getX(), p1.getY(), p2.getX(), p2.getY(),
                arrowColor, shaftWidth, headLen, headWidth, dashed);
    }

    private static void drawStyledArrow(
            GraphicsContext gc,
            double x1,
            double y1,
            double x2,
            double y2,
            Color arrowColor,
            double shaftWidth,
            double headLen,
            double headWidth,
            boolean dashed
    ) {
        double dx = x2 - x1;
        double dy = y2 - y1;
        double len = Math.hypot(dx, dy);
        if (len < 1.0) return;

        double ux = dx / len;
        double uy = dy / len;

        double lineEndX = x2 - ux * (headLen * 0.72);
        double lineEndY = y2 - uy * (headLen * 0.72);

        if (dashed) {
            gc.setLineDashes(8.0, 5.5);
        } else {
            gc.setLineDashes();
        }
        gc.setStroke(arrowColor);
        gc.setLineWidth(shaftWidth);
        gc.strokeLine(x1, y1, lineEndX, lineEndY);
        gc.setLineDashes();

        double px = -uy;
        double py = ux;
        double baseX = x2 - ux * headLen;
        double baseY = y2 - uy * headLen;

        double[] xs = {x2, baseX + px * headWidth, baseX - px * headWidth};
        double[] ys = {y2, baseY + py * headWidth, baseY - py * headWidth};
        gc.setFill(arrowColor);
        gc.fillPolygon(xs, ys, 3);
    }

    private static String toHex(Color c) {
        return String.format("#%02X%02X%02X",
                (int) Math.round(c.getRed() * 255),
                (int) Math.round(c.getGreen() * 255),
                (int) Math.round(c.getBlue() * 255));
    }
}
