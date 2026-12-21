# AutoBookkeeper

> 截图即记账：iPhone 支付后轻点背面，视觉大模型自动读出金额、商户、日期并分类入库，Web 端看板、月报、年报一站式复盘。

- 在线演示：https://tiantian-bookkeeper.go.altare.global （登录页点「体验演示账号」即可查看预置的 12 个月模拟账目，只读）
- 仓库：https://github.com/Aimer0810/autobookkeeper
- API 文档：部署后访问 `/swagger-ui/index.html`（需登录或设备 Token）

## 一句话架构

```
iPhone 快捷指令 ──POST /api/process (X-API-Token)──▶ Spring Boot 3 (Java 17)
   ▲                                                      │
   │ 轻点背面自动截屏 → Base64                             ├─ 多模态模型识别（硅基流动 Qwen3-VL）
   │                                                      │   失败降级 OCR / 待复核
   └────────── Web 看板（Vue 3 + TS，HttpOnly 会话）◀──────┴─ PostgreSQL / H2 + Flyway 迁移 + 复合索引
```

## 功能一览

| 能力 | 说明 |
|---|---|
| 截图自动记账 | iPhone 快捷指令上传支付截图，视觉模型抽取金额 / 商户 / 日期 / 分类并入库；重复截图幂等去重 |
| 账单批量导入 | 支付宝 / 微信 CSV、XLSX 智能导入（自动识别编码与列），按（日期 + 金额 + 商户）去重 |
| 报表与复盘 | 月度汇总、趋势、年度报告、分类图表、AI 月度消费分析 |
| 多用户隔离 | 邀请码注册，账目按 owner_key 隔离，互不可见 |
| 演示账号 | 只读演示账号 + 12 个月模拟账目，登录页一键进入 |

## 技术栈

- 后端：Java 17、Spring Boot 3.3.5、Spring Data JPA、PostgreSQL（生产）/ H2（本地）
- 前端：Vue 3 + TypeScript + Vite + Vue Router + Pinia，Chart.js 与 lucide 图标本地打包，PWA（可添加到主屏幕、离线提示）
- 鉴权：Web 端 HttpOnly 会话 Cookie + 设备端 `X-API-Token`（iPhone 快捷指令），登录与识别接口限流
- 识别：OpenAI 兼容多模态接口（默认硅基流动 `Qwen/Qwen3-VL-30B-A3B-Instruct`，可切换任意兼容服务商），失败自动降级到 OCR / 待复核
- 部署：前端构建产物打进 Spring Boot jar，由同一进程静态托管（SPA 路由刷新回退到 `index.html`）
- 数据层：Flyway 版本化迁移（`src/main/resources/db/migration`），Hibernate `ddl-auto: validate`，`transactions(owner_key, transaction_date)` 复合索引
- 可观测：Spring Boot Actuator（`/actuator/health` 公开，`/actuator/metrics`、`/actuator/info` 需鉴权），`/api/health` 返回真实 git commit 与构建时间
- 文档与质量：springdoc OpenAPI（`/v3/api-docs`、`/swagger-ui/index.html`，需登录或设备 Token 访问），JaCoCo 行覆盖率门禁 ≥ 60%
- 演示：`AUTOBOOKKEEPER_DEMO_ENABLED=true` 时启动自动创建只读 `demo` 账号与 12 个月模拟账目

## 推荐架构

- Java 后端部署到 Render、Railway、Fly.io、Altare 或自有云服务器，前端产物随 jar 一起托管。
- iPhone 快捷指令通过 HTTPS 调用 `/api/process`。
- 本地开发使用 H2，云端生产建议使用 PostgreSQL。

## 快速启动

先构建前端（需要 Node 20+，产物输出到 `frontend/dist`，Maven 打包时会复制进 jar 的 `static/`）：

```powershell
cd frontend
npm ci
npm run build
cd ..
```

再打包并启动后端（首次运行前请准备好密钥，见下方「本地 iPhone 联调启动」）：

```powershell
mvn clean package "-DskipTests"
java -jar target/autobookkeeper-0.1.0.jar --spring.profiles.active=local
```

打开：

```text
http://localhost:8080
```

前端开发模式（热更新，`/api` 代理到 `localhost:8080`）：

```powershell
cd frontend
npm run dev
```

前端质量检查：

```powershell
cd frontend
npm run lint && npm run format:check && npm run typecheck && npm run test && npm run build
```

健康检查：

```powershell
Invoke-RestMethod http://localhost:8080/api/health
```

响应会包含运行状态、版本和当前 profile：

```json
{
  "status": "UP",
  "version": "0.1.0",
  "profiles": ["local"]
}
```

## 本地 iPhone 联调启动

先打包应用：

```powershell
mvn package "-DskipTests"
```

设置本地访问 Token、邀请码和 AI Key（缺少任意一个，应用会在启动时直接失败并提示缺失的变量名）：

