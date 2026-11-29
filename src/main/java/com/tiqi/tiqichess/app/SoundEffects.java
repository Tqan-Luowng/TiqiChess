package com.tiqi.tiqichess.app;

import com.tiqi.tiqichess.analysis.MoveClassification;
import com.tiqi.tiqichess.core.PlayedMove;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;
import java.io.BufferedInputStream;
import java.io.InputStream;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Hệ thống âm thanh bàn cờ chuẩn **Chess.com Default Sound Pack**:
 * <ul>
 *   <li>Giải mã sẵn toàn bộ file {@code .wav} (PCM 16-bit 44.1kHz) trong {@code /com/tiqi/tiqichess/sounds/}
 *       vào bộ nhớ ngay khi khởi tạo để phát tức thì với độ trễ gần bằng 0ms.</li>
 *   <li>Phân biệt rõ tiếng tự đi ({@code move-self}), tiếng đối thủ đi ({@code move-opponent}),
 *       ăn quân ({@code capture}), nhập thành ({@code castle}), phong cấp ({@code promote}),
 *       chiếu tướng ({@code move-check}), nước lỗi ({@code illegal}), bắt đầu ván ({@code game-start}),
 *       kết thúc ván ({@code game-end}) và tổ hợp chiếu hết ({@code move-check} + {@code game-end}).</li>
 *   <li>Tự động dự phòng sóng PCM nội bộ nếu thiếu tài nguyên ngoài.</li>
 * </ul>
 */
public final class SoundEffects {

    public enum ClipId {
        GAME_START("game-start.wav"),
        MOVE_SELF("move-self.wav"),
        MOVE_OPPONENT("move-opponent.wav"),
        CAPTURE("capture.wav"),
        CASTLE("castle.wav"),
        PROMOTE("promote.wav"),
        CHECK("move-check.wav"),
        GAME_END("game-end.wav"),
        ILLEGAL("illegal.wav"),
        SELECT("premove.wav"),
        NOTIFY("notify.wav");

        private final String fileName;

        ClipId(String fileName) {
            this.fileName = fileName;
        }

        public String resourcePath() {
            return "/com/tiqi/tiqichess/sounds/" + fileName;
        }
    }

    private record DecodedClip(AudioFormat format, byte[] pcmBytes, boolean fromResource) {
    }

    private static final AudioFormat FALLBACK_FORMAT = new AudioFormat(44_100f, 16, 1, true, false);

