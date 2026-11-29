package com.tiqi.tiqichess.data;

import java.time.LocalDateTime;

/**
 * Hồ sơ người chơi local (bảng {@code Players}).
 */
public record PlayerProfile(int playerId, String displayName, LocalDateTime createdAt) {
    @Override
    public String toString() {
        return displayName;
    }
}
