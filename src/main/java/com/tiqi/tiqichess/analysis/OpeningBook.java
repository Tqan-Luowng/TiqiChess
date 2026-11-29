package com.tiqi.tiqichess.analysis;

import com.tiqi.tiqichess.core.Fen;
import com.tiqi.tiqichess.core.Game;
import com.tiqi.tiqichess.core.PlayedMove;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Cây lý thuyết Khai cuộc ECO (Opening Tree V2):
 * <ul>
 *   <li>Nhận diện tên khai cuộc theo thời gian thực khi đang đánh.</li>
 *   <li>Đề xuất các bước triển khai lý thuyết kế tiếp ({@code nextTheoryMoves} kèm chuỗi mẫu).</li>
 *   <li>Gợi ý các nhánh rẽ / đổi hướng khai cuộc ({@code switchOptions}) ngay tại thế cờ hiện tại hoặc nút rẽ gần nhất.</li>
 * </ul>
 */
public final class OpeningBook {

    public record OpeningContinuation(
            String moveSan,
            String moveUci,
            String resultingOpeningName,
            String sampleFollowUp
    ) {
    }

    public record OpeningContext(
            String currentOpeningName,
            boolean inTheoryNow,
            String strategicSummary,
            List<OpeningContinuation> nextTheoryMoves,
            List<OpeningContinuation> switchOptions
    ) {
    }

    private static final class EdgeBuilder {
        final String moveSan;
        final String moveUci;
        final String targetPosKey;
        String namedOpening;
        String sampleFollowUp = "";

        EdgeBuilder(String moveSan, String moveUci, String targetPosKey, String namedOpening) {
            this.moveSan = moveSan;
            this.moveUci = moveUci;
            this.targetPosKey = targetPosKey;
            this.namedOpening = namedOpening;
        }
    }

    private static final Map<String, String> POSITION_TO_OPENING = new LinkedHashMap<>();
    private static final Map<String, Map<String, EdgeBuilder>> POSITION_EDGES = new LinkedHashMap<>();

