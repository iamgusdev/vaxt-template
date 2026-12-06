CREATE TABLE IF NOT EXISTS sys_access_revision (
    id INT NOT NULL PRIMARY KEY,
    revision BIGINT NOT NULL
);
MERGE INTO sys_access_revision (id, revision) KEY(id) VALUES (1, 0);

CREATE TABLE IF NOT EXISTS sys_user_session_version (
    user_id VARCHAR(64) NOT NULL PRIMARY KEY,
    version BIGINT NOT NULL
);

CREATE TABLE IF NOT EXISTS sys_permission (
    code VARCHAR(128) NOT NULL PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    create_by VARCHAR(64) NOT NULL,
    create_time TIMESTAMP(3) NOT NULL,
    create_ip VARCHAR(45) NOT NULL
);

CREATE TABLE IF NOT EXISTS sys_menu (
    id VARCHAR(64) NOT NULL PRIMARY KEY,
    parent_id VARCHAR(64) NOT NULL,
    name VARCHAR(100) NOT NULL,
    kind VARCHAR(16) NOT NULL,
    path VARCHAR(255) UNIQUE,
    permission VARCHAR(128) UNIQUE,
    sort_order INT NOT NULL,
    visible BOOLEAN NOT NULL DEFAULT TRUE,
    cacheable BOOLEAN NOT NULL DEFAULT FALSE,
    open_in_new_tab BOOLEAN NOT NULL DEFAULT FALSE,
    icon VARCHAR(64),
    create_by VARCHAR(64) NOT NULL,
    create_time TIMESTAMP(3) NOT NULL,
    create_ip VARCHAR(45) NOT NULL,
    update_by VARCHAR(64),
    update_time TIMESTAMP(3),
    update_ip VARCHAR(45)
);

CREATE TABLE IF NOT EXISTS sys_org (
    id VARCHAR(64) NOT NULL PRIMARY KEY,
    org_name VARCHAR(100) NOT NULL,
    parent_id VARCHAR(64) NOT NULL,
    org_level INT NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    create_by VARCHAR(64) NOT NULL,
    create_time TIMESTAMP(3) NOT NULL,
    create_ip VARCHAR(45) NOT NULL,
    update_by VARCHAR(64),
    update_time TIMESTAMP(3),
    update_ip VARCHAR(45)
);

CREATE TABLE IF NOT EXISTS sys_user (
    id VARCHAR(64) NOT NULL PRIMARY KEY,
    username VARCHAR(64) NOT NULL UNIQUE,
    password VARCHAR(255) NOT NULL,
    full_name VARCHAR(100) NOT NULL,
    dept_id VARCHAR(64) NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    gender INT NOT NULL DEFAULT 0,
    mobile_number VARCHAR(20),
    email VARCHAR(100),
    create_by VARCHAR(64) NOT NULL,
    create_time TIMESTAMP(3) NOT NULL,
    create_ip VARCHAR(45) NOT NULL,
    update_by VARCHAR(64),
    update_time TIMESTAMP(3),
    update_ip VARCHAR(45)
);

CREATE TABLE IF NOT EXISTS sys_access_group (
    id VARCHAR(64) NOT NULL PRIMARY KEY,
    kind VARCHAR(16) NOT NULL,
    code VARCHAR(64) NOT NULL,
    name VARCHAR(100) NOT NULL,
    org_id VARCHAR(64),
    scope_kind VARCHAR(16),
    UNIQUE (kind, code),
    create_by VARCHAR(64) NOT NULL,
    create_time TIMESTAMP(3) NOT NULL,
    create_ip VARCHAR(45) NOT NULL,
    update_by VARCHAR(64),
    update_time TIMESTAMP(3),
    update_ip VARCHAR(45)
);

CREATE TABLE IF NOT EXISTS sys_group_menu (
    group_id VARCHAR(64) NOT NULL,
    menu_id VARCHAR(64) NOT NULL,
    PRIMARY KEY (group_id, menu_id),
    create_by VARCHAR(64) NOT NULL,
    create_time TIMESTAMP(3) NOT NULL,
    create_ip VARCHAR(45) NOT NULL
);

CREATE TABLE IF NOT EXISTS sys_group_member (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    group_id VARCHAR(64) NOT NULL,
    user_id VARCHAR(64) NOT NULL,
    scope_kind VARCHAR(16),
    UNIQUE (group_id, user_id),
    create_by VARCHAR(64) NOT NULL,
    create_time TIMESTAMP(3) NOT NULL,
    create_ip VARCHAR(45) NOT NULL
);

