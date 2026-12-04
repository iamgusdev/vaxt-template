# Vaxt Template

基于 `com.valcub:vaxt:1.0.0` 构建的 **Java 21 + Spring Boot 3.4.3** 标准化业务工程模板，遵循 **函数式领域建模（Functional DDD）** 与 **垂直切片架构（Vertical Slice Architecture）**。

## 工程结构

- `shared/`：业务级共享内核
  - `shared/vo/`：业务共享值对象（如 `Money`、`Email`）
  - `shared/domain/`：跨域纯函数策略（如 `TaxCalculationPolicy`）
  - `shared/events/`：跨模块集成事件（如 `OrderPaidIntegrationEvent`）
  - `shared/kernel/`：项目级共享内核扩展（`vaxt` 内核之外的自定义契约）
  - `shared/port/`：项目级业务端口（如 `FileStoragePort`，具体实现放 `integrations/`）
- `integrations/`：三方库集成与自定义扩展（按需创建子目录）
  - `integrations/audit/`：认证审计事件监听（如 `AuthAuditListener`）
  - `integrations/security/`：自定义 `TokenProvider`、`CaptchaStore`、`TokenRevocationStore`、`PasswordEncoder`、`Authenticator` 扩展
  - `integrations/redis/`：Redis 缓存、分布式锁与分布式存储配置
  - `integrations/mq/`：MQ 消费者/生产者与死信队列适配
  - `integrations/persistence/`：ORM（MyBatis-Plus / JPA / jOOQ）配置、事务编排与审计字段自动填充（配合 `VaxtContext`）
  - `integrations/external/`：三方 SDK 适配器（如 `payment/`、`sms/`、`storage/`）
- `modules/auth/`：认证示例切片（`Login`、`GetProfile` 与示例 `InMemoryDemoUserCredentialsProvider`；`/auth/captcha`、`/auth/refresh`、`/auth/logout` 由 `vaxt` 自动提供）
- `modules/order/`：核心复杂域示例（`Sealed Interface` 状态机 + `VersionedAggregate` + `Decider` 纯函数 + 三明治编排切片；按需可扩展 `subscribers/`、`jobs/`）
- `modules/tag/`：简单 CRUD 支撑域示例（扁平结构，豁免 `Decider`）
- `resources/`：仅存放配置文件（**严禁创建 `db/migration/*.sql`**）
- `.agents/skills/vaxt-template/SKILL.md`：随模板沉淀的专属业务开发 Agent Skill

## 验证运行

```bash
./mvnw clean test
```

包含：
- `ArchitectureGuardTest`（ArchUnit 架构守卫：`domain/` 零 Spring/IO/ORM 依赖、模块间零直接耦合、Controller 显式返回 `ApiResponse`）
- `OrderDeciderTest`（零 Spring、零 Mock 纯领域单测）
- `AuthSliceTest`、`CreateOrderSliceTest`、`CreateTagSliceTest`（MockMvc 端到端切片测试）
