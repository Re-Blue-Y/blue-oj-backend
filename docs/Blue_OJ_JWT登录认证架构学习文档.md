# Blue OJ JWT 登录认证架构学习与实战指南

本文用于系统理解 Blue OJ 当前采用的 **RS256 JWT + Redis + Spring MVC 拦截器 + ThreadLocal** 登录认证架构。版本基线为 Java 17、Spring Boot 4.2.0、Nimbus JOSE JWT 10.10、Spring Data Redis，以及当前单体项目中的真实用户注册、登录、退出和获取当前用户场景。

本文不把 JWT 当作一个孤立工具，而是从密码校验、令牌签发、请求认证、用户上下文、主动失效和异常处理六个环节解释完整认证链路。

## 1. 核心概念与定位

### 1.1 一句话定义

这套架构使用 **JWT 证明客户端身份**，使用 **Redis 解决 JWT 主动失效问题**，使用 **拦截器统一认证请求**，再使用 **ThreadLocal 保存一次请求中的当前用户信息**。

四个组件的职责不能混淆：

- JWT：携带并证明用户身份。
- Redis：保存黑名单和账号认证版本，使 JWT 可以主动失效。
- 拦截器：在 Controller 执行前完成认证。
- ThreadLocal：让同一次请求中的后续代码方便地取得当前用户。

### 1.2 它解决了什么问题

如果没有统一认证体系，业务代码通常会逐渐变成这样：

- 每个 Controller 都重复读取 Token。
- 每个接口都自己解析 userId。
- 客户端可能直接提交 userId，产生越权风险。
- 退出登录后 Token 仍然有效。
- 修改密码或封禁账号后旧 Token 不能立即失效。
- Service 层不知道当前请求属于哪个用户。
- 认证异常返回格式和 HTTP 状态不一致。

当前架构把这些问题集中到认证基础设施中，业务接口只需要从可信的 `UserContext` 获取当前用户。

### 1.3 能力边界

它负责：

- 校验账号密码并签发访问令牌。
- 验证 JWT 的签名、算法、签发方、受众和有效期。
- 阻止被篡改、过期、已退出或版本失效的 JWT。
- 在当前请求线程中保存 userId 和角色。
- 让未登录请求返回 HTTP 401。
- 为后续角色鉴权提供可信身份基础。

它不负责：

- 对 JWT Payload 进行保密。普通签名 JWT 的 Payload 可以被读取。
- 自动完成按钮级、资源级权限控制。
- 自动防止暴力破解、撞库或验证码绕过。
- 自动解决前端 XSS 和 Token 存储安全问题。
- 自动把 ThreadLocal 上下文传播到异步线程。
- 代替 HTTPS。Token 在网络上传输仍然必须使用 TLS。

