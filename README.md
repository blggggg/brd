# BRD 管理系统

已实现本地可运行的文件版本管理和账号管理，不含审批。

## 先看这里：要启动哪个文件？

- **发布或更新服务器**：双击项目根目录的 `package.bat`。它会构建前后端、上传 JAR 并重启服务器。首次运行前要配置 `deploy.local.ps1` 和 SSH 私钥 `~/.ssh/brd_deploy`。
- **只在本机启动现有版本**：运行 `powershell -ExecutionPolicy Bypass -File .\start.ps1`。它要求先有构建好的 JAR，不会部署到服务器。
- **开发前端页面**：进入 `backend/src/main/frontend` 后运行 `npm run dev`；普通使用或发布不用单独启动 Vite。

通常发布只需双击 `package.bat`。不要直接运行旁边的 `package.ps1`；它是批处理入口调用的内部实现。`deploy.local.ps1` 仅保存本机部署配置。

## 技术

- 后端：Java 17、Spring Boot 4、Spring Security、MyBatis、Flyway。BRD 业务表和 BVLDB 项目/任务表通过 MyBatis Mapper 访问；Spring Session 使用 JDBC 持久化会话。
- 前端：原生 HTML + CSS + JavaScript；Vite 只用于开发和打包，不使用 Vue/TypeScript。
- 当前本地开发数据库：H2 文件库。不要复用 pet 项目的数据库或密码。

## 使用

前后端源码都在 `backend` Spring Boot 项目内：

```text
backend/
├─ pom.xml
├─ src/main/java/           Java 后端源码
├─ src/main/resources/      后端配置及数据库迁移
├─ src/main/frontend/       HTML、CSS、JavaScript、前端依赖及测试
│  ├─ index.html
│  ├─ src/
│  └─ package.json
└─ target/brd-management-0.1.0.jar
```

原根目录 `frontend` 已移入 `backend/src/main/frontend`。构建产物会复制到 `target/classes/static` 并打入 JAR，不把生成文件写入源码资源目录。

页面和接口统一地址 `http://127.0.0.1:8091/`。前端已打入 Spring Boot JAR，运行时只需要 Java 17，不需要 Node.js 或前端开发服务器。

从源码构建需要 Java 17、Maven 3.9、Node.js 20 和 npm。在 `backend` 目录运行 `mvn clean verify`，会自动安装前端依赖、运行前端测试、构建前端、复制资源并打包。生成文件为 `backend/target/brd-management-0.1.0.jar`。

在 `backend` 目录运行（Windows 也可在项目根目录执行 `powershell -ExecutionPolicy Bypass -File .\start.ps1`）：

```powershell
java -jar target/brd-management-0.1.0.jar
```

必须从同一个 backend 工作目录启动，才能使用同一份 `data` 文件数据库。首次创建空库前请设置至少 12 位的 `BRD_ADMIN_PASSWORD` 环境变量；已有账号不受该变量影响。首次登录需更改临时密码。默认配置里的旧示例密码不应作为部署密码。

## AI 团队模型配置

AI 团队默认通过 Groq Responses API 调用 `openai/gpt-oss-20b`。服务端设置 `GROQ_API_KEY` 后重启即可启用；默认配置为 `AI_PROVIDER=groq`、`AI_MODEL=openai/gpt-oss-20b`。密钥只放在服务器环境配置中，不提交到 Git 或 JAR。当前服务器的启动脚本读取 `/etc/brd-projects.env`。也可配置 `AI_PROVIDER=openrouter` 使用 OpenRouter，或 `AI_PROVIDER=openai` 使用 OpenAI。

Groq 免费层有模型级请求速率与每日限额；升级至 Developer 层后会按 token 计费。主管协作会按参与岗位发起多次调用；部署前先检查 Groq 控制台中的账户限额。Groq Responses API 不支持 OpenAI 的 `store` 字段，因此网关会在 Groq 请求中省略它。

## 已实现

文档列表、标题/项目/批次搜索、分页、新建文档、PDF/DOCX 上传、变更说明、版本历史、内容去重、下载、手动切换当前使用版（可回退）、操作记录、元数据编辑和管理员转交负责人。管理员可维护按公司、报告格式和执行顺序排列的任务配置；“生成报告”入口可查看 Walmart Canada 任务清单。

Walmart Canada 页面当前用于查看任务计划。完整报告生成尚未接入：需要真实 WMCA 报告任务源码、Word 模板和业务数据 Mapper。页面会明确显示引擎未接入，不会生成示例报告。

管理员可创建账号、修改显示名称与角色、启停账号、重置密码。上传者只能修改自己负责的文档，阅读者只能查看和下载。首次修改密码和会话失效均由后端校验。

上传新版本不会自动替代当前使用版，第一版除外。历史版本不可覆盖。不包含审批、在线编辑、文件语义比较或分支合并。

## 测试

`backend/src/main/frontend`: `npm test`、`npm run build`。单 JAR 浏览器验收：设置 `JAVA_HOME` 为 Java 17，在该目录运行 `npx playwright test --config=playwright.jar.config.js`。HTTP 兼容性验收使用 `--config=playwright.http.config.js`。测试自动在 8092 启动同一个 JAR，使用隔离的内存数据库，不启动 Vite。开发模式仍可在该目录运行 `npm run dev` 使用 5173 热更新。

`backend`: `mvn test` 使用内存数据库验证登录/改密、CSRF、上传去重、当前版切换/回退、下载、账号权限、停用和密码重置，不改动实际业务库。

## 限制

当前为本地开发版。结构校验不是完整杀毒，生产上线前需要配置 ClamAV、HTTPS、数据库账号、强密码、备份和监控。数据库和上传文件保存在 backend/data 中，独立于 JAR；移动程序时要保留此目录，不能只搬走 JAR 后丢弃业务数据。

原设计文档在 `docs` 中，技术选型以本说明为准。
