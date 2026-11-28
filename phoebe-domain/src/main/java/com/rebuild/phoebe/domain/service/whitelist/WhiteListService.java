package com.rebuild.phoebe.domain.service.whitelist;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.rebuild.phoebe.domain.entity.WhiteListItem;
import com.rebuild.phoebe.domain.enums.WhiteListType;
import com.rebuild.phoebe.domain.mapper.WhiteListItemMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

/** 名单服务（含黑名单类型）。 */
@Service
public class WhiteListService {
    @Autowired
    private WhiteListItemMapper whiteListItemMapper;

    public boolean isInWhiteList(Object value, WhiteListType type) {
        if (value == null) {
            return false;
        }
        return whiteListItemMapper.selectCount(new LambdaQueryWrapper<WhiteListItem>()
                .eq(WhiteListItem::getType, type)
                .eq(WhiteListItem::getItemValue, String.valueOf(value))) > 0;
    }

    public List<WhiteListItem> getWhiteList(WhiteListType type) {
        return whiteListItemMapper.selectList(new LambdaQueryWrapper<WhiteListItem>()
                .eq(type != null, WhiteListItem::getType, type)
                .orderByAsc(WhiteListItem::getId));
    }

    public List<String> getWhiteListValues(WhiteListType type) {
        return getWhiteList(type).stream().map(WhiteListItem::getItemValue).collect(Collectors.toList());
    }

    public WhiteListItem add(WhiteListType type, String value, String remark) {
        WhiteListItem item = new WhiteListItem();
        item.setType(type);
        item.setItemValue(value.trim());
        item.setRemark(remark);
        whiteListItemMapper.insert(item);
        return item;
    }

    public void remove(Long id) {
        whiteListItemMapper.deleteById(id);
    }
}