    static {
        // ---- Khai cuộc cánh Vua (1. e4) ----
        register("King's Pawn Opening", "e4");
        register("Open Game", "e4", "e5");
        register("King's Knight Opening", "e4", "e5", "Nf3");
        register("Italian Game", "e4", "e5", "Nf3", "Nc6", "Bc4");
        register("Italian Game: Giuoco Piano", "e4", "e5", "Nf3", "Nc6", "Bc4", "Bc5");
        register("Italian Game: Giuoco Pianissimo", "e4", "e5", "Nf3", "Nc6", "Bc4", "Bc5", "c3", "Nf6", "d3", "d6", "O-O");
        register("Italian Game: Center Attack", "e4", "e5", "Nf3", "Nc6", "Bc4", "Bc5", "c3", "Nf6", "d4", "exd4", "cxd4", "Bb4+");
        register("Italian Game: Evans Gambit", "e4", "e5", "Nf3", "Nc6", "Bc4", "Bc5", "b4", "Bxb4", "c3", "Ba5", "d4");
        register("Italian Game: Two Knights Defense", "e4", "e5", "Nf3", "Nc6", "Bc4", "Nf6");
        register("Italian Game: Quiet d3 System", "e4", "e5", "Nf3", "Nc6", "Bc4", "Nf6", "d3", "Be7", "O-O", "O-O");
        register("Italian Game: Fried Liver Attack", "e4", "e5", "Nf3", "Nc6", "Bc4", "Nf6", "Ng5", "d5", "exd5", "Nxd5", "Nxf7");
        register("Italian Game: Polerio Defense", "e4", "e5", "Nf3", "Nc6", "Bc4", "Nf6", "Ng5", "d5", "exd5", "Na5", "Bb5+", "c6");
        register("Ruy Lopez (Spanish Opening)", "e4", "e5", "Nf3", "Nc6", "Bb5");
        register("Ruy Lopez: Morphy Defense", "e4", "e5", "Nf3", "Nc6", "Bb5", "a6", "Ba4", "Nf6", "O-O", "Be7", "Re1", "b5", "Bb3");
        register("Ruy Lopez: Berlin Defense", "e4", "e5", "Nf3", "Nc6", "Bb5", "Nf6", "O-O", "Nxe4", "d4", "Nd6");
        register("Ruy Lopez: Exchange Variation", "e4", "e5", "Nf3", "Nc6", "Bb5", "a6", "Bxc6", "dxc6", "O-O");
        register("Scotch Game", "e4", "e5", "Nf3", "Nc6", "d4", "exd4", "Nxd4", "Nf6", "Nxc6", "bxc6");
        register("Scotch Gambit", "e4", "e5", "Nf3", "Nc6", "d4", "exd4", "Bc4", "Bc5", "c3");
        register("Four Knights Game", "e4", "e5", "Nf3", "Nc6", "Nc3", "Nf6", "Bb5", "Bb4", "O-O", "O-O");
        register("Petroff's Defense", "e4", "e5", "Nf3", "Nf6", "Nxe5", "d6", "Nf3", "Nxe4", "d4", "d5");
        register("Philidor Defense", "e4", "e5", "Nf3", "d6", "d4", "Nf6", "Nc3", "Nbd7");
        register("Vienna Game", "e4", "e5", "Nc3", "Nf6", "f4", "d5", "fxe5", "Nxe4");
        register("Bishop's Opening", "e4", "e5", "Bc4", "Nf6", "d3", "c6", "Nf3", "d5");
        register("King's Gambit", "e4", "e5", "f4", "exf4", "Nf3", "g5", "Bc4");
        register("King's Gambit Declined", "e4", "e5", "f4", "Bc5", "Nf3", "d6");

        // ---- Phòng thủ Sicilian (1. e4 c5) ----
        register("Sicilian Defense", "e4", "c5");
        register("Sicilian Defense: Open", "e4", "c5", "Nf3", "d6", "d4", "cxd4", "Nxd4", "Nf6", "Nc3");
        register("Sicilian Defense: Najdorf", "e4", "c5", "Nf3", "d6", "d4", "cxd4", "Nxd4", "Nf6", "Nc3", "a6", "Be3", "e5");
        register("Sicilian Defense: Dragon", "e4", "c5", "Nf3", "d6", "d4", "cxd4", "Nxd4", "Nf6", "Nc3", "g6", "Be3", "Bg7", "f3");
        register("Sicilian Defense: Classical", "e4", "c5", "Nf3", "d6", "d4", "cxd4", "Nxd4", "Nf6", "Nc3", "Nc6", "Bg5");
        register("Sicilian Defense: Sveshnikov", "e4", "c5", "Nf3", "Nc6", "d4", "cxd4", "Nxd4", "Nf6", "Nc3", "e5", "Ndb5", "d6");
        register("Sicilian Defense: Rossolimo", "e4", "c5", "Nf3", "Nc6", "Bb5", "g6", "O-O", "Bg7");
        register("Sicilian Defense: Alapin", "e4", "c5", "c3", "Nf6", "e5", "Nd5", "d4", "cxd4", "Nf3");
        register("Sicilian Defense: Closed", "e4", "c5", "Nc3", "Nc6", "g3", "g6", "Bg2", "Bg7", "d3");
        register("Sicilian Defense: Grand Prix Attack", "e4", "c5", "Nc3", "Nc6", "f4", "g6", "Nf3", "Bg7");
        register("Sicilian Defense: Smith-Morra Gambit", "e4", "c5", "d4", "cxd4", "c3", "dxc3", "Nxc3");

        // ---- Phòng thủ Pháp, Caro-Kann, Scandinavian, Pirc ----
        register("French Defense", "e4", "e6", "d4", "d5");
        register("French Defense: Advance", "e4", "e6", "d4", "d5", "e5", "c5", "c3", "Nc6", "Nf3", "Qb6");
        register("French Defense: Exchange", "e4", "e6", "d4", "d5", "exd5", "exd5", "Nf3", "Bd6");
        register("French Defense: Classical", "e4", "e6", "d4", "d5", "Nc3", "Nf6", "Bg5", "Be7", "e5");
        register("French Defense: Winawer", "e4", "e6", "d4", "d5", "Nc3", "Bb4", "e5", "c5", "a3");
        register("French Defense: Tarrasch", "e4", "e6", "d4", "d5", "Nd2", "Nf6", "e5", "Nfd7");
        register("Caro-Kann Defense", "e4", "c6", "d4", "d5");
        register("Caro-Kann Defense: Advance", "e4", "c6", "d4", "d5", "e5", "Bf5", "Nf3", "e6");
        register("Caro-Kann Defense: Classical", "e4", "c6", "d4", "d5", "Nc3", "dxe4", "Nxe4", "Bf5", "Ng3", "Bg6");
        register("Caro-Kann Defense: Exchange", "e4", "c6", "d4", "d5", "exd5", "cxd5", "Bd3", "Nc6");
        register("Caro-Kann Defense: Fantasy Variation", "e4", "c6", "d4", "d5", "f3", "dxe4", "fxe4");
        register("Scandinavian Defense", "e4", "d5", "exd5", "Qxd5", "Nc3", "Qa5", "d4", "Nf6");
        register("Scandinavian Defense: Modern", "e4", "d5", "exd5", "Nf6", "d4", "Nxd5", "Nf3");
        register("Pirc Defense", "e4", "d6", "d4", "Nf6", "Nc3", "g6", "Nf3", "Bg7");
        register("Austrian Attack (vs Pirc)", "e4", "d6", "d4", "Nf6", "Nc3", "g6", "f4", "Bg7", "Nf3");
        register("Alekhine's Defense", "e4", "Nf6", "e5", "Nd5", "d4", "d6", "Nf3");
        register("Modern Defense", "e4", "g6", "d4", "Bg7", "Nc3", "d6");

        // ---- Khai cuộc cánh Hậu (1. d4) ----
        register("Queen's Pawn Opening", "d4");
        register("Closed Game", "d4", "d5");
        register("Queen's Gambit", "d4", "d5", "c4");
        register("Queen's Gambit Declined", "d4", "d5", "c4", "e6", "Nc3", "Nf6", "Bg5", "Be7", "e3", "O-O");
        register("Queen's Gambit: Exchange Variation", "d4", "d5", "c4", "e6", "Nc3", "Nf6", "cxd5", "exd5", "Bg5");
        register("Queen's Gambit Accepted", "d4", "d5", "c4", "dxc4", "Nf3", "Nf6", "e3", "e6", "Bxc4");
        register("Slav Defense", "d4", "d5", "c4", "c6", "Nf3", "Nf6", "Nc3", "dxc4", "a4");
        register("Semi-Slav Defense", "d4", "d5", "c4", "c6", "Nf3", "Nf6", "Nc3", "e6", "Bg5");
        register("London System", "d4", "d5", "Bf4", "Nf6", "e3", "e6", "Nf3", "c5", "c3");
        register("London System (vs Nf6)", "d4", "Nf6", "Bf4", "d5", "e3", "c5", "c3", "Nc6", "Nd2");
        register("Jobava London System", "d4", "d5", "Nc3", "Nf6", "Bf4", "e6", "Nb5");
        register("Trompowsky Attack", "d4", "Nf6", "Bg5", "Ne4", "Bf4", "d5");
        register("Indian Defense", "d4", "Nf6", "c4");
        register("King's Indian Defense", "d4", "Nf6", "c4", "g6", "Nc3", "Bg7", "e4", "d6", "Nf3", "O-O", "Be2", "e5");
        register("Grünfeld Defense", "d4", "Nf6", "c4", "g6", "Nc3", "d5", "cxd5", "Nxd5", "e4", "Nxc3", "bxc3");
        register("Nimzo-Indian Defense", "d4", "Nf6", "c4", "e6", "Nc3", "Bb4", "e3", "O-O", "Bd3");
        register("Queen's Indian Defense", "d4", "Nf6", "c4", "e6", "Nf3", "b6", "g3", "Bb7", "Bg2");
        register("Catalan Opening", "d4", "Nf6", "c4", "e6", "g3", "d5", "Bg2", "Be7", "Nf3", "O-O", "O-O");
        register("Benoni Defense", "d4", "Nf6", "c4", "c5", "d5", "e6", "Nc3", "exd5", "cxd5", "d6");
        register("Benko Gambit", "d4", "Nf6", "c4", "c5", "d5", "b5", "cxb5", "a6");
        register("Dutch Defense", "d4", "f5", "g3", "Nf6", "Bg2", "e6", "Nf3", "Be7");

        // ---- Khai cuộc cánh (1. c4, 1. Nf3, 1. f4, 1. b3) ----
        register("English Opening", "c4", "e5", "Nc3", "Nf6", "Nf3", "Nc6", "g3");
        register("English Opening: Symmetrical", "c4", "c5", "Nc3", "Nc6", "g3", "g6", "Bg2", "Bg7");
        register("Réti Opening", "Nf3", "d5", "c4", "e6", "g3", "Nf6", "Bg2", "Be7");
        register("King's Indian Attack", "Nf3", "d5", "g3", "Nf6", "Bg2", "e6", "O-O", "Be7", "d3");
        register("Bird's Opening", "f4", "d5", "Nf3", "Nf6", "e3", "g6");
        register("Nimzo-Larsen Attack", "b3", "e5", "Bb2", "Nc6", "e3", "Nf6");

        // ---- Biến sắc sảo cho hệ thống Bot Nhân cách (Wayward Queen / Traxler / Albin) ----
        register("Wayward Queen Attack", "e4", "e5", "Qh5", "Nc6", "Bc4", "g6", "Qf3", "Nf6");
        register("Scholar's Mate Setup", "e4", "e5", "Bc4", "Nc6", "Qh5", "g6", "Qf3", "Nf6");
        register("Two Knights: Traxler Counterattack", "e4", "e5", "Nf3", "Nc6", "Bc4", "Nf6", "Ng5", "Bc5");
        register("Albin Countergambit", "d4", "d5", "c4", "e5", "dxe5", "d4");
    }

