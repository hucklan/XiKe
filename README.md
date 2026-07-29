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

上传 PDF、Word、Excel、PPT、TXT、Markdown 等非结构化文档，通过 AI 自动提取自定义的结构化字段，支持在线编辑与 Excel 一键导出。

**核心链路**：上传文档 → Tika/PDFBox 解析切片 → AI 全局聚合提取 → 交互式表格编辑 → EasyExcel 导出。

---

## 功能

- 📄 **多格式文档上传** — PDF/Word/Excel/PPT/TXT/Markdown，最大 20MB，每次最多 3 个文档
- ✂️ **智能切片** — Tika 解析 + PDFBox 强解 + UTF-8 纯文本回退，段落感知切片
- 🤖 **AI 全局提取** — 合并全文档文本 → DeepSeek 单次调用 → 跨段落实体聚合
- ✏️ **交互式表格** — 提取结果在线编辑、字段自由增删、一键复制
- 📥 **一键导出 Excel** — EasyExcel 动态列导出
- 👤 **用户体系** — JWT 认证、邮箱验证码注册、SHA-256 密码、忘记密码找回
- 🎫 **兑换码模式** — 管理员批量生成兑换码，用户激活套餐，配额叠加
- 📊 **管理面板** — 数据概览、兑换码管理、用户反馈查看
- 🛡️ **安全防护** — IP 限流、图形验证码、邮件 CD 冷却、文档用户隔离
- 📈 **成本控制** — 64K 字上限 + 3 文档限制 + 128K 合计限制，拒绝超长文档
- 💬 **用户反馈** — 匿名/登录用户意见提交

---

## 技术栈

| 层次 | 技术 |
|------|------|
| 后端框架 | Spring Boot 4.0.7 (Java 25) |
| ORM | MyBatis + MyBatis-Plus 3.5 |
| 文档解析 | Apache Tika 3.2.2 + PDFBox |
| 认证 | jjwt 0.12（HMAC-SHA256） |
| 邮件 | Spring Boot Mail (QQ SMTP) |
| 导出 | EasyExcel 3.3 |
| 缓存 | Redis 7 |
| LLM API | DeepSeek（OpenAI 兼容协议） |
| 前端 | Vue 3.4 + Element Plus 2.6 + Axios |
| 构建 | Vite 5 / Maven |
| 部署 | Docker + Docker Compose + Nginx |
| 数据库 | MySQL 8.0 |

---

## 快速开始

### 前置条件

- JDK 25+ / Maven（本地开发）
- Node.js 22+（前端开发）
- MySQL 8.0 / Redis
- Docker Desktop（容器化部署）

### 1. 克隆仓库

```bash
git clone https://github.com/hucklan/XiKe.git
cd XiKe
```

### 2. 配置环境变量

```bash
cp .env.example .env
# 编辑 .env，填入 DeepSeek API Key、JWT Secret、邮箱 SMTP 密码等
```

### 3. Docker Compose 一键启动

```bash
docker compose up -d
```

四容器自动编排：MySQL 初始化建表 → Redis → 后端编译启动 → 前端 Nginx 启动。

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

---

## 项目结构

```
XiKe/
├── src/main/java/org/example/media_matrix/
│   ├── aspect/            # AOP 限流（Redis 滑动窗口）
│   ├── common/            # Result<T> 统一响应体
│   ├── config/            # JWT / 验证码 / Auth 拦截器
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
│   │       ├── LoginDialog.vue         # 登录/注册/忘记密码
│   │       ├── PricingDialog.vue       # 套餐查看
│   │       ├── RedeemDialog.vue        # 兑换码激活
│   │       ├── AdminPanel.vue          # 管理面板（概览/兑换码/反馈）
│   │       └── FeedbackDialog.vue      # 意见反馈
│   ├── Dockerfile          # 前端 Docker 构建
│   └── docker/nginx/nginx.conf
├── Dockerfile              # 后端 Docker 构建
├── docker-compose.yml      # 四服务编排
├── docker/fix-encoding.sql # 套餐名乱码修复脚本
└── .env                    # 环境变量（不提交 Git）
```

---

## API 概览

### 认证 `/api/auth`
| 方法 | 路径 | 说明 |
|------|------|------|
| POST | `/login` | 登录 |
| POST | `/register` | 注册（8位+字母数字+邮箱验证） |
| GET | `/me` | 当前用户信息 + 配额 |
| GET | `/captcha` | 获取图形验证码 |
| POST | `/send-code` | 发送邮箱验证码 |
| POST | `/verify-code` | 验证邮箱验证码 |
| POST | `/reset-password/request` | 申请密码重置（发送验证码） |
| POST | `/reset-password` | 重置密码 |

### 文档 `/api/document`
| 方法 | 路径 | 说明 |
|------|------|------|
| POST | `/upload` | 上传文档（Tika/PDFBox 解析 + 切片） |
| GET | `/list` | 当前用户已上传文档列表 |
| DELETE | `/{docId}` | 删除文档（校验归属） |

### 提取 `/api/extract`
| 方法 | 路径 | 说明 |
|------|------|------|
| POST | `/batch` | 批量 AI 提取（每次最多 3 个文档） |
| POST | `/export` | 导出 Excel |

### 订阅 `/api/subscription`
| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/plans` | 套餐列表 |
| POST | `/redeem` | 兑换码激活套餐 |
| POST | `/redeem-preview` | 预校验兑换码 |

### 管理员 `/api/admin`
| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/stats` | 数据概览 |
| GET | `/codes` | 兑换码列表 |
| POST | `/codes/generate` | 批量生成兑换码 |
| PUT | `/codes/{id}/void` | 作废兑换码 |
| GET | `/codes/export` | 导出兑换码 CSV |
| GET | `/feedback` | 用户反馈列表 |

---

## 套餐体系

| 套餐 | 价格 | 提取次数 | 有效期 |
|------|------|----------|--------|
| 游客 | 免费 | 1 次 | — |
| 体验单次包 | ¥4.90 | 50 次 | 7 天 |
| 标准月卡 | ¥19.90 | 400 次 | 30 天 |
| 高级专业版 | ¥39.90 | 800 次 | 30 天 |

> 通过兑换码激活套餐，配额可叠加、有效期自动延长。

---

## 成本控制

- **字数上限**：单文档 64K 字，合计 128K 字，超限拒绝
- **数量限制**：每次最多提取 3 个文档
- **文件大小**：单个上传最大 20MB
- **文档隔离**：每个用户只看到自己上传的文档

---

## 部署

```bash
cp .env.example .env   # 编辑真实密钥
docker compose up -d
```

---

## License

MIT © 2026 Xike