JWT 是一种紧凑的声明传输格式，声明可以被签名或加密；当前项目使用的是 **JWS 签名 JWT**，并没有加密 Payload。因此密码、手机号、身份证号等敏感数据绝不能写入 Claims。标准定义可参考 [RFC 7519](https://datatracker.ietf.org/doc/html/rfc7519)。

### 1.4 使用场景与边界

适合当前项目的原因：

- 前后端分离，前端可以通过 `Authorization` 请求头传递 Token。
- 后续计划从单体拆成微服务，RS256 公钥验证模式便于扩展。
- 项目已有 Redis，可以承担黑名单和认证版本检查。
- 当前接口数量有限，拦截器白名单容易管理。
- 希望摆脱 Cookie Session 的服务端会话模型。

不适合直接照搬的场景：

- 纯服务端页面应用，Cookie Session 可能更简单。
- 对 Token 立即吊销没有要求，却仍为每次请求查询多次 Redis，此时可能过度设计。
- 已经完整使用 Spring Security Resource Server，再额外手写一套拦截器会产生重复认证链路。
- 大规模开放平台、第三方授权或单点登录，应优先考虑 OAuth 2.1 / OpenID Connect，而不是自行扩展登录协议。

什么时候属于过度设计：

- 单机练习项目只有一个受保护接口，却同时引入 Access Token、Refresh Token、Redis 黑名单、设备管理和多密钥轮换。
- Token 有效期只有几分钟，也没有退出登录要求，却仍然维护大量黑名单数据。
- 业务根本不需要跨服务认证，却为了“看起来先进”引入复杂的密钥中心。

### 1.5 JWT、Session 与 ThreadLocal 的区别

| 概念 | 保存位置 | 生命周期 | 核心用途 |
|---|---|---|---|
| Cookie + Session | Cookie 保存 Session ID，状态保存在服务端 | 跨请求 | 服务端会话登录 |
| JWT | Token 通常由客户端携带 | 跨请求，直到过期或失效 | 证明身份、携带声明 |
| ThreadLocal | 当前 JVM 请求线程 | 单次请求 | 保存已验证的当前用户 |
| Redis 黑名单 | Redis | 通常到 JWT 过期 | 主动撤销某个 JWT |
| 认证版本 | Redis 或数据库 | 跨请求 | 批量使某个用户的旧 JWT 失效 |

> 核心原理总结：JWT 负责“你拿着什么身份证明”，拦截器负责“检查证明”，ThreadLocal 负责“在本次请求中记住检查结果”，Redis 负责“让原本难以撤销的证明可以失效”。

## 2. 架构与内核逻辑

### 2.1 总体认证架构

```mermaid
flowchart LR
    A[前端] -->|账号和密码| B[登录接口]
    B --> C[BCrypt 密码校验]
    C -->|成功| D[RS256 私钥签发 JWT]
    D --> A
    A -->|Bearer JWT| E[LoginInterceptor]
    E --> F[RS256 公钥验签]
    F --> G[校验 iss aud exp jti]
    G --> H[Redis 黑名单]
    H --> I[Redis 认证版本]
    I --> J[UserContext ThreadLocal]
    J --> K[Controller 和 Service]
    E -->|失败| L[全局异常处理]
```

### 2.2 登录签发时序

```mermaid
sequenceDiagram
    participant F as 前端
    participant C as UserController
    participant S as UserService
    participant DB as MySQL
    participant R as Redis
    participant J as JwtService

    F->>C: POST /user/login
    C->>S: 账号和密码
    S->>DB: 根据账号查询用户
    DB-->>S: User
    S->>S: BCrypt matches
    S->>R: 获取 authVersion
    R-->>S: 当前版本
    S->>J: userId role version
    J->>J: RS256 私钥签名
    J-->>S: accessToken expiresAt
    S-->>C: UserLoginVO
    C-->>F: Token 和用户信息
```

密码比对通过后才会签发 JWT。数据库中保存的是 BCrypt 哈希，后端调用 `matches(明文, 哈希)`，不会也不能解密数据库密码。

### 2.3 受保护请求时序

```mermaid
sequenceDiagram
    participant F as 前端
    participant I as LoginInterceptor
    participant J as JwtService
    participant R as Redis
    participant T as UserContext
    participant C as Controller

    F->>I: Authorization Bearer JWT
    I->>J: 解析并验证 JWT
    J-->>I: LoginUser
    I->>R: 检查 jti 黑名单
    R-->>I: 未退出
    I->>R: 检查用户认证版本
    R-->>I: 版本一致
    I->>T: set LoginUser
    I->>C: 放行请求
    C->>T: getRequired
    T-->>C: userId 和 role
    C-->>F: 业务响应
    I->>T: afterCompletion remove
```

### 2.4 关键组件职责

#### `PasswordUtils`

- 注册时调用 `encode()`。
- 登录时调用 `matches()`。
- 处理 BCrypt 的 72 字节输入边界。
- 不负责 JWT，也不负责登录状态。

#### `JwtService`

- 使用 RSA 私钥签发 RS256 JWT。
- 使用 RSA 公钥验证签名。
- 固定只接受 RS256，拒绝客户端任意切换算法。
- 校验 `iss`、`aud`、`iat`、`exp`、`sub`、`jti`、`role` 和 `ver`。
- 将可信 Claims 转换为 `LoginUser`。

#### `LoginInterceptor`

- 从 `Authorization` 请求头提取 Bearer Token。
- 限制 Token 最大长度，避免异常超长输入。
- 调用 `JwtService` 验证 Token。
- 查询 Redis 黑名单和认证版本。
- 验证成功后写入 `UserContext`。
- 请求结束时清理 ThreadLocal。

#### `UserContext`

- 只保存当前线程已经验证过的 `LoginUser`。
- 不解析 Token，不访问数据库，不签发 Token。
- 不应该保存完整 `User` 实体，更不能保存密码哈希。

#### `TokenBlacklistService`

- 退出登录时写入 `jti`。
- Redis Key 的 TTL 等于 JWT 剩余有效期。
- JWT 自然过期后，黑名单 Key 也自动清理。

#### `AuthVersionService`

- 保存 `userId -> authVersion`。
- 修改密码、角色或封禁状态时递增版本。
- JWT 中的旧版本与 Redis 当前版本不一致时拒绝请求。

### 2.5 内核思想：拦截器链与请求上下文

Spring MVC 拦截器使用的是一种类似责任链的处理方式：请求到达 Controller 之前依次执行 `preHandle`，Controller 完成后执行后置阶段，最终执行 `afterCompletion`。

认证逻辑放在 Controller 之前，可以把“是否登录”从业务接口中抽离。公开接口通过白名单排除，其他接口统一经过认证链路。

ThreadLocal 为每个线程保存独立副本，适合关联 userId、traceId 等线程上下文。Java 17 官方文档也将“关联用户 ID 或事务 ID”列为典型用途，并提供 `remove()` 删除当前线程值。[Java 17 ThreadLocal 文档](https://docs.oracle.com/en/java/javase/17/docs/api/java.base/java/lang/ThreadLocal.html)

通俗类比：

- JWT 像带防伪签章的访客证。
- 拦截器像门卫。
- Redis 黑名单像挂失名单。
- 认证版本像访客证批次。
- ThreadLocal 像门卫验证后贴在本次办事单上的身份标签。

准确边界是：ThreadLocal 本身不具备任何防伪能力。只有在 JWT 验证完成后写入 ThreadLocal，其中的 userId 才可信。

### 2.6 失败路径

以下任意条件成立，请求都会被拒绝：

- 没有 `Authorization` 请求头。
- 认证方案不是 Bearer。
- JWT 格式错误或被篡改。
- JWT 算法不是 RS256。
- RSA 签名验证失败。
- `issuer` 或 `audience` 不匹配。
- JWT 已过期。
- `jti` 已进入 Redis 黑名单。
- JWT 中的 `ver` 与 Redis 当前版本不一致。
- 用户角色为 `ban`，或者业务查询发现用户已不存在。

认证失败由全局异常处理器转换为统一响应，并使用真实 HTTP 状态：未登录为 401，无权限或封禁为 403。

> 注意：Spring 官方指出 MVC Interceptor 并不是最理想的通用安全层，因为路径匹配可能与其他 HandlerMapping 不一致。当前方案适合 Blue OJ 单体教学阶段；生产强化阶段应考虑 Servlet Filter 或 Spring Security Filter Chain。[Spring MVC Interceptor 文档](https://docs.spring.io/spring-framework/reference/web/webmvc/mvc-config/interceptors.html)

## 3. 快速实战 Quick Start

### 3.1 环境与版本

- Java 17
- Spring Boot 4.2.0
- MyBatis-Plus 3.5.18
- Nimbus JOSE JWT 10.10
- MySQL
- Redis

### 3.2 Maven 依赖

```xml
<properties>
    <java.version>17</java.version>
    <nimbus-jose-jwt.version>10.10</nimbus-jose-jwt.version>
</properties>

<dependencies>
    <dependency>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-data-redis</artifactId>
    </dependency>

    <dependency>
        <groupId>org.springframework.security</groupId>
        <artifactId>spring-security-crypto</artifactId>
    </dependency>

    <dependency>
        <groupId>com.nimbusds</groupId>
        <artifactId>nimbus-jose-jwt</artifactId>
        <version>${nimbus-jose-jwt.version}</version>
    </dependency>
</dependencies>
```

项目不再依赖 `spring-boot-starter-session-data-redis`，因为 Redis 不再用于保存 Session，而是用于 JWT 黑名单和认证版本。

### 3.3 核心配置

```yaml
app:
  jwt:
    issuer: blue-oj
    audience: blue-oj-api
    access-token-ttl: 30m
    clock-skew: 30s
    private-key: ${JWT_PRIVATE_KEY:}
    public-key: ${JWT_PUBLIC_KEY:}
```

字段含义：

- `issuer`：签发方，防止其他系统的 Token 被当前系统接受。
- `audience`：目标服务，防止 Token 被错误地用于其他 API。
- `access-token-ttl`：访问令牌有效期。
- `clock-skew`：允许服务器之间存在少量时钟误差。
- `private-key`：PKCS#8 RSA 私钥。
- `public-key`：X.509 RSA 公钥。

开发和测试环境没有提供密钥时，项目会生成临时 RSA 密钥。项目重启后旧 Token 会全部失效。生产环境不允许生成临时密钥，缺少环境变量时会拒绝启动。

生成 RSA 密钥的示例：

```bash
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out jwt-private.pem
openssl pkey -in jwt-private.pem -pubout -out jwt-public.pem
```

当前配置支持 PEM 内容，也支持去除 PEM 头尾后的 Base64 内容。私钥不能提交到 Git。

### 3.4 JWT 中的用户模型

```java
public record LoginUser(
        Long userId,
        String userRole,
        String tokenId,
        long authVersion,
        Instant expiresAt
) {
}
```

`LoginUser` 只包含认证所需的最小信息。不要直接把数据库 `User` 实体存入上下文，否则容易扩大敏感信息暴露范围。

### 3.5 ThreadLocal 用户上下文

```java
public final class UserContext {

    private static final ThreadLocal<LoginUser> CURRENT_USER = new ThreadLocal<>();

    private UserContext() {
    }

    public static void set(LoginUser loginUser) {
        CURRENT_USER.set(loginUser);
    }

    public static LoginUser getRequired() {
        LoginUser loginUser = CURRENT_USER.get();
        if (loginUser == null) {
            throw new BusinessException(ErrorCode.NOT_LOGIN_ERROR);
        }
        return loginUser;
    }

    public static void remove() {
        CURRENT_USER.remove();
    }
}
```

### 3.6 JWT 签发核心逻辑

下面是当前 `JwtService` 的核心签发逻辑节选，异常转换和完整验证代码仍以项目源码为准：

```java
public IssuedToken issue(Long userId, String userRole, long authVersion) {
    Instant issuedAt = Instant.now().truncatedTo(ChronoUnit.SECONDS);
    Instant expiresAt = issuedAt.plus(properties.accessTokenTtl());

    JWTClaimsSet claims = new JWTClaimsSet.Builder()
            .issuer(properties.issuer())
            .audience(properties.audience())
            .subject(String.valueOf(userId))
            .issueTime(Date.from(issuedAt))
            .expirationTime(Date.from(expiresAt))
            .jwtID(UUID.randomUUID().toString())
            .claim("role", userRole)
            .claim("ver", authVersion)
            .build();

    SignedJWT signedJwt = new SignedJWT(
            new JWSHeader.Builder(JWSAlgorithm.RS256)
                    .type(JOSEObjectType.JWT)
                    .build(),
            claims
    );

    signedJwt.sign(signer);
    return new IssuedToken(signedJwt.serialize(), expiresAt);
}
```

安全重点不是“能解析 Token”，而是必须同时完成：

- 固定验证 RS256。
- 验证签名结果。
- 验证 `iss` 和 `aud`。
- 验证 `iat` 和 `exp`。
- 验证 `sub`、`jti`、`role`、`ver` 是否存在且类型正确。

JWT 安全最佳实践要求服务端明确允许的算法集合，不能盲目信任 Token Header 中的 `alg`。[RFC 8725](https://datatracker.ietf.org/doc/html/rfc8725)

### 3.7 登录逻辑

```java
public UserLoginVO login(UserLoginRequest request) {
    User user = userMapper.selectOne(
            new LambdaQueryWrapper<User>()
                    .eq(User::getUserAccount, request.getUserAccount())
    );

    if (user == null
            || !passwordUtils.matches(request.getUserPassword(), user.getUserPassword())) {
        throw new BusinessException(ErrorCode.USER_LOGIN_ERROR);
    }

    if (UserRole.BAN.getUserRole().equals(user.getUserRole())) {
        throw new BusinessException(ErrorCode.FORBIDDEN_ERROR, "账号已被封禁");
    }

    long version = authVersionService.getVersion(user.getId());
    IssuedToken token = jwtService.issue(user.getId(), user.getUserRole(), version);

    return new UserLoginVO(
            token.value(),
            "Bearer",
            token.expiresAt(),
            UserVO.toVO(user)
    );
}
```

账号不存在和密码错误返回相同提示，是为了降低账号枚举风险。

### 3.8 拦截器核心逻辑

```java
@Override
public boolean preHandle(
        HttpServletRequest request,
        HttpServletResponse response,
        Object handler
) {
    UserContext.remove();

    if (HttpMethod.OPTIONS.matches(request.getMethod())) {
        return true;
    }

    String token = resolveToken(request.getHeader(HttpHeaders.AUTHORIZATION));
    LoginUser loginUser = jwtService.parseAndValidate(token);

    if (tokenBlacklistService.contains(loginUser.tokenId())) {
        throw new BusinessException(ErrorCode.NOT_LOGIN_ERROR, "登录凭证已失效");
    }

    long currentVersion = authVersionService.getVersion(loginUser.userId());
    if (currentVersion != loginUser.authVersion()) {
        throw new BusinessException(ErrorCode.NOT_LOGIN_ERROR, "登录状态已失效，请重新登录");
    }

    UserContext.set(loginUser);
    return true;
}

@Override
public void afterCompletion(
        HttpServletRequest request,
        HttpServletResponse response,
        Object handler,
        Exception exception
) {
    UserContext.remove();
}
```

白名单配置：

```java
registry.addInterceptor(loginInterceptor)
        .addPathPatterns("/**")
        .excludePathPatterns(
                "/user/register",
                "/user/login",
                "/v3/api-docs/**",
                "/swagger-ui/**",
                "/swagger-ui.html",
                "/webjars/**",
                "/error"
        );
```

### 3.9 使用当前用户

错误方式：

```java
@GetMapping("/get/login")
public BaseResponse<UserVO> getLoginUser(Long userId) {
    // userId 来自客户端，可以被伪造
}
```

正确方式：

```java
@GetMapping("/get/login")
public BaseResponse<UserVO> getLoginUser() {
    LoginUser loginUser = UserContext.getRequired();
    return ResultUtils.success(
            userService.getCurrentUserInfo(loginUser.userId())
    );
}
```

### 3.10 请求验证

登录：

```bash
curl -X POST "http://localhost:8121/api/user/login" \
  -H "Content-Type: application/json" \
  -d '{"userAccount":"blue","userPassword":"password123"}'
```

登录成功响应结构：

```json
{
  "code": 0,
  "data": {
    "accessToken": "eyJ...",
    "tokenType": "Bearer",
    "expiresAt": "2026-11-25T13:30:00Z",
    "user": {
      "id": "123456789",
      "userAccount": "blue",
      "userRole": 1
    }
  },
  "message": "ok"
}
```

访问受保护接口：

```bash
curl "http://localhost:8121/api/user/get/login" \
  -H "Authorization: Bearer eyJ..."
```

退出登录：

```bash
curl -X POST "http://localhost:8121/api/user/logout" \
  -H "Authorization: Bearer eyJ..."
```

缺少 Token 时应返回 HTTP 401：

```json
{
  "code": 40100,
  "data": null,
  "message": "请提供 Bearer 登录凭证"
}
```

### 3.11 Quick Start 省略的生产项

为了保持当前阶段可学习，项目暂未完整实现：

- Refresh Token 与轮换策略。
- 登录失败次数限制和验证码。
- 多设备登录管理。
- 密钥轮换和 `kid`。
- Spring Security Filter Chain。
- 设备指纹和异常登录检测。
- 密钥托管服务或 KMS。

> 踩坑点：登录和受保护请求都依赖 Redis。MySQL 正常但 Redis 未启动时，密码可能验证成功，认证版本查询仍会失败。该行为属于“认证基础设施故障时默认拒绝”，比绕过 Redis 放行更安全。

## 4. 核心功能详解

### 4.1 RS256 签发与验证

**解决的问题**

防止客户端伪造或修改 userId、role、exp 等 Claims。

**工作机制**

RS256 使用 RSA 私钥签名、公钥验签：

- 私钥只应该存在于认证签发端。
- 公钥可以提供给网关或其他微服务。
- 拿到公钥只能验证 Token，不能签发新的合法 Token。

**真实业务用法**

单体阶段由当前后端同时持有私钥和公钥。未来拆分微服务后，认证服务保留私钥，网关和业务服务只配置公钥。

**关键配置**

```yaml
app:
  jwt:
    issuer: blue-oj
    audience: blue-oj-api
```

验证端必须固定允许 RS256，同时校验 `issuer` 和 `audience`。

**限制与踩坑**

- JWT 签名不等于加密。
- 私钥泄露意味着攻击者可以签发任意身份 Token。
- 公私钥不匹配会导致签发后无法验证。
- 使用临时开发密钥时，重启项目会让全部 Token 失效。

### 4.2 ThreadLocal 当前用户上下文

**解决的问题**

避免 Controller 和 Service 反复解析 Token，也避免每个方法都显式传递 userId。

**工作机制**

拦截器验证 Token 后调用 `UserContext.set(loginUser)`。同一个请求线程中的代码通过 `getRequired()` 读取。请求结束后执行 `remove()`。

**真实业务用法**

```java
Long loginUserId = UserContext.getRequired().userId();
```

后续判断题目编辑权限时：

```java
LoginUser loginUser = UserContext.getRequired();
boolean owner = question.getUserId().equals(loginUser.userId());
boolean admin = UserRole.ADMIN.getUserRole().equals(loginUser.userRole());
if (!owner && !admin) {
    throw new BusinessException(ErrorCode.NO_AUTH_ERROR);
}
```

**限制与踩坑**

- Servlet 容器会复用线程，必须 `remove()`。
- `@Async`、线程池和消息消费者不会自动继承当前 ThreadLocal。
- 不应使用 `InheritableThreadLocal` 盲目解决线程池传播问题。
- 定时任务没有用户请求，不应该调用 `getRequired()`。

### 4.3 Redis JWT 黑名单

**解决的问题**

纯 JWT 在过期前通常一直有效。用户点击退出登录后，如果什么都不记录，旧 Token 仍可继续访问接口。

**工作机制**

每个 JWT 都有唯一 `jti`。退出时保存：

```text
blue-oj:auth:blacklist:{jti} = 1
```

TTL 设置为 JWT 剩余有效期。Redis Key 到期后自动删除，不需要长期保存历史 Token。Redis 的过期机制可参考 [Redis EXPIRE 文档](https://redis.io/docs/latest/commands/expire/)。

**真实业务用法**

```java
Duration ttl = Duration.between(Instant.now(), expiresAt);
if (!ttl.isNegative() && !ttl.isZero()) {
    redisTemplate.opsForValue().set(key, "1", ttl);
}
```

**限制与踩坑**

- 黑名单只能撤销已知 `jti`。
- 如果 Redis 数据丢失，被退出的 Token 可能重新有效，直到自然过期。
- Redis 应配置合理持久化、权限和网络隔离。
- Access Token 越长寿，黑名单保留时间越长。

### 4.4 账号认证版本

**解决的问题**

修改密码、封禁账号、修改角色时，通常需要让该用户所有旧 Token 一次性失效。逐个查找所有 `jti` 成本高且容易遗漏。

**工作机制**

Redis 保存：

```text
blue-oj:auth:version:{userId} = 3
```

签发 JWT 时把版本写入 `ver`。每次请求比较 JWT 版本和 Redis 当前版本。

当发生以下操作时递增版本：

- 用户修改密码。
- 管理员重置密码。
- 管理员封禁或解封账号。
- 用户角色发生变化。
- 发现账号被盗，需要强制全部设备退出。

**关键代码**

```java
authVersionService.incrementVersion(userId);
```

**限制与踩坑**

- 仅仅实现 `incrementVersion()` 不够，所有敏感状态变更入口都必须调用它。
- 数据库更新成功但 Redis 版本递增失败时会产生一致性问题。
- 生产实现应考虑事务后事件、重试或补偿任务。

### 4.5 密码哈希与 JWT 的分工

**解决的问题**

数据库泄露时降低明文密码暴露风险，并防止登录阶段错误地“解密密码”。

**工作机制**

- 注册：`BCrypt.encode(rawPassword)`。
- 登录：`BCrypt.matches(rawPassword, encodedPassword)`。
- 登录成功后：签发 JWT。

JWT 不应该包含密码，也不能代替密码哈希。密码用于证明用户有权登录，JWT 用于证明登录验证已经成功。

**限制与踩坑**

- BCrypt 常见实现具有 72 字节输入限制。
- 密码长度的“字符数”不等于 UTF-8 字节数。
- DTO 的 `toString()` 应排除密码，防止日志泄露。
- 数据库 `userPassword` 建议使用 `VARCHAR(255)`。

## 5. 高阶配置与调优

### 5.1 默认方案与生产方案权衡

| 关注点 | 当前默认方案 | 生产调优方案 | 代价 |
|---|---|---|---|
| 密钥 | 非生产环境临时生成 | KMS、密钥文件挂载或密钥管理平台 | 运维复杂度增加 |
| Token 有效期 | 30 分钟 | 按风险调整为 10～30 分钟 | 越短越频繁登录或刷新 |
| 主动失效 | 黑名单 + 认证版本 | Redis 高可用、持久化、监控 | 增加 Redis 依赖 |
| 认证入口 | MVC Interceptor | Servlet Filter / Spring Security | 学习和配置成本提高 |
| 角色信息 | JWT 内保存 role | role + version，或实时权限缓存 | 增加缓存查询 |
| 密钥轮换 | 单密钥 | JWT Header 添加 `kid`，支持多公钥 | 验证逻辑更复杂 |

### 5.2 Token 有效期设计

当前访问令牌有效期为 30 分钟。不要把这个数值当成永久最佳实践。

调整依据：

- 后台管理接口风险高，应缩短有效期。
- 普通 OJ 做题请求需要兼顾使用体验。
- 已有 Refresh Token 时，Access Token 可以更短。
- 没有 Refresh Token 时，过短会导致频繁重新登录。

推荐通过压测和安全需求确定，而不是随意设置为 7 天或 30 天。

### 5.3 Redis 请求成本

当前每个受保护请求至少执行：

1. 查询 `jti` 是否在黑名单。
2. 查询用户当前认证版本。

这意味着认证本身会产生两次 Redis 访问。

可选优化：

- 使用 Redis Pipeline 合并网络往返。
- 将黑名单和版本检查封装为 Lua 脚本。
- 对认证版本做短时间本地缓存，但会延迟封禁生效。
- 缩短 JWT 有效期并取消黑名单，但退出不能立即生效。

不能为了性能在 Redis 超时后直接放行，否则认证基础设施故障会变成绕过认证。

### 5.4 密钥轮换

生产系统不应永久使用同一对 RSA 密钥。标准做法是在 JWT Header 中加入 `kid`：

```json
{
  "alg": "RS256",
  "typ": "JWT",
  "kid": "blue-oj-key-2026-01"
}
```

验证端根据 `kid` 选择公钥。轮换期间同时保留新旧公钥，等旧 Token 全部过期后再删除旧公钥。

### 5.5 微服务演进

单体阶段：

```text
Blue OJ 后端 = 签发 JWT + 验证 JWT + 业务接口
```

微服务阶段：

```text
认证服务持有私钥并签发 JWT
网关持有公钥并做第一层验证
业务服务持有公钥并做必要的二次验证
```

不要让所有业务服务持有私钥。私钥只属于签发方。

网关向下游转发 userId 时，也不能简单信任外部可提交的 `X-User-Id`。应清除外部同名 Header，再由可信网关写入，并使用内网隔离、服务间签名或 mTLS 防止绕过网关直连。

### 5.6 一致性设计

修改密码时可能出现：

```text
数据库密码更新成功
Redis authVersion 递增失败
旧 JWT 仍然有效
```

可选解决办法：

- 数据库事务提交后发布领域事件。
- 事件消费者递增认证版本。
- 失败时重试并记录告警。
- 在用户表中持久化 `authVersion`，Redis 只作为缓存。
- 对封禁、改密等高风险操作采用同步失败策略。

### 5.7 可观测性

建议记录：

- 登录成功和失败次数。
- 登录失败原因分类，但不要把具体原因返回客户端。
- JWT 验签失败、过期、黑名单命中、版本不一致次数。
- Redis 认证查询耗时和错误率。
- 用户被强制下线、修改密码、角色变更事件。

禁止记录：

- 原始密码。
- 完整 JWT。
- RSA 私钥。
- Redis 密码。

可以记录 `jti` 的摘要或截断值用于排查，但不能把完整访问令牌写入日志。

## 6. 常见坑点与 FAQ

### Q1：为什么不能直接把 userId 放到请求参数或 Header？

**症状：** 用户把 `userId=1` 改成 `userId=2` 后访问了其他用户的数据。

**原因：** 客户端提交的数据都是不可信输入。普通 Header 也可以被伪造。

**处理：** userId 必须来自验签成功的 JWT，再由拦截器写入 `UserContext`。

### Q2：JWT Payload 已经 Base64 编码，为什么还不能放密码？

**症状：** 在在线 JWT 解析工具中可以直接看到 Payload。

**原因：** Base64URL 是编码，不是加密。RS256 提供完整性和来源验证，不提供 Payload 保密。

**处理：** JWT 只放最小身份声明；敏感数据保存在服务端。

### Q3：为什么 JWT 已经验证成功，还要访问 Redis？

**原因：** JWT 签名只能证明 Token 未被篡改，不能说明它是否已退出、账号是否刚被封禁、密码是否刚被修改。

**处理：** 黑名单解决单个 Token 撤销，认证版本解决该用户全部旧 Token 撤销。

### Q4：退出登录为什么不直接删除前端 Token？

**症状：** 前端删除 Token 后，复制出来的旧 Token 仍然可以访问接口。

**原因：** 删除前端 Token 只影响当前客户端，服务端无法知道该 JWT 已退出。

**处理：** 退出接口将 `jti` 写入 Redis 黑名单，并设置到期时间。

### Q5：为什么 ThreadLocal 必须 remove？

**症状：** 极端情况下后一个请求可能读取到前一个请求残留的用户，或者长期运行后出现内存问题。

**原因：** Servlet 线程池会复用线程，ThreadLocal 值不会因为一次 HTTP 请求结束而自动清除。

**处理：** 在 `afterCompletion` 中无条件调用 `UserContext.remove()`，并在 `preHandle` 开始时防御性清理。

### Q6：为什么 `@Async` 中读取不到当前用户？

**症状：** Controller 中能读取 `UserContext`，异步方法中却得到 null。

**原因：** 异步任务运行在另一个线程，普通 ThreadLocal 不会跨线程传播。

**处理：** 在提交异步任务前显式提取必要的 userId，并作为参数传入。不要把完整请求上下文长期传入后台任务。

### Q7：为什么开发环境重启后 Token 全失效？

**原因：** 未配置密钥时，开发环境会在启动时生成临时 RSA 密钥。重启后公私钥发生变化。

**处理：** 本地需要稳定 Token 时配置固定的 `JWT_PRIVATE_KEY` 和 `JWT_PUBLIC_KEY`；生产环境必须配置。

### Q8：Redis 挂了，是否可以只验 JWT 然后继续放行？

**原因：** 这样会绕过黑名单和认证版本，已退出或已封禁账号可能恢复访问。

**处理：** 默认失败关闭，即认证基础设施异常时拒绝请求；再通过 Redis 高可用、超时、监控和容量规划提升可用性。

### Q9：JWT 和 ThreadLocal 哪一个保存登录状态？

**回答：** JWT 跨请求携带身份，ThreadLocal 只保存当前请求已经验证后的身份。ThreadLocal 不是登录凭证，也不能跨请求保存登录状态。

### Q10：JWT 是否就是完全无状态？

**回答：** 纯 JWT 可以无状态，但当前项目为了支持退出、封禁和改密立即失效，引入了 Redis，因此属于 **JWT + 服务端撤销状态的混合方案**。

### Q11：Interceptor 和 Spring Security 有什么区别？

**回答：** Interceptor 属于 Spring MVC Handler 层，简单直观，适合当前教学和单体阶段。Spring Security 基于更完整的安全过滤器链，能够统一处理认证、授权、CSRF、异常入口、方法权限等，更适合生产安全体系。

### Q12：角色放在 JWT 中会不会过期？

**回答：** 会。角色修改后旧 JWT 仍带旧角色。当前方案通过递增 `authVersion` 使旧 JWT 整体失效，重新登录后取得新角色。

### 版本兼容注意事项

- 当前项目基于 Java 17，不使用更高版本 JDK 才提供的 API。
- Nimbus JOSE JWT 固定为 10.10，升级时需要重新执行签发、验签和篡改测试。
- Spring Boot 或 Spring Framework 大版本升级后，应检查 `HandlerInterceptor`、异常解析和配置属性绑定行为。
- 如果迁移到 Spring Security，不应同时保留两套互相独立的认证逻辑。

### 故障排查顺序

遇到“登录成功但访问接口仍然 401”时，按以下顺序排查：

1. 检查前端是否发送 `Authorization: Bearer <token>`。
2. 检查 Bearer 后是否多了引号、换行或错误前缀。
3. 查看后端日志属于解析失败、签名失败、过期、黑名单还是版本不一致。
4. 检查 `issuer` 和 `audience` 是否与签发端一致。
5. 检查当前实例使用的 RSA 公钥是否与签发私钥配对。
6. 检查多实例是否使用相同固定密钥，而不是各自生成临时密钥。
7. 检查 Redis 是否可访问，黑名单和认证版本 Key 是否正确。
8. 检查服务器时间是否同步，避免 `iat`、`exp` 判断异常。
9. 检查请求路径是否错误地加入或漏出拦截器白名单。
10. 最后使用测试用例验证 JWT 签发、篡改拒绝和 HTTP 401 行为。

> 踩坑点：白名单是认证系统的重要攻击面。新增公开接口时必须经过评审，不能为了临时调试把大范围路径排除，例如直接排除 `/user/**`。

## 7. 思维导图总结

```mermaid
mindmap
  root((Blue OJ JWT认证))
    定位
      JWT证明身份
      Redis控制失效
      拦截器统一认证
      ThreadLocal保存请求上下文
    内核
      BCrypt校验密码
      RS256私钥签发
      RS256公钥验签
      校验issuer和audience
      校验过期时间
    请求链路
      Bearer请求头
      LoginInterceptor
      黑名单检查
      认证版本检查
      UserContext
      请求结束清理
    核心功能
      登录签发
      当前用户
      退出黑名单
      强制全部下线
      角色鉴权基础
    调优
      Token有效期
      Redis高可用
      密钥轮换
      kid多密钥
      Filter或SpringSecurity
    坑点
      Payload不加密
      客户端userId不可信
      ThreadLocal泄漏
      异步线程不传播
      Redis故障
      临时密钥重启失效
```

- **JWT、Redis、拦截器和 ThreadLocal 是四层不同职责，任何一个都不能简单替代其他三个。**
- **服务端必须固定允许的 JWT 算法，并验证签名、issuer、audience、过期时间和必要 Claims。**
- **客户端提交的 userId 永远不可信，业务身份只能来自验签成功后的请求上下文。**
- **ThreadLocal 的价值是请求内共享，安全底线是只写入已认证数据，并在请求结束后清理。**
- **当前方案是适合单体教学阶段的 JWT 混合认证；生产化时应继续补充 Spring Security、密钥轮换、登录限流、Refresh Token 和可观测性。**
