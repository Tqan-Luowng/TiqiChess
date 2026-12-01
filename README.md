<p align="center">
  <img src="src/main/resources/com/tiqi/tiqichess/icons/app-logo.png" alt="TiqiChess Logo" width="96" height="96" />
</p>

<h1 align="center">TiqiChess</h1>

<p align="center">
  <strong>Ứng dụng Cờ vua Desktop bằng Java 21 &amp; JavaFX 21 — tích hợp Stockfish 19, Chế độ Thử biến (What-If Sandbox), Mũi tên kiểu Chess.com, Chấm điểm trực tiếp V2, Maia/Lc0 và Gia sư Chiến lược AI.</strong>
</p>

---

## Tính năng nổi bật

- **Hệ thống Bot đa chế độ:**
  - **Stockfish Cổ điển (6 cấp độ):** từ *Tập chơi* (~600 Elo) đến *Đại kiện tướng* (~2800 Elo) sử dụng `UCI_LimitStrength` & `Skill Level`.
  - **Bot Nâng cấp (6 cấp độ):** sử dụng `MultiPV` kết hợp Sách khai cuộc (*Opening Book*) và thuật toán chống lỗi ngớ ngẩn để tạo trải nghiệm tự nhiên theo từng mức Elo.
  - **Maia / Leela Chess Zero (tùy chọn):** hỗ trợ gắn `lc0.exe` và trọng số `maia-*.pb.gz` để đấu với phong cách giống người thật.
- **Chế độ Thử biến / Giả định (*What-If Sandbox* — thuần Stockfish 19):**
  - Bật nút **`Thử biến`** ngay trong trận đấu **hoặc trong màn Xem lại** để tự do kéo **cả quân Trắng lẫn quân Đen** trên bản sao độc lập (không ảnh hưởng ván đấu thật hay CSDL).
  - Nút **`Thử nước Bot`** / **`Thử lại nước này`** lùi mốc về ngay trước nước vừa đi để tự tay kiểm chứng phương án thay thế.
  - Phân tích tức thì bằng **Stockfish 19 (`MultiPV = 3` + cache FEN)** kèm giải thích tiếng Việt, vẽ mũi tên biến `#1` / `#2` và nút **`▶ Xem`** chạy hoạt ảnh mô phỏng chuỗi nước đi trực tiếp trên bàn cờ.
- **Đấu theo Loạt ván (Series Scoreboard) & Hoàn tác hai chiều (Undo / Redo):**
  - Tự động tích lũy tỉ số loạt đấu (`1 – 0`, `1.5 – 0.5`, `2 – 1`...) ngay trên bảng điểm 2 bên và tự động **đổi phe Trắng ↔ Đen** mỗi khi bấm **Đấu lại**.
  - Hỗ trợ **Lùi (`Ctrl + Z`)** và **Tiến lại (`Ctrl + Y` / `Ctrl + Shift + Z`)** nếu bấm lùi bước nhầm, đồng bộ nhất quán với CSDL.
- **Vẽ mũi tên & tô ô kiểu Chess.com:**
  - Giữ **chuột phải kéo** từ ô A → B để vẽ mũi tên (tự động vẽ mũi tên chữ **L** cho quân Mã); **nhấp chuột phải** 1 ô để tô sáng.
  - 4 màu phím bổ trợ: mặc định **Vàng cam**, `Ctrl` **Xanh lá**, `Shift` **Đỏ**, `Alt` **Xanh lam**; **nhấp chuột trái** để xóa nhanh.
- **Chấm điểm nước đi trực tiếp & Xem lại hậu trận:**
  - Phân loại chuẩn Chess.com V2 (`Brilliant !!`, `Great !`, `Best`, `Excellent`, `Good`, `Inaccuracy`, `Mistake`, `Miss`, `Blunder`) dựa trên xác suất thắng/hòa/thua (`UCI_ShowWDL` — *Expected Points*).
  - Biểu đồ lợi thế, tính % độ chính xác (*Accuracy*), nhận diện Khai cuộc trực tiếp và gợi ý đổi hướng khai cuộc.
- **Gia sư Chiến lược AI (tùy chọn):**
  - Kết hợp Stockfish 19 với Gemini API để giải thích kế hoạch tác chiến đa nhánh, kèm nút **`▶ Xem biến`** ngay trên thẻ hướng dẫn. Khi chưa gắn API Key vẫn tự động hoạt động bằng chế độ dự phòng thuần Stockfish.
- **Giao diện Grandmaster Salon & Game Feel:**
  - Nhúng sẵn bộ font tiếng Việt (`Source Serif 4`, `Be Vietnam Pro`, `JetBrains Mono`), kéo-thả 60fps, hoạt ảnh lướt quân, âm thanh xúc giác và nhiều chủ đề bàn cờ / bộ quân cờ.
