package com.tiqi.tiqichess.coach;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.tiqi.tiqichess.analysis.OpeningBook;
import com.tiqi.tiqichess.core.Square;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Client HTTP chuẩn Java 21 gọi Gemini Interactions API v1 ({@code POST /v1/interactions})
 * để vạch kế hoạch tác chiến đa nhánh (Tấn công / Phòng thủ / Giăng bẫy / Chiến lược),
 * tính toán kịch bản đối phó nếu đối thủ chặn đường hoặc phản công, và tư vấn hướng khai cuộc.
 */
public final class GeminiCoachClient {
    public static final URI DEFAULT_INTERACTIONS_URI =
            URI.create("https://generativelanguage.googleapis.com/v1/interactions");

    private static final String SYSTEM_INSTRUCTION = """
            Bạn là Huấn luyện viên & Chiến lược gia Cờ vua tiếng Việt giàu kinh nghiệm sư phạm.
            Thay vì chỉ đọc tên một nước cờ đơn lẻ, bạn phải VẠCH RA MỘT KẾ HOẠCH TÁC CHIẾN ĐA BƯỚC dựa trên HỒ SƠ DỮ LIỆU ĐÃ ĐƯỢC STOCKFISH VÀ CÂY KHAI CUỘC KIỂM CHỨNG.
            Quy tắc bắt buộc:
            1. Nước khởi phát bắt buộc là nước #1 trong hồ sơ của Stockfish, tuyệt đối không bịa nước đi khác.
            2. Xác định rõ tính chất kế hoạch (planType: "TẤN CÔNG DỒN DẬP", "PHÒNG THỦ & PHẢN KÍCH", "GIĂNG BẪY & ĐỘT PHÁ" hoặc "CHIẾN LƯỢC CHIẾM VỊ TRÍ") và mặt trận trọng tâm (targetZone: Cánh Vua / Trung tâm / Cánh Hậu).
            3. Vạch lộ trình nhiều nước (followUpPlan), kể cả cách giăng bẫy chiến thuật hoặc công phá dồn dập khi thế cờ cho phép.
            4. Phân tích cụ thể kịch bản ĐỐI THỦ CHẶN ĐƯỜNG HOẶC PHẢN CÔNG (opponentCounterResponses) dựa trên các nhánh đối thủ trong hồ sơ: "Nếu đối thủ chặn bằng X → ta đánh Y; Nếu đối thủ phản công / tham ăn bằng Z → ta trừng phạt bằng W".
            5. Hướng dẫn khai cuộc (openingGuidance): cho người chơi biết đang ở khai cuộc nào, triển khai tiếp ra sao, và nếu muốn ĐỔI KHAI CUỘC / RẼ NHÁNH BẤT NGỜ thì chọn phương án nào.
            6. Mỗi mảng tọa độ ô minh họa (gainedSquares, vacatedSquares, threatenedSquares) chỉ chọn từ 0 đến tối đa 4 ô tiêu biểu nhất.
            """;

    private final URI endpointUri;
    private final Duration requestTimeout;
    private final HttpClient httpClient;

    public GeminiCoachClient() {
        this(DEFAULT_INTERACTIONS_URI, Duration.ofSeconds(28));
    }

    public GeminiCoachClient(URI endpointUri, Duration requestTimeout) {
        this.endpointUri = endpointUri;
        this.requestTimeout = requestTimeout;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    public CoachAdvice generateAdvice(String apiKey, String modelId, PositionDelta delta)
            throws IOException, InterruptedException {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IOException("Chưa cấu hình Gemini API Key.");
        }
        String normalizedModel = GeminiModelOption.normalizeId(modelId);

        JsonObject body = new JsonObject();
        body.addProperty("model", normalizedModel);
        body.addProperty("store", false);
        body.addProperty("system_instruction", SYSTEM_INSTRUCTION);
        body.addProperty("input", buildTutorPrompt(delta));
        body.add("response_format", buildAdviceResponseFormat());

        String responseJson = sendPost(apiKey.trim(), body.toString());
        String modelOutputText = extractModelOutputText(responseJson);
        return parseAndSanitizeAdvice(modelOutputText, delta);
    }

    public String testConnection(String apiKey, String modelId) throws IOException, InterruptedException {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IOException("Vui lòng nhập Gemini API Key trước khi kiểm tra.");
        }
        String normalizedModel = GeminiModelOption.normalizeId(modelId);

