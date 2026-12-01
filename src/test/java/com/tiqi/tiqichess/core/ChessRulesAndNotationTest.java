package com.tiqi.tiqichess.core;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Kiểm thử chi tiết các ca hiếm của luật cờ vua, kết thúc ván, FEN round-trip, SAN và PGN (mục 13 Spec).
 */
class ChessRulesAndNotationTest {

    @Test
    void cannotCastleThroughAttackedSquare() {
        // Xe đen ở f8 khống chế ô f1 -> Trắng không được O-O (nhưng vẫn được O-O-O vì e1,d1,c1 an toàn)
        Position pos = Fen.parse("4k2r/8/8/8/8/8/8/R3K2R w KQk - 0 1");
        // Đưa xe đen về f8
        pos = Fen.parse("4kr2/8/8/8/8/8/8/R3K2R w KQ - 0 1");
        List<Move> moves = MoveGenerator.generateLegalMoves(pos);

        assertFalse(moves.stream().anyMatch(m -> m.toUci().equals("e1g1")), "Không được nhập thành đi qua ô f1 đang bị chiếu");
        assertTrue(moves.stream().anyMatch(m -> m.toUci().equals("e1c1")), "Cánh hậu không bị khống chế nên vẫn được O-O-O");
    }

    @Test
    void capturingCornerRookRevokesOpponentCastlingRight() {
        // Tượng trắng ở b2 ăn Xe đen ở h8 -> Đen mất quyền nhập thành cánh vua 'k', giữ 'q'
        Position pos = Fen.parse("r3k2r/8/8/8/8/8/1B6/4K3 w kq - 0 1");
        Move captureRook = MoveGenerator.findLegalMoveByUci(pos, "b2h8");
        assertNotNull(captureRook);
        pos.makeMove(captureRook);
        assertFalse(pos.canCastle(Position.CASTLE_BLACK_KING), "Xe h8 bị ăn phải xóa quyền nhập thành cánh vua của Đen");
        assertTrue(pos.canCastle(Position.CASTLE_BLACK_QUEEN), "Quyền nhập thành cánh hậu của Đen vẫn còn");
    }

    @Test
    void enPassantExposingHorizontalRookPinIsIllegal() {
        // Vua trắng ở a5, tốt trắng ở b5, tốt đen vừa đi c7-c5 (ep = c6), Xe đen ở h5:
        // Nếu tốt trắng ăn qua đường bxc6 e.p. thì cả b5 và c5 đều trống, lộ mặt Vua a5 trước Xe h5 -> BẤT HỢP LỆ!
        Position pos = Fen.parse("8/8/8/KPp4r/8/8/8/7k w - c6 0 1");
        Move illegalEp = MoveGenerator.findLegalMoveByUci(pos, "b5c6");
        assertNull(illegalEp, "Bắt tốt qua đường làm lộ Vua theo hàng ngang phải bị loại bỏ");
    }

    @Test
    void promotionWithCaptureGeneratesFourChoices() {
        Position pos = Fen.parse("1n2k3/P7/8/8/8/8/8/4K3 w - - 0 1");
        List<Move> moves = MoveGenerator.generateLegalMovesFrom(pos, Square.fromAlgebraic("a7"));
        // 4 nước phong cấp thẳng a7a8(q/r/b/n) + 4 nước ăn Mã phong cấp a7b8(q/r/b/n) = 8 nước
        assertEquals(8, moves.size());
    }

    @Test
    void foolsMateCheckmateAndPgnExport() {
        Game game = new Game();
        game.playSan("f3", 100);
        game.playSan("e5", 100);
        game.playSan("g4", 100);
        PlayedMove mateMove = game.playSan("Qh4#", 120);

        assertTrue(game.isOver());
        assertEquals(GameResult.BLACK_WIN, game.getResult());
        assertEquals(Termination.CHECKMATE, game.getTermination());
        assertEquals("Qh4#", mateMove.san());
        assertTrue(mateMove.mate());

        String pgn = Pgn.export(game, "Alice", "Bot", "UnitTest");
        assertTrue(pgn.contains("1. f3 e5 2. g4 Qh4# 0-1"));
    }

