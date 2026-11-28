package com.rebuild.phoebe.domain.api.resource.impl;

import com.rebuild.phoebe.domain.api.resource.ResourceFacade;
import com.rebuild.phoebe.domain.api.resource.WordConflictDto;
import com.rebuild.phoebe.domain.entity.HuabiaoOccupation;
import com.rebuild.phoebe.domain.repository.HuabiaoOccupationRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@Service
public class LocalResourceFacadeImpl implements ResourceFacade {
    @Autowired
    private HuabiaoOccupationRepository huabiaoOccupationRepository;

    @Override
    public Map<String, WordConflictDto> queryHuabiaoQueriesConflict(List<String> words, LocalDate start, LocalDate end) {
        Map<String, WordConflictDto> result = new LinkedHashMap<>();
        if (words == null || words.isEmpty()) {
            return result;
        }
        List<String> lower = words.stream().map(w -> w.trim().toLowerCase(Locale.ROOT)).distinct()
                .collect(Collectors.toList());
        List<HuabiaoOccupation> occupied = huabiaoOccupationRepository
                .findByWordInAndStartDateLessThanEqualAndEndDateGreaterThanEqual(lower, end, start);
        for (String w : lower) {
            WordConflictDto dto = new WordConflictDto();
            dto.setWord(w);
            occupied.stream().filter(o -> o.getWord().equals(w))
                    .forEach(o -> dto.getConflictIntervals().add(
                            new WordConflictDto.ConflictInterval(o.getStartDate(), o.getEndDate())));
            dto.setIsConflict(!dto.getConflictIntervals().isEmpty());
            result.put(w, dto);
        }
        log.info("queryHuabiaoQueriesConflict, words: {}, {}~{}, conflict: {}", lower, start, end,
                result.values().stream().filter(WordConflictDto::getIsConflict).map(WordConflictDto::getWord)
                        .collect(Collectors.toList()));
        return result;
    }
}
