package com.valcub.modules.dictionary.repository;

import com.valcub.modules.dictionary.domain.DictionaryValues;
import com.valcub.shared.port.DictionaryOptionsQuery;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
public class DictionarySnapshots implements DictionaryOptionsQuery {
    private final DictionaryMapper mapper;
    private final DictionarySnapshotCache cache;
    private final TransactionTemplate committedRead;

    public DictionarySnapshots(DictionaryMapper mapper, DictionarySnapshotCache cache, PlatformTransactionManager tx) {
        this.mapper = mapper;
        this.cache = cache;
        this.committedRead = new TransactionTemplate(tx);
        committedRead.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        committedRead.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
        committedRead.setReadOnly(true);
    }

    @Override
    public Map<String, List<Option>> allOptions() {
        String version = Objects.requireNonNull(committedRead.execute(status -> mapper.catalogVersion()),
                "Dictionary catalog version is missing");
        var cached = cache.get(version);
        if (cached != null) {
            return cached;
        }

        // On a miss, read the version and its rows in one statement. A delayed fill can only write its own version.
        var rows = Objects.requireNonNull(committedRead.execute(status -> mapper.snapshotRows()));
        if (rows.isEmpty()) {
            throw new IllegalStateException("Dictionary catalog version is missing");
        }
        var options = toOptions(rows);
        cache.put(rows.getFirst().version(), options);
        return options;
    }

    private static Map<String, List<Option>> toOptions(List<DictionaryMapper.SnapshotRow> rows) {
        Map<String, List<Option>> options = new LinkedHashMap<>();
        for (var row : rows) {
            if (row.code() == null) {
                continue;
            }
            var items = options.computeIfAbsent(row.code(), ignored -> new ArrayList<>());
            if (row.valueText() != null) {
                items.add(new Option(DictionaryValues.decode(row.valueType(), row.valueText()), row.label(),
                        row.sortOrder(), row.enabled()));
            }
        }
        return options;
    }
}
