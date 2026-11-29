package com.tiqi.tiqichess.core;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Xuất ván đấu sang định dạng chuẩn PGN (Portable Game Notation).
 */
public final class Pgn {
    private static final DateTimeFormatter PGN_DATE = DateTimeFormatter.ofPattern("yyyy.MM.dd");

    private Pgn() {
    }

    public static String export(Game game, String whiteName, String blackName, String eventName) {
        StringBuilder sb = new StringBuilder(512);
        sb.append("[Event \"").append(escape(eventName != null ? eventName : "TiqiChess Match")).append("\"]\n");
        sb.append("[Site \"TiqiChess Offline\"]\n");
        sb.append("[Date \"").append(LocalDate.now().format(PGN_DATE)).append("\"]\n");
        sb.append("[White \"").append(escape(whiteName != null ? whiteName : "White")).append("\"]\n");
        sb.append("[Black \"").append(escape(blackName != null ? blackName : "Black")).append("\"]\n");
        sb.append("[Result \"").append(game.getResult().getPgnToken()).append("\"]\n");
        if (!Fen.START_FEN.equals(game.getStartFen())) {
            sb.append("[SetUp \"1\"]\n");
            sb.append("[FEN \"").append(game.getStartFen()).append("\"]\n");
        }
        if (game.getTermination() != null) {
            sb.append("[Termination \"").append(game.getTermination().name()).append("\"]\n");
        }
        sb.append('\n');

        List<PlayedMove> moves = game.getMoves();
        int lineLen = 0;
        for (int i = 0; i < moves.size(); i++) {
            PlayedMove pm = moves.get(i);
            StringBuilder token = new StringBuilder();
            if (pm.side() == Color.WHITE) {
                int moveNum = (i / 2) + 1;
                token.append(moveNum).append(". ").append(pm.san());
            } else if (i == 0) {
                token.append("1... ").append(pm.san());
            } else {
                token.append(pm.san());
            }

            if (lineLen > 0 && lineLen + 1 + token.length() > 80) {
                sb.append('\n');
                lineLen = 0;
            } else if (lineLen > 0) {
                sb.append(' ');
                lineLen++;
            }
            sb.append(token);
            lineLen += token.length();
        }

        String res = game.getResult().getPgnToken();
        if (lineLen > 0) {
            sb.append(' ');
        }
        sb.append(res).append('\n');
        return sb.toString();
    }

    private static String escape(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
