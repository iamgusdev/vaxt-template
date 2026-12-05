package com.valcub.modules.dictionary.repository;

import com.valcub.modules.dictionary.domain.DictionaryType;
import com.valcub.shared.port.DictionaryReadPort.Binding;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Collection;
import java.util.List;

@Mapper
public interface DictionaryMapper {
    record StoredItem(String id, String code, String valueType, String valueText, String label,
                      int sortOrder, boolean enabled, boolean typeEnabled, long revision) {}

    record SnapshotRow(String version, String code, String valueType, String valueText, String label,
                       int sortOrder, boolean enabled) {}

    record ItemRevision(String id, long revision) {}

    String catalogVersion();

    List<SnapshotRow> snapshotRows();

    int advanceCatalogVersion(@Param("version") String version);

    List<DictionaryType> listTypes();

    DictionaryType getType(@Param("code") String code);

    DictionaryType lockType(@Param("code") String code);

    List<StoredItem> listItems(@Param("codes") Collection<String> codes);

    List<Binding> bindable(@Param("codes") Collection<String> codes, @Param("valueType") String valueType);

    boolean activeValue(@Param("code") String code, @Param("value") String value);

    int createType(DictionaryType type);

    int updateType(@Param("code") String code, @Param("name") String name,
                   @Param("enabled") boolean enabled, @Param("revision") long revision,
                   @Param("nextRevision") long nextRevision);

    int changeRevision(@Param("code") String code, @Param("nextRevision") long nextRevision);

    int deleteItems(@Param("code") String code);

    int deleteSelectedItems(@Param("code") String code, @Param("items") List<ItemRevision> items);

    int deleteType(@Param("code") String code, @Param("revision") long revision);

    int createItem(@Param("id") String id, @Param("code") String code, @Param("value") String value,
                   @Param("label") String label, @Param("sortOrder") int sortOrder, @Param("enabled") boolean enabled);

    int updateItem(@Param("code") String code, @Param("id") String id, @Param("label") String label,
                   @Param("sortOrder") int sortOrder, @Param("enabled") boolean enabled,
                   @Param("revision") long revision);
}
