package com.endurance.ui;

import com.endurance.model.Car;
import com.endurance.sim.RaceSimulator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 圈内显示状态：把上一圈到最新已结算圈的差距变化，分散到下一圈的动画中。
 * 赛道位置和排名共用此状态，不预测未来圈速、不改变比赛计算或存档。
 */
public final class RaceMotion {
    private RaceSimulator source;
    private int completedLaps = -1;
    private Map<Integer, Double> from = Map.of();
    private Map<Integer, Double> to = Map.of();
    private Map<Integer, Double> displayed = Map.of();
    private double lastPhase;
    private boolean interpolating;

    public void update(RaceSimulator simulator, double phase, boolean animate) {
        if (source == simulator && simulator.completedLaps() == completedLaps && phase < lastPhase) {
            // 红旗等待周期不增加圈数，不能每次回到 phase=0 都重放旧的差距变化。
            from = to;
        }
        if (source != simulator || simulator.completedLaps() != completedLaps) {
            Map<Integer, Double> current = new LinkedHashMap<>();
            for (Car car : simulator.cars()) {
                current.put(car.number(), car.totalTime());
            }
            boolean consecutive = source == simulator && simulator.completedLaps() == completedLaps + 1;
            from = consecutive && animate ? to : current;
            to = current;
            source = simulator;
            completedLaps = simulator.completedLaps();
        }
        // 单步推进、读档和完赛直接显示结算结果；暂停不改变 animate，因而不会跳位。
        interpolating = animate && !simulator.isFinished();
        double p = interpolating ? Math.max(0, Math.min(1, phase)) : 1;
        double eased = p * p * (3 - 2 * p);
        Map<Integer, Double> frame = new LinkedHashMap<>();
        for (Car car : simulator.cars()) {
            double end = to.getOrDefault(car.number(), car.totalTime());
            double start = from.getOrDefault(car.number(), end);
            frame.put(car.number(), start + (end - start) * eased);
        }
        displayed = frame;
        lastPhase = phase;
    }

    public double time(Car car) {
        return displayed.getOrDefault(car.number(), car.totalTime());
    }

    public boolean isInterpolating() {
        return interpolating;
    }

    public List<Car> standings() {
        if (source == null) {
            return List.of();
        }
        List<Car> cars = new ArrayList<>(source.cars());
        // 排序稳定；相同时间时不反复抖动，退赛车仍按官方规则排最后。
        cars.sort(Comparator.comparing(Car::isRetired)
                .thenComparingDouble(car -> car.isRetired() ? 0 : time(car)));
        return cars;
    }

    public double gap(Car car) {
        double leader = source.cars().stream().filter(c -> !c.isRetired())
                .mapToDouble(this::time).min().orElse(0);
        return Math.max(0, time(car) - leader);
    }

    public double progress(Car car, double phase) {
        if (car.isRetired()) {
            return 0.995;
        }
        double average = source.config().track().baseLapSeconds() + 4;
        double fraction = phase - gap(car) / average;
        return fraction - Math.floor(fraction);
    }
}
