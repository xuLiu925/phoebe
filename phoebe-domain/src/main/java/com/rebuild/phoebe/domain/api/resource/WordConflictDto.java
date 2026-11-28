package com.rebuild.phoebe.domain.api.resource;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** 词在华表位的占用冲突结果。 */
@Data
public class WordConflictDto {
    private String word;
    private Boolean isConflict = false;
    private List<ConflictInterval> conflictIntervals = new ArrayList<>();

    /** 冲突区间（含首尾日期）。 */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ConflictInterval {
        private LocalDate startDate;
        private LocalDate endDate;
    }
}