    private static final ExecutorService AUDIO_POOL = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "tiqichess-audio");
        t.setDaemon(true);
        return t;
    });

    private static final Map<ClipId, DecodedClip> CLIPS = loadAllClips();

    private final AppSettings settings;

    public SoundEffects(AppSettings settings) {
        this.settings = settings;
    }

    public static boolean isResourceLoaded(ClipId id) {
        DecodedClip c = CLIPS.get(id);
        return c != null && c.fromResource() && c.pcmBytes().length > 0;
    }

    public static int pcmByteLength(ClipId id) {
        DecodedClip c = CLIPS.get(id);
        return c != null ? c.pcmBytes().length : 0;
    }

    /**
     * Xác định chuỗi hiệu ứng âm thanh chuẩn Chess.com cho một nước đi:
     * ưu tiên Chiếu -> Phong cấp -> Nhập thành -> Ăn quân -> Đi thường (Self / Opponent),
     * và nối thêm {@code GAME_END} nếu nước đi đó kết thúc ván đấu (Chiếu hết / Hết nước / Hòa).
     */
    public static List<ClipId> resolveMoveSoundSequence(PlayedMove pm, boolean isSelfMove, boolean gameOver) {
        ClipId primary;
        if (pm == null) {
            primary = isSelfMove ? ClipId.MOVE_SELF : ClipId.MOVE_OPPONENT;
        } else if (pm.check()) {
            primary = ClipId.CHECK;
        } else if (pm.promotionChar() != null) {
            primary = ClipId.PROMOTE;
        } else if (pm.castleSide() != null) {
            primary = ClipId.CASTLE;
        } else if (pm.capturedPiece() != null) {
            primary = ClipId.CAPTURE;
        } else {
            primary = isSelfMove ? ClipId.MOVE_SELF : ClipId.MOVE_OPPONENT;
        }

        if (gameOver) {
            return List.of(primary, ClipId.GAME_END);
        }
        return List.of(primary);
    }

    public void playGameStart() {
        playClip(ClipId.GAME_START, 1.0);
    }

    public void playSelect() {
        // Âm premove nhẹ nhàng ở mức âm lượng 45% để phản hồi chọn quân tinh tế, không át tiếng đi quân chính
        playClip(ClipId.SELECT, 0.45);
    }

    public void playInvalidDrop() {
        playClip(ClipId.ILLEGAL, 1.0);
    }

    public void playMove() {
        playClip(ClipId.MOVE_SELF, 1.0);
    }

    public void playMoveSelf() {
        playClip(ClipId.MOVE_SELF, 1.0);
    }

    public void playMoveOpponent() {
        playClip(ClipId.MOVE_OPPONENT, 1.0);
    }

    public void playCapture() {
        playClip(ClipId.CAPTURE, 1.0);
    }

    public void playCastle() {
        playClip(ClipId.CASTLE, 1.0);
    }

    public void playPromote() {
        playClip(ClipId.PROMOTE, 1.0);
    }

    public void playCheck() {
        playClip(ClipId.CHECK, 1.0);
    }

    public void playGameEnd() {
        playClip(ClipId.GAME_END, 1.0);
    }

    public void playNotify() {
        playClip(ClipId.NOTIFY, 1.0);
    }

    public void playPlayedMove(PlayedMove pm, boolean isSelfMove, boolean gameOver) {
        if (!settings.isSoundEnabled()) {
            return;
        }
        List<ClipId> seq = resolveMoveSoundSequence(pm, isSelfMove, gameOver);
        if (seq.size() == 1) {
            playClip(seq.getFirst(), 1.0);
            return;
        }
        AUDIO_POOL.submit(() -> {
            for (int i = 0; i < seq.size(); i++) {
                if (!settings.isSoundEnabled()) {
                    return;
                }
                if (i > 0) {
                    try {
                        Thread.sleep(135L);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                }
                writeClipBlocking(CLIPS.get(seq.get(i)));
            }
        });
    }

    public void playMoveRating(MoveClassification classification) {
        if (classification == null) {
            return;
        }
        if (classification == MoveClassification.BRILLIANT || classification == MoveClassification.GREAT) {
            playClip(ClipId.NOTIFY, 0.85);
        }
    }

    private void playClip(ClipId id, double gain) {
        if (!settings.isSoundEnabled()) {
            return;
        }
        DecodedClip clip = CLIPS.get(id);
        if (clip == null || clip.pcmBytes().length == 0) {
            return;
        }
        byte[] payload = (gain >= 0.99) ? clip.pcmBytes() : scalePcm16(clip.pcmBytes(), gain);
        DecodedClip effective = (payload == clip.pcmBytes())
                ? clip
                : new DecodedClip(clip.format(), payload, clip.fromResource());

        AUDIO_POOL.submit(() -> {
            if (!settings.isSoundEnabled()) {
                return;
            }
            writeClipBlocking(effective);
        });
    }

    private static void writeClipBlocking(DecodedClip clip) {
        if (clip == null || clip.pcmBytes().length == 0) {
            return;
        }
        try (SourceDataLine line = AudioSystem.getSourceDataLine(clip.format())) {
            line.open(clip.format(), Math.min(65_536, Math.max(4_096, clip.pcmBytes().length)));
            line.start();
            line.write(clip.pcmBytes(), 0, clip.pcmBytes().length);
            line.drain();
        } catch (Exception ignored) {
        }
    }

    private static Map<ClipId, DecodedClip> loadAllClips() {
        Map<ClipId, DecodedClip> map = new EnumMap<>(ClipId.class);
        for (ClipId id : ClipId.values()) {
            DecodedClip loaded = loadResourceClip(id.resourcePath());
            if (loaded != null) {
                map.put(id, loaded);
            } else {
                map.put(id, new DecodedClip(FALLBACK_FORMAT, synthesizeFallbackTone(220.0, 80), false));
            }
        }
        return map;
    }

    private static DecodedClip loadResourceClip(String resourcePath) {
        try (InputStream raw = SoundEffects.class.getResourceAsStream(resourcePath)) {
            if (raw == null) {
                return null;
            }
            try (AudioInputStream ais = AudioSystem.getAudioInputStream(new BufferedInputStream(raw))) {
                AudioFormat base = ais.getFormat();
                AudioFormat target = new AudioFormat(
                        AudioFormat.Encoding.PCM_SIGNED,
                        base.getSampleRate(),
                        16,
                        base.getChannels(),
                        base.getChannels() * 2,
                        base.getSampleRate(),
                        false
                );
                try (AudioInputStream pcmStream = AudioSystem.isConversionSupported(target, base)
                        ? AudioSystem.getAudioInputStream(target, ais)
                        : ais) {
                    byte[] bytes = pcmStream.readAllBytes();
                    return new DecodedClip(pcmStream.getFormat(), bytes, true);
                }
            }
        } catch (Exception e) {
            return null;
        }
    }

    private static byte[] scalePcm16(byte[] src, double gain) {
        byte[] out = new byte[src.length];
        for (int i = 0; i + 1 < src.length; i += 2) {
            short sample = (short) ((src[i] & 0xFF) | (src[i + 1] << 8));
            int scaled = (int) Math.round(sample * gain);
            short clamped = (short) Math.clamp(scaled, Short.MIN_VALUE, Short.MAX_VALUE);
            out[i] = (byte) (clamped & 0xFF);
            out[i + 1] = (byte) ((clamped >>> 8) & 0xFF);
        }
        return out;
    }

    private static byte[] synthesizeFallbackTone(double hz, int ms) {
        int samples = Math.max(1, (int) ((ms / 1000.0) * 44_100));
        byte[] buf = new byte[samples * 2];
        for (int i = 0; i < samples; i++) {
            double t = i / 44_100.0;
            double v = Math.sin(2.0 * Math.PI * hz * t) * Math.exp(-t * 35.0) * 0.35;
            short s = (short) Math.round(v * Short.MAX_VALUE);
            buf[2 * i] = (byte) (s & 0xFF);
            buf[2 * i + 1] = (byte) ((s >>> 8) & 0xFF);
        }
        return buf;
    }
}