CREATE TABLE IF NOT EXISTS sys_data_scope (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    role_member_id BIGINT,
    position_id VARCHAR(64),
    org_id VARCHAR(64) NOT NULL,
    create_by VARCHAR(64) NOT NULL,
    create_time TIMESTAMP(3) NOT NULL,
    create_ip VARCHAR(45) NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_sys_menu_parent ON sys_menu (parent_id);
CREATE INDEX IF NOT EXISTS idx_sys_org_parent ON sys_org (parent_id);
CREATE INDEX IF NOT EXISTS idx_sys_user_dept ON sys_user (dept_id);
CREATE INDEX IF NOT EXISTS idx_sys_user_create_time ON sys_user (create_time, id);
CREATE INDEX IF NOT EXISTS idx_sys_access_group_org ON sys_access_group (org_id);
CREATE INDEX IF NOT EXISTS idx_sys_group_menu_menu ON sys_group_menu (menu_id);
CREATE INDEX IF NOT EXISTS idx_sys_group_member_user ON sys_group_member (user_id);
CREATE INDEX IF NOT EXISTS idx_sys_data_scope_role_member ON sys_data_scope (role_member_id);
CREATE INDEX IF NOT EXISTS idx_sys_data_scope_position ON sys_data_scope (position_id);
CREATE INDEX IF NOT EXISTS idx_sys_data_scope_org ON sys_data_scope (org_id);

MERGE INTO sys_org (id, org_name, parent_id, org_level, enabled, create_by, create_time, create_ip)
KEY(id) VALUES ('org-root', '测试机构', '0', 1, TRUE, 'system', CURRENT_TIMESTAMP(3), '0.0.0.0');

MERGE INTO sys_user (id, username, password, full_name, dept_id, enabled, gender, mobile_number, email, create_by, create_time, create_ip)
KEY(id) VALUES ('1', 'admin', '$2a$10$HXeismr4knXJBqGqc06BXuHcDBybErAcJfLRkRoRd79XHOSz5Lkcq', '系统管理员', 'org-root', TRUE, 0, '13800000000', 'admin@valcub.com', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0');

MERGE INTO sys_access_group (id, kind, code, name, create_by, create_time, create_ip)
KEY(id) VALUES ('role-admin', 'ROLE', 'SYSTEM_ADMINISTRATOR', '系统管理员', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0');

MERGE INTO sys_group_member (group_id, user_id, create_by, create_time, create_ip)
KEY(group_id, user_id) VALUES ('role-admin', '1', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0');

MERGE INTO sys_permission (code, name, create_by, create_time, create_ip) KEY(code) VALUES
('users:query', '查询用户', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('users:create', '新增用户', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('users:update', '编辑用户', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('users:delete', '删除用户', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('menus:query', '查询菜单', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('menus:create', '新增菜单', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('menus:update', '编辑菜单', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('menus:delete', '删除菜单', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('menus:reorder', '排序菜单', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('roles:query', '查询角色', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('roles:create', '新增角色', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('roles:update', '编辑角色', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('roles:delete', '删除角色', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('organizations:query', '查询机构', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('organizations:create', '新增机构', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('organizations:update', '编辑机构', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('organizations:delete', '删除机构', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('positions:query', '查询岗位', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('positions:create', '新增岗位', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('positions:update', '编辑岗位', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('positions:delete', '删除岗位', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0');

MERGE INTO sys_menu (id, parent_id, name, kind, path, permission, sort_order, visible, cacheable, icon, create_by, create_time, create_ip) KEY(id) VALUES
('system', '0', '系统管理', 'DIRECTORY', NULL, NULL, 0, TRUE, FALSE, 'settings', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('system-users', 'system', '用户管理', 'PAGE', '/users', NULL, 1, TRUE, TRUE, 'users', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('system-menus', 'system', '菜单管理', 'PAGE', '/menus', NULL, 2, TRUE, TRUE, 'list', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('system-roles', 'system', '角色管理', 'PAGE', '/roles', NULL, 3, TRUE, TRUE, 'shield', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('system-organizations', 'system', '机构管理', 'PAGE', '/organizations', NULL, 4, TRUE, TRUE, 'building-office', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('system-positions', 'system', '岗位管理', 'PAGE', '/positions', NULL, 5, TRUE, TRUE, 'briefcase', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('system-users-query', 'system-users', '查询用户', 'BUTTON', NULL, 'users:query', 0, TRUE, FALSE, NULL, 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('system-users-create', 'system-users', '新增用户', 'BUTTON', NULL, 'users:create', 1, TRUE, FALSE, NULL, 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('system-users-update', 'system-users', '编辑用户', 'BUTTON', NULL, 'users:update', 2, TRUE, FALSE, NULL, 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('system-users-delete', 'system-users', '删除用户', 'BUTTON', NULL, 'users:delete', 3, TRUE, FALSE, NULL, 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('system-menus-query', 'system-menus', '查询菜单', 'BUTTON', NULL, 'menus:query', 0, TRUE, FALSE, NULL, 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('system-menus-create', 'system-menus', '新增菜单', 'BUTTON', NULL, 'menus:create', 1, TRUE, FALSE, NULL, 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('system-menus-update', 'system-menus', '编辑菜单', 'BUTTON', NULL, 'menus:update', 2, TRUE, FALSE, NULL, 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('system-menus-delete', 'system-menus', '删除菜单', 'BUTTON', NULL, 'menus:delete', 3, TRUE, FALSE, NULL, 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('system-menus-reorder', 'system-menus', '排序菜单', 'BUTTON', NULL, 'menus:reorder', 4, TRUE, FALSE, NULL, 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('system-roles-query', 'system-roles', '查询角色', 'BUTTON', NULL, 'roles:query', 0, TRUE, FALSE, NULL, 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('system-roles-create', 'system-roles', '新增角色', 'BUTTON', NULL, 'roles:create', 1, TRUE, FALSE, NULL, 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('system-roles-update', 'system-roles', '编辑角色', 'BUTTON', NULL, 'roles:update', 2, TRUE, FALSE, NULL, 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('system-roles-delete', 'system-roles', '删除角色', 'BUTTON', NULL, 'roles:delete', 3, TRUE, FALSE, NULL, 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('system-organizations-query', 'system-organizations', '查询机构', 'BUTTON', NULL, 'organizations:query', 0, TRUE, FALSE, NULL, 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('system-organizations-create', 'system-organizations', '新增机构', 'BUTTON', NULL, 'organizations:create', 1, TRUE, FALSE, NULL, 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('system-organizations-update', 'system-organizations', '编辑机构', 'BUTTON', NULL, 'organizations:update', 2, TRUE, FALSE, NULL, 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('system-organizations-delete', 'system-organizations', '删除机构', 'BUTTON', NULL, 'organizations:delete', 3, TRUE, FALSE, NULL, 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('system-positions-query', 'system-positions', '查询岗位', 'BUTTON', NULL, 'positions:query', 0, TRUE, FALSE, NULL, 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('system-positions-create', 'system-positions', '新增岗位', 'BUTTON', NULL, 'positions:create', 1, TRUE, FALSE, NULL, 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('system-positions-update', 'system-positions', '编辑岗位', 'BUTTON', NULL, 'positions:update', 2, TRUE, FALSE, NULL, 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('system-positions-delete', 'system-positions', '删除岗位', 'BUTTON', NULL, 'positions:delete', 3, TRUE, FALSE, NULL, 'system', CURRENT_TIMESTAMP(3), '0.0.0.0');

MERGE INTO sys_group_menu (group_id, menu_id, create_by, create_time, create_ip) KEY(group_id, menu_id) VALUES
('role-admin', 'system', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('role-admin', 'system-users', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('role-admin', 'system-menus', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('role-admin', 'system-roles', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('role-admin', 'system-organizations', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('role-admin', 'system-positions', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('role-admin', 'system-users-query', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('role-admin', 'system-users-create', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('role-admin', 'system-users-update', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('role-admin', 'system-users-delete', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('role-admin', 'system-menus-query', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('role-admin', 'system-menus-create', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('role-admin', 'system-menus-update', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('role-admin', 'system-menus-delete', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('role-admin', 'system-menus-reorder', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('role-admin', 'system-roles-query', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('role-admin', 'system-roles-create', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('role-admin', 'system-roles-update', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('role-admin', 'system-roles-delete', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('role-admin', 'system-organizations-query', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('role-admin', 'system-organizations-create', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('role-admin', 'system-organizations-update', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('role-admin', 'system-organizations-delete', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('role-admin', 'system-positions-query', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('role-admin', 'system-positions-create', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('role-admin', 'system-positions-update', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('role-admin', 'system-positions-delete', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0');

CREATE TABLE IF NOT EXISTS sys_dictionary (
    dict_code VARCHAR(64) PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    value_type VARCHAR(16) NOT NULL CHECK (value_type IN ('string', 'integer', 'boolean')),
    system_defined BOOLEAN NOT NULL DEFAULT FALSE,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    revision BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS sys_dictionary_item (
    id VARCHAR(64) PRIMARY KEY,
    dict_code VARCHAR(64) NOT NULL REFERENCES sys_dictionary(dict_code),
    value_text VARCHAR(128) NOT NULL,
    label VARCHAR(100) NOT NULL,
    sort_order INT NOT NULL DEFAULT 0,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    revision BIGINT NOT NULL DEFAULT 0,
    UNIQUE (dict_code, value_text)
);
CREATE TABLE IF NOT EXISTS sys_management_migration (name VARCHAR(64) PRIMARY KEY);

CREATE TABLE IF NOT EXISTS sys_dictionary_version (
    id INT NOT NULL PRIMARY KEY,
    revision CHAR(36) NOT NULL
);

CREATE TABLE IF NOT EXISTS sys_dictionary_folder (
    id VARCHAR(64) PRIMARY KEY,
    name VARCHAR(100) NOT NULL UNIQUE,
    sort_order INT NOT NULL
);

CREATE TABLE IF NOT EXISTS sys_dictionary_placement (
    dict_code VARCHAR(64) PRIMARY KEY REFERENCES sys_dictionary(dict_code) ON DELETE CASCADE,
    folder_id VARCHAR(64) REFERENCES sys_dictionary_folder(id),
    sort_order INT NOT NULL
);

CREATE TABLE IF NOT EXISTS sys_dictionary_tree_version (
    id INT PRIMARY KEY,
    revision CHAR(36) NOT NULL
);

CREATE TABLE IF NOT EXISTS flow_definition (
    id BIGINT NOT NULL PRIMARY KEY,
    flow_code VARCHAR(40) NOT NULL,
    flow_name VARCHAR(100) NOT NULL,
    model_value VARCHAR(40) NOT NULL DEFAULT 'CLASSICS',
    category VARCHAR(100) DEFAULT NULL,
    version VARCHAR(20) NOT NULL,
    is_publish TINYINT NOT NULL DEFAULT 0,
    form_custom CHAR(1) DEFAULT 'N',
    form_path VARCHAR(100) DEFAULT NULL,
    activity_status TINYINT NOT NULL DEFAULT 1,
    listener_type VARCHAR(100) DEFAULT NULL,
    listener_path VARCHAR(400) DEFAULT NULL,
    ext VARCHAR(500) DEFAULT NULL,
    create_time TIMESTAMP DEFAULT NULL,
    create_by VARCHAR(64) DEFAULT '',
    update_time TIMESTAMP DEFAULT NULL,
    update_by VARCHAR(64) DEFAULT '',
    del_flag CHAR(1) DEFAULT '0',
    tenant_id VARCHAR(40) DEFAULT NULL
);

CREATE TABLE IF NOT EXISTS flow_node (
    id BIGINT NOT NULL PRIMARY KEY,
    node_type TINYINT NOT NULL,
    definition_id BIGINT NOT NULL,
    node_code VARCHAR(100) NOT NULL,
    node_name VARCHAR(100) DEFAULT NULL,
    permission_flag VARCHAR(200) DEFAULT NULL,
    node_ratio VARCHAR(200) DEFAULT NULL,
    coordinate VARCHAR(100) DEFAULT NULL,
    any_node_skip VARCHAR(100) DEFAULT NULL,
    listener_type VARCHAR(100) DEFAULT NULL,
    listener_path VARCHAR(400) DEFAULT NULL,
    form_custom CHAR(1) DEFAULT 'N',
    form_path VARCHAR(100) DEFAULT NULL,
    version VARCHAR(20) NOT NULL,
    create_time TIMESTAMP DEFAULT NULL,
    create_by VARCHAR(64) DEFAULT '',
    update_time TIMESTAMP DEFAULT NULL,
    update_by VARCHAR(64) DEFAULT '',
    ext TEXT,
    del_flag CHAR(1) DEFAULT '0',
    tenant_id VARCHAR(40) DEFAULT NULL
);

CREATE TABLE IF NOT EXISTS flow_skip (
    id BIGINT NOT NULL PRIMARY KEY,
    definition_id BIGINT NOT NULL,
    now_node_code VARCHAR(100) NOT NULL,
    now_node_type TINYINT DEFAULT NULL,
    next_node_code VARCHAR(100) NOT NULL,
    next_node_type TINYINT DEFAULT NULL,
    skip_name VARCHAR(100) DEFAULT NULL,
    skip_type VARCHAR(40) DEFAULT NULL,
    skip_condition VARCHAR(200) DEFAULT NULL,
    coordinate VARCHAR(100) DEFAULT NULL,
    create_time TIMESTAMP DEFAULT NULL,
    create_by VARCHAR(64) DEFAULT '',
    update_time TIMESTAMP DEFAULT NULL,
    update_by VARCHAR(64) DEFAULT '',
    del_flag CHAR(1) DEFAULT '0',
    tenant_id VARCHAR(40) DEFAULT NULL
);

CREATE TABLE IF NOT EXISTS flow_instance (
    id BIGINT NOT NULL PRIMARY KEY,
    definition_id BIGINT NOT NULL,
    business_id VARCHAR(40) NOT NULL,
    node_type TINYINT NOT NULL,
    node_code VARCHAR(40) NOT NULL,
    node_name VARCHAR(100) DEFAULT NULL,
    variable TEXT,
    flow_status VARCHAR(20) NOT NULL,
    activity_status TINYINT NOT NULL DEFAULT 1,
    def_json TEXT,
    create_time TIMESTAMP DEFAULT NULL,
    create_by VARCHAR(64) DEFAULT '',
    update_time TIMESTAMP DEFAULT NULL,
    update_by VARCHAR(64) DEFAULT '',
    ext VARCHAR(500) DEFAULT NULL,
    del_flag CHAR(1) DEFAULT '0',
    tenant_id VARCHAR(40) DEFAULT NULL
);

CREATE TABLE IF NOT EXISTS flow_task (
    id BIGINT NOT NULL PRIMARY KEY,
    definition_id BIGINT NOT NULL,
    instance_id BIGINT NOT NULL,
    node_code VARCHAR(100) NOT NULL,
    node_name VARCHAR(100) DEFAULT NULL,
    node_type TINYINT NOT NULL,
    flow_status VARCHAR(20) NOT NULL,
    form_custom CHAR(1) DEFAULT 'N',
    form_path VARCHAR(100) DEFAULT NULL,
    create_time TIMESTAMP DEFAULT NULL,
    create_by VARCHAR(64) DEFAULT '',
    update_time TIMESTAMP DEFAULT NULL,
    update_by VARCHAR(64) DEFAULT '',
    del_flag CHAR(1) DEFAULT '0',
    tenant_id VARCHAR(40) DEFAULT NULL
);

CREATE TABLE IF NOT EXISTS flow_his_task (
    id BIGINT NOT NULL PRIMARY KEY,
    definition_id BIGINT NOT NULL,
    instance_id BIGINT NOT NULL,
    task_id BIGINT NOT NULL,
    node_code VARCHAR(100) DEFAULT NULL,
    node_name VARCHAR(100) DEFAULT NULL,
    node_type TINYINT DEFAULT NULL,
    target_node_code VARCHAR(200) DEFAULT NULL,
    target_node_name VARCHAR(200) DEFAULT NULL,
    approver VARCHAR(40) DEFAULT NULL,
    cooperate_type TINYINT NOT NULL DEFAULT 0,
    collaborator VARCHAR(500) DEFAULT NULL,
    skip_type VARCHAR(10) NOT NULL,
    flow_status VARCHAR(20) NOT NULL,
    form_custom CHAR(1) DEFAULT 'N',
    form_path VARCHAR(100) DEFAULT NULL,
    message VARCHAR(500) DEFAULT NULL,
    variable TEXT DEFAULT NULL,
    ext TEXT DEFAULT NULL,
    create_time TIMESTAMP DEFAULT NULL,
    update_time TIMESTAMP DEFAULT NULL,
    del_flag CHAR(1) DEFAULT '0',
    tenant_id VARCHAR(40) DEFAULT NULL
);

CREATE TABLE IF NOT EXISTS flow_user (
    id BIGINT NOT NULL PRIMARY KEY,
    type CHAR(1) NOT NULL,
    processed_by VARCHAR(80) DEFAULT NULL,
    associated BIGINT NOT NULL,
    create_time TIMESTAMP DEFAULT NULL,
    create_by VARCHAR(80) DEFAULT NULL,
    update_time TIMESTAMP DEFAULT NULL,
    update_by VARCHAR(64) DEFAULT '',
    del_flag CHAR(1) DEFAULT '0',
    tenant_id VARCHAR(40) DEFAULT NULL
);

CREATE INDEX IF NOT EXISTS idx_flow_user_processed_type ON flow_user (processed_by, type);
CREATE INDEX IF NOT EXISTS idx_flow_user_associated ON flow_user (associated);

CREATE TABLE IF NOT EXISTS biz_product_category (
    id VARCHAR(64) PRIMARY KEY,
    code VARCHAR(64) NOT NULL UNIQUE,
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
    update_time TIMESTAMP(3)
);

CREATE TABLE IF NOT EXISTS sys_data_page (
    id VARCHAR(64) PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    dataset_id VARCHAR(64) NOT NULL,
    dataset_revision VARCHAR(64) NOT NULL,
    draft_spec_json CLOB NOT NULL,
    data_scope_policy VARCHAR(32) NOT NULL DEFAULT 'MENU_ORG_SCOPE',
    workflow_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    workflow_nodes_json CLOB,
    draft_revision BIGINT NOT NULL DEFAULT 1,
    published_version INT NOT NULL DEFAULT 0,
    published_release_id VARCHAR(64),
    create_by VARCHAR(64) NOT NULL,
    create_time TIMESTAMP(3) NOT NULL,
    update_by VARCHAR(64),
    update_time TIMESTAMP(3)
);

CREATE TABLE IF NOT EXISTS sys_data_page_tag (
    page_id VARCHAR(64) NOT NULL,
    tag VARCHAR(64) NOT NULL,
    PRIMARY KEY (page_id, tag),
    FOREIGN KEY (page_id) REFERENCES sys_data_page(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS sys_data_page_release (
    id VARCHAR(64) PRIMARY KEY,
    page_id VARCHAR(64) NOT NULL,
    version INT NOT NULL,
    dataset_id VARCHAR(64) NOT NULL,
    dataset_revision VARCHAR(64) NOT NULL,
    spec_json CLOB NOT NULL,
    data_scope_policy VARCHAR(32) NOT NULL,
    workflow_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    workflow_nodes_json CLOB,
    workflow_def_id BIGINT DEFAULT NULL,
    workflow_flow_code VARCHAR(64) DEFAULT NULL,
    published_by VARCHAR(64) NOT NULL,
    published_time TIMESTAMP(3) NOT NULL,
    UNIQUE (page_id, version),
    FOREIGN KEY (page_id) REFERENCES sys_data_page(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS sys_data_page_menu_binding (
    page_id VARCHAR(64) PRIMARY KEY,
    menu_id VARCHAR(64) NOT NULL UNIQUE,
    menu_path VARCHAR(255) NOT NULL UNIQUE,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    revision BIGINT NOT NULL DEFAULT 1,
    bound_by VARCHAR(64) NOT NULL,
    bound_time TIMESTAMP(3) NOT NULL,
    FOREIGN KEY (page_id) REFERENCES sys_data_page(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS sys_dataset (
    id VARCHAR(64) PRIMARY KEY,
    dataset_id VARCHAR(64) NOT NULL UNIQUE,
    name VARCHAR(100) NOT NULL,
    source_type VARCHAR(16) NOT NULL DEFAULT 'TABLE',
    table_name VARCHAR(128),
    sql_text TEXT,
    row_key VARCHAR(64) DEFAULT 'id',
    org_field VARCHAR(64) DEFAULT 'orgId',
    creator_field VARCHAR(64) DEFAULT 'createBy',
    allow_create BOOLEAN NOT NULL DEFAULT TRUE,
    allow_update BOOLEAN NOT NULL DEFAULT TRUE,
    allow_delete BOOLEAN NOT NULL DEFAULT TRUE,
    fields_json CLOB NOT NULL,
    revision BIGINT NOT NULL DEFAULT 1,
    create_by VARCHAR(64) NOT NULL,
    create_time TIMESTAMP(3) NOT NULL,
    update_by VARCHAR(64),
    update_time TIMESTAMP(3)
);

CREATE TABLE IF NOT EXISTS sys_data_page_idempotency (
    scope_key VARCHAR(128) PRIMARY KEY,
    result_id VARCHAR(128) NOT NULL,
    create_time TIMESTAMP(3) NOT NULL
);
