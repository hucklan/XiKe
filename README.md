<p align="center">
  <h1 align="center">析客 Xike</h1>
  <p align="center">智能 AI 文档提取平台 — 非结构化文档 → 结构化数据</p>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Spring%20Boot-4.0.7-brightgreen" alt="Spring Boot">
  <img src="https://img.shields.io/badge/Java-25-orange" alt="Java 25">
  <img src="https://img.shields.io/badge/Vue-3.4-blue" alt="Vue 3">
  <img src="https://img.shields.io/badge/MySQL-8.0-blue" alt="MySQL 8">
  <img src="https://img.shields.io/badge/Docker-ready-2496ED" alt="Docker">
  <img src="https://img.shields.io/badge/license-MIT-green" alt="License">
</p>

---

## 简介

上传 PDF、Word、Excel、PPT 等非结构化文档，通过 DeepSeek AI 自动提取自定义的结构化字段，支持在线编辑与 Excel 一键导出。

**核心链路**：上传文档 → Tika 解析切片 → AI 全局聚合提取 → 交互式表格编辑 → EasyExcel 导出。

---

## 功能

- 📄 **多格式文档上传** — PDF / Word / Excel / PPT / TXT / Markdown，最大 50MB
- ✂️ **智能切片** — Apache Tika 解析文本，固定步长切片入库
- 🤖 **AI 全局提取** — 合并全文档文本 → DeepSeek 单次调用 → 跨段落实体聚合
- ✏️ **交互式表格** — 提取结果在线编辑、字段自由增删
- 📥 **一键导出 Excel** — EasyExcel 动态列导出
- 👤 **用户体系** — JWT 认证、邮箱验证码注册、SHA-256 密码
- 📦 **套餐计费** — 游客免费 1 次 / 付费多档套餐（支付待上线）
- 🛡️ **安全防护** — IP 限流、图形验证码、邮件发送频率限制
- 🔍 **全文检索** — MySQL ngram 中文分词索引
- 💬 **用户反馈** — 匿名/登录用户意见提交

---

## 技术栈

| 层次 | 技术 |
|------|------|
| 后端框架 | Spring Boot 4.0.7 (Java 25) |
| ORM | MyBatis + MyBatis-Plus 3.5 |
| 文档解析 | Apache Tika 3.2.2 |
| 认证 | jjwt 0.12（HMAC-SHA256） |
| 邮件 | Spring Boot Mail (QQ SMTP) |
| 导出 | EasyExcel 3.3 |
| LLM API | DeepSeek (OpenAI 兼容协议) |
| 前端 | Vue 3.4 + Element Plus 2.6 + Axios |
| 构建 | Vite 5 / Maven |
| 部署 | Docker + Docker Compose + Nginx |
| CI/CD | GitHub Actions |
| 数据库 | MySQL 8.0 |

---

## 快速开始

### 前置条件

- JDK 25+ / Maven（本地开发）
- Node.js 22+（前端开发）
- MySQL 8.0+
- Docker Desktop（容器化部署）

### 1. 克隆仓库

```bash
git clone https://github.com/hucklan/XiKe.git
cd XiKe
```

### 2. 配置环境变量

```bash
cp .env.example .env
# 编辑 .env，填入真实的数据库密码、DeepSeek API Key、邮箱 SMTP 密码等
```

### 3. Docker Compose 一键启动

```bash
docker compose up -d
```

三容器自动编排：MySQL 初始化建表 → 后端编译启动 → 前端 Nginx 启动。

浏览器打开 **http://localhost** 即可使用。

### 4. 本地开发

**后端**：

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

**前端**：

```bash
cd media-matrix-frontend
npm install --registry=https://registry.npmmirror.com
npm run dev
```

前端 dev server 自动代理 `/api` 到 `localhost:8080`。

---

## 项目结构

```
XiKe/
├── src/main/java/org/example/media_matrix/
│   ├── aspect/            # AOP 限流
│   ├── common/            # Result&lt;T&gt; 统一响应体
│   ├── config/            # JWT / 验证码 / Auth 拦截器 / CORS
│   ├── controller/        # REST 接口层
│   ├── dto/               # 请求/响应 DTO
│   ├── entity/            # 数据库实体
│   ├── mapper/            # MyBatis Mapper
│   └── service/           # 业务逻辑 + 邮件服务
├── src/main/resources/
│   ├── application.yml    # 生产配置（环境变量占位符）
│   ├── application-dev.yml# 本地开发配置（不提交 Git）
│   └── init.sql           # 数据库建表 + 预置套餐
├── media-matrix-frontend/
│   ├── src/
│   │   ├── api/kb.js          # 全部 API 封装
│   │   ├── utils/request.js   # Axios + token 拦截
│   │   └── components/        # Vue 组件
│   │       ├── DocumentExtractView.vue  # 提取工作台（主页面）
│   │       ├── LoginDialog.vue         # 登录/注册/邮箱验证
│   │       ├── PricingDialog.vue       # 套餐选择
│   │       └── FeedbackDialog.vue      # 意见反馈
│   ├── Dockerfile          # 前端 Docker 构建
│   └── docker/nginx/nginx.conf
├── Dockerfile              # 后端 Docker 构建
├── docker-compose.yml      # 三服务编排
├── .github/workflows/ci.yml# CI 自动构建
└── .env.example            # 环境变量模板
```

---

## API 概览

### 认证 `/api/auth`
| 方法 | 路径 | 说明 |
|------|------|------|
| POST | `/login` | 登录 |
| POST | `/register` | 注册（需先验证邮箱） |
| GET | `/me` | 当前用户信息 + 配额 |
| GET | `/captcha` | 获取图形验证码 |
| POST | `/send-code` | 发送邮箱验证码 |
| POST | `/verify-code` | 验证邮箱验证码 |

### 文档 `/api/document`
| 方法 | 路径 | 说明 |
|------|------|------|
| POST | `/upload` | 上传文档（Tika 解析 + 切片） |
| GET | `/list` | 已上传文档列表 |
| DELETE | `/{docId}` | 删除文档及所有切片 |

### 提取 `/api/extract`
| 方法 | 路径 | 说明 |
|------|------|------|
| POST | `/batch` | 批量 AI 提取结构化数据 |
| POST | `/export` | 导出 Excel |

### 订阅 `/api/subscription`
| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/plans` | 套餐列表 |
| POST | `/purchase` | 购买套餐（支付待上线） |

### 反馈 `/api/feedback`
| 方法 | 路径 | 说明 |
|------|------|------|
| POST | `/` | 提交用户反馈 |

---

## 套餐体系

| 套餐 | 价格 | 提取次数 | 有效期 |
|------|------|----------|--------|
| 游客 | 免费 | 1 次 | — |
| 体验单次包 | ¥4.90 | 100 次 | 7 天 |
| 标准月卡 | ¥19.90 | 1,200 次 | 30 天 |
| 高级专业版 | ¥39.90 | 3,000 次 | 30 天 |

> 支付功能（微信/支付宝）即将上线，当前版本购买按钮已锁定。

---

## 部署

### Docker（推荐）

```bash
cp .env.example .env   # 编辑真实密钥
docker compose up -d
```

### CI/CD

push `main` 分支自动触发 GitHub Actions：
1. 后端 `mvnw test` → Docker build
2. 前端 `npm build` → Docker build

---

## License

MIT © 2024 Xike

---

<p align="center">
  <sub>Built with ❤️ by Hucklan · Powered by DeepSeek AI</sub>
</p>
