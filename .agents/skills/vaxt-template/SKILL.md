---
name: vaxt-template
description: Vaxt 业务开发架构宪法 Skill。用于在基于 vaxt-template（com.valcub:vaxt）的项目中新增或重构业务模块，强制执行防字段幻觉、双轨制领域建模路由（复杂域 vs 简单 CRUD 支撑域）、显式 ApiResponse 契约与纯单元测试镜像规范。
---

# Vaxt 业务开发架构宪法

在基于 `vaxt-template`（依赖 `com.valcub:vaxt:1.0.0`）开发任何新业务需求或修改现有模块时，必须严格遵守以下 **3 条硬性护栏** 与 **工程规范**。

---

## 一、 三条硬性护栏（不可违反）

### 1. 防字段幻觉前置动作（DDL-First）
- **编写任何涉及数据库的 SQL、Mapper、Entity、DO、Repository 查询代码之前，必须先检查当前上下文（对话或仓库文件）中是否已提供对应表的建表 DDL（`CREATE TABLE ...`）。**
- **若未提供 DDL**：必须立即停止生成数据库相关代码，先向用户索要建表语句，**严禁凭空猜测表名、字段名、字段类型或索引**。
- **严禁生成 `db/migration/*.sql`**：数据库表结构由外部统一维护，模板工程内不得创建 Flyway / Liquibase SQL 迁移脚本。

### 2. 双轨制路由决策（Dual-Track Routing）
接到新业务模块或新功能需求时，必须先判断其所属轨道，再选择目录与代码结构：

#### 轨道 A：核心复杂域（如订单、支付、审批流、库存履约、状态机业务）
- **判定条件**：存在多状态流转、跨实体业务规则校验、乐观锁并发控制或需要发出领域事件。
- **强制结构**（参考 `modules/order/`）：
  - `domain/model/`：使用 Java 21 `sealed interface` 定义状态机（实现 `com.valcub.vaxt.kernel.VersionedAggregate`），各状态用 `record` 表达。
  - `domain/event/`：使用 `sealed interface` 定义领域事件（实现 `com.valcub.vaxt.kernel.DomainEvent`）。
  - `domain/error/`：使用 `enum` 实现 `com.valcub.vaxt.kernel.DomainError`（错误码遵循 `BIZ_{DOMAIN}_{REASON}`）。
  - `domain/rule/`：编写纯函数 `Decider`（`(State, Command, ...) -> Result<CommandOutcome<State, Event>, DomainError>`），**零 Spring / Web / IO / ORM 依赖**。
  - `commands/` 与 `queries/`：每个文件 = 1 个独立 `@RestController`，采用 **三明治编排**（读现状 / 取端口值 → 调 `Decider` 纯函数 → 落库 + `EventPublisher.publishAll(...)` → `result.fold(ApiResponse::ok, ApiResponse::fail)`）。

#### 轨道 B：简单 CRUD 支撑域（如标签、字典、配置、基础资料）
- **判定条件**：无复杂状态机流转，仅做增删改查与简单唯一性/非空校验。
- **强制结构**（参考 `modules/tag/`）：
  - 扁平结构：`domain/`（仅 `record` 模型与 `DomainError` 枚举）、`repository/`、`commands/`、`queries/`。
  - **豁免 `Decider`**：由 `commands/` 直接调用 `repository/` 完成写入并返回 `ApiResponse`。

### 3. 测试镜像要求（Testing Mirror）
- **核心复杂域**：必须在 `src/test/java/com/valcub/modules/<domain>/domain/` 下配套生成 **零 Spring、零 Mock 的纯单元测试**（直接调用 `Decider` 验证状态流转、所有权/权限边界与错误分支）。
- **切片与架构守卫**：每个核心切片建议在 `slices/` 下配套 `MockMvc` 测试；所有代码必须通过 `ArchitectureGuardTest`（`ArchUnit`）。

---

## 二、 通用工程红线

1. **零 Lombok**：禁止使用任何 Lombok 注解（`@Data`、`@Builder`、`@RequiredArgsConstructor` 等）。值对象、DTO、事件、状态全用 Java 21 `record`；Controller / 仓储使用显式构造函数注入。
2. **显式响应契约**：不使用 `GlobalResponseAdvice` 切面。所有 `@RestController` 公开方法签名必须显式返回 `com.valcub.vaxt.model.ApiResponse<T>`；正常业务请求（含 `Result.Err` 与 `BizException`）统一返回 HTTP `200`。
3. **模块解耦**：`modules/<domainA>/` 不得直接依赖 `modules/<domainB>/`。跨模块协作必须通过 `shared/events/` 发布与监听 `DomainEvent`，或将通用纯策略下沉到 `shared/domain/`。
4. **安全与上下文**：
   - 公开接口标注 `@PublicAccess`；需登录接口直接在 Controller 参数中注入 `CurrentUser`（或自定义子类）与 `RequestContext`。
   - 审计/切面等非 Controller 场景使用 `VaxtContext.currentUser()` / `VaxtContext.clientIp()`。
   - 认证、验证码、Cookie、Token 刷新与注销复用 `vaxt` 底座能力。
5. **自定义扩展包位约定**（按需创建，勿与 `vaxt` 底座重复）：
   - `shared/kernel/`、`shared/port/`：项目级内核扩展与跨模块端口（如 OSS、短信、支付网关）。
   - `integrations/{log,persistence,security,mq,external}/`：日志/审计监听（如 `AuthLogListener`）、MyBatis 持久化配置（`MyBatisConfig`）、自定义认证组件及三方 SDK 适配器；Redisson 分布式能力优先通过入口类 `@EnableVaxtRedisson` 复用 `vaxt` 底座。
   - `modules/<domain>/{subscribers,jobs}/`：模块内跨模块事件订阅者与定时任务。
