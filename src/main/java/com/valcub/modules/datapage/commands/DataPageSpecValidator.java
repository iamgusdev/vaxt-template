package com.valcub.modules.datapage.commands;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.valcub.shared.port.DatasetPort.DatasetDescriptor;
import com.valcub.vaxt.kernel.BizException;
import com.valcub.vaxt.model.ResponseCode;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

/**
 * Server-side json-render document validator mirroring the P1 TypeScript Catalog contract.
 */
@Component
public class DataPageSpecValidator {

    public static final String FORMAT_VERSION = "1.0";
    public static final String CATALOG_VERSION = "1.0.0";

    private static final Set<String> ALLOWED_COMPONENTS = Set.of(
            "PageShell", "FilterForm", "ActionBar", "RecordTable", "RecordForm"
    );

    private static final Set<String> ALLOWED_ACTIONS = Set.of(
            "queryRecords", "openCreateForm", "openEditForm", "submitRecord", "deleteRecord"
    );

    private final ObjectMapper objectMapper;

    public DataPageSpecValidator(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public JsonNode parseAndValidate(String documentJson, DatasetDescriptor dataset) {
        JsonNode doc;
        try {
            doc = objectMapper.readTree(documentJson);
        } catch (Exception ex) {
            throw new BizException(ResponseCode.REQ_INVALID_PARAM.code(), "页面文档 JSON 格式无效");
        }
        if (doc == null || !doc.isObject()) {
            throw new BizException(ResponseCode.REQ_INVALID_PARAM.code(), "页面文档必须为 JSON 对象");
        }
        if (!FORMAT_VERSION.equals(doc.path("formatVersion").asText())) {
            throw new BizException(ResponseCode.REQ_INVALID_PARAM.code(), "不支持的文档格式版本");
        }
        if (!CATALOG_VERSION.equals(doc.path("catalogVersion").asText())) {
            throw new BizException(ResponseCode.REQ_INVALID_PARAM.code(), "不支持的目录版本");
        }
        JsonNode spec = doc.path("spec");
        String root = spec.path("root").asText("");
        JsonNode elements = spec.path("elements");
        if (root.isBlank() || !elements.isObject() || !elements.has(root)) {
            throw new BizException(ResponseCode.REQ_INVALID_PARAM.code(), "文档缺少有效的根节点 root");
        }

        validateTree(root, elements, new HashSet<>(), new HashSet<>());

        Set<String> datasetFields = new HashSet<>();
        if (dataset != null) {
            dataset.fields().forEach(f -> datasetFields.add(f.key()));
        }

        Iterator<Map.Entry<String, JsonNode>> iter = elements.fields();
        while (iter.hasNext()) {
            Map.Entry<String, JsonNode> entry = iter.next();
            String nodeKey = entry.getKey();
            JsonNode node = entry.getValue();
            String type = node.path("type").asText("");
            if (!ALLOWED_COMPONENTS.contains(type)) {
                throw new BizException(ResponseCode.REQ_INVALID_PARAM.code(), "节点 " + nodeKey + " 包含未知组件类型: " + type);
            }
            validateActions(nodeKey, node.path("on"));
            if (dataset != null) {
                validateDatasetBindings(nodeKey, type, node.path("props"), dataset, datasetFields);
            }
        }
        return doc;
    }

    private void validateTree(String key, JsonNode elements, Set<String> visiting, Set<String> visited) {
        if (!visiting.add(key)) {
            throw new BizException(ResponseCode.REQ_INVALID_PARAM.code(), "文档节点存在循环引用: " + key);
        }
        if (visited.contains(key)) {
            visiting.remove(key);
            return;
        }
        JsonNode node = elements.get(key);
        if (node == null || !node.isObject()) {
            throw new BizException(ResponseCode.REQ_INVALID_PARAM.code(), "文档引用的子节点不存在: " + key);
        }
        JsonNode children = node.path("children");
        if (children.isArray()) {
            for (JsonNode child : children) {
                String childKey = child.asText("");
                if (childKey.isBlank() || !elements.has(childKey)) {
                    throw new BizException(ResponseCode.REQ_INVALID_PARAM.code(), "节点 " + key + " 引用了不存在的子节点: " + childKey);
                }
                validateTree(childKey, elements, visiting, visited);
            }
        }
        visiting.remove(key);
        visited.add(key);
    }

    private void validateActions(String nodeKey, JsonNode onNode) {
        if (!onNode.isObject()) {
            return;
        }
        Iterator<Map.Entry<String, JsonNode>> it = onNode.fields();
        while (it.hasNext()) {
            JsonNode binding = it.next().getValue();
            if (binding.isObject() && binding.has("action")) {
                checkAction(nodeKey, binding.path("action").asText(""));
            } else if (binding.isArray()) {
                for (JsonNode item : binding) {
                    if (item.isObject() && item.has("action")) {
                        checkAction(nodeKey, item.path("action").asText(""));
                    }
                }
            }
        }
    }

    private void checkAction(String nodeKey, String action) {
        if (!ALLOWED_ACTIONS.contains(action)) {
            throw new BizException(ResponseCode.REQ_INVALID_PARAM.code(), "节点 " + nodeKey + " 包含未声明动作: " + action);
        }
    }

    private void validateDatasetBindings(
            String nodeKey,
            String type,
            JsonNode props,
            DatasetDescriptor dataset,
            Set<String> datasetFields
    ) {
        if ("RecordTable".equals(type)) {
            for (JsonNode col : props.path("columns")) {
                String key = col.path("key").asText("");
                if (!datasetFields.contains(key)) {
                    throw new BizException(ResponseCode.REQ_INVALID_PARAM.code(), "表格列不属于当前数据集: " + key);
                }
            }
            if (props.path("allowUpdate").asBoolean(false) && (!dataset.capabilities().update() || dataset.rowKey() == null)) {
                throw new BizException(ResponseCode.REQ_INVALID_PARAM.code(), "当前数据集不支持行修改");
            }
            if (props.path("allowDelete").asBoolean(false) && (!dataset.capabilities().delete() || dataset.rowKey() == null)) {
                throw new BizException(ResponseCode.REQ_INVALID_PARAM.code(), "当前数据集不支持行删除");
            }
        } else if ("ActionBar".equals(type)) {
            if (props.path("allowCreate").asBoolean(false) && !dataset.capabilities().create()) {
                throw new BizException(ResponseCode.REQ_INVALID_PARAM.code(), "当前数据集不支持新增");
            }
        } else if ("RecordForm".equals(type)) {
            if (!dataset.capabilities().create() && !dataset.capabilities().update()) {
                throw new BizException(ResponseCode.REQ_INVALID_PARAM.code(), "只读数据集不允许包含写入表单");
            }
            for (JsonNode field : props.path("fields")) {
                String key = field.path("key").asText("");
                if (!datasetFields.contains(key)) {
                    throw new BizException(ResponseCode.REQ_INVALID_PARAM.code(), "表单字段不属于当前数据集: " + key);
                }
            }
        }
    }
}
