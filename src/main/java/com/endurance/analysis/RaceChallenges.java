package com.endurance.analysis;

import com.endurance.sim.LapResult;
import java.util.List;

/** 单场挑战只读取同一辆车按圈号排列的记录，名次为全场名次。 */
public final class RaceChallenges {
    private RaceChallenges() {}

    public record Badge(String name, boolean earned, String detail) {}

    public static List<Badge> evaluate(List<LapResult> laps, int totalLaps, boolean retired) {
        long bestSpread = Long.MAX_VALUE;
        int bestEnd = 0;
        int gain = 0;
        int gainLap = 0;
        int finalGain = 0;
        for (int i = 1; i < laps.size(); i++) {
            LapResult prev = laps.get(i - 1);
            LapResult cur = laps.get(i);
            if (cur.lap() != prev.lap() + 1 || cur.safetyCar() || prev.safetyCar()) {
                continue;
            }
            int change = prev.position() - cur.position();
            if (change > gain) {
                gain = change;
                gainLap = cur.lap();
            }
            if (cur.lap() == totalLaps && !retired) {
                finalGain = change;
            }
            if (i < 2) continue;
            LapResult first = laps.get(i - 2);
            if (first.safetyCar() || first.lap() != cur.lap() - 2) continue;

            // 与复盘显示的毫秒精度一致，避免浮点误差影响临界值。
            long a = Math.round(first.lapTime() * 1000);
            long b = Math.round(prev.lapTime() * 1000);
            long c = Math.round(cur.lapTime() * 1000);
            long spread = Math.max(a, Math.max(b, c)) - Math.min(a, Math.min(b, c));
            if (spread < bestSpread) {
                bestSpread = spread;
                bestEnd = cur.lap();
            }
        }
        return List.of(
                new Badge("节拍大师", bestSpread <= 500, bestEnd == 0
                        ? "连续三圈用时极差 ≤ 500 毫秒"
                        : "第 " + (bestEnd - 2) + "–" + bestEnd + " 圈相差 " + bestSpread + " / 500 毫秒"),
                new Badge("突围高手", gain >= 3, gain == 0
                        ? "单圈提升 3 名" : "第 " + gainLap + " 圈提升 " + gain + " 名（目标 3 名）"),
                new Badge("压线冲刺", finalGain > 0, finalGain > 0
                        ? "末圈提升 " + finalGain + " 名" : "末圈提升至少 1 名并完赛"));
    }
}
