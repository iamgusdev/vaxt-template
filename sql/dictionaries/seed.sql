BEGIN;

INSERT INTO sys_dictionary_version (id, revision)
SELECT 1, UUID() WHERE NOT EXISTS (SELECT 1 FROM sys_dictionary_version WHERE id = 1);

INSERT INTO sys_dictionary_tree_version (id, revision)
SELECT 1, UUID() WHERE NOT EXISTS (SELECT 1 FROM sys_dictionary_tree_version WHERE id = 1);

-- Existing labels, ordering and revisions belong to the administrator.
INSERT INTO sys_dictionary (dict_code, name, value_type, system_defined)
SELECT s.code, s.name, s.value_type, TRUE FROM (
    SELECT 'sys.gender' AS code, '性别' AS name, 'integer' AS value_type
    UNION ALL SELECT 'sys.enabled', '启停状态', 'boolean'
    UNION ALL SELECT 'sys.menu-kind', '菜单类型', 'string'
    UNION ALL SELECT 'sys.yes-no', '是否', 'boolean'
) s WHERE NOT EXISTS (SELECT 1 FROM sys_dictionary d WHERE d.dict_code = s.code);

INSERT INTO sys_dictionary_item (id, dict_code, value_text, label, sort_order)
SELECT CONCAT(s.code, '.', s.val), s.code, s.val, s.label, s.sort_order FROM (
    SELECT 'sys.gender' AS code, '0' AS val, '未知' AS label, 0 AS sort_order
    UNION ALL SELECT 'sys.gender', '1', '男', 1
    UNION ALL SELECT 'sys.gender', '2', '女', 2
    UNION ALL SELECT 'sys.enabled', 'true', '启用', 0
    UNION ALL SELECT 'sys.enabled', 'false', '停用', 1
    UNION ALL SELECT 'sys.menu-kind', 'DIRECTORY', '目录', 0
    UNION ALL SELECT 'sys.menu-kind', 'PAGE', '页面', 1
    UNION ALL SELECT 'sys.menu-kind', 'BUTTON', '按钮', 2
    UNION ALL SELECT 'sys.yes-no', 'true', '是', 0
    UNION ALL SELECT 'sys.yes-no', 'false', '否', 1
) s WHERE NOT EXISTS (
    SELECT 1 FROM sys_dictionary_item i WHERE i.dict_code = s.code AND i.value_text = s.val
);

-- Install the initial menu and grants once. Re-running must respect later revocations.
INSERT INTO sys_permission (code, name, create_by, create_time, create_ip)
SELECT s.code, s.name, 'system', CURRENT_TIMESTAMP(3), '0.0.0.0' FROM (
    SELECT 'dictionaries:query' AS code, '查询字典' AS name
    UNION ALL SELECT 'dictionaries:create', '新增字典'
    UNION ALL SELECT 'dictionaries:update', '维护字典'
) s WHERE NOT EXISTS (SELECT 1 FROM sys_management_migration WHERE name = 'manage-dictionaries-v1')
AND NOT EXISTS (SELECT 1 FROM sys_permission p WHERE p.code = s.code);

INSERT INTO sys_menu (id, parent_id, name, kind, path, permission, sort_order, visible, cacheable, create_by, create_time, create_ip)
SELECT s.id, s.parent_id, s.name, s.kind, s.path, s.permission, s.sort_order, TRUE, FALSE, 'system', CURRENT_TIMESTAMP(3), '0.0.0.0' FROM (
    SELECT 'system-dictionaries' AS id, 'system' AS parent_id, '字典管理' AS name, 'PAGE' AS kind, '/dictionaries' AS path, NULL AS permission, 6 AS sort_order
    UNION ALL SELECT 'system-dictionaries-query', 'system-dictionaries', '查询字典', 'BUTTON', NULL, 'dictionaries:query', 0
    UNION ALL SELECT 'system-dictionaries-create', 'system-dictionaries', '新增字典', 'BUTTON', NULL, 'dictionaries:create', 1
    UNION ALL SELECT 'system-dictionaries-update', 'system-dictionaries', '维护字典', 'BUTTON', NULL, 'dictionaries:update', 2
) s WHERE NOT EXISTS (SELECT 1 FROM sys_management_migration WHERE name = 'manage-dictionaries-v1')
AND NOT EXISTS (SELECT 1 FROM sys_menu m WHERE m.id = s.id);