        JsonObject genCfg = new JsonObject();
        genCfg.addProperty("thinking_level", "low");
        genCfg.addProperty("max_output_tokens", 256);

        JsonObject body = new JsonObject();
        body.addProperty("model", normalizedModel);
        body.addProperty("store", false);
        body.addProperty("input", "Trả lời đúng một từ: OK");
        body.add("generation_config", genCfg);

        String responseJson = sendPost(apiKey.trim(), body.toString());
        String text = extractModelOutputText(responseJson);
        if (text.isBlank()) {
            throw new IOException("Kết nối được nhưng phản hồi rỗng từ Gemini.");
        }
        return "Kết nối thành công với model " + normalizedModel + "!";
    }

    private String sendPost(String apiKey, String jsonPayload) throws IOException, InterruptedException {
        HttpRequest req = HttpRequest.newBuilder(endpointUri)
                .timeout(requestTimeout)
                .header("x-goog-api-key", apiKey)
                .header("Content-Type", "application/json; charset=UTF-8")
                .POST(HttpRequest.BodyPublishers.ofString(jsonPayload, StandardCharsets.UTF_8))
                .build();

        HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        int code = resp.statusCode();
        if (code < 200 || code >= 300) {
            throw mapHttpError(code, resp.body());
        }
        return resp.body();
    }

    private static IOException mapHttpError(int statusCode, String rawBody) {
        String detail = extractApiErrorMessage(rawBody);
        String suffix = detail.isEmpty() ? "" : " (" + detail + ")";
        return switch (statusCode) {
            case 400 -> new IOException("Yêu cầu không hợp lệ hoặc API Key sai định dạng — HTTP 400" + suffix);
            case 401, 403 -> new IOException("Gemini API Key không hợp lệ hoặc bị từ chối quyền truy cập — HTTP " + statusCode + suffix);
            case 429 -> new IOException("Đã chạm giới hạn hạn mức (quota) gọi Gemini API — HTTP 429" + suffix);
            default -> new IOException("Máy chủ Gemini phản hồi lỗi HTTP " + statusCode + suffix);
        };
    }

    private static String extractApiErrorMessage(String rawBody) {
        if (rawBody == null || rawBody.isBlank()) {
            return "";
        }
        try {
            JsonObject obj = JsonParser.parseString(rawBody).getAsJsonObject();
            if (obj.has("error") && obj.get("error").isJsonObject()) {
                JsonObject err = obj.getAsJsonObject("error");
                if (err.has("message") && !err.get("message").isJsonNull()) {
                    String msg = err.get("message").getAsString().trim();
                    return msg.length() > 90 ? msg.substring(0, 90) + "..." : msg;
                }
            }
        } catch (Exception ignored) {
        }
        return "";
    }

    static String extractModelOutputText(String interactionResponseJson) throws IOException {
        try {
            JsonObject root = JsonParser.parseString(interactionResponseJson).getAsJsonObject();
            StringBuilder sb = new StringBuilder();
            if (root.has("steps") && root.get("steps").isJsonArray()) {
                JsonArray steps = root.getAsJsonArray("steps");
                for (JsonElement stepEl : steps) {
                    if (!stepEl.isJsonObject()) continue;
                    JsonObject step = stepEl.getAsJsonObject();
                    String stepType = getStringOrEmpty(step, "type");
                    if ("model_output".equals(stepType) && step.has("content") && step.get("content").isJsonArray()) {
                        for (JsonElement partEl : step.getAsJsonArray("content")) {
                            if (!partEl.isJsonObject()) continue;
                            JsonObject part = partEl.getAsJsonObject();
                            if ("text".equals(getStringOrEmpty(part, "type"))) {
                                sb.append(getStringOrEmpty(part, "text"));
                            }
                        }
                    }
                }
            }
            if (sb.isEmpty() && root.has("output_text") && !root.get("output_text").isJsonNull()) {
                sb.append(root.get("output_text").getAsString());
            }
            String extracted = sb.toString().trim();
            if (extracted.isEmpty()) {
                throw new IOException("Không tìm thấy nội dung model_output trong phản hồi Gemini.");
            }
            return extracted;
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("Không đọc được cấu trúc phản hồi từ Gemini: " + e.getMessage(), e);
        }
    }

    static CoachAdvice parseAndSanitizeAdvice(String jsonText, PositionDelta delta) throws IOException {
        CoachAdvice fallback = CoachAdvice.fallbackFromDelta(delta, null);
        try {
            JsonObject obj = JsonParser.parseString(jsonText).getAsJsonObject();

            String planType = nonBlankOrDefault(getStringOrEmpty(obj, "planType"), fallback.planType());
            String targetZone = nonBlankOrDefault(getStringOrEmpty(obj, "targetZone"), fallback.targetZone());
            String headline = nonBlankOrDefault(getStringOrEmpty(obj, "headline"), fallback.headline());
            String whyGood = nonBlankOrDefault(getStringOrEmpty(obj, "whyGood"), fallback.whyGood());
            String gainedPos = nonBlankOrDefault(getStringOrEmpty(obj, "gainedPositions"), fallback.gainedPositions());
            String leftBehindPos = nonBlankOrDefault(getStringOrEmpty(obj, "leftBehindPositions"), fallback.leftBehindPositions());
            String followUpPlan = nonBlankOrDefault(getStringOrEmpty(obj, "followUpPlan"), fallback.followUpPlan());
            String counterResp = nonBlankOrDefault(getStringOrEmpty(obj, "opponentCounterResponses"), fallback.opponentCounterResponses());
            String openingGuide = nonBlankOrDefault(getStringOrEmpty(obj, "openingGuidance"), fallback.openingGuidance());

            List<Square> gainedSqs = parseSquareArray(obj, "gainedSquares");
            List<Square> vacatedSqs = parseSquareArray(obj, "vacatedSquares");
            List<Square> threatenedSqs = parseSquareArray(obj, "threatenedSquares");

            String followUci = nonBlankOrDefault(getStringOrEmpty(obj, "followUpArrowUci"), delta.playerFollowUpUci());
            Square followFrom = CoachAdvice.parseFrom(followUci);
            Square followTo = CoachAdvice.parseTo(followUci);

            String oppReplyUci = nonBlankOrDefault(getStringOrEmpty(obj, "opponentReplyArrowUci"), delta.opponentBestReplyUci());
            Square oppFrom = CoachAdvice.parseFrom(oppReplyUci);
            Square oppTo = CoachAdvice.parseTo(oppReplyUci);

            return new CoachAdvice(
                    delta.fenBefore(),
                    delta.recommendedMoveUci(),
                    delta.recommendedMoveSan(),
                    delta.recommendedMove().from(),
                    delta.recommendedMove().to(),
                    followFrom,
                    followTo,
                    oppFrom,
                    oppTo,
                    delta.evalSummary(),
                    planType,
                    targetZone,
                    headline,
                    whyGood,
                    gainedPos,
                    leftBehindPos,
                    followUpPlan,
                    counterResp,
                    openingGuide,
                    gainedSqs,
                    vacatedSqs,
                    threatenedSqs,
                    false,
                    null,
                    delta.pvUci()
            );
        } catch (Exception e) {
            throw new IOException("Dữ liệu JSON từ Gemini không đúng định dạng kế hoạch: " + e.getMessage(), e);
        }
    }

    private static List<Square> parseSquareArray(JsonObject obj, String fieldName) {
        if (!obj.has(fieldName) || !obj.get(fieldName).isJsonArray()) {
            return List.of();
        }
        Set<Square> unique = new LinkedHashSet<>();
        for (JsonElement el : obj.getAsJsonArray(fieldName)) {
            if (el == null || !el.isJsonPrimitive()) continue;
            String token = el.getAsString().trim();
            if (token.length() != 2) continue;
            try {
                unique.add(Square.fromAlgebraic(token));
                if (unique.size() >= CoachAdvice.MAX_HIGHLIGHTS_PER_GROUP) {
                    break;
                }
            } catch (IllegalArgumentException ignored) {
            }
        }
        return List.copyOf(new ArrayList<>(unique));
    }

    private static String buildTutorPrompt(PositionDelta d) {
        StringBuilder p = new StringBuilder(1350);
        p.append("HỒ SƠ TÁC CHIẾN THẾ CỜ HIỆN TẠI (ĐÃ XÁC THỰC):\n");
        p.append("- Lượt đi: Bên ").append(d.mover().getVietnameseName())
                .append(" (nước thứ ").append(d.fullmoveNumber()).append(")\n");
        p.append("- FEN hiện tại: ").append(d.fenBefore()).append("\n");
        if (!d.recentSanHistory().isEmpty()) {
            p.append("- Diễn biến gần đây: ").append(String.join(" ", d.recentSanHistory())).append("\n");
        }
        if (d.lastOpponentMoveSan() != null && !d.lastOpponentMoveSan().isBlank()) {
            p.append("- NƯỚC ĐỐI THỦ VỪA ĐI NGAY TRƯỚC LƯỢT NÀY: ").append(d.lastOpponentMoveSan())
                    .append(" (Hãy giải thích ngắn gọn ý đồ nước vừa rồi của đối thủ trong whyGood rồi nối mạch sang nước đáp trả & kế hoạch tiếp theo của người chơi!)\n");
        }

        if (d.openingContext() != null) {
            OpeningBook.OpeningContext oc = d.openingContext();
            p.append("\nTHÔNG TIN CÂY KHAI CUỘC:\n");
            p.append("- Khai cuộc hiện tại: ").append(oc.currentOpeningName())
                    .append(oc.inTheoryNow() ? " (đang đúng sách lý thuyết)\n" : " (đã rẽ khỏi sách lý thuyết)\n");
            p.append("- Tinh thần khai cuộc: ").append(oc.strategicSummary()).append("\n");
            if (!oc.nextTheoryMoves().isEmpty()) {
                String nexts = oc.nextTheoryMoves().stream()
                        .map(c -> c.moveSan() + " (" + c.resultingOpeningName()
                                + (c.sampleFollowUp().isBlank() ? "" : ", tiếp bằng: " + c.sampleFollowUp()) + ")")
                        .collect(Collectors.joining("; "));
                p.append("- Bước lý thuyết tiếp theo: ").append(nexts).append("\n");
            }
            if (!oc.switchOptions().isEmpty()) {
                String sw = oc.switchOptions().stream()
                        .map(c -> c.moveSan() + " -> " + c.resultingOpeningName())
                        .collect(Collectors.joining("; "));
                p.append("- Phương án ĐỔI HƯỚNG / RẼ NHÁNH KHAI CUỘC: ").append(sw).append("\n");
            }
        }

        p.append("\nPHÂN TÍCH TỪ ").append(d.usedStockfish() ? "STOCKFISH 19" : "BỘ CHIẾN LƯỢC").append(":\n");
        p.append("- Nước khởi phát kế hoạch số #1 (BẮT BUỘC DÙNG): ").append(d.recommendedMoveSan())
                .append(" (UCI: ").append(d.recommendedMoveUci()).append(")\n");
        p.append("- Đánh giá thế trận: ").append(d.evalSummary()).append("\n");
        p.append("- Tính chất gợi ý: ").append(d.suggestedPlanType())
                .append(" | Mặt trận trọng tâm: ").append(d.suggestedTargetZone()).append("\n");
        p.append("- Biến chính 5-6 ply (PV): ").append(String.join(" ", d.pvSan())).append("\n");
        if (d.opponentCounterBranches() != null && !d.opponentCounterBranches().isEmpty()) {
            p.append("- KỊCH BẢN ĐỐI THỦ CHẶN ĐƯỜNG / PHẢN CÔNG ĐÃ TÍNH SẴN:\n");
            for (String br : d.opponentCounterBranches()) {
                p.append("  * ").append(br).append("\n");
            }
        }

        p.append("\nCHÊNH LỆCH KIỂM SOÁT Ô SAU NƯỚC ").append(d.recommendedMoveSan()).append(":\n");
        p.append("- Ô vừa rời đi: ").append(d.vacatedOrigin().toAlgebraic()).append("\n");
        p.append("- Ô mới chiếm thêm quyền kiểm soát: ").append(formatSquareList(d.newlyControlledSquares())).append("\n");
        p.append("- Mục tiêu đối phương mới bị uy hiếp: ")
                .append(d.newlyThreatenedEnemyPieces().isEmpty() ? "Không có" : String.join(", ", d.newlyThreatenedEnemyPieces()))
                .append("\n");
        p.append("- Ô bỏ lại / mất kiểm soát: ").append(formatSquareList(d.lostControlSquares())).append("\n");
        p.append("- Quân đồng minh cần bọc lót: ")
                .append(d.undefendedFriendlyPieces().isEmpty() ? "Không có (đội hình kín kẽ)" : String.join(", ", d.undefendedFriendlyPieces()))
                .append("\n\n");
        p.append("Hãy lập kế hoạch toàn diện (tấn công/phòng thủ/giăng bẫy ở đâu, đối phó ra sao nếu đối thủ chặn hay phản công, và hướng dẫn khai cuộc) cho người chơi cầm quân ")
                .append(d.mover().getVietnameseName()).append(".");
        return p.toString();
    }

    private static String formatSquareList(List<Square> squares) {
        if (squares == null || squares.isEmpty()) {
            return "Không có";
        }
        return squares.stream().map(Square::toAlgebraic).collect(Collectors.joining(", "));
    }

    private static JsonObject buildAdviceResponseFormat() {
        JsonObject props = new JsonObject();
        props.add("planType", stringProp("Nhãn ngắn 2-4 từ nêu loại kế hoạch: 'TẤN CÔNG DỒN DẬP', 'PHÒNG THỦ & PHẢN KÍCH', 'GIĂNG BẪY & ĐỘT PHÁ' hoặc 'CHIẾN LƯỢC CHIẾM VỊ TRÍ'."));
        props.add("targetZone", stringProp("Mặt trận trọng tâm trên bàn cờ (ví dụ: 'Cánh Vua đối phương (f7-h7)', 'Trung tâm (d4-e5)', 'Cột mở c Cánh Hậu')."));
        props.add("headline", stringProp("Một câu tiêu đề tổng quát nêu chiến dịch hành động."));
        props.add("whyGood", stringProp("Giải thích vì sao phát động kế hoạch này từ thế cờ hiện tại."));
        props.add("gainedPositions", stringProp("Các ô, đường mở và mục tiêu mới chiếm lĩnh được."));
        props.add("leftBehindPositions", stringProp("Các ô bỏ lại hoặc điểm yếu cần bọc lót để không bị phản kích."));
        props.add("followUpPlan", stringProp("Kế hoạch triển khai 2-3 bước tiếp theo (kể cả ý đồ giăng bẫy hoặc dồn quân công phá)."));
        props.add("opponentCounterResponses", stringProp("Phân tích cụ thể: nếu đối thủ chặn đường bằng nước X hoặc phản công bằng nước Y thì người chơi đáp trả như thế nào."));
        props.add("openingGuidance", stringProp("Cho biết đang dùng khai cuộc nào, triển khai tiếp ra sao, và nếu muốn đổi hướng/rẽ nhánh khai cuộc thì đi nước nào."));
        props.add("gainedSquares", stringArrayProp("Tối đa 4 tọa độ ô đại số thể hiện vị trí chiếm thêm."));
        props.add("vacatedSquares", stringArrayProp("Tối đa 4 tọa độ ô đại số thể hiện ô bỏ lại / cần cảnh giác."));
        props.add("threatenedSquares", stringArrayProp("Tối đa 4 tọa độ ô đại số của mục tiêu đối phương bị đe dọa."));
        props.add("followUpArrowUci", stringProp("Tùy chọn: 1 nước UCI 4 ký tự (ví dụ 'g1f3') minh họa bước tiếp theo của người chơi, hoặc chuỗi rỗng."));
        props.add("opponentReplyArrowUci", stringProp("Tùy chọn: 1 nước UCI 4 ký tự minh họa nước chặn/phản công nguy hiểm nhất của đối thủ, hoặc chuỗi rỗng."));

        JsonArray required = new JsonArray();
        for (String reqField : List.of(
                "planType", "targetZone", "headline", "whyGood",
                "gainedPositions", "leftBehindPositions", "followUpPlan",
                "opponentCounterResponses", "openingGuidance",
                "gainedSquares", "vacatedSquares", "threatenedSquares", "followUpArrowUci"
        )) {
            required.add(reqField);
        }

        JsonObject schema = new JsonObject();
        schema.addProperty("type", "object");
        schema.add("properties", props);
        schema.add("required", required);

        JsonObject format = new JsonObject();
        format.addProperty("type", "text");
        format.addProperty("mime_type", "application/json");
        format.add("schema", schema);
        return format;
    }

    private static JsonObject stringProp(String description) {
        JsonObject p = new JsonObject();
        p.addProperty("type", "string");
        p.addProperty("description", description);
        return p;
    }

    private static JsonObject stringArrayProp(String description) {
        JsonObject item = new JsonObject();
        item.addProperty("type", "string");

        JsonObject arr = new JsonObject();
        arr.addProperty("type", "array");
        arr.add("items", item);
        arr.addProperty("description", description);
        return arr;
    }

    private static String getStringOrEmpty(JsonObject obj, String key) {
        if (obj == null || !obj.has(key) || obj.get(key).isJsonNull()) {
            return "";
        }
        return obj.get(key).getAsString();
    }

    private static String nonBlankOrDefault(String value, String fallback) {
        return (value == null || value.isBlank()) ? fallback : value.trim();
    }
}