- **Lưu hồ sơ & Thống kê (MS SQL Server):**
  - Tự động lưu lịch sử ván đấu, biên bản PGN, thống kê thắng/hòa/thua theo cấp độ Bot; tự chuyển sang chế độ Offline mượt mà nếu chưa cấu hình SQL Server.

---

## Công nghệ sử dụng

| Thành phần | Công nghệ |
|---|---|
| Ngôn ngữ & UI | Java 21, JavaFX 21.0.5, CSS tùy biến |
| Chess Engine | Stockfish 19 (giao tiếp UCI 2 tiến trình độc lập), Maia / Lc0 (tùy chọn) |
| AI Coach (tùy chọn) | Google Gemini Interactions API + `PositionDeltaExtractor` |
| Cơ sở dữ liệu | Microsoft SQL Server (`mssql-jdbc`) |
| Build & Đóng gói | Maven 3, `jpackage` (Portable Windows `.exe`), JUnit 5 |

---

## Cấu trúc dự án

```text
src/
├── main/
│   ├── java/com/tiqi/tiqichess/
│   │   ├── core/        # Luật cờ vua thuần Java (Position, MoveGenerator, FEN, SAN, PGN, Perft)
│   │   ├── engine/      # StockfishEngine (UCI), UpgradedBotEngine, MaiaUciEngine, Locator
│   │   ├── analysis/    # LiveMoveEvaluator, MoveClassifier, SandboxExplorer, SandboxAnalyzer, OpeningBook
│   │   ├── coach/       # CoachService, GeminiCoachClient, PositionDeltaExtractor
│   │   ├── data/        # Kết nối MS SQL Server & các Repository
│   │   ├── app/         # GameService, AppSettings, SoundEffects
│   │   └── ui/          # BoardView, MatchScreen, HomeScreen, ReviewScreen, StatsScreen, OptionsScreen
│   └── resources/com/tiqi/tiqichess/
│       ├── fonts/       # Font tiếng Việt nhúng sẵn (.ttf)
│       ├── icons/       # Logo quân Mã nền xanh lá (.png / .ico)
│       ├── sprites/     # Bộ quân cờ pixel-art & classic
│       └── styles/      # app.css (Grandmaster Salon theme)
└── test/                # 57 JUnit 5 tests (Perft, Rules, MultiPV, Maia, Sandbox, Coach, UI)
```

---

## Hướng dẫn cài đặt & chạy

### 1. Yêu cầu môi trường
- **JDK 21** trở lên
- **Maven 3.9+** (hoặc Maven tích hợp sẵn trong IntelliJ IDEA)
- **Stockfish 19** (`stockfish.exe`)

### 2. Chuẩn bị Engine & Cấu hình DB (tùy chọn)
1. Tải `stockfish.exe` và đặt vào thư mục `engines/stockfish.exe` (ngay bên trong hoặc ngang cấp thư mục `Chess`), hoặc chọn đường dẫn trực tiếp trong màn hình **Options** của game.
2. *(Tùy chọn)* Nếu muốn lưu lịch sử vào MS SQL Server, tạo bản sao cấu hình từ [db.properties.example](src/main/resources/db.properties.example) thành `src/main/resources/db.properties` và điền thông tin kết nối của bạn. Nếu bỏ qua, game vẫn chạy bình thường ở chế độ Offline.

### 3. Chạy ứng dụng & Kiểm thử
```bash
# Chạy toàn bộ bộ test (57 tests)
mvn test

# Chạy trực tiếp ứng dụng JavaFX
mvn javafx:run
```
Hoặc mở dự án bằng IntelliJ IDEA và chạy trực tiếp lớp `com.tiqi.tiqichess.Launcher`.

---

## Đóng gói Portable `.exe` trên Windows

Sử dụng `jpackage` đi kèm JDK 21 để tạo thư mục Portable chạy được trên máy Windows chưa cài Java:

```powershell
# 1. Build JAR và gom toàn bộ thư viện runtime
mvn clean package dependency:copy-dependencies "-DoutputDirectory=target\jpackage-input" "-DincludeScope=runtime"
Copy-Item "target\Chess-1.0-SNAPSHOT.jar" -Destination "target\jpackage-input" -Force

# 2. Đóng gói TiqiChess.exe (app-image)
jpackage --type app-image `
  --name TiqiChess `
  --app-version 1.0.0 `
  --input target\jpackage-input `
  --main-jar Chess-1.0-SNAPSHOT.jar `
  --main-class com.tiqi.tiqichess.Launcher `
  --dest dist `
  --icon src\main\resources\com\tiqi\tiqichess\icons\app-logo.ico `
  --java-options "-Dfile.encoding=UTF-8"
```
Sau đó chép `stockfish.exe` vào `dist\TiqiChess\engines\stockfish.exe` là có thể chạy trực tiếp `dist\TiqiChess\TiqiChess.exe`.