INSERT INTO sys_group_menu (group_id, menu_id, create_by, create_time, create_ip)
SELECT g.id, m.id, 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'
FROM sys_access_group g CROSS JOIN sys_menu m
WHERE g.kind = 'ROLE' AND g.code = 'SYSTEM_ADMINISTRATOR'
AND m.id IN ('system-dictionaries', 'system-dictionaries-query', 'system-dictionaries-create', 'system-dictionaries-update')
AND NOT EXISTS (SELECT 1 FROM sys_management_migration WHERE name = 'manage-dictionaries-v1')
AND NOT EXISTS (SELECT 1 FROM sys_group_menu gm WHERE gm.group_id = g.id AND gm.menu_id = m.id);

UPDATE sys_access_revision SET revision = revision + 1
WHERE id = 1 AND NOT EXISTS (SELECT 1 FROM sys_management_migration WHERE name = 'manage-dictionaries-v1');
INSERT INTO sys_management_migration (name) SELECT 'manage-dictionaries-v1'
WHERE NOT EXISTS (SELECT 1 FROM sys_management_migration WHERE name = 'manage-dictionaries-v1');
COMMIT;

-- Existing installations also receive the separate delete permission, once.
BEGIN;

INSERT INTO sys_permission (code, name, create_by, create_time, create_ip)
SELECT 'dictionaries:delete', '删除字典', 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'
WHERE NOT EXISTS (SELECT 1 FROM sys_management_migration WHERE name = 'dictionary-delete-v1')
AND NOT EXISTS (SELECT 1 FROM sys_permission WHERE code = 'dictionaries:delete');

INSERT INTO sys_menu (id, parent_id, name, kind, permission, sort_order, visible, cacheable, create_by, create_time, create_ip)
SELECT 'system-dictionaries-delete', page.id, '删除字典', 'BUTTON', 'dictionaries:delete', 3, TRUE, FALSE,
       'system', CURRENT_TIMESTAMP(3), '0.0.0.0'
FROM sys_menu page
WHERE page.path = '/dictionaries' AND page.kind = 'PAGE'
AND NOT EXISTS (SELECT 1 FROM sys_management_migration WHERE name = 'dictionary-delete-v1')
AND NOT EXISTS (SELECT 1 FROM sys_menu WHERE permission = 'dictionaries:delete');

INSERT INTO sys_group_menu (group_id, menu_id, create_by, create_time, create_ip)
SELECT g.id, button.id, 'system', CURRENT_TIMESTAMP(3), '0.0.0.0'
FROM sys_access_group g
JOIN sys_group_menu page_grant ON page_grant.group_id = g.id
JOIN sys_menu page ON page.id = page_grant.menu_id AND page.path = '/dictionaries' AND page.kind = 'PAGE'
JOIN sys_menu button ON button.parent_id = page.id AND button.kind = 'BUTTON' AND button.permission = 'dictionaries:delete'
WHERE g.kind = 'ROLE' AND g.code = 'SYSTEM_ADMINISTRATOR'
AND NOT EXISTS (SELECT 1 FROM sys_management_migration WHERE name = 'dictionary-delete-v1')
AND EXISTS (
    SELECT 1 FROM sys_group_menu maintenance JOIN sys_menu action ON action.id = maintenance.menu_id
    WHERE maintenance.group_id = g.id AND action.parent_id = page.id AND action.permission = 'dictionaries:update'
)
AND NOT EXISTS (SELECT 1 FROM sys_group_menu gm WHERE gm.group_id = g.id AND gm.menu_id = button.id);

UPDATE sys_access_revision SET revision = revision + 1
WHERE id = 1 AND NOT EXISTS (SELECT 1 FROM sys_management_migration WHERE name = 'dictionary-delete-v1');
INSERT INTO sys_management_migration (name) SELECT 'dictionary-delete-v1'
WHERE NOT EXISTS (SELECT 1 FROM sys_management_migration WHERE name = 'dictionary-delete-v1');
COMMIT;
