CREATE TABLE IF NOT EXISTS sys_dictionary (
    dict_code VARCHAR(64) COLLATE utf8mb4_bin PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    value_type VARCHAR(16) NOT NULL,
    system_defined BOOLEAN NOT NULL DEFAULT FALSE,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    revision BIGINT NOT NULL DEFAULT 0,
    CHECK (value_type IN ('string', 'integer', 'boolean'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS sys_dictionary_item (
    id VARCHAR(64) PRIMARY KEY,
    dict_code VARCHAR(64) COLLATE utf8mb4_bin NOT NULL,
    value_text VARCHAR(128) COLLATE utf8mb4_bin NOT NULL,
    label VARCHAR(100) NOT NULL,
    sort_order INT NOT NULL DEFAULT 0,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    revision BIGINT NOT NULL DEFAULT 0,
    UNIQUE KEY uk_dictionary_value (dict_code, value_text),
    KEY idx_dictionary_order (dict_code, sort_order, id),
    FOREIGN KEY (dict_code) REFERENCES sys_dictionary(dict_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS sys_dictionary_version (
    id INT NOT NULL PRIMARY KEY,
    revision CHAR(36) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=ascii;

CREATE TABLE IF NOT EXISTS sys_dictionary_folder (
    id VARCHAR(64) PRIMARY KEY,
    name VARCHAR(100) COLLATE utf8mb4_bin NOT NULL UNIQUE,
    sort_order INT NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS sys_dictionary_placement (
    dict_code VARCHAR(64) COLLATE utf8mb4_bin PRIMARY KEY,
    folder_id VARCHAR(64),
    sort_order INT NOT NULL,
    FOREIGN KEY (dict_code) REFERENCES sys_dictionary(dict_code) ON DELETE CASCADE,
    FOREIGN KEY (folder_id) REFERENCES sys_dictionary_folder(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS sys_dictionary_tree_version (
    id INT PRIMARY KEY,
    revision CHAR(36) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=ascii;

CREATE TABLE IF NOT EXISTS sys_management_migration (
    name VARCHAR(64) PRIMARY KEY
) ENGINE=InnoDB;
