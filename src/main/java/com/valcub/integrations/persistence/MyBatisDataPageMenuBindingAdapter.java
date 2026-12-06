package com.valcub.integrations.persistence;

import com.valcub.shared.port.AccessRevisionPort;
import com.valcub.shared.port.DataPageMenuBindingPort;
import com.valcub.vaxt.kernel.BizException;
import com.valcub.vaxt.port.ClockProvider;
import com.valcub.vaxt.port.IdGenerator;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Component
public class MyBatisDataPageMenuBindingAdapter implements DataPageMenuBindingPort {

    private final DataPageMenuBindingMapper mapper;
    private final AccessRevisionPort accessRevisionPort;
    private final IdGenerator idGenerator;
    private final ClockProvider clockProvider;

    public MyBatisDataPageMenuBindingAdapter(
            DataPageMenuBindingMapper mapper,
            AccessRevisionPort accessRevisionPort,
            IdGenerator idGenerator,
            ClockProvider clockProvider
    ) {
        this.mapper = mapper;
        this.accessRevisionPort = accessRevisionPort;
        this.idGenerator = idGenerator;
        this.clockProvider = clockProvider;
    }

    @Override
    public Optional<Binding> findActiveByPageId(String pageId) {
        if (pageId == null || pageId.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(mapper.selectActiveByPageId(pageId));
    }

    @Override
    public Optional<Binding> findActiveByMenuId(String menuId) {
        if (menuId == null || menuId.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(mapper.selectActiveByMenuId(menuId));
    }

    @Override
    public Map<String, Binding> findActiveByPageIds(Collection<String> pageIds) {
        if (pageIds == null || pageIds.isEmpty()) {
            return Map.of();
        }
        Map<String, Binding> map = new LinkedHashMap<>();
        for (Binding binding : mapper.selectActiveByPageIds(pageIds)) {
            map.put(binding.pageId(), binding);
        }
        return map;
    }

    @Override
    public List<Binding> listActiveBindings() {
        return mapper.selectAllActive();
    }

    @Override
    @Transactional
    public Binding bindNewMenu(String pageId, String parentMenuId, String menuName, String actorId, String clientIp) {
        accessRevisionPort.lockRevision();
        Binding existing = mapper.selectActiveByPageId(pageId);
        if (existing != null) {
            return existing;
        }
        String canonicalPath = DataPageMenuBindingPort.canonicalPath(pageId);
        Instant now = clockProvider.now();
        String existingMenuId = mapper.selectMenuIdByPath(canonicalPath);
        if (existingMenuId != null) {
            Binding priorBinding = mapper.selectAnyByPageId(pageId);
            if (priorBinding == null || !existingMenuId.equals(priorBinding.menuId())) {
                throw new BizException("BIZ_MENU_PATH_CONFLICT", "目标业务路径已被其他菜单占用: " + canonicalPath);
            }
            mapper.upsertBinding(pageId, existingMenuId, canonicalPath, actorId, now);
            accessRevisionPort.bumpRevision();
            return mapper.selectActiveByPageId(pageId);
        }
        String menuId = String.valueOf(idGenerator.nextId());
        String parent = (parentMenuId == null || parentMenuId.isBlank()) ? "0" : parentMenuId.trim();
        mapper.insertManagedMenu(menuId, parent, menuName, canonicalPath, 100, actorId, now, clientIp);
        mapper.upsertBinding(pageId, menuId, canonicalPath, actorId, now);
        accessRevisionPort.bumpRevision();
        return mapper.selectActiveByPageId(pageId);
    }

    @Override
    @Transactional
    public boolean unbind(String pageId, String expectedMenuId, long expectedRevision) {
        accessRevisionPort.lockRevision();
        int updated = mapper.deactivateBinding(pageId, expectedMenuId, expectedRevision);
        if (updated > 0) {
            accessRevisionPort.bumpRevision();
            return true;
        }
        return false;
    }
}