```powershell
$env:AUTOBOOKKEEPER_API_TOKEN="your-long-random-token"
$env:AUTOBOOKKEEPER_INVITE_CODE="your-invite-code"
$env:VISION_API_KEY="your-siliconflow-api-key"
```

也可以把三项密钥写进 `config/application-local.yml`（已加入 `.gitignore`，模板见 `config/application-local.yml.example`），再以 `local` profile 启动，无需每次导出环境变量。

启动本地后端：

```powershell
.\scripts\start-local.ps1
```

脚本默认使用硅基流动 OpenAI 兼容接口：

```text
VISION_API_ENDPOINT=https://api.siliconflow.cn/v1/chat/completions
VISION_MODEL=Qwen/Qwen3-VL-30B-A3B-Instruct
AUTOBOOKKEEPER_AI_TIMEOUT_MS=30000
```

如需覆盖默认值，可在启动脚本前设置同名环境变量。

检查 AI 配置是否生效：

```powershell
Invoke-RestMethod http://localhost:8080/api/health | ConvertTo-Json -Depth 5
```

确认响应中：

```json
{
  "ai": {
    "apiKeyConfigured": true,
    "endpoint": "https://api.siliconflow.cn/v1/chat/completions",
    "model": "Qwen/Qwen3-VL-30B-A3B-Instruct",
    "timeoutMs": 30000
  }
}
```

## 环境变量

```text
AUTOBOOKKEEPER_API_TOKEN=your-long-random-token
AUTOBOOKKEEPER_INVITE_CODE=your-invite-code
VISION_API_KEY={{API_KEY}}
VISION_API_ENDPOINT=https://api.siliconflow.cn/v1/chat/completions
VISION_MODEL=Qwen/Qwen3-VL-30B-A3B-Instruct
AUTOBOOKKEEPER_AI_TIMEOUT_MS=30000
AUTOBOOKKEEPER_DEMO_ENABLED=false
SPRING_PROFILES_ACTIVE=cloud
DATABASE_URL=jdbc:postgresql://host:5432/autobookkeeper
DATABASE_USERNAME=postgres
DATABASE_PASSWORD=your-password
```

可以复制 `.env.example` 作为部署平台的环境变量清单。不要把真实 `.env` 文件提交到 Git。

### 演示账号

设置 `AUTOBOOKKEEPER_DEMO_ENABLED=true` 后，应用启动时会自动创建只读 `demo` 账号，并生成覆盖近 12 个月的模拟账目（约 330 条，含房租、工资、餐饮、交通、购物、生活缴费等分类，随机但可复现）。登录页会出现「体验演示账号」入口：

- `POST /api/auth/demo`：签发一个普通 Web 会话，无需密码
- `GET /api/auth/demo-status`：返回 `{"enabled": true/false}`，前端据此显示/隐藏入口
- 演示账号**严格只读**：任何非 GET/HEAD 的 API 调用都会返回 403；前端也会隐藏编辑、删除、导入、迁移、改密等控件，仅保留浏览与图表

### 鉴权与限流

- **Web 端**：登录后下发 `HttpOnly` + `SameSite=Lax` 的会话 Cookie（服务端仅保存 SHA-256 哈希，默认 7 天滑动过期）。登出、修改密码会吊销会话；删掉浏览器 Cookie 即可退出。
- **设备 / 快捷指令**：继续使用 `X-API-Token` 请求头，账号的设备 Token 可在 `GET /api/auth/profile` 查看，通过 `POST /api/auth/token/rotate` 轮换（旧 Token 立即失效）。
- **限流**（内存固定窗口，默认 5 分钟）：登录按 IP 30 次 + 同一账号 10 次，注册按 IP 30 次，`/api/process` 按账号 30 次 + 按 IP 120 次；超限返回 `429` 和 `Retry-After`。可用 `RATE_LIMIT_*` 环境变量调整，详见 `.env.example`。

使用硅基流动 OpenAI 兼容接口时，可以设置：

```text
VISION_API_ENDPOINT=https://api.siliconflow.cn/v1/chat/completions
VISION_MODEL=Qwen/Qwen3-VL-30B-A3B-Instruct
```

### 数据库迁移

schema 由 Flyway 管理，启动时自动执行 `db/migration` 下尚未应用的脚本：

- `V1__baseline_schema.sql`：基线建表（`CREATE TABLE IF NOT EXISTS`，兼容已有库与全新库）
- `V2__indexes_and_image_hash.sql`：新增 `transactions.image_hash` 与复合索引/唯一索引

已有数据库首次升级时会自动建立基线（`baseline-version: 0`）后顺序执行 V1、V2；升级前请先备份数据库。执行计划验证见 `docs/perf/explain-indexes.txt`。

### 幂等与重试

