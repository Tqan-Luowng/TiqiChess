package com.tiqi.tiqichess;

import com.tiqi.tiqichess.ui.TiqiChessApp;

/**
 * Launcher không kế thừa {@link javafx.application.Application} để chạy trực tiếp
 * từ nút Run của IntelliJ IDEA mà không cần cấu hình thêm VM options module-path.
 */
public final class Launcher {
    private Launcher() {
    }

    public static void main(String[] args) {
        TiqiChessApp.main(args);
    }
}
