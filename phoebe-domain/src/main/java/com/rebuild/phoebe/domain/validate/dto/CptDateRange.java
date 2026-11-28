package com.rebuild.phoebe.domain.validate.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/**
 * CPT 占用时段（含首尾日期）。ownerId 为占用方（CPT 订单 id；外部占用为空）。
 * 对应原项目 CptIdeaDuplicateFilter.CacheDateRange，原项目按秒存 [start, end)，重建版按天存闭区间。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CptDateRange {
    private Long ownerId;
    private LocalDate start;
    private LocalDate end;

    public CptDateRange(LocalDate start, LocalDate end) {
        this(null, start, end);
    }

    public long days() {
        return end.toEpochDay() - start.toEpochDay() + 1;
    }

    public boolean overlaps(CptDateRange o) {
        return !(end.isBefore(o.start) || start.isAfter(o.end));
    }

    public String toDateRangeString() {
        return start + "~" + end;
    }

    /** 期望时段是否与任一占用时段冲突。 */
    public static boolean isRangeOverlap(CptDateRange range, List<CptDateRange> ranges) {
        return ranges.stream().anyMatch(range::overlaps);
    }

    /** 期望时段全部被占满（没有任何可用日期）。 */
    public static boolean isRangeOverlapAll(List<CptDateRange> checkRanges, List<CptDateRange> occupied) {
        return checkRanges.stream().allMatch(r -> calculateAvailableRanges(r.start, r.end, occupied).isEmpty());
    }

    /**
     * 在 [start, end] 中去掉已占用时段，返回剩余可用时段（按时间排序，相邻不合并）。
     */
    public static List<CptDateRange> calculateAvailableRanges(LocalDate start, LocalDate end, List<CptDateRange> occupied) {
        List<CptDateRange> available = new ArrayList<>();
        List<CptDateRange> sorted = occupied.stream()
                .sorted(Comparator.comparing(CptDateRange::getStart))
                .collect(Collectors.toList());
        LocalDate cursor = start;
        for (CptDateRange r : sorted) {
            if (r.end.isBefore(cursor)) {
                continue;
            }
            if (r.start.isAfter(end)) {
                break;
            }
            if (r.start.isAfter(cursor)) {
                available.add(new CptDateRange(cursor, r.start.minusDays(1)));
            }
            if (!r.end.isBefore(cursor)) {
                cursor = r.end.plusDays(1);
            }
            if (cursor.isAfter(end)) {
                break;
            }
        }
        if (!cursor.isAfter(end)) {
            available.add(new CptDateRange(cursor, end));
        }
        return available;
    }

    /** 多个基础时段分别去掉占用时段。 */
    public static List<CptDateRange> subtract(List<CptDateRange> base, List<CptDateRange> occupied) {
        List<CptDateRange> result = new ArrayList<>();
        base.forEach(b -> result.addAll(calculateAvailableRanges(b.start, b.end, occupied)));
        return result;
    }

    /** 冲突部分：基础时段与占用时段的交集，用于提示。 */
    public static List<CptDateRange> intersect(List<CptDateRange> base, List<CptDateRange> occupied) {
        List<CptDateRange> result = new ArrayList<>();
        for (CptDateRange b : base) {
            for (CptDateRange o : occupied) {
                if (b.overlaps(o)) {
                    LocalDate s = b.start.isAfter(o.start) ? b.start : o.start;
                    LocalDate e = b.end.isBefore(o.end) ? b.end : o.end;
                    result.add(new CptDateRange(o.ownerId, s, e));
                }
            }
        }
        result.sort(Comparator.comparing(CptDateRange::getStart));
        return result;
    }

    public static String join(List<CptDateRange> ranges) {
        return ranges.stream().map(CptDateRange::toDateRangeString).collect(Collectors.joining("，"));
    }
}
