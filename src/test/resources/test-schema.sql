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

MERGE INTO sys_org (id, org_name, parent_id, org_level, enabled, create_by, create_time, create_ip)
KEY(id) VALUES ('org-root', '测试机构', '0', 1, TRUE, 'system', CURRENT_TIMESTAMP(3), '0.0.0.0');

MERGE INTO sys_user (id, username, password, full_name, dept_id, enabled, gender, mobile_number, email, create_by, create_time, create_ip)
KEY(id) VALUES ('1', 'admin', '$2a$10$HXeismr4knXJBqGqc06BXuHcDBybErAcJfLRkRoRd79XHOSz5Lkcq', '系统管理员', 'org-root', TRUE, 0, '13800000000', 'admin@valcub.com', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0');

MERGE INTO sys_permission (code, name, create_by, create_time, create_ip) KEY(code) VALUES
('system:users:query', '查询用户', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('system:users:create', '新增用户', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('system:users:update', '编辑用户', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('system:users:delete', '删除用户', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('system:menus:query', '查询菜单', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('system:menus:create', '新增菜单', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('system:menus:update', '编辑菜单', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('system:menus:delete', '删除菜单', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('system:menus:reorder', '排序菜单', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('system:roles:query', '查询角色', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('system:roles:create', '新增角色', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('system:roles:update', '编辑角色', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('system:roles:delete', '删除角色', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('system:organizations:query', '查询机构', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('system:organizations:create', '新增机构', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('system:organizations:update', '编辑机构', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('system:organizations:delete', '删除机构', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('system:positions:query', '查询岗位', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('system:positions:create', '新增岗位', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('system:positions:update', '编辑岗位', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('system:positions:delete', '删除岗位', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0');

MERGE INTO sys_menu (id, parent_id, name, kind, path, permission, sort_order, visible, cacheable, icon, create_by, create_time, create_ip) KEY(id) VALUES
('system', '0', '系统管理', 'DIRECTORY', NULL, NULL, 0, TRUE, FALSE, 'settings', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('system-users', 'system', '用户管理', 'PAGE', '/system/users', NULL, 1, TRUE, TRUE, 'users', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('system-menus', 'system', '菜单管理', 'PAGE', '/system/menus', NULL, 2, TRUE, TRUE, 'list', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('system-roles', 'system', '角色管理', 'PAGE', '/system/roles', NULL, 3, TRUE, TRUE, 'shield', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('system-organizations', 'system', '机构管理', 'PAGE', '/system/organizations', NULL, 4, TRUE, TRUE, 'building-office', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'),
('system-positions', 'system', '岗位管理', 'PAGE', '/system/positions', NULL, 5, TRUE, TRUE, 'briefcase', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0');
