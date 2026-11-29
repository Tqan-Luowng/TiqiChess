-- ============================================================================
-- TiqiChess – MS SQL Server Schema (Idempotent)
-- Bảng: Players, BotLevels, Games, Moves, GameStats
-- View: vw_WinRateByLevel, vw_PlayerSummary, vw_AccuracyTrend
-- ============================================================================

IF OBJECT_ID(N'dbo.Players', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.Players (
        PlayerId    INT IDENTITY(1,1) NOT NULL CONSTRAINT PK_Players PRIMARY KEY,
        DisplayName NVARCHAR(80)      NOT NULL CONSTRAINT UQ_Players_DisplayName UNIQUE,
        CreatedAt   DATETIME2(3)      NOT NULL CONSTRAINT DF_Players_CreatedAt DEFAULT SYSDATETIME()
    );
END;
GO

IF OBJECT_ID(N'dbo.BotLevels', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.BotLevels (
        LevelId       INT           NOT NULL CONSTRAINT PK_BotLevels PRIMARY KEY,
        Name          NVARCHAR(60)  NOT NULL,
        ApproxElo     INT           NOT NULL,
        EngineOptions NVARCHAR(255) NOT NULL CONSTRAINT DF_BotLevels_EngineOptions DEFAULT N'',
        MoveTimeMs    INT           NOT NULL CONSTRAINT DF_BotLevels_MoveTimeMs DEFAULT 0,
        DepthLimit    INT           NOT NULL CONSTRAINT DF_BotLevels_DepthLimit DEFAULT 0
    );
END;
GO

MERGE dbo.BotLevels AS target
USING (VALUES
    (0,  N'Ngẫu nhiên',         400,  N'',                                       50,   1),
    (1,  N'Người mới',          800,  N'Skill Level=0',                          0,    1),
    (2,  N'Dễ',                 1100, N'Skill Level=3',                          100,  0),
    (3,  N'Trung bình',         1400, N'UCI_LimitStrength=true;UCI_Elo=1400',    300,  0),
    (4,  N'Khá',                1800, N'UCI_LimitStrength=true;UCI_Elo=1800',    500,  0),
    (5,  N'Khó',                2200, N'UCI_LimitStrength=true;UCI_Elo=2200',    800,  0),
    (6,  N'Bậc thầy',           2700, N'UCI_LimitStrength=false;Skill Level=20', 1500, 0),
    (7,  N'Maia (Lc0 Neural)',  1500, N'MAIA_LC0_NODES_1',                       0,    1),
    (11, N'Tập sự+',            650,  N'UCI_LimitStrength=false;Skill Level=20', 0,    2),
    (12, N'Dễ+',                1100, N'UCI_LimitStrength=false;Skill Level=20', 0,    3),
    (13, N'Trung bình+',        1450, N'UCI_LimitStrength=false;Skill Level=20', 0,    5),
    (14, N'Khá+',               1800, N'UCI_LimitStrength=false;Skill Level=20', 0,    10),
    (15, N'Khó+',               2200, N'UCI_LimitStrength=false;Skill Level=20', 0,    14),
    (16, N'Bậc thầy+',          2750, N'UCI_LimitStrength=false;Skill Level=20', 1400, 0)
) AS src (LevelId, Name, ApproxElo, EngineOptions, MoveTimeMs, DepthLimit)
ON target.LevelId = src.LevelId
WHEN MATCHED THEN
    UPDATE SET
        Name = src.Name,
        ApproxElo = src.ApproxElo,
        EngineOptions = src.EngineOptions,
        MoveTimeMs = src.MoveTimeMs,
        DepthLimit = src.DepthLimit
WHEN NOT MATCHED THEN
    INSERT (LevelId, Name, ApproxElo, EngineOptions, MoveTimeMs, DepthLimit)
    VALUES (src.LevelId, src.Name, src.ApproxElo, src.EngineOptions, src.MoveTimeMs, src.DepthLimit);
GO

IF NOT EXISTS (SELECT 1 FROM dbo.Players)
BEGIN
    INSERT INTO dbo.Players (DisplayName) VALUES (N'Người chơi 1');
END;
GO

IF OBJECT_ID(N'dbo.Games', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.Games (
        GameId         BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT PK_Games PRIMARY KEY,
        PlayerId       INT                  NOT NULL CONSTRAINT FK_Games_Players REFERENCES dbo.Players(PlayerId),
        LevelId        INT                  NOT NULL CONSTRAINT FK_Games_BotLevels REFERENCES dbo.BotLevels(LevelId),
        PlayerColor    CHAR(1)              NOT NULL,
        StartFen       VARCHAR(120)         NOT NULL,
        Result         VARCHAR(16)          NOT NULL CONSTRAINT DF_Games_Result DEFAULT '*',
        Termination    VARCHAR(24)          NULL,
        PlayerOutcome  VARCHAR(16)          NOT NULL CONSTRAINT DF_Games_Outcome DEFAULT 'IN_PROGRESS',
        StartedAt      DATETIME2(3)         NOT NULL CONSTRAINT DF_Games_StartedAt DEFAULT SYSDATETIME(),
        EndedAt        DATETIME2(3)         NULL,
        TotalPlies     INT                  NOT NULL CONSTRAINT DF_Games_TotalPlies DEFAULT 0,
        Pgn            NVARCHAR(MAX)        NULL,
        PlayerAccuracy DECIMAL(5,2)         NULL,
        BotAccuracy    DECIMAL(5,2)         NULL,
        AnalysisStatus VARCHAR(20)          NOT NULL CONSTRAINT DF_Games_Analysis DEFAULT 'NONE'
    );

    CREATE INDEX IX_Games_Player_StartedAt ON dbo.Games (PlayerId, StartedAt DESC);
END;
GO

IF OBJECT_ID(N'dbo.Moves', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.Moves (
        GameId         BIGINT       NOT NULL CONSTRAINT FK_Moves_Games REFERENCES dbo.Games(GameId) ON DELETE CASCADE,
        Ply            INT          NOT NULL,
        Side           CHAR(1)      NOT NULL,
        Uci            VARCHAR(10)  NOT NULL,
        San            VARCHAR(16)  NOT NULL,
        FenAfter       VARCHAR(120) NOT NULL,
        CapturedPiece  CHAR(1)      NULL,
        IsCheck        BIT          NOT NULL CONSTRAINT DF_Moves_IsCheck DEFAULT 0,
        IsMate         BIT          NOT NULL CONSTRAINT DF_Moves_IsMate DEFAULT 0,
        CastleSide     CHAR(1)      NULL,
        IsEnPassant    BIT          NOT NULL CONSTRAINT DF_Moves_IsEP DEFAULT 0,
        Promotion      CHAR(1)      NULL,
        ThinkTimeMs    INT          NOT NULL CONSTRAINT DF_Moves_ThinkTime DEFAULT 0,
        EvalBeforeCp   INT          NULL,
        EvalAfterCp    INT          NULL,
        MateIn         INT          NULL,
        BestMoveUci    VARCHAR(10)  NULL,
        WinPctLoss     DECIMAL(6,2) NULL,
        Classification VARCHAR(20)  NULL,
        CONSTRAINT PK_Moves PRIMARY KEY (GameId, Ply)
    );
END;
GO

IF OBJECT_ID(N'dbo.GameStats', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.GameStats (
        GameId          BIGINT  NOT NULL CONSTRAINT PK_GameStats PRIMARY KEY
                                CONSTRAINT FK_GameStats_Games REFERENCES dbo.Games(GameId) ON DELETE CASCADE,
        ChecksGiven     INT     NOT NULL CONSTRAINT DF_GS_ChecksGiven DEFAULT 0,
        ChecksReceived  INT     NOT NULL CONSTRAINT DF_GS_ChecksReceived DEFAULT 0,
        CapturesMade    INT     NOT NULL CONSTRAINT DF_GS_CapturesMade DEFAULT 0,
        PiecesLost      INT     NOT NULL CONSTRAINT DF_GS_PiecesLost DEFAULT 0,
        QueenLost       BIT     NOT NULL CONSTRAINT DF_GS_QueenLost DEFAULT 0,
        QueenLostPly    INT     NULL,
        QueenTraded     BIT     NOT NULL CONSTRAINT DF_GS_QueenTraded DEFAULT 0,
        CastleSide      CHAR(1) NULL,
        CastlePly       INT     NULL,
        Promotions      INT     NOT NULL CONSTRAINT DF_GS_Promotions DEFAULT 0,
        Blunders        INT     NOT NULL CONSTRAINT DF_GS_Blunders DEFAULT 0,
        Mistakes        INT     NOT NULL CONSTRAINT DF_GS_Mistakes DEFAULT 0,
        Inaccuracies    INT     NOT NULL CONSTRAINT DF_GS_Inaccuracies DEFAULT 0,
        FirstBlunderPly INT     NULL
    );
END;
GO

CREATE OR ALTER VIEW dbo.vw_WinRateByLevel AS
SELECT
    g.PlayerId,
    b.LevelId,
    b.Name AS LevelName,
    b.ApproxElo,
    COUNT(*) AS TotalGames,
    SUM(CASE WHEN g.PlayerOutcome = 'WIN'  THEN 1 ELSE 0 END) AS Wins,
    SUM(CASE WHEN g.PlayerOutcome = 'DRAW' THEN 1 ELSE 0 END) AS Draws,
    SUM(CASE WHEN g.PlayerOutcome = 'LOSS' THEN 1 ELSE 0 END) AS Losses
FROM dbo.Games g
INNER JOIN dbo.BotLevels b ON b.LevelId = g.LevelId
WHERE g.PlayerOutcome IN ('WIN', 'DRAW', 'LOSS')
GROUP BY g.PlayerId, b.LevelId, b.Name, b.ApproxElo;
GO

CREATE OR ALTER VIEW dbo.vw_PlayerSummary AS
SELECT
    g.PlayerId,
    COUNT(*) AS TotalGames,
    SUM(CASE WHEN g.PlayerOutcome = 'WIN'  THEN 1 ELSE 0 END) AS Wins,
    SUM(CASE WHEN g.PlayerOutcome = 'DRAW' THEN 1 ELSE 0 END) AS Draws,
    SUM(CASE WHEN g.PlayerOutcome = 'LOSS' THEN 1 ELSE 0 END) AS Losses,
    AVG(CAST(g.PlayerAccuracy AS FLOAT)) AS AvgAccuracy,
    AVG(CAST(CASE WHEN gs.CastleSide IS NOT NULL THEN 100.0 ELSE 0.0 END AS FLOAT)) AS CastledRatePct,
    AVG(CAST(CASE WHEN gs.QueenLost = 1 THEN 100.0 ELSE 0.0 END AS FLOAT)) AS QueenLostRatePct
FROM dbo.Games g
LEFT JOIN dbo.GameStats gs ON gs.GameId = g.GameId
WHERE g.PlayerOutcome IN ('WIN', 'DRAW', 'LOSS')
  AND g.LevelId > 0
GROUP BY g.PlayerId;
GO

CREATE OR ALTER VIEW dbo.vw_AccuracyTrend AS
SELECT
    g.GameId,
    g.PlayerId,
    g.LevelId,
    b.Name AS LevelName,
    g.StartedAt,
    g.PlayerOutcome,
    g.PlayerAccuracy,
    g.BotAccuracy,
    ISNULL(gs.Blunders, 0) AS Blunders,
    ISNULL(gs.Mistakes, 0) AS Mistakes
FROM dbo.Games g
INNER JOIN dbo.BotLevels b ON b.LevelId = g.LevelId
LEFT JOIN dbo.GameStats gs ON gs.GameId = g.GameId
WHERE g.PlayerOutcome IN ('WIN', 'DRAW', 'LOSS')
  AND g.AnalysisStatus = 'DONE'
  AND g.PlayerAccuracy IS NOT NULL;
GO