    private OpeningBook() {
    }

    private static void register(String name, String... sanMoves) {
        Game g = new Game();
        String prevKey = positionKey(g.getStartFen());
        for (int i = 0; i < sanMoves.length; i++) {
            PlayedMove pm = g.playSan(sanMoves[i], 0);
            String afterKey = positionKey(pm.fenAfter());

            if (i == sanMoves.length - 1) {
                POSITION_TO_OPENING.put(afterKey, name);
            } else {
                POSITION_TO_OPENING.putIfAbsent(afterKey, name);
            }

            Map<String, EdgeBuilder> outgoing = POSITION_EDGES.computeIfAbsent(prevKey, k -> new LinkedHashMap<>());
            EdgeBuilder edge = outgoing.get(pm.uci());
            if (edge == null) {
                edge = new EdgeBuilder(pm.san(), pm.uci(), afterKey, name);
                outgoing.put(pm.uci(), edge);
            } else if (i == sanMoves.length - 1) {
                edge.namedOpening = name;
            }

            // Ghi lại tối đa 3 nước tiếp theo làm chuỗi minh họa triển khai
            StringBuilder sample = new StringBuilder();
            for (int j = i + 1; j < sanMoves.length && j <= i + 3; j++) {
                if (!sample.isEmpty()) sample.append(' ');
                sample.append(sanMoves[j]);
            }
            if (!sample.isEmpty() && edge.sampleFollowUp.isEmpty()) {
                edge.sampleFollowUp = sample.toString();
            }

            prevKey = afterKey;
        }
    }

