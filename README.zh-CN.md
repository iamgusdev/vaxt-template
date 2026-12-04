<p align="right">
  <a href="README.md">English</a> | <strong>简体中文</strong>
</p>

# Vaxt Template

基于 `com.valcub:vaxt:1.0.0` 构建的 **Java 21 + Spring Boot 3.4.3** 标准化业务工程模板，遵循 **函数式领域建模（Functional DDD）** 与 **垂直切片架构（Vertical Slice Architecture）**，全工程 **零 Lombok**。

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
- 注入 `DistributedLockHelper` 与 `DistributedRateLimiter`（已在 `PayOrder` 切片中演示分布式锁用法）。

### 3. 运行测试

```bash
./mvnw clean test
```

测试套件涵盖：
- `ArchitectureGuardTest`（ArchUnit 架构守卫：`domain/` 零 Spring/IO/ORM 依赖、模块间零直接耦合、Controller 显式返回 `ApiResponse`）
- `OrderDeciderTest`（零 Spring、零 Mock 纯领域单测）
- `AuthSliceTest`、`CreateOrderSliceTest`、`CreateTagSliceTest`（MockMvc 端到端切片测试，使用 H2 + `test-schema.sql`）

## 工程结构

- `shared/`：业务级共享内核
  - `shared/vo/`：业务共享值对象（如 `Money`、`Email`）
  - `shared/domain/`：跨域纯函数策略（如 `TaxCalculationPolicy`）
  - `shared/events/`：跨模块集成事件（如 `OrderPaidIntegrationEvent`）
  - `shared/kernel/`：项目级共享内核扩展（`SharedKernelMarker`，`vaxt` 内核之外的自定义契约）
  - `shared/port/`：项目级业务端口（如 `FileStoragePort`，具体实现放 `integrations/`）
- `integrations/`：三方库集成与自定义扩展（按需创建子目录）
  - `integrations/log/`：日志与审计事件监听（如 `AuthLogListener`）
  - `integrations/persistence/`：MyBatis 持久化配置（`MyBatisConfig`，使用 `mybatis-spring-boot-starter:3.0.4`）
  - `integrations/security/`、`integrations/mq/`、`integrations/external/`：按需扩展自定义认证组件、MQ 适配器或三方 SDK 适配器
- `modules/auth/`：认证示例切片（`Login`、`GetProfile` 与示例 `InMemoryDemoUserCredentialsProvider`；`/auth/captcha`、`/auth/refresh`、`/auth/logout` 由 `vaxt` 自动提供）
- `modules/order/`：核心复杂域示例
  - `Sealed Interface` 状态机（`Order`）+ `VersionedAggregate` + `OrderDecider` 纯函数 + `OrderPricingPolicy`
  - 切片：`CreateOrder`、`PayOrder`（`DistributedLockHelper` + `OrderPaidIntegrationEvent`）、`CancelOrder`、`GetOrderDetail`、`ListOrders`
  - `subscribers/`：跨模块事件订阅预留目录
- `modules/tag/`：简单 CRUD 支撑域示例（豁免 `Decider`）
  - `Tag`、`TagError`、MyBatis `TagMapper`（`@Mapper` + SQL `LIMIT/OFFSET` 分页）、`TagRepository`
  - 切片：`CreateTag`、`UpdateTag`、`DeleteTag`、`GetTagDetail`、`ListTags`（基于 `PageQuery` / `PageResult` 分页）
- `resources/`：仅存放配置文件（**严禁创建 `db/migration/*.sql`**）

## Agent Skills（推荐安装）

推荐安装独立仓库 [vaxt-skills](https://github.com/iamgusdev/vaxt-skills) 中的 `vaxt` 与 `vaxt-template` 标准 Skill，帮助 AI 编程助手自动遵循 `vaxt` 用法、DDL-First 防字段幻觉与双轨制架构规范：

```bash
npx skills add iamgusdev/vaxt-skills
```
