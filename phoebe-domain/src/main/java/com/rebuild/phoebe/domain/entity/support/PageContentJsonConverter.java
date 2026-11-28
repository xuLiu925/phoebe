package com.rebuild.phoebe.domain.entity.support;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rebuild.phoebe.domain.middlepage.PageContent;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/** 中间页内容 ⇄ JSON 文本列。 */
@Converter
public class PageContentJsonConverter implements AttributeConverter<PageContent, String> {
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Override
    public String convertToDatabaseColumn(PageContent attribute) {
        if (attribute == null) {
            return null;
        }
        try {
            return MAPPER.writeValueAsString(attribute);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("无法序列化中间页内容", e);
        }
    }

    @Override
    public PageContent convertToEntityAttribute(String dbData) {
        if (dbData == null || dbData.isBlank()) {
            return null;
        }
        try {
            return MAPPER.readValue(dbData, PageContent.class);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("中间页内容 JSON 格式错误", e);
        }
    }
}
