package com.tiqi.tiqichess.app;

import com.tiqi.tiqichess.data.StatsDashboardData;
import com.tiqi.tiqichess.data.StatsRepository;

import java.sql.SQLException;

/**
 * Tầng Service cung cấp số liệu thống kê và nhận xét lối chơi cho giao diện Thống kê.
 */
public final class StatsService {
    private final StatsRepository statsRepository = new StatsRepository();

    public StatsDashboardData loadDashboard(int playerId, Integer levelFilter, Integer recentDaysFilter) throws SQLException {
        return statsRepository.loadDashboard(playerId, levelFilter, recentDaysFilter);
    }
}
