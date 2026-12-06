package com.valcub.modules.dictionary.slices;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import java.io.IOException;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertEquals;

class DictionaryInstallationTest {
    @Test
    void repeatInstallPreservesLabelsOrderingAndRevokedGrants() throws IOException {
        var db = new DriverManagerDataSource("jdbc:h2:mem:dictionary_install;MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
        var seed = new ResourceDatabasePopulator(new ClassPathResource("dictionary-install/seed.sql"));
        new ResourceDatabasePopulator(new ClassPathResource("test-schema.sql")).execute(db);
        var sql = new JdbcTemplate(db);
        sql.execute("DROP TABLE sys_management_migration");
        String schema = new ClassPathResource("dictionary-install/schema.mysql.sql").getContentAsString(UTF_8)
                .replace(" COLLATE utf8mb4_bin", "")
                .replace(" DEFAULT CHARSET=utf8mb4", "")
                .replace(" DEFAULT CHARSET=ascii", "");
        new ResourceDatabasePopulator(new ByteArrayResource(schema.getBytes(UTF_8))).execute(db);
        sql.execute("CREATE USER seed_runner PASSWORD ''");
        sql.execute("GRANT SELECT, INSERT, UPDATE, DELETE ON SCHEMA PUBLIC TO seed_runner");
        var seedRunner = new DriverManagerDataSource("jdbc:h2:mem:dictionary_install", "seed_runner", "");
        seed.execute(seedRunner);
        assertEquals(4, sql.queryForObject("SELECT COUNT(*) FROM sys_dictionary", Integer.class));
        assertEquals(10, sql.queryForObject("SELECT COUNT(*) FROM sys_dictionary_item", Integer.class));
        assertEquals(1, sql.update("""
                UPDATE sys_dictionary_item SET label = '未填写', sort_order = 9 WHERE id = 'sys.gender.0'
                """));
        assertEquals(2, sql.update("""
                DELETE FROM sys_group_menu WHERE group_id = 'role-admin'
                AND menu_id IN ('system-dictionaries-create', 'system-dictionaries-delete')
                """));
        String versionQuery = "SELECT revision FROM sys_dictionary_version WHERE id = 1";
        var catalogVersion = sql.queryForObject(versionQuery, String.class);
        long revision = sql.queryForObject("SELECT revision FROM sys_access_revision WHERE id = 1", Long.class);
        seed.execute(seedRunner);
        assertEquals("未填写", sql.queryForObject("""
                SELECT label FROM sys_dictionary_item WHERE id = 'sys.gender.0' AND sort_order = 9
                """, String.class));
        assertEquals(10, sql.queryForObject("SELECT COUNT(*) FROM sys_dictionary_item", Integer.class));
        assertEquals(3, sql.queryForObject("""
                SELECT COUNT(*) FROM sys_group_menu WHERE group_id = 'role-admin' AND menu_id LIKE 'system-dictionaries%'
                """, Integer.class));
        assertEquals(catalogVersion, sql.queryForObject(versionQuery, String.class));
        assertEquals(revision, sql.queryForObject("SELECT revision FROM sys_access_revision WHERE id = 1", Long.class));
    }
}
