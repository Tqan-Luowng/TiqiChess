package com.tiqi.tiqichess.app;

import com.tiqi.tiqichess.core.Game;
import com.tiqi.tiqichess.core.PlayedMove;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SoundEffectsTest {

    @Test
    void allBundledChessComSoundClipsDecodeIntoNonEmptyPcm16Buffers() {
        for (SoundEffects.ClipId id : SoundEffects.ClipId.values()) {
            assertTrue(SoundEffects.isResourceLoaded(id),
                    "Phải nạp thành công file âm thanh Chess.com từ resources cho: " + id);
            assertTrue(SoundEffects.pcmByteLength(id) > 4_000,
                    "Buffer PCM 16-bit đã giải mã phải có dữ liệu âm thanh thực tế cho: " + id);
        }
    }

    @Test
    void resolvesAuthenticChessComSoundSequenceForSelfOpponentPromoteAndCheckmate() {
        Game g = new Game();
        PlayedMove e4 = g.playSan("e4", 10);
        PlayedMove e5 = g.playSan("e5", 10);

        assertEquals(List.of(SoundEffects.ClipId.MOVE_SELF),
                SoundEffects.resolveMoveSoundSequence(e4, true, false));
        assertEquals(List.of(SoundEffects.ClipId.MOVE_OPPONENT),
                SoundEffects.resolveMoveSoundSequence(e5, false, false));

        // Fool's Mate: Qh4# phải phát tổ hợp CHECK + GAME_END chuẩn Chess.com
        Game mate = new Game();
        mate.playSan("f3", 10);
        mate.playSan("e5", 10);
        mate.playSan("g4", 10);
        PlayedMove qh4Mate = mate.playSan("Qh4#", 10);
        assertEquals(List.of(SoundEffects.ClipId.CHECK, SoundEffects.ClipId.GAME_END),
                SoundEffects.resolveMoveSoundSequence(qh4Mate, false, true));

        // Phong cấp không chiếu: phải ưu tiên âm thanh PROMOTE
        Game promo = new Game("4k3/P7/8/8/8/8/8/4K3 w - - 0 1");
        PlayedMove a8n = promo.playUci("a7a8n", 10);
        assertFalse(a8n.check());
        assertEquals(List.of(SoundEffects.ClipId.PROMOTE),
                SoundEffects.resolveMoveSoundSequence(a8n, true, false));
    }
}
