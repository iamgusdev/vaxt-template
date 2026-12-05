package com.valcub.modules.dictionary.repository;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface DictionaryTreeMapper {
    record Folder(String id, String name, int sortOrder) {}

    record PlacedDictionary(String code, String name, String valueType, boolean systemDefined,
                            boolean enabled, long revision, String folderId, int sortOrder) {}

    String revision();

    String lockRevision();

    int advanceRevision(@Param("revision") String revision);

    List<Folder> folders();

    List<PlacedDictionary> dictionaries();

    void createFolder(Folder folder);

    void reorderFolder(@Param("id") String id, @Param("sortOrder") int sortOrder);

    void placeDictionary(@Param("code") String code, @Param("folderId") String folderId, @Param("sortOrder") int sortOrder);

    void deleteFolder(@Param("id") String id);
}
