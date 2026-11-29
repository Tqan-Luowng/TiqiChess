package com.tiqi.tiqichess.engine;

import com.tiqi.tiqichess.core.PieceType;

/**
 * Hồ sơ kỹ thuật cho các cấp độ Bot Nâng cấp (MultiPV + Tủ Khai cuộc + Chống lỗi máy hỏng,
 * không dùng nhân cách hay lời thoại).
 */
public enum AdvancedBotProfile {

    NOVICE(
            11,
            "Tập sự+",
            650,
            PieceType.PAWN,
            "MultiPV 20 (depth 2) + chống lỗi máy hỏng — đánh tự nhiên, dễ mắc sai sót chiến thuật 1–2 nước.",
            2, 2, 0, 20, 145.0, 220, 0.28, 120, 540
    ),
    ATTACKER(
            12,
            "Dễ+",
            1100,
            PieceType.KNIGHT,
            "MultiPV 16 (depth 3) + khai cuộc 4 ply — đánh chủ động hơn nhưng vẫn hở chiến thuật.",
            4, 3, 0, 16, 98.0, 165, 0.22, 105, 400
    ),
    CLUB(
            13,
            "Trung bình+",
            1450,
            PieceType.BISHOP,
            "MultiPV 11 (depth 5) + khai cuộc 6 ply — giữ thế chắc chắn, sai số trung cuộc mức câu lạc bộ.",
            6, 5, 0, 11, 54.0, 98, 0.11, 75, 240
    ),
    TACTICAL(
            14,
            "Khá+",
            1800,
            PieceType.ROOK,
            "MultiPV 6 (depth 10) + khai cuộc 8 ply — phối hợp sắc bén, ít khi bỏ sót đòn chiến thuật.",
            8, 10, 0, 6, 25.0, 48, 0.035, 50, 125
    ),
    MASTER(
            15,
            "Khó+",
            2200,
            PieceType.QUEEN,
            "MultiPV 4 (depth 14) + khai cuộc 12 ply — tính toán sâu và kiểm soát thế trận chặt chẽ.",
            12, 14, 0, 4, 11.0, 22, 0.0, 0, 22
    ),
    GRANDMASTER(
            16,
            "Bậc thầy+",
            2750,
            PieceType.KING,
            "Khai cuộc ECO 14 ply + Stockfish 19 tối đa (1400ms) không giới hạn sức mạnh.",
            14, 0, 1400, 1, 0.0, 0, 0.0, 0, 0
    );

    private final int levelId;
    private final String displayName;
    private final int approxElo;
    private final PieceType iconPiece;
    private final String description;
    private final int maxBookPly;
    private final int searchDepth;
    private final int moveTimeMs;
    private final int multiPvCount;
    private final double temperatureCp;
    private final int normalCapCp;
    private final double oversightProbability;
    private final int oversightMinDropCp;
    private final int oversightCapCp;

    AdvancedBotProfile(
            int levelId,
            String displayName,
            int approxElo,
            PieceType iconPiece,
            String description,
            int maxBookPly,
            int searchDepth,
            int moveTimeMs,
            int multiPvCount,
            double temperatureCp,
            int normalCapCp,
            double oversightProbability,
            int oversightMinDropCp,
            int oversightCapCp
    ) {
        this.levelId = levelId;
        this.displayName = displayName;
        this.approxElo = approxElo;
        this.iconPiece = iconPiece;
        this.description = description;
        this.maxBookPly = maxBookPly;
        this.searchDepth = searchDepth;
        this.moveTimeMs = moveTimeMs;
        this.multiPvCount = multiPvCount;
        this.temperatureCp = temperatureCp;
        this.normalCapCp = normalCapCp;
        this.oversightProbability = oversightProbability;
        this.oversightMinDropCp = oversightMinDropCp;
        this.oversightCapCp = oversightCapCp;
    }

    public static AdvancedBotProfile fromLevelId(int levelId) {
        for (AdvancedBotProfile p : values()) {
            if (p.levelId == levelId) {
                return p;
            }
        }
        return null;
    }

    public int levelId() { return levelId; }
    public String displayName() { return displayName; }
    public int approxElo() { return approxElo; }
    public PieceType iconPiece() { return iconPiece; }
    public String description() { return description; }
    public int maxBookPly() { return maxBookPly; }
    public int searchDepth() { return searchDepth; }
    public int moveTimeMs() { return moveTimeMs; }
    public int multiPvCount() { return multiPvCount; }
    public double temperatureCp() { return temperatureCp; }
    public int normalCapCp() { return normalCapCp; }
    public double oversightProbability() { return oversightProbability; }
    public int oversightMinDropCp() { return oversightMinDropCp; }
    public int oversightCapCp() { return oversightCapCp; }
}
