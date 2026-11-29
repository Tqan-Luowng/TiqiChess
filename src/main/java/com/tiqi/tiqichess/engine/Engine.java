package com.tiqi.tiqichess.engine;

import com.tiqi.tiqichess.core.Move;
import com.tiqi.tiqichess.core.Position;

/**
 * Giao diện chung cho mọi Chess Engine (Stockfish UCI, RandomEngine, hoặc engine tự viết sau này).
 */
public interface Engine extends AutoCloseable {
    void newGame();

    void configure(BotLevel level);

    Move bestMove(Position pos, SearchLimit limit);

    Evaluation analyse(Position pos, SearchLimit limit);

    boolean isAvailable();

    String getEngineName();

    @Override
    void close();
}
