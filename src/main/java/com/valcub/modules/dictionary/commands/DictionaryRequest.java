package com.valcub.modules.dictionary.commands;

import com.fasterxml.jackson.databind.JsonNode;
import com.valcub.vaxt.kernel.BizException;
import com.valcub.vaxt.model.ResponseCode;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Parses the write contract without Jackson's default string/number/boolean coercions. */
record DictionaryRequest(JsonNode body) {
    static DictionaryRequest read(JsonNode body, String... fields) {
        if (body == null || !body.isObject()) {
            throw invalid("请求须为 JSON 对象");
        }
        Set<String> allowed = Set.of(fields);
        body.fieldNames().forEachRemaining(field -> {
            if (!allowed.contains(field)) {
                throw invalid("不支持修改字段 " + field);
            }
        });
        return new DictionaryRequest(body);
    }

    DictionaryRequest optionalObject(String field, String... fields) {
        JsonNode node = body.get(field);
        return node == null ? null : read(node, fields);
    }

    List<DictionaryRequest> array(String field, String... fields) {
        JsonNode node = body.get(field);
        if (node == null) {
            return List.of();
        }
        if (!node.isArray()) {
            throw invalid(field + " 必须是数组");
        }
        var requests = new ArrayList<DictionaryRequest>(node.size());
        for (JsonNode element : node) {
            requests.add(read(element, fields));
        }
        return requests;
    }

    String text(String field, int maxLength) {
        JsonNode node = body.path(field);
        if (!node.isTextual() || node.textValue().isBlank()) {
            throw invalid(field + " 不能为空");
        }
        String text = node.textValue().strip();
        if (text.codePointCount(0, text.length()) > maxLength) {
            throw invalid(field + " 超出长度限制");
        }
        return text;
    }

    String nullableText(String field, int maxLength) {
        JsonNode node = body.path(field);
        return node.isMissingNode() || node.isNull() ? null : text(field, maxLength);
    }

    boolean enabled() {
        JsonNode node = body.path("enabled");
        if (!node.isBoolean()) {
            throw invalid("enabled 必须是布尔值");
        }
        return node.booleanValue();
    }

    int sortOrder() {
        JsonNode node = body.path("sortOrder");
        if (!node.isIntegralNumber() || !node.canConvertToInt()) {
            throw invalid("sortOrder 必须是有效整数");
        }
        return node.intValue();
    }

    long revision() {
        JsonNode node = body.path("revision");
        if (!node.isIntegralNumber() || !node.canConvertToLong() || node.longValue() < 0) {
            throw invalid("revision 必须是有效版本号");
        }
        return node.longValue();
    }

    Object value() {
        JsonNode node = body.path("value");
        if (node.isTextual()) return node.textValue();
        if (node.isIntegralNumber()) return node.bigIntegerValue();
        if (node.isBoolean()) return node.booleanValue();
        throw invalid("value 必须是文本、整数或布尔值");
    }

    static BizException invalid(String message) {
        return new BizException(ResponseCode.REQ_INVALID_PARAM.code(), message);
    }
}
