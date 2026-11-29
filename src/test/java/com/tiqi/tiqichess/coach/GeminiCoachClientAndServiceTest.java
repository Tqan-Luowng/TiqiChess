package com.tiqi.tiqichess.coach;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpServer;
import com.tiqi.tiqichess.app.AppSettings;
import com.tiqi.tiqichess.core.Fen;
import com.tiqi.tiqichess.core.Game;
import com.tiqi.tiqichess.core.Move;
import com.tiqi.tiqichess.core.MoveGenerator;
import com.tiqi.tiqichess.core.Position;
import com.tiqi.tiqichess.core.Square;
import com.tiqi.tiqichess.engine.BotLevel;
import com.tiqi.tiqichess.engine.Engine;
import com.tiqi.tiqichess.engine.Evaluation;
import com.tiqi.tiqichess.engine.SearchLimit;
import org.junit.jupiter.api.Test;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class GeminiCoachClientAndServiceTest {

    private static Engine stubBestMoveEngine(String uci, List<String> pv) {
        return new Engine() {
            @Override
            public void newGame() {
            }

            @Override
            public void configure(BotLevel level) {
            }

            @Override
            public Move bestMove(Position pos, SearchLimit limit) {
                return MoveGenerator.findLegalMoveByUci(pos, uci);
            }

            @Override
            public Evaluation analyse(Position pos, SearchLimit limit) {
                return new Evaluation(35, null, uci, pv, 15, null, 0.54, 0.51);
            }

            @Override
            public boolean isAvailable() {
                return true;
            }

            @Override
            public String getEngineName() {
                return "StubStockfish";
            }

            @Override
            public void close() {
            }
        };
    }

    private static String wrapInteractionJson(String innerAdviceJson) {
        JsonObject textPart = new JsonObject();
        textPart.addProperty("type", "text");
        textPart.addProperty("text", innerAdviceJson);

        com.google.gson.JsonArray contentArr = new com.google.gson.JsonArray();
        contentArr.add(textPart);

        JsonObject step = new JsonObject();
        step.addProperty("type", "model_output");
        step.add("content", contentArr);

        com.google.gson.JsonArray steps = new com.google.gson.JsonArray();
        steps.add(step);

        JsonObject root = new JsonObject();
        root.addProperty("id", "v1_test_123");
        root.addProperty("status", "completed");
        root.add("steps", steps);
        return root.toString();
    }

    @Test
    void clientSendsInteractionsV1RequestAndSanitizesAdviceCoordinates() throws Exception {
        AtomicReference<String> capturedApiKey = new AtomicReference<>();
        AtomicReference<String> capturedBody = new AtomicReference<>();

        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/interactions", exchange -> {
            capturedApiKey.set(exchange.getRequestHeaders().getFirst("x-goog-api-key"));
            capturedBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            String inner = """
                    {
                      "planType": "CHIẾN LƯỢC CHIẾM VỊ TRÍ",
                      "targetZone": "Khu vực Trung tâm (d4-e5)",
                      "headline": "Chiếm trung tâm ngay từ nước đầu",
                      "whyGood": "Mở đường cho Tượng trắng f1 và Hậu d1 phát triển nhanh.",
                      "gainedPositions": "Kiểm soát hai ô trung tâm d5 và f5.",
                      "leftBehindPositions": "Ô d4 và f3 không còn Tốt e2 giữ nhưng chưa có nguy hiểm.",
                      "followUpPlan": "Phát triển Mã g1 lên f3 rồi Tượng c4 gây sức ép lên f7.",
                      "opponentCounterResponses": "Nếu Đen đáp trả e5 -> nhảy Mã f3 công e5; nếu Đen chơi c5 -> mở trung tâm bằng Nf3 và d4.",
                      "openingGuidance": "Đang mở màn King's Pawn Opening — có thể dẫn vào Italian Game, Ruy Lopez hoặc rẽ sang King's Gambit.",
                      "gainedSquares": ["d5", "f5", "e5", "c4", "b5", "z9"],
                      "vacatedSquares": ["d3", "f3", "bad"],
                      "threatenedSquares": [],
                      "followUpArrowUci": "g1f3",
                      "opponentReplyArrowUci": "e7e5"
                    }
                    """;
            byte[] bytes = wrapInteractionJson(inner).getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        server.start();

        try {
            URI uri = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/v1/interactions");
            GeminiCoachClient client = new GeminiCoachClient(uri, Duration.ofSeconds(5));

            Position start = Position.initial();
            Move e4 = MoveGenerator.findLegalMoveByUci(start, "e2e4");
            PositionDelta delta = PositionDeltaExtractor.extract(
                    start, e4, List.of("e2e4", "e7e5", "g1f3"), "+0.3", Fen.START_FEN, List.of(), true
            );

            CoachAdvice advice = client.generateAdvice("secret-key", "gemini-4-hydrogen", delta);

            assertEquals("secret-key", capturedApiKey.get());
            JsonObject sent = JsonParser.parseString(capturedBody.get()).getAsJsonObject();
            assertEquals("gemini-4-hydrogen", sent.get("model").getAsString());
            assertFalse(sent.get("store").getAsBoolean());
            assertEquals("application/json",
                    sent.getAsJsonObject("response_format").get("mime_type").getAsString());

            assertFalse(advice.fromFallback());
            assertEquals("e4", advice.recommendedMoveSan());
            assertEquals(Square.fromAlgebraic("e2"), advice.primaryFrom());
            assertEquals(Square.fromAlgebraic("e4"), advice.primaryTo());
            assertEquals(Square.fromAlgebraic("g1"), advice.followUpFrom());
            assertEquals(Square.fromAlgebraic("f3"), advice.followUpTo());
            assertEquals(Square.fromAlgebraic("e7"), advice.opponentReplyFrom());
            assertEquals(Square.fromAlgebraic("e5"), advice.opponentReplyTo());
            assertEquals("CHIẾN LƯỢC CHIẾM VỊ TRÍ", advice.planType());
            assertTrue(advice.opponentCounterResponses().contains("Nf3"));
            assertTrue(advice.openingGuidance().contains("Italian"));
            assertEquals(4, advice.gainedSquares().size(), "Must cap square highlights at 4 and drop invalid z9");
            assertEquals(2, advice.vacatedSquares().size(), "Must drop invalid algebraic coordinate 'bad'");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void serviceCachesSuccessfulAdviceByFenAndModelUntilForceRefresh() throws Exception {
        AtomicInteger httpCalls = new AtomicInteger(0);
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/interactions", exchange -> {
            httpCalls.incrementAndGet();
            String inner = """
                    {
                      "headline": "Đẩy Tốt e4 làm chủ trung tâm",
                      "whyGood": "Phát triển nhanh cánh Vua.",
                      "gainedPositions": "Khống chế d5, f5.",
                      "leftBehindPositions": "Không để lộ điểm yếu đáng kể.",
                      "followUpPlan": "Nhảy Mã f3.",
                      "gainedSquares": ["d5", "f5"],
                      "vacatedSquares": ["f3"],
                      "threatenedSquares": [],
                      "followUpArrowUci": ""
                    }
                    """;
            byte[] bytes = wrapInteractionJson(inner).getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        server.start();

        URI uri = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/v1/interactions");
        AppSettings settings = new AppSettings();
        settings.setGeminiApiKey("valid-key");
        settings.setGeminiModel("gemini-4-hydrogen");

        CoachService service = new CoachService(
                settings,
                () -> Optional.of(stubBestMoveEngine("e2e4", List.of("e2e4", "e7e5"))),
                new GeminiCoachClient(uri, Duration.ofSeconds(5))
        );
        try {
            Game game = new Game();
            CoachAdvice first = service.requestHintAsync(game, false).get();
            CoachAdvice second = service.requestHintAsync(game, false).get();
            assertFalse(first.fromFallback());
            assertEquals(first.headline(), second.headline());
            assertEquals(1, httpCalls.get(), "Second hint on identical FEN+model must hit cache");

            service.requestHintAsync(game, true).get();
            assertEquals(2, httpCalls.get(), "forceRefresh=true must bypass cache");
        } finally {
            service.close();
            server.stop(0);
        }
    }

    @Test
    void serviceReturnsDeterministicFallbackOnQuotaErrorWithoutCachingFailure() throws Exception {
        AtomicInteger httpCalls = new AtomicInteger(0);
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/interactions", exchange -> {
            int callNo = httpCalls.incrementAndGet();
            if (callNo == 1) {
                byte[] err = "{\"error\":{\"message\":\"Quota exceeded\"}}".getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(429, err.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(err);
                }
            } else {
                String inner = """
                        {
                          "headline": "Đã kết nối lại thành công",
                          "whyGood": "Kiểm soát trung tâm.",
                          "gainedPositions": "Ô d5, f5.",
                          "leftBehindPositions": "An toàn.",
                          "followUpPlan": "Mã lên f3.",
                          "gainedSquares": ["d5"],
                          "vacatedSquares": [],
                          "threatenedSquares": [],
                          "followUpArrowUci": ""
                        }
                        """;
                byte[] ok = wrapInteractionJson(inner).getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, ok.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(ok);
                }
            }
        });
        server.start();

        URI uri = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/v1/interactions");
        AppSettings settings = new AppSettings();
        settings.setGeminiApiKey("valid-key");

        CoachService service = new CoachService(
                settings,
                () -> Optional.of(stubBestMoveEngine("e2e4", List.of("e2e4", "e7e5"))),
                new GeminiCoachClient(uri, Duration.ofSeconds(5))
        );
        try {
            Game game = new Game();
            CoachAdvice fallback = service.requestHintAsync(game, false).get();
            assertTrue(fallback.fromFallback());
            assertNotNull(fallback.warningBanner());
            assertTrue(fallback.warningBanner().contains("429") || fallback.warningBanner().toLowerCase().contains("hạn mức"));
            assertEquals("e4", fallback.recommendedMoveSan());
            assertEquals(Square.fromAlgebraic("e2"), fallback.primaryFrom());
            assertEquals(Square.fromAlgebraic("e4"), fallback.primaryTo());

            CoachAdvice retry = service.requestHintAsync(game, false).get();
            assertFalse(retry.fromFallback(), "Fallback advice must not poison cache");
            assertEquals(2, httpCalls.get());
        } finally {
            service.close();
            server.stop(0);
        }
    }

    @Test
    void missingApiKeySkipsNetworkAndStaleFenCheckDetectsBoardChange() throws Exception {
        AtomicInteger httpCalls = new AtomicInteger(0);
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/interactions", exchange -> {
            httpCalls.incrementAndGet();
            exchange.sendResponseHeaders(500, -1);
        });
        server.start();

        URI uri = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/v1/interactions");
        AppSettings settings = new AppSettings();
        settings.setGeminiApiKey("");

        CoachService service = new CoachService(
                settings,
                () -> Optional.of(stubBestMoveEngine("e2e4", List.of("e2e4", "e7e5"))),
                new GeminiCoachClient(uri, Duration.ofSeconds(5))
        );
        try {
            Game game = new Game();
            String initialFen = game.getPosition().toFen();
            CoachAdvice advice = service.requestHintAsync(game, false).get();

            assertEquals(0, httpCalls.get(), "Blank API key must not fire HTTP request");
            assertTrue(advice.fromFallback());
            assertTrue(advice.isApplicableToFen(initialFen));

            game.playSan("e4", 20);
            assertFalse(advice.isApplicableToFen(game.getPosition().toFen()),
                    "Advice requested on an older FEN must be rejected once a move is played");
        } finally {
            service.close();
            server.stop(0);
        }
    }

    @Test
    void testConnectionUsesLowThinkingAndAdequateTokenBudget() throws Exception {
        AtomicReference<String> capturedBody = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/interactions", exchange -> {
            capturedBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] ok = wrapInteractionJson("OK").getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, ok.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(ok);
            }
        });
        server.start();

        try {
            URI uri = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/v1/interactions");
            GeminiCoachClient client = new GeminiCoachClient(uri, Duration.ofSeconds(5));
            String msg = client.testConnection("test-key", "gemini-4-hydrogen");
            assertTrue(msg.contains("gemini-4-hydrogen"));

            JsonObject sent = JsonParser.parseString(capturedBody.get()).getAsJsonObject();
            assertTrue(sent.has("generation_config"), "testConnection must specify generation_config");
            JsonObject genCfg = sent.getAsJsonObject("generation_config");
            assertEquals("low", genCfg.get("thinking_level").getAsString(),
                    "Must use low thinking_level so thought tokens do not starve OK response");
            if (genCfg.has("max_output_tokens")) {
                assertTrue(genCfg.get("max_output_tokens").getAsInt() >= 128,
                        "max_output_tokens must be >= 128 on Gemini 4 thinking models");
            }
        } finally {
            server.stop(0);
        }
    }
}
