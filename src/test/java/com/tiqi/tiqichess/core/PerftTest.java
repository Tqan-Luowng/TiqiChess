package com.tiqi.tiqichess.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Kiểm chứng độ chính xác 100% của bộ sinh nước đi {@link MoveGenerator} và {@link Position}
 * đối chiếu với bảng chuẩn Perft quốc tế (ChessProgramming Wiki – Perft Results, mục 6.4 Spec).
 */
class PerftTest {

    @Test
    void initialPositionPerftDepth1To5() {
        Position pos = Position.initial();
        assertEquals(20L, MoveGenerator.perft(pos, 1));
        assertEquals(400L, MoveGenerator.perft(pos, 2));
        assertEquals(8_902L, MoveGenerator.perft(pos, 3));
        assertEquals(197_281L, MoveGenerator.perft(pos, 4));
        assertEquals(4_865_609L, MoveGenerator.perft(pos, 5));
        assertEquals(Fen.START_FEN, pos.toFen(), "Sau Perft bàn cờ phải hoàn tác về đúng trạng thái gốc");
        assertEquals(pos.computeZobristKey(), pos.getZobristKey(), "Khóa Zobrist phải khớp tuyệt đối");
    }

    @Test
    void kiwipetePerftDepth1To4() {
        String kiwipete = "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1";
        Position pos = Fen.parse(kiwipete);
        assertEquals(48L, MoveGenerator.perft(pos, 1));
        assertEquals(2_039L, MoveGenerator.perft(pos, 2));
        assertEquals(97_862L, MoveGenerator.perft(pos, 3));
        assertEquals(4_085_603L, MoveGenerator.perft(pos, 4));
        assertEquals(kiwipete, pos.toFen());
        assertEquals(pos.computeZobristKey(), pos.getZobristKey());
    }

    @Test
    void position3EnPassantHorizontalPinPerftDepth1To5() {
        String pos3 = "8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1";
        Position pos = Fen.parse(pos3);
        assertEquals(14L, MoveGenerator.perft(pos, 1));
        assertEquals(191L, MoveGenerator.perft(pos, 2));
        assertEquals(2_812L, MoveGenerator.perft(pos, 3));
        assertEquals(43_238L, MoveGenerator.perft(pos, 4));
        assertEquals(674_624L, MoveGenerator.perft(pos, 5));
    }

    @Test
    void position4PromotionsAndCornerRookCapturePerftDepth1To4() {
        String pos4 = "r3k2r/Pppp1ppp/1b3nbN/nP6/BBP1P3/q4N2/Pp1P2PP/R2Q1RK1 w kq - 0 1";
        Position pos = Fen.parse(pos4);
        assertEquals(6L, MoveGenerator.perft(pos, 1));
        assertEquals(264L, MoveGenerator.perft(pos, 2));
        assertEquals(9_467L, MoveGenerator.perft(pos, 3));
        assertEquals(422_333L, MoveGenerator.perft(pos, 4));
    }

    @Test
    void position5ComplexTacticalPerftDepth1To3() {
        String pos5 = "rnbq1k1r/pp1Pbppp/2p5/8/2B5/8/PPP1NnPP/RNBQK2R w KQ - 1 8";
        Position pos = Fen.parse(pos5);
        assertEquals(44L, MoveGenerator.perft(pos, 1));
        assertEquals(1_486L, MoveGenerator.perft(pos, 2));
        assertEquals(62_379L, MoveGenerator.perft(pos, 3));
    }

    @Test
    void position6MiddleGamePerftDepth1To3() {
        String pos6 = "r4rk1/1pp1qppp/p1np1n2/2b1p1B1/2B1P1b1/P1NP1N2/1PP1QPPP/R4RK1 w - - 0 10";
        Position pos = Fen.parse(pos6);
        assertEquals(46L, MoveGenerator.perft(pos, 1));
        assertEquals(2_079L, MoveGenerator.perft(pos, 2));
        assertEquals(89_890L, MoveGenerator.perft(pos, 3));
    }
}