    /**
     * Trả về tên khai cuộc nếu thế cờ sau nước đi khớp lý thuyết ECO trong bảng khai cuộc.
     */
    public static Optional<String> lookupOpening(String fenAfter, int ply) {
        if (fenAfter == null || ply > 28) {
            return Optional.empty();
        }
        return Optional.ofNullable(POSITION_TO_OPENING.get(positionKey(fenAfter)));
    }

    /**
     * Trả về toàn bộ các nhánh lý thuyết tiếp theo từ thế cờ hiện tại (dùng cho Tủ Khai cuộc Nhân vật Bot).
     */
    public static List<OpeningContinuation> continuationsAt(String startFen, List<PlayedMove> moves) {
        if (!Fen.START_FEN.equals(startFen)) {
            return List.of();
        }
        String key = (moves == null || moves.isEmpty())
                ? positionKey(Fen.START_FEN)
                : positionKey(moves.getLast().fenAfter());
        return continuationsFromKey(key);
    }

    /**
     * Phân tích trạng thái khai cuộc thời gian thực cho ván đấu hiện tại:
     * cho biết tên khai cuộc đang dùng, hướng triển khai tiếp theo và các nhánh rẽ nếu người chơi muốn đổi khai cuộc.
     */
    public static OpeningContext inspectGame(String startFen, List<PlayedMove> moves) {
        if (!Fen.START_FEN.equals(startFen)) {
            return new OpeningContext("Thế cờ tùy chỉnh", false,
                    "Ván đấu bắt đầu từ thế cờ FEN tùy chỉnh.", List.of(), List.of());
        }

        if (moves == null || moves.isEmpty()) {
            List<OpeningContinuation> starters = continuationsFromKey(positionKey(Fen.START_FEN));
            List<OpeningContinuation> main = starters.isEmpty() ? List.of() : List.of(starters.getFirst());
            List<OpeningContinuation> switches = starters.size() > 1 ? starters.subList(1, Math.min(5, starters.size())) : List.of();
            return new OpeningContext(
                    "Thế khởi đầu chuẩn",
                    true,
                    "Chưa đi nước mở màn — bạn có thể chiếm trung tâm trực diện bằng 1.e4, chơi chắc chắn với 1.d4, hoặc đánh linh hoạt 1.c4 / 1.Nf3.",
                    main,
                    switches
            );
        }

        String lastKnownName = null;
        boolean stillInBook = true;
        String lastBookParentKey = positionKey(Fen.START_FEN);
        String lastBookChosenUci = null;

        for (int i = 0; i < moves.size(); i++) {
            PlayedMove pm = moves.get(i);
            Optional<String> opt = lookupOpening(pm.fenAfter(), pm.ply());
            if (stillInBook && opt.isPresent()) {
                lastKnownName = opt.get();
                lastBookParentKey = i == 0 ? positionKey(Fen.START_FEN) : positionKey(moves.get(i - 1).fenAfter());
                lastBookChosenUci = pm.uci();
            } else {
                stillInBook = false;
            }
        }

        String currentKey = positionKey(moves.getLast().fenAfter());
        List<OpeningContinuation> currentOutgoing = continuationsFromKey(currentKey);

        String displayOpening = lastKnownName != null ? lastKnownName : "Khai cuộc tự do";
        String summary = describeOpeningStrategy(displayOpening, stillInBook);

        List<OpeningContinuation> mainMoves = new ArrayList<>();
        List<OpeningContinuation> switchMoves = new ArrayList<>();

        if (!currentOutgoing.isEmpty()) {
            // Nước đầu tiên giữ mạch khai cuộc hiện tại; các nước khác là nhánh rẽ đổi biến / đổi khai cuộc
            mainMoves.add(currentOutgoing.getFirst());
            for (int i = 1; i < currentOutgoing.size() && switchMoves.size() < 4; i++) {
                switchMoves.add(currentOutgoing.get(i));
            }
        }

        // Nếu tại thế hiện tại chỉ còn 1 mạch thẳng nhưng ở nước trước có ngã rẽ đổi khai cuộc, bổ sung gợi ý tham khảo
        if (switchMoves.isEmpty() && lastBookChosenUci != null) {
            for (OpeningContinuation sibling : continuationsFromKey(lastBookParentKey)) {
                if (!sibling.moveUci().equalsIgnoreCase(lastBookChosenUci) && switchMoves.size() < 3) {
                    switchMoves.add(sibling);
                }
            }
        }

        return new OpeningContext(
                displayOpening,
                stillInBook,
                summary,
                List.copyOf(mainMoves),
                List.copyOf(switchMoves)
        );
    }

