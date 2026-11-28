package com.rebuild.phoebe.domain.api.resource;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * 资源系统接口（对应原项目调用外部资源系统查询华表买词冲突）。
 * 重建版默认实现读本地表 pb_huabiao_occupation；接入真实系统时替换实现即可。
 */
public interface ResourceFacade {

    /**
     * 查询词在 [start, end]（含首尾）内与华表位已售排期的冲突。key 为小写后的词。
     */
    Map<String, WordConflictDto> queryHuabiaoQueriesConflict(List<String> words, LocalDate start, LocalDate end);
}
