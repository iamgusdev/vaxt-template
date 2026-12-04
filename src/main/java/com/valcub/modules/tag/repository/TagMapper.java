package com.valcub.modules.tag.repository;

import com.valcub.modules.tag.domain.Tag;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * MyBatis mapper for {@code t_tag}.
 * Scanned automatically by {@code @EnableVaxtMyBatis}.
 */
@Mapper
public interface TagMapper {

    @Insert("INSERT INTO t_tag (id, name, created_at) VALUES (#{id}, #{name}, #{createdAt})")
    int insert(Tag tag);

    @Update("UPDATE t_tag SET name = #{name} WHERE id = #{id}")
    int updateName(@Param("id") long id, @Param("name") String name);

    @Select("SELECT id, name, created_at FROM t_tag WHERE id = #{id}")
    Tag selectById(@Param("id") long id);

    @Select("SELECT COUNT(1) FROM t_tag WHERE LOWER(name) = LOWER(#{name})")
    long countByName(@Param("name") String name);

    @Select("SELECT COUNT(1) FROM t_tag")
    long countAll();

    @Select("SELECT id, name, created_at FROM t_tag ORDER BY created_at DESC, id DESC LIMIT #{size} OFFSET #{offset}")
    List<Tag> selectPage(@Param("offset") long offset, @Param("size") int size);

    @Delete("DELETE FROM t_tag WHERE id = #{id}")
    int deleteById(@Param("id") long id);
}
