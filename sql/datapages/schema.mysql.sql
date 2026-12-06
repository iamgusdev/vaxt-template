CREATE TABLE IF NOT EXISTS biz_product_category (
    id VARCHAR(64) PRIMARY KEY,
    code VARCHAR(64) COLLATE utf8mb4_bin NOT NULL UNIQUE,
    name VARCHAR(100) NOT NULL,
    sort_order INT NOT NULL DEFAULT 0,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    org_id VARCHAR(64) NOT NULL,
    workflow_status VARCHAR(16) NOT NULL DEFAULT 'DRAFT',
    workflow_instance_id BIGINT DEFAULT NULL,
    revision BIGINT NOT NULL DEFAULT 1,
    create_by VARCHAR(64) NOT NULL,
    create_time TIMESTAMP(3) NOT NULL,
    update_by VARCHAR(64),
    update_time TIMESTAMP(3),
    KEY idx_biz_pc_org (org_id, sort_order, id),
    KEY idx_biz_pc_creator (create_by)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS sys_data_page (
    id VARCHAR(64) PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    dataset_id VARCHAR(64) NOT NULL,
    dataset_revision VARCHAR(64) NOT NULL,
    draft_spec_json MEDIUMTEXT NOT NULL,
    data_scope_policy VARCHAR(32) NOT NULL DEFAULT 'MENU_ORG_SCOPE',
    workflow_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    workflow_nodes_json TEXT,
    draft_revision BIGINT NOT NULL DEFAULT 1,
    published_version INT NOT NULL DEFAULT 0,
    published_release_id VARCHAR(64),
    create_by VARCHAR(64) NOT NULL,
    create_time TIMESTAMP(3) NOT NULL,
    update_by VARCHAR(64),
    update_time TIMESTAMP(3),
    KEY idx_dp_dataset (dataset_id),
    KEY idx_dp_updated (update_time, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS sys_data_page_tag (
    page_id VARCHAR(64) NOT NULL,
    tag VARCHAR(64) COLLATE utf8mb4_bin NOT NULL,
    PRIMARY KEY (page_id, tag),
    KEY idx_dp_tag (tag, page_id),
    FOREIGN KEY (page_id) REFERENCES sys_data_page(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS sys_data_page_release (
    id VARCHAR(64) PRIMARY KEY,
    page_id VARCHAR(64) NOT NULL,
    version INT NOT NULL,
    dataset_id VARCHAR(64) NOT NULL,
    dataset_revision VARCHAR(64) NOT NULL,
    spec_json MEDIUMTEXT NOT NULL,
    data_scope_policy VARCHAR(32) NOT NULL,
    workflow_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    workflow_nodes_json TEXT,
    workflow_def_id BIGINT DEFAULT NULL,
    workflow_flow_code VARCHAR(64) DEFAULT NULL,
    published_by VARCHAR(64) NOT NULL,
    published_time TIMESTAMP(3) NOT NULL,
    UNIQUE KEY uk_dp_release_version (page_id, version),
    KEY idx_dp_release_wf_def (workflow_def_id),
    FOREIGN KEY (page_id) REFERENCES sys_data_page(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS sys_data_page_menu_binding (
    page_id VARCHAR(64) PRIMARY KEY,
    menu_id VARCHAR(64) NOT NULL UNIQUE,
    menu_path VARCHAR(255) COLLATE utf8mb4_bin NOT NULL UNIQUE,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    revision BIGINT NOT NULL DEFAULT 1,
    bound_by VARCHAR(64) NOT NULL,
    bound_time TIMESTAMP(3) NOT NULL,
    FOREIGN KEY (page_id) REFERENCES sys_data_page(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS sys_dataset (
    id VARCHAR(64) PRIMARY KEY,
    dataset_id VARCHAR(64) COLLATE utf8mb4_bin NOT NULL UNIQUE,
    name VARCHAR(100) NOT NULL,
    source_type VARCHAR(16) NOT NULL DEFAULT 'TABLE',
    table_name VARCHAR(128) DEFAULT NULL,
    sql_text TEXT DEFAULT NULL,
    row_key VARCHAR(64) DEFAULT 'id',
    org_field VARCHAR(64) DEFAULT 'orgId',
    creator_field VARCHAR(64) DEFAULT 'createBy',
    allow_create BOOLEAN NOT NULL DEFAULT TRUE,
    allow_update BOOLEAN NOT NULL DEFAULT TRUE,
    allow_delete BOOLEAN NOT NULL DEFAULT TRUE,
    fields_json MEDIUMTEXT NOT NULL,
    revision BIGINT NOT NULL DEFAULT 1,
    create_by VARCHAR(64) NOT NULL,
    create_time TIMESTAMP(3) NOT NULL,
    update_by VARCHAR(64),
    update_time TIMESTAMP(3),
    KEY idx_sys_dataset_updated (update_time, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS sys_data_page_idempotency (
    scope_key VARCHAR(128) COLLATE utf8mb4_bin PRIMARY KEY,
    result_id VARCHAR(128) NOT NULL,
    create_time TIMESTAMP(3) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