- `POST /api/process` 对截图字节做 SHA-256；同一用户重复提交同一截图会直接返回已有账目，不再调用视觉模型（唯一索引 `uk_transactions_owner_image_hash` 兜底并发）。
- 账单导入按（日期 + 金额 + 商户）去重，响应新增 `skipped` 字段：`{"status":"ok","imported":3,"skipped":2,"total":5}`。
- 视觉 API 对传输错误、HTTP 429、5xx 做指数退避重试（默认最多重试 2 次、基础间隔 400ms，可用 `AUTOBOOKKEEPER_AI_MAX_RETRIES` / `AUTOBOOKKEEPER_AI_RETRY_DELAY_MS` 调整）；重试耗尽仍失败则降级为待复核记录。

### 测试与覆盖率

```shell
mvn clean verify
```

执行后端单元/接口测试、JaCoCo 报告（`target/site/jacoco/index.html`）与行覆盖率 ≥ 60% 门禁；当前基线约 90%（1284/1430 行）。

## Docker 部署

项目包含 `Dockerfile`（Node 构建前端 → Maven 打包 → JRE 运行），可用于 Render、Railway、Fly.io 或普通 VPS：

```powershell
docker build -t autobookkeeper .
docker run -p 8080:8080 --env-file .env autobookkeeper
```

如果你的本地 Docker 网络无法稳定访问 Maven Central，可以先在宿主机打包（注意先 `cd frontend && npm ci && npm run build` 生成前端产物），再用 `Dockerfile.runtime` 验证运行镜像：

```powershell
cd frontend; npm ci; npm run build; cd ..
mvn clean package "-DskipTests"
docker build -f Dockerfile.runtime -t autobookkeeper:runtime-local .
docker run -p 18080:8080 -e SPRING_PROFILES_ACTIVE=local autobookkeeper:runtime-local
Invoke-RestMethod http://localhost:18080/api/health
```

## Render Blueprint

项目包含 `render.yaml`，可在 Render 中创建 Web Service 和 PostgreSQL 数据库。创建后请在 Render 控制台手动设置：

```text
AUTOBOOKKEEPER_API_TOKEN
VISION_API_KEY
VISION_API_ENDPOINT
```

Render 的 PostgreSQL `connectionString` 默认是 `postgresql://...`。项目的 Docker 入口脚本会自动转换为 Spring Boot 需要的 `jdbc:postgresql://...`。

Render 会为 Web Service 注入 `PORT` 环境变量，应用会通过 `server.port=${PORT:8080}` 自动监听 Render 指定端口；本地开发仍默认使用 `8080`。`render.yaml` 已配置 `healthCheckPath: /api/health`。

## API 示例

iPhone 快捷指令调用 `/api/process` 时，请使用：

```text
Method: POST
Content-Type: application/json
Header: X-API-Token: your-long-random-token
Body:
{
  "imageBase64": "Base64 encoded screenshot",
  "source": "ios-shortcuts"
}
```

后端会兼容 iPhone 快捷指令可能产生的 `data:image/...;base64,` 前缀和换行符。

```powershell
$body = @{ imageBase64 = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes('fake-image')); source = 'ios-shortcuts' } | ConvertTo-Json
Invoke-RestMethod https://your-domain.example/api/process -Method Post -ContentType 'application/json' -Headers @{ 'X-API-Token' = 'your-token' } -Body $body
```

账目查询接口同样需要 Token：

```powershell
Invoke-RestMethod 'https://your-domain.example/api/transactions?page=0&size=20' -Headers @{ 'X-API-Token' = 'your-token' }
```

查询月度汇总：

```powershell
Invoke-RestMethod 'https://your-domain.example/api/transactions/summary?month=2026-05' -Headers @{ 'X-API-Token' = 'your-token' }
```

查询单条识别详情：

```powershell
Invoke-RestMethod 'http://localhost:8080/api/transactions/1' -Headers @{ 'X-API-Token' = 'your-token' } | ConvertTo-Json -Depth 5
```

人工复核或修正 AI 识别结果：

```powershell
$review = @{ transactionDate = '2026-05-25'; amount = 18.50; merchant = '星巴克'; category = '餐饮'; status = 'PROCESSED' } | ConvertTo-Json
Invoke-RestMethod 'https://your-domain.example/api/transactions/1' -Method Patch -ContentType 'application/json' -Headers @{ 'X-API-Token' = 'your-token' } -Body $review
```

删除误识别账目：

```powershell
Invoke-RestMethod 'https://your-domain.example/api/transactions/1' -Method Delete -Headers @{ 'X-API-Token' = 'your-token' }
```

## 隐私默认值

- 不硬编码真实 AI Key。
- 外部 AI Key 使用 `{{API_KEY}}` 占位符或环境变量。
- 原始截图默认不持久化。
- 云端部署必须启用 HTTPS 和 API Token。
