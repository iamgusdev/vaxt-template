<p align="right">
  <a href="README.md">English</a> | <strong>简体中文</strong>
</p>

# Vaxt Template

基于 `com.valcub:vaxt:1.0.1` 构建的 **Java 21 + Spring Boot 3.4.3** 标准化业务工程模板，遵循 **函数式领域建模（Functional DDD）** 与 **垂直切片架构（Vertical Slice Architecture）**，全工程 **零 Lombok**。

## 快速开始

### 1. 环境配置

复制环境变量模板并按需修改（`.env` 已加入 `.gitignore`，严禁提交至 Git）：

```bash
cp .env.example .env
```

`src/main/resources/application.yml` 通过 `spring.config.import: optional:file:.env[.properties]` 自动加载 `.env`，`vaxt.security.jwt-secret` 等敏感配置通过 `${VAXT_JWT_SECRET:}` 注入。

### 2. 启动与启用能力

入口类 `VaxtTemplateApplication` 启用了 `@EnableVaxtRedisson`：
- 自动接管 `CaptchaStore` 与 `TokenRevocationStore` 至 Redis（基于 Redisson `JsonJacksonCodec` 与 `RedisTemplate` JSON 序列化）。
- 注入 `DistributedLockHelper` 与 `DistributedRateLimiter`。

### 3. 运行测试

```bash
./mvnw clean test
```

测试套件涵盖：
- `ArchitectureGuardTest`（ArchUnit 架构守卫：`domain/` 零 Spring/IO/ORM 依赖、模块间零直接耦合、Controller 显式返回 `ApiResponse`）
- `MenuDeciderTest`、`OrganizationDeciderTest`、`RoleDeciderTest`、`PositionDeciderTest`（零 Spring、零 Mock 纯领域单测）
- `AuthSliceTest`、`MenuSliceTest`、`OrganizationSliceTest`、`PositionSliceTest`、`RoleSliceTest`、`UserSliceTest`（MockMvc 端到端切片测试，使用 H2 + `test-schema.sql`）

## 工程结构

- `shared/`：业务级共享内核
  - `shared/vo/`：业务共享值对象
  - `shared/domain/`：跨域纯函数策略与树工具（`TreeNode`、`DirectoryTree`）
  - `shared/events/`：跨模块集成事件
  - `shared/kernel/`：项目级共享内核扩展
  - `shared/port/`：项目级跨模块端口（`AccessRevisionPort`、`OrganizationReadPort`、`MenuReadPort`、`UserReadPort`，具体实现放 `integrations/persistence/`）
- `integrations/`：三方库集成与自定义扩展（按需创建子目录）
  - `integrations/log/`：日志与审计事件监听（如 `AuthLogListener`）
  - `integrations/persistence/`：MyBatis 持久化配置（`MyBatisConfig` 扫描 `modules` 与 `integrations.persistence`、`MyBatisSystemDirectoryAdapter`、`SystemDirectoryMapper` + 同包 XML）
  - `integrations/security/`：会话版本校验拦截器（`SessionVersionInterceptor`、`WebSecurityMvcConfig`），可按需扩展自定义认证组件
  - `integrations/mq/`、`integrations/external/`：按需扩展 MQ 适配器或三方 SDK 适配器
- `modules/auth/`：认证切片（`Login`、`GetCurrentSession` `/auth/me` 与基于 MyBatis 的 `DatabaseUserCredentialsProvider`；`/auth/captcha`、`/auth/refresh`、`/auth/logout` 由 `vaxt` 自动提供）
- `modules/menu/`、`modules/organization/`、`modules/role/`、`modules/position/`：Track A 核心复杂域模块（`Decider` + `DomainEvent` + 全局 `sys_access_revision` 乐观并发控制 + `@PreAuthorize` + 同包 `*Mapper.xml`）
- `modules/user/`：Track B 简单 CRUD 支撑域模块（豁免 `Decider`，扁平 `domain/` + `repository/` + `commands/` + `queries/`，`@PreAuthorize`）
- `resources/`：仅存放配置文件（**严禁创建 `db/migration/*.sql`**）

## Agent Skills（推荐安装）

推荐安装独立仓库 [vaxt-skills](https://github.com/iamgusdev/vaxt-skills) 中的统一 `vaxt` 标准 Skill，帮助 AI 编程助手自动遵循 `vaxt` 用法、DDL-First 防字段幻觉、MyBatis XML 与双轨制架构规范：

```bash
npx skills add iamgusdev/vaxt-skills
```

### 字典管理

在已有系统管理库中依次执行 [MySQL 建表脚本](sql/dictionaries/schema.mysql.sql) 和 [初始化脚本](sql/dictionaries/seed.sql)。初始化创建四种系统字典和「系统管理 → 字典管理」菜单，为系统管理员角色（`SYSTEM_ADMINISTRATOR`）分配查询、新增、维护和删除权限。重复执行会保留已修改的标签、排序和后续授权。其他角色和岗位可通过原有菜单授权流程分配。重新登录后可看到新入口。

登录后，前端通过 `GET /dictionary-options` 一次加载全部字典选项，切换业务菜单复用同一份数据。字典管理使用独立的 `/dictionaries` 接口和操作权限。

升级已有安装时，也需依次执行上述两个脚本，以创建并初始化 `sys_dictionary_version`。字典变更和版本更新在同一事务提交。读取时按已提交版本访问 Redis，未命中时从数据库加载全量快照。
