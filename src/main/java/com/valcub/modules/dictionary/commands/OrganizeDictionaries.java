package com.valcub.modules.dictionary.commands;

import com.fasterxml.jackson.databind.JsonNode;
import com.valcub.modules.dictionary.repository.DictionaryTreeMapper;
import com.valcub.modules.dictionary.repository.DictionaryTreeMapper.Folder;
import com.valcub.vaxt.kernel.BizException;
import com.valcub.vaxt.model.ApiResponse;
import com.valcub.vaxt.port.IdGenerator;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@RestController
public class OrganizeDictionaries {
    private record Node(String id, boolean folder, String parentId, int sortOrder) {
        String key() {
            return (folder ? "folder:" : "dictionary:") + id;
        }
    }

    private static final Comparator<Node> ORDER = Comparator.comparingInt(Node::sortOrder).thenComparing(Node::key);

    private final DictionaryTreeMapper mapper;
    private final IdGenerator ids;

    public OrganizeDictionaries(DictionaryTreeMapper mapper, IdGenerator ids) {
        this.mapper = mapper;
        this.ids = ids;
    }

    @PutMapping("/dictionaries/tree/order")
    @PreAuthorize("hasAuthority('dictionaries:update')")
    @Transactional
    public ApiResponse<Void> move(@RequestBody JsonNode body) {
        var request = DictionaryRequest.read(body, "revision", "nodeKey", "parentId", "beforeKey");
        String parentId = request.nullableText("parentId", 64);
        String beforeKey = request.nullableText("beforeKey", 80);
        checkRevision(request.text("revision", 36));

        var nodes = nodes();
        var moving = find(nodes, request.text("nodeKey", 80));
        if (parentId != null) {
            if (moving.folder()) {
                throw DictionaryRequest.invalid("目录不能放入其他目录");
            }
            find(nodes, "folder:" + parentId);
        }
        var siblings = children(nodes, parentId);
        int oldIndex = siblings.indexOf(moving);
        if (moving.key().equals(beforeKey) && oldIndex >= 0) {
            return ApiResponse.ok();
        }
        siblings.remove(moving);
        int index = beforeKey == null ? siblings.size() : siblings.indexOf(find(siblings, beforeKey));
        if (oldIndex == index) {
            return ApiResponse.ok();
        }
        siblings.add(index, moving);
        for (int i = 0; i < siblings.size(); i++) {
            var sibling = siblings.get(i);
            int order = i + 1;
            if (Objects.equals(sibling.parentId(), parentId) && sibling.sortOrder() == order) {
                continue;
            }
            if (sibling.folder()) {
                mapper.reorderFolder(sibling.id(), order);
            } else {
                mapper.placeDictionary(sibling.id(), parentId, order);
            }
        }
        advanceRevision();
        return ApiResponse.ok();
    }

    @DeleteMapping("/dictionaries/folders/{id}")
    @PreAuthorize("hasAuthority('dictionaries:delete')")
    @Transactional
    public ApiResponse<Void> delete(@PathVariable String id, @RequestParam String revision) {
        checkRevision(revision);
        var nodes = nodes();
        find(nodes, "folder:" + id);
        if (!children(nodes, id).isEmpty()) {
            throw new BizException("BIZ_DICTIONARY_FOLDER_NOT_EMPTY", "目录中仍有字典，无法删除");
        }
        mapper.deleteFolder(id);
        advanceRevision();
        return ApiResponse.ok();
    }

    String lock() {
        String revision = mapper.lockRevision();
        if (revision == null) {
            throw new IllegalStateException("Dictionary tree version is missing");
        }
        return revision;
    }

    void placeNew(String code, String folderName) {
        var nodes = nodes();
        String parentId = null;
        if (folderName != null) {
            parentId = mapper.folders().stream()
                    .filter(folder -> folder.name().equals(folderName))
                    .map(Folder::id)
                    .findFirst()
                    .orElseGet(() -> {
                        String id = String.valueOf(ids.nextId());
                        mapper.createFolder(new Folder(id, folderName, nextOrder(nodes, null)));
                        return id;
                    });
        }
        mapper.placeDictionary(code, parentId, nextOrder(nodes, parentId));
        advanceRevision();
    }

    void advanceRevision() {
        if (mapper.advanceRevision(UUID.randomUUID().toString()) != 1) {
            throw new IllegalStateException("Dictionary tree version is missing");
        }
    }

    private void checkRevision(String expected) {
        if (!lock().equals(expected)) {
            throw new BizException("BIZ_DICTIONARY_TREE_REVISION_CONFLICT", "字典目录已变更，请刷新后重试");
        }
    }

    private List<Node> nodes() {
        var nodes = new ArrayList<Node>();
        mapper.folders().forEach(folder -> nodes.add(new Node(folder.id(), true, null, folder.sortOrder())));
        mapper.dictionaries().forEach(type -> nodes.add(new Node(type.code(), false, type.folderId(), type.sortOrder())));
        return nodes;
    }

    private static List<Node> children(List<Node> nodes, String parentId) {
        var siblings = new ArrayList<Node>();
        for (var node : nodes) {
            if (Objects.equals(node.parentId(), parentId)) {
                siblings.add(node);
            }
        }
        siblings.sort(ORDER);
        return siblings;
    }

    private static Node find(List<Node> nodes, String key) {
        return nodes.stream().filter(node -> node.key().equals(key)).findFirst()
                .orElseThrow(() -> DictionaryRequest.invalid("字典树中没有对应位置的节点"));
    }

    private static int nextOrder(List<Node> nodes, String parentId) {
        return nodes.stream().filter(node -> Objects.equals(node.parentId(), parentId))
                .mapToInt(Node::sortOrder).max().orElse(0) + 1;
    }
}
