# AlanOJ 单体版

Spring Boot 2.7.2、JDK 8、MyBatis Plus。业务后端单实例运行，代码经本机独立 Docker 沙箱判题。仅支持 C17 和 Java 8。前端与沙箱分别在同级仓库。

## 本机启动

在 Windows 启动 Docker Desktop 的 Linux 引擎。本机已初始化数据库和示例题，无需重建。以下命令按顺序运行。已启动的进程无需重复启动。

```powershell
Set-Location D:\APro\local-services
docker compose up -d --no-deps mysql redis
# MinIO 可选，当前业务不依赖它
docker compose up -d --no-deps minio

Set-Location D:\Projects\alanoj-code-sandbox-master
docker compose up -d
Invoke-RestMethod http://127.0.0.1:8090/health

Set-Location D:\Projects\alanoj-backend-master
mvn clean package
java -jar target/alanoj-backend-master-0.0.1-SNAPSHOT.jar
```

另开一个 PowerShell 窗口启动前端。

```powershell
Set-Location D:\Projects\alanoj-frontend-master
# 首次安装依赖时运行 npm ci
npm run serve -- --host localhost --port 8080
```

- [题库](http://localhost:8080/) 和 [接口文档](http://localhost:8101/api/doc.html)
- 本机管理员 `alanoj_admin` 的初始凭证位于当前 Windows 用户目录的 `.alanoj/local-admin.txt`。第一行为账号，第二行为密码。用普通账号验收时可自行注册。
- 正常停止时先在前端、后端终端分别按 Ctrl+C，再按需在沙箱目录运行 `docker compose stop`。共享的数据库和其他服务不随沙箱停止。
- 本机验收结果见 [验收报告](ACCEPTANCE.md)。

## 配置与迁移

已有本地配置请保留。新环境中先按沙箱 README 配置 `sandbox.secret`，拉取 `gcc:13` 和 `eclipse-temurin:8-jdk`。在后端将 `src/main/resources/application-example.yml` 复制为同目录的 `application.yml`，用环境变量 `ALANOJ_DB_PASSWORD` 和 `ALANOJ_SANDBOX_SECRET` 分别提供数据库密码及相同的沙箱密钥。若在本地配置直接填写密码，构建产物也可能包含凭证，禁止分发。真实配置、凭证和构建目录不提交版本库。

- MySQL 使用 `127.0.0.1:3306/alan`，业务账号 `alanoj`。空库使用本地 `sql/create_table.sql`，先确认目标库。现有库无需执行 DDL。
- Redis 使用 `127.0.0.1:6379` 的 DB 1，命名空间为 `alanoj:session`，Session 超时 30 天。Cookie 保存会话标识，服务端 Session 仅保存用户 ID，每次从数据库读取角色。注销后失效，Redis 过期事件相关的辅助键可能延迟清理。
- 前端来源仅允许本机 8080 端口。使用 `localhost` 时保持前后端主机名一致。
- MinIO 的 9000、9001 仅绑定本机。存储桶私有，尚未连接到应用。无需配置 COS、RabbitMQ 或 Nacos。

## 阿里云 OSS 图片

本机使用北京地域的 `anlay` 桶。未配置 OSS 时仍能启动服务、登录和做题。MinIO 保留作本地独立存储。

- 更换环境时将 [配置模板](oss.example.properties) 复制到运行后端的用户目录 `.alanoj/oss.properties`，填写地域、端点、桶和凭证后重启后端。端点使用带 `https://` 的地域地址，不带桶名。配置文件仅供后端读取，不要放入项目或前端。轮换时先验证新凭证再停用旧凭证。
- 将业务权限限定在桶的 `alanoj/` 前缀。需要写入对象、为题解指定私有 ACL、读取私有题解图片和删除旧对象（`oss:DeleteObject`）。公共头像和题面继承现有桶的公共读权限，应用不会修改桶策略。
- 登录后向 `POST /api/file/upload` 提交 `multipart/form-data`。字段为 `file` 和 `biz`（`avatar`、`question`、`answer`）。编辑题目时附上 `questionId`，后端校验题主或管理员并使用原题主作为对象归属人。
- 只收 JPEG、PNG，头像最大 2 MB，其他图片每张最大 5 MB，最长边 8192 像素，总像素不超过 1600 万。服务端校验并重新编码，使用随机文件名。通过 `POST /api/user/update/my` 保存本人头像地址，空字符串移除头像。
- 题解图片上传时即指定私有权限，Markdown 使用 `/api/file/answer/{owner}/{name}`。仅题主和管理员可带 Cookie 读取。部署静态页面时，将该路径原样代理到后端并转发 Cookie，禁止共享缓存。开发代理见前端 `vue.config.js`。
- 上传完成即写入 OSS。更换或移除头像、删除题目以及保存编辑移除旧图片后，后端会在数据库操作提交后自动清理归属该用户或题主的旧 OSS 对象；清理失败仅记日志，不影响主流程。放弃未保存的编辑仍可能残留未引用图片，外部网址不受影响。私有保护只适用于在题解编辑器上传的图片，直接贴入的外部网址保留原有访问权限。

可选的真实 OSS 测试会写入随机测试对象，检查匿名及凭证读取结果，并在结束后删除。

```powershell
$env:ALANOJ_OSS_TESTS='true'
mvn -Dtest=OssIntegrationTest test
Remove-Item Env:ALANOJ_OSS_TESTS
```

## 判题约定

登录用户可以创建题目，管理自己的题目。管理员可以管理全部题目。原始答案及用例仅题主和管理员可见。提交源码和编译诊断仅提交者和管理员可见。

| 方法 | 相对于 /api 的路径 | 用途 |
| --- | --- | --- |
| POST | `/question/question_submit/do` | 传入 questionId、language、code，返回提交 ID |
| GET | `/question/question_submit/get/vo?id=...` | 获取提交详情及判题进度 |
| POST | `/question/question_submit/list/page` | 按题号、语言、状态等分页查询 |

- 状态 0 等待，1 执行，2 已判定，3 系统失败。只有 `judgeInfo.message` 为 `Accepted` 时累计通过数。错误答案、编译错误、运行错误和超过资源限制均为已判定。耗时为毫秒，内存为 KB，缺失指标保留为空。
- 新题默认 2000 ms、262144 KB，允许 1–20 组用例。按每组标准输入分别运行，取各组最大耗时及内存峰值。Java 计入 JVM 启动耗时，内存包含容器开销。输出将 CRLF 统一为 LF，并忽略最后一个换行，其余空白严格比较。堆栈字段保留，暂不单独测量。
- 事务提交后调度，2 个执行线程，8 个排队位置。MySQL 保留等待记录，每 2 秒补调度，每 30 秒检查超过 4 分钟的任务。启动时接管未完成任务，仅适用单实例。判题按执行时的题目配置进行，编辑题目不会主动重判历史记录。
- 状态变更带执行标识校验，结果与通过数在同一事务内提交。删除题目一并逻辑删除提交记录。

## 测试与排查

```powershell
mvn test
# 开启沙箱后，追加真实容器联调
$env:ALANOJ_SANDBOX_TESTS='true'
mvn clean package
Remove-Item Env:ALANOJ_SANDBOX_TESTS
```

- 登录态异常先检查 Redis DB 1 和前端访问地址，确认浏览器允许 Cookie。请勿清空共享 Redis。
- `System Error` 时按提交 ID 检查后台日志。HTTP 403 检查两边密钥，429 表示沙箱忙。健康检查仅验证 HTTP，执行异常时另查 Docker 引擎和两种镜像。
- 时间超限检查题目限制与沙箱单组 5 秒硬上限。内存超限检查单位，Java 堆上限仍为 128 MiB。判题超时不等于浏览器等待超时，可回提交列表继续查看。
- 该环境用于本机开发，沙箱管理容器具有 Docker Socket 权限，不可直接对外开放。