    @Test
    void stalemateDetection() {
        Game game = new Game("7k/5K2/8/8/8/8/8/6Q1 w - - 0 1");
        game.playUci("g1g6", 50); // Hậu g6 làm Vua đen h8 hết nước đi nhưng không bị chiếu
        assertTrue(game.isOver());
        assertEquals(GameResult.DRAW, game.getResult());
        assertEquals(Termination.STALEMATE, game.getTermination());
    }

    @Test
    void insufficientMaterialCases() {
        assertTrue(Fen.parse("8/8/4k3/8/8/4K3/8/8 w - - 0 1").hasInsufficientMaterial(), "K vs K");
        assertTrue(Fen.parse("8/8/4k3/8/3N4/4K3/8/8 w - - 0 1").hasInsufficientMaterial(), "K+N vs K");
        assertTrue(Fen.parse("8/8/4k3/8/3B4/4K3/8/8 w - - 0 1").hasInsufficientMaterial(), "K+B vs K");
        // Hai tượng đứng ở c1 (dark: file 2 + rank 0 = 2 chẵn) và f8 (dark: file 5 + rank 7 = 12 chẵn) -> cùng màu ô!
        assertTrue(Fen.parse("5b2/8/4k3/8/8/4K3/8/2B5 w - - 0 1").hasInsufficientMaterial(), "K+B vs K+B cùng màu ô");
        // Hai tượng khác màu ô (c1 tối, c8 sáng) -> VẪN ĐỦ QUÂN chiếu hết theo FIDE
        assertFalse(Fen.parse("2b5/8/4k3/8/8/4K3/8/2B5 w - - 0 1").hasInsufficientMaterial(), "K+B vs K+B khác màu ô");
    }

    @Test
    void threefoldRepetitionAndFiftyMoveRule() {
        Game game = new Game();
        // Lặp thế cờ khởi đầu đủ 3 lần (lần 1 lúc bắt đầu, lần 2 sau 4 ply, lần 3 sau 8 ply)
        String[] cycle = {"g1f3", "g8f6", "f3g1", "f6g8", "g1f3", "g8f6", "f3g1", "f6g8"};
        for (String uci : cycle) {
            game.playUci(uci, 10);
        }
        assertTrue(game.isOver());
        assertEquals(Termination.THREEFOLD, game.getTermination());

        // Luật 50 nước (halfmoveClock đạt 100 sau một nước không ăn quân, không đi tốt)
        Game fifty = new Game("8/8/4k3/8/8/4K3/8/R7 w - - 99 70");
        fifty.playUci("a1a2", 10);
        assertTrue(fifty.isOver());
        assertEquals(Termination.FIFTY_MOVE, fifty.getTermination());
    }

    @Test
    void fenRoundTripAndSanDisambiguation() {
        String complexFen = "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 4 12";
        assertEquals(complexFen, Fen.parse(complexFen).toFen());

        // 3 Hậu trắng ở d1, h1, d5 cùng đi được tới d3 -> Hậu ở d1 cần phân biệt cả cột lẫn hàng: Qd1d3
        Position disambig = Fen.parse("4k3/8/8/3Q4/8/8/8/3Q2KQ w - - 0 1");
        // Hậu ở h5, d1, h1 cùng đi tới d1? Đổi thành: Hậu ở a4, e4, a1 cùng đi tới e1 (a1-e1, e4-e1, a4? a4 không tới e1).
        // Chuẩn xác: 3 Hậu trắng tại d4, h4, d8 cùng đi tới h8 (hoặc d4, h4, h1 cùng chiếu tới d4? Không, cùng đi tới f2: d4->f2, h4->f2, f4->f2!)
        Position threeQueens = Fen.parse("4k3/8/8/8/3Q1Q1Q/8/8/4K3 w - - 0 1");
        // Thêm Hậu ở f1 thay cho f4 để có 2 Hậu cùng cột f (f4, f1) và cùng hàng 4 (d4, f4): d4->d2, f4->d2, f2?
        // Cụ thể: Hậu tại b4, e4, b1 cùng đi tới e1:
        // - b4 -> e1 (đường chéo b4-c3-d2-e1)
        // - e4 -> e1 (cột e)
        // - b1 -> e1 (hàng 1)
        // Khi đó Hậu ở b4 trùng cột b với b1 VÀ trùng hàng 4 với e4, đồng thời chiếu Vua đen ở e8 -> "Qb4e1+"!
        Position exactDisambig = Fen.parse("4k3/8/8/8/1Q2Q3/8/8/1Q4K1 w - - 0 1");
        Move qb4e1 = MoveGenerator.findLegalMoveByUci(exactDisambig, "b4e1");
        assertNotNull(qb4e1);
        assertEquals("Qb4e1+", San.toSan(exactDisambig, qb4e1));
        assertEquals(qb4e1, San.parseSan(exactDisambig, "Qb4e1+"));
    }