    private static List<OpeningContinuation> continuationsFromKey(String posKey) {
        Map<String, EdgeBuilder> map = POSITION_EDGES.get(posKey);
        if (map == null || map.isEmpty()) {
            return List.of();
        }
        List<OpeningContinuation> list = new ArrayList<>(map.size());
        for (EdgeBuilder e : map.values()) {
            String targetName = POSITION_TO_OPENING.getOrDefault(e.targetPosKey, e.namedOpening);
            list.add(new OpeningContinuation(e.moveSan, e.moveUci, targetName, e.sampleFollowUp));
        }
        return list;
    }

    private static String describeOpeningStrategy(String openingName, boolean inTheoryNow) {
        String lower = openingName.toLowerCase();
        String idea;
        if (lower.contains("evans gambit")) {
            idea = "Thí Tốt cánh b4 để chiếm trung tâm thần tốc bằng c3 + d4 và mở đường chéo tấn công thẳng vào f7.";
        } else if (lower.contains("fried liver")) {
            idea = "Đòn tấn công sắc bén nhắm thẳng vào điểm yếu f7 buộc Vua đối phương phải bước ra giữa bàn cờ.";
        } else if (lower.contains("italian")) {
            idea = "Phát triển Tượng c4 nhắm vào ô yếu f7, chuẩn bị c3–d4 xây trung tâm vững hoặc d3–O-O đánh vị trí bền bỉ.";
        } else if (lower.contains("ruy lopez")) {
            idea = "Gây sức ép gián tiếp lên trung tâm e5 qua Mã c6, nhập thành sớm rồi đưa Xe ra e1 và củng cố c3–d4.";
        } else if (lower.contains("scotch")) {
            idea = "Đập vỡ trung tâm ngay ở nước thứ 3 bằng d4 để mở thoáng đường cho Tượng và Hậu hoạt động sớm.";
        } else if (lower.contains("sicilian")) {
            idea = "Thế trận bất đối xứng giàu tính đối kháng: Trắng thường tấn công cánh Vua (Be3, f3, g4), Đen phản công mạnh dọc cột nửa mở c.";
        } else if (lower.contains("french")) {
            idea = "Đen dựng tường Tốt e6–d5 chắc chắn rồi dùng c5 và Qb6 công phá gốc dây xích Tốt d4 của Trắng.";
        } else if (lower.contains("caro-kann")) {
            idea = "Cấu trúc phòng thủ siêu bền e6–d5–c6 mà vẫn đưa được Tượng ô sáng ra ngoài dây xích Tốt trước khi đóng e6.";
        } else if (lower.contains("queen's gambit") || lower.contains("slav")) {
            idea = "Tranh chấp quyền kiểm soát trung tâm d5 bằng Tốt c4, phát triển Mã c3/f3 và đặt Xe lên cột c/d.";
        } else if (lower.contains("london")) {
            idea = "Hệ thống tam giác Tốt c3–d4–e3 cực kỳ vững chắc kết hợp Tượng f4 kiểm soát đường chéo h2–b8 và ô e5.";
        } else if (lower.contains("king's indian") || lower.contains("pirc") || lower.contains("modern")) {
            idea = "Nhường trung tâm tạm thời để Tượng kiểm soát từ xa trên đường chéo lớn g7, sau đó phản kích bằng e5 hoặc c5.";
        } else if (lower.contains("nimzo") || lower.contains("catalan") || lower.contains("indian")) {
            idea = "Kiểm soát các ô trung tâm bằng lực lượng quân nhẹ và áp lực đường chéo thay vì dâng Tốt cố định sớm.";
        } else if (lower.contains("english") || lower.contains("réti")) {
            idea = "Khai cuộc cánh linh hoạt kiểm soát ô d5 từ xa, rất dễ chuyển thế (transpose) sang Gambit Hậu hoặc Catalan.";
        } else {
            idea = "Ưu tiên đưa Mã và Tượng ra trung tâm, nhập thành sớm an toàn cho Vua rồi nối thông hai Xe.";
        }
        return inTheoryNow ? idea : ("Đã rẽ khỏi sách lý thuyết (" + openingName + "). " + idea);
    }

    private static String positionKey(String fen) {
        String[] parts = fen.trim().split("\\s+");
        if (parts.length < 3) {
            return fen.trim();
        }
        return parts[0] + " " + parts[1] + " " + parts[2];
    }
}
