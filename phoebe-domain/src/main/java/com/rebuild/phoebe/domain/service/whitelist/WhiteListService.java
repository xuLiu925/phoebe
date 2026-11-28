package com.rebuild.phoebe.domain.service.whitelist;

import com.rebuild.phoebe.domain.entity.WhiteListItem;
import com.rebuild.phoebe.domain.enums.WhiteListType;
import com.rebuild.phoebe.domain.repository.WhiteListItemRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

/** 名单服务（含黑名单类型）。 */
@Service
public class WhiteListService {
    @Autowired
    private WhiteListItemRepository whiteListItemRepository;

    public boolean isInWhiteList(Object value, WhiteListType type) {
        if (value == null) {
            return false;
        }
        return whiteListItemRepository.existsByTypeAndItemValue(type, String.valueOf(value));
    }

    public List<WhiteListItem> getWhiteList(WhiteListType type) {
        return type == null ? whiteListItemRepository.findAllByOrderByIdAsc()
                : whiteListItemRepository.findByTypeOrderByIdAsc(type);
    }

    public List<String> getWhiteListValues(WhiteListType type) {
        return getWhiteList(type).stream().map(WhiteListItem::getItemValue).collect(Collectors.toList());
    }

    public WhiteListItem add(WhiteListType type, String value, String remark) {
        WhiteListItem item = new WhiteListItem();
        item.setType(type);
        item.setItemValue(value.trim());
        item.setRemark(remark);
        whiteListItemRepository.save(item);
        return item;
    }

    public void remove(Long id) {
        whiteListItemRepository.deleteById(id);
    }
}