    @Test
    void undoTurnInVsBotAndDev2pRestoresExactStateAndRepetitionCount() {
        Game game = new Game();
        assertFalse(game.canUndoForPlayer(Color.WHITE, false));

        game.playSan("e4", 50);
        String fenAfterE4 = game.getPosition().toFen();
        game.playSan("e5", 50);

        // Chế độ đấu với Bot (người chơi cầm Trắng): lùi 1 bước phải thu hồi cả nước đáp trả của Bot (e5) lẫn nước của người chơi (e4)
        assertTrue(game.canUndoForPlayer(Color.WHITE, false));
        List<PlayedMove> undoneVsBot = game.undoTurnForPlayer(Color.WHITE, false);
        assertEquals(2, undoneVsBot.size());
        assertEquals(Fen.START_FEN, game.getPosition().toFen());
        assertEquals(game.getPosition().computeZobristKey(), game.getPosition().getZobristKey());
        assertTrue(game.getMoves().isEmpty());

        // Chế độ 2 người cùng máy (Dev 2P): lùi từng nửa nước (1 ply) một
        game.playSan("e4", 30);
        game.playSan("d5", 30);
        List<PlayedMove> undoneDev = game.undoTurnForPlayer(Color.WHITE, true);
        assertEquals(1, undoneDev.size());
        assertEquals("d5", undoneDev.getFirst().san());
        assertEquals(fenAfterE4, game.getPosition().toFen());
        assertEquals(Color.BLACK, game.getSideToMove());

        // Kiểm thử hoàn tác khi ván đấu vừa chạm lặp 3 lần (Threefold) -> phải mở lại IN_PROGRESS và giảm đếm hash
        Game rep = new Game();
        String[] cycle = {"g1f3", "g8f6", "f3g1", "f6g8", "g1f3", "g8f6", "f3g1", "f6g8"};
        for (String uci : cycle) {
            rep.playUci(uci, 10);
        }
        assertTrue(rep.isOver());
        assertEquals(Termination.THREEFOLD, rep.getTermination());

        PlayedMove poppedRep = rep.undoLastPly();
        assertNotNull(poppedRep);
        assertFalse(rep.isOver(), "Lùi nước cuối gây lặp 3 lần phải khôi phục ván đấu về IN_PROGRESS");
        assertEquals(GameResult.IN_PROGRESS, rep.getResult());
        assertNull(rep.getTermination());
    }

    @Test
    void undoReopensCheckmateButRejectsResignedOrOpeningBotMove() {
        // Người chơi cầm Đen: Bot đi 1. e4 mở màn -> Đen chưa đi nước nào nên chưa được lùi nước của Bot
        Game asBlack = new Game();
        asBlack.playSan("e4", 40);
        assertFalse(asBlack.canUndoForPlayer(Color.BLACK, false),
                "Người chơi cầm Đen chưa đi nước nào thì không được lùi nước khai cuộc của Bot");

        // Đen đi c5, Bot đi Nf3 -> giờ Đen lùi 1 bước sẽ thu hồi Nf3 + c5, trở về lượt Đen sau 1. e4
        asBlack.playSan("c5", 40);
        asBlack.playSan("Nf3", 40);
        assertTrue(asBlack.canUndoForPlayer(Color.BLACK, false));
        List<PlayedMove> undoneBlack = asBlack.undoTurnForPlayer(Color.BLACK, false);
        assertEquals(2, undoneBlack.size());
        assertEquals(1, asBlack.getMoves().size());
        assertEquals("e4", asBlack.getLastMove().san());
        assertEquals(Color.BLACK, asBlack.getSideToMove());

        // Bị chiếu hết bởi Qh4# -> người chơi cầm Trắng bấm lùi 1 bước sẽ lùi Qh4# + g4 để sửa sai
        Game mateGame = new Game();
        mateGame.playSan("f3", 20);
        mateGame.playSan("e5", 20);
        mateGame.playSan("g4", 20);
        mateGame.playSan("Qh4#", 20);
        assertTrue(mateGame.isOver());
        assertTrue(mateGame.canUndoForPlayer(Color.WHITE, false));

        mateGame.undoTurnForPlayer(Color.WHITE, false);
        assertFalse(mateGame.isOver());
        assertEquals(2, mateGame.getMoves().size());
        assertEquals(Color.WHITE, mateGame.getSideToMove());

        // Nếu đã bấm Xin thua (RESIGN) thì khóa hoàn tác
        mateGame.resign(Color.WHITE);
        assertFalse(mateGame.canUndoForPlayer(Color.WHITE, false));
    }

