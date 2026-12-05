# alanoj-backend-master

基于 Java 8 和 Spring Boot 2.7.2 的后端项目，当前包含用户管理、题目管理（含题目提交记录）和文件上传功能。

## 技术栈与特性

### 主流框架 & 特性

- Spring Boot 2.7.2
- Spring MVC
- MyBatis + MyBatis Plus 数据访问（开启分页）
- Spring Boot 调试工具和项目处理器
- Spring AOP 切面编程
- Spring 事务注解

### 数据存储

- MySQL 数据库（当前启用）
- 腾讯云 COS 对象存储（文件上传，需自行配置密钥）
- Redis 内存数据库（分布式 Session，默认关闭，按需开启）

### 工具类

- Hutool 工具库
- Apache Commons Lang3 工具类
- Lombok 注解

### 业务特性

- Spring Session Redis 分布式登录（可选，默认关闭）
- 全局请求响应拦截器（记录日志）
- 全局异常处理器
- 自定义错误码
- 封装通用响应类
- Swagger + Knife4j 接口文档
- 自定义权限注解 + 全局校验
- 全局跨域处理
- 长整数丢失精度解决
- 多环境配置


## 业务功能

- 提供示例 SQL（用户表、题目表、题目提交表）
- 用户登录、注册、注销、更新、检索、权限管理
- 题目增删改查、分页检索、我的题目、题目提交记录（判题服务待接入）
- 支持分业务的文件上传

### 架构设计

- 合理分层


## 快速上手

> 需要修改的地方已标记为 `todo`，便于定位。

### MySQL 数据库

1）修改 `application.yml` 的数据库配置为你自己的（当前已指向 `alan` 库）：

```yml
spring:
  datasource:
    driver-class-name: com.mysql.cj.jdbc.Driver
    url: jdbc:mysql://<你的数据库地址>:3306/alan
    username: <你的账号>
    password: <你的密码>
```

2）执行 `sql/create_table.sql` 中的数据库语句，自动创建库表

3）完成所需服务配置后，运行 `MainApplication` 或执行 `mvn spring-boot:run` 启动项目，访问 `http://localhost:8101/api/doc.html` 查看接口文档。

### Redis 分布式登录

1）修改 `application.yml` 的 Redis 配置为你自己的：

```yml
spring:
  redis:
    database: 1
    host: localhost
    port: 6379
    timeout: 5000
    password: 123456
```

2）修改 `application.yml` 中的 session 存储方式：

```yml
spring:
  session:
    store-type: redis
```

3）移除 `MainApplication` 类开头 `@SpringBootApplication` 注解内的 exclude 参数：

修改前：

```java
@SpringBootApplication(exclude = {RedisAutoConfiguration.class})
```

修改后：


```java
@SpringBootApplication
```

