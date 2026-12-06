<p align="right">
  <a href="README.md">English</a> | <strong>简体中文</strong>
</p>

# Vaxt Template

Vaxt 业务应用模板。

## 快速开始

### 1. 环境配置

复制环境变量模板并填入本地配置。

```bash
cp .env.example .env
```

### 2. 启动应用

使用 JDK 21，配置好 MySQL 和 Redis 后启动应用。

```bash
./mvnw spring-boot:run
```

### 3. 运行测试

```bash
./mvnw clean test
```

## 字典管理

在已有系统管理库中依次执行 [MySQL 建表脚本](sql/dictionaries/schema.mysql.sql) 和 [初始化脚本](sql/dictionaries/seed.sql)。初始化创建四种系统字典和「系统管理 → 字典管理」菜单，为系统管理员角色（`SYSTEM_ADMINISTRATOR`）分配查询、新增、维护和删除权限。重复执行会保留已修改的标签、排序和后续授权。其他角色和岗位可通过原有菜单授权流程分配。重新登录后可看到新入口。

升级时也要按原顺序执行这两个脚本。已有字典位于根级。