    @Test
    void redoRestoresUndoneTurnsInOrderAndClearsOnNewMove() {
        // 1. Đấu với Bot (cầm Trắng): lùi 2 lượt liên tiếp rồi tiến lại đủ 2 lượt
        Game vsBot = new Game();
        vsBot.playSan("e4", 10);
        vsBot.playSan("e5", 10);
        String fenAfterMove1 = vsBot.getPosition().toFen();
        vsBot.playSan("Nf3", 10);
        vsBot.playSan("Nc6", 10);
        String fenAfterMove2 = vsBot.getPosition().toFen();

        assertFalse(vsBot.canRedoTurn());

        // Lùi lượt 2 (Nc6 + Nf3), rồi lùi tiếp lượt 1 (e5 + e4)
        assertEquals(2, vsBot.undoTurnForPlayer(Color.WHITE, false).size());
        assertEquals(fenAfterMove1, vsBot.getPosition().toFen());
        assertTrue(vsBot.canRedoTurn());

        assertEquals(2, vsBot.undoTurnForPlayer(Color.WHITE, false).size());
        assertEquals(0, vsBot.getMoves().size());
        assertTrue(vsBot.canRedoTurn());

        // Tiến lại lượt 1 -> khôi phục đúng e4, e5
        List<PlayedMove> redone1 = vsBot.redoLastTurn();
        assertEquals(2, redone1.size());
        assertEquals("e4", redone1.get(0).san());
        assertEquals("e5", redone1.get(1).san());
        assertEquals(fenAfterMove1, vsBot.getPosition().toFen());
        assertTrue(vsBot.canRedoTurn());

        // Tiến lại lượt 2 -> khôi phục đúng Nf3, Nc6
        List<PlayedMove> redone2 = vsBot.redoLastTurn();
        assertEquals(2, redone2.size());
        assertEquals("Nf3", redone2.get(0).san());
        assertEquals("Nc6", redone2.get(1).san());
        assertEquals(fenAfterMove2, vsBot.getPosition().toFen());
        assertFalse(vsBot.canRedoTurn(), "Hết ngăn xếp Redo sau khi khôi phục toàn bộ");

        // 2. Nếu lùi bước rồi đi một nước khác -> phải xóa sạch lịch sử Redo cũ
        vsBot.undoTurnForPlayer(Color.WHITE, false);
        assertTrue(vsBot.canRedoTurn());
        vsBot.playSan("Bc4", 10);
        assertFalse(vsBot.canRedoTurn(), "Đi nhánh mới phải xóa lịch sử Redo cũ");

        // 3. Lùi nước chiếu hết rồi tiến lại -> khôi phục nguyên trạng chiếu hết
        Game mateGame = new Game();
        mateGame.playSan("f3", 10);
        mateGame.playSan("e5", 10);
        mateGame.playSan("g4", 10);
        mateGame.playSan("Qh4#", 10);
        assertTrue(mateGame.isOver());

        mateGame.undoTurnForPlayer(Color.WHITE, false);
        assertFalse(mateGame.isOver());
        assertTrue(mateGame.canRedoTurn());

        List<PlayedMove> redoneMate = mateGame.redoLastTurn();
        assertEquals(2, redoneMate.size());
        assertTrue(mateGame.isOver());
        assertEquals(Termination.CHECKMATE, mateGame.getTermination());
        assertFalse(mateGame.canRedoTurn());
    }
}
