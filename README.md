# ShortLink · 高性能短链服务

一个可以直接 `git clone` 后一条命令跑起来的短链服务。**不依赖 MySQL、Redis、Docker**，却把短链服务里最值得讲的几个设计点都做了真实实现。

> 与其说是"短链"，不如说是一个 **高并发读场景的缓存与查询优化练习场**：缓存穿透怎么挡、发号器怎么不打爆数据库、限流怎么做才准确、UV 怎么用 16KB 内存估算上亿。

## 技术栈

| 层次 | 选型 | 说明 |
| --- | --- | --- |
| 框架 | Spring Boot 2.7.18 / JDK 11 | 内嵌 Tomcat，单 jar 启动 |
| 存储 | H2（内存模式）+ Spring JDBC | 免安装，`schema.sql` 自动建表 |
| 缓存 | Caffeine | 进程内 LRU，带 TTL |
| 算法 | 手写布隆过滤器 / HyperLogLog / 滑动窗口 | 无第三方依赖，代码即讲解 |
| 测试 | JUnit 5 + MockMvc | 27 个用例，含端到端 |

## 请求链路

```
                     ┌──────────────────────────────────────────────┐
   GET /{code}  ───► │  限流拦截器（滑动窗口，按 IP）                 │
                     └───────────────┬──────────────────────────────┘
                                     ▼
                     ┌──────────────────────────────────────────────┐
                     │ 1. 参数校验（Base62 字符集 / 长度）            │
                     │ 2. 本地缓存命中？ ── 命中 ──► 302 跳转          │
                     │ 3. 空值缓存命中？ ── 命中 ──► 404（挡重复穿透） │
                     │ 4. 布隆过滤器 ── 判"不存在" ──► 404（不查库）   │
                     │ 5. 查 H2 ── 未命中 ──► 写空值缓存 + 404       │
                     │            └ 命中 ──► 回填缓存 + 302 跳转      │
                     └──────────────────────────────────────────────┘

   POST /api/shorten ─► 校验 URL ─► 号段发号 ─► 可逆混淆 ─► Base62
                                  └► 落库（唯一索引兜底，冲突重试 3 次）
                                  └► 写布隆过滤器 + 写缓存
```

## 六个设计点

### 1. 号段发号器，而不是数据库自增

`SegmentIdGenerator` 一次从 `id_segment` 表领 1000 个号缓存在内存，本地 `AtomicLong` 分发，用完再领。

- 数据库压力被摊薄 1000 倍：发 10 万个短链只碰 100 次库。
- 多实例部署时各领不同号段，天然不冲突，代价是号段间有空洞（短链业务完全可接受）。
- 对比方案：UUID（太长、无序、索引不友好）、雪花算法（依赖时钟回拨处理）。**号段是"简单 + 够用"的最优解。**

### 2. 手写布隆过滤器挡缓存穿透

如果不用布隆过滤器，攻击者拿随机短码刷接口，每次都会穿透缓存打到数据库。

`BloomFilter` 由期望元素数 n 和误判率 p 反推位图大小 m 与哈希次数 k：

```
m = -n * ln(p) / (ln2)^2      k = (m/n) * ln2
```

100 万条、1% 误判率 ≈ 1.2 MB 内存、7 次哈希。

两个实现细节：
- 用 `AtomicLongArray` 而不是 `BitSet`，因为并发 `set` 会丢位；**丢位会造成假阴性（真实存在的短码被判不存在），比误判严重得多**。
- 重启后必须预热（把数据库现有短码灌回去），否则所有存量短链直接 404。这个坑写在 `ShortLinkService#warmUpBloomFilter` 里。

### 3. 空值缓存兜第二层

布隆过滤器有 1% 误判，会放过少量不存在的短码。对这些漏网的，把"不存在"缓存 60 秒，避免同一恶意短码反复查库。TTL 比正常缓存短，因为一旦这条短码被创建，要尽快失效。

### 4. 短码可逆混淆，防止顺序遍历

自增 ID 直接 Base62 会得到 `000001`、`000002`……，规律肉眼可见。

`CodeScrambler` 在模 `62^6` 空间做仿射变换 `f(x) = (a*x + b) mod N`，`a` 取大质数且与 N 互质，保证是双射（不重不漏）且可逆。效果：

```
id = 1 → 00aJNs
id = 2 → 00eVWx
id = 3 → 00ihg2
```

> 注意这是"防遍历"不是"防猜测"。支付类、隐私类短链应该用不可逆的 128 bit 随机 token。

### 5. 手写 HyperLogLog 做 UV

UV 如果用 `Set<IP>` 精确统计，一个热门链接几百万独立 IP 就会吃掉几百 MB。

HLL 把 64 位哈希切成"桶下标 + 前导零计数"，16384 个桶只占 16 KB，估算上亿基数误差约 0.8%。代码在 `HyperLogLog.java`，包含小基数线性计数修正（否则元素很少时会严重高估）。

### 6. 滑动窗口限流

固定窗口在边界会被打爆（前一秒末尾 100 次 + 后一秒开头 100 次 = 2 秒 200 次）。`SlidingWindowLimiter` 把 1 秒切成 10 个 100ms 小格，统计"当前格 + 前 9 格"。

实测：配置 100 QPS，同一 IP 并发 400 次请求，**恰好 100 次通过、300 次返回 429**。

## 压测数据

环境：Ubuntu 22.04 云主机，**2 vCPU / 3.9 GB 内存**，JDK 11，单实例。压测客户端与服务端同机（会互相抢 CPU，真实部署会更好）。

| 场景 | 并发 | 总请求 | QPS | P50 | P95 | P99 | 失败 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| 跳转（走缓存） | 50 | 10,000 | **3,582** | 10.3 ms | 32.9 ms | 71.0 ms | 0 |
| 跳转（走缓存） | 100 | 20,000 | **3,878** | 18.6 ms | 52.4 ms | 75.4 ms | 0 |
| 创建短链（发号+落库） | 20 | 2,000 | **2,021** | 7.9 ms | 21.3 ms | 32.9 ms | 0 |
| 限流验证（100 QPS 配置） | 40 | 400 | — | — | — | — | 100 通过 / 300 × 429 |

复现方式见下方「压测」。

## 快速开始

要求：JDK 11+、Maven 3.6+。**不需要安装 MySQL / Redis**。

```bash
git clone https://github.com/tuneful-echo/shortlink.git
cd shortlink
mvn spring-boot:run
```

启动后访问 <http://localhost:8080/api/health>，看到 `"status":"UP"` 即成功。

H2 控制台：<http://localhost:8080/h2-console>，JDBC URL `jdbc:h2:mem:shortlink`，用户名 `sa`，密码空。

### 换成本地文件库 / MySQL

改 `application.yml` 的 `spring.datasource.url` 即可，`schema.sql` 语法对 MySQL 兼容（`TINYINT`、`BIGINT` 通用）。把 `code-obfuscation: false` 可以关掉混淆。

## API

### 创建短链

```bash
curl -X POST http://localhost:8080/api/shorten \
  -H "Content-Type: application/json" \
  -d '{"url":"https://github.com/tuneful-echo/seckill","expireDays":30}'
```

```json
{"code":0,"msg":"ok","data":{"code":"00aJNs","shortUrl":"http://localhost:8080/00aJNs",
 "url":"https://github.com/tuneful-echo/seckill","expireAt":1798274599480}}
```

参数：`url` 必填（只接受 http/https）；`code` 可选（4~16 位 Base62，不能与系统保留字冲突）；`expireDays` 可选（0 或空为永久）。

### 跳转

```bash
curl -i http://localhost:8080/00aJNs
# HTTP/1.1 302
# Location: https://github.com/tuneful-echo/seckill
# Cache-Control: no-store, no-cache, must-revalidate
```

默认 302 而非 301：301 会被浏览器长期缓存，之后既统计不到访问量，链接失效也收不回来。加 `?permanent=true` 返回 301。

### 其他

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/info/{code}` | 元信息（不跳转，方便调试） |
| GET | `/api/stats/{code}` | PV / UV |
| DELETE | `/api/link/{code}` | 软删除 |
| GET | `/api/health` | 健康检查与运行指标 |

错误码：`40000` 参数非法，`40400` 不存在/已失效，`40900` 短码冲突，`42900` 限流，`50000` 内部错误。

## 压测

```bash
# 1) 造 2000 条数据
python3 scripts/bench.py seed --base-url http://localhost:8080 --count 2000

# 2) 压跳转（服务端要先把限流调大，否则 429 会污染结果）
java -jar target/shortlink.jar --shortlink.limit-qps=1000000
python3 scripts/bench.py redirect --base-url http://localhost:8080 --threads 100 --requests 200

# 3) 压创建
python3 scripts/bench.py create --base-url http://localhost:8080 --threads 20 --requests 100
```

## 测试

```bash
mvn test
```

27 个用例，覆盖：

- Base62 编解码往返、定长补齐、非法字符
- 布隆过滤器无假阴性、误判率接近配置值
- HyperLogLog 小/大基数误差、重复值不膨胀
- 短码混淆双射性与可逆性
- 滑动窗口限流、窗口滑过后恢复
- 端到端：创建 → 302 → 统计 → 删除、自定义短码冲突 409、非法 URL 400、未知短码 404

## 目录结构

```
src/main/java/com/example/shortlink/
├── bloom/BloomFilter.java          布隆过滤器（AtomicLongArray 位图）
├── codec/Base62Codec.java          Base62 编解码
├── codec/CodeScrambler.java        可逆混淆，防顺序遍历
├── common/                       统一响应、异常、哈希工具
├── config/                        参数、限流拦截器注册
├── controller/ShortLinkController  REST 接口
├── counter/HyperLogLog.java        UV 估算
├── counter/LinkStats.java          PV/UV 聚合
├── entity/  repo/  dto/            数据层
├── id/SegmentIdGenerator.java      号段发号器
├── limiter/                       滑动窗口限流
└── service/ShortLinkService.java   核心读写链路
```

## 已知局限（面试时值得主动说）

1. **统计在进程内存里**，重启丢失。生产应落 Redis（`INCR` + `PFADD`）或定时刷库。
2. **缓存是单机 Caffeine**，多实例之间不一致。生产应换成 Redis 作为共享 L1，本地 Caffeine 做 L2（两级缓存）。
3. **号段用 `UPDATE ... SELECT` 非原子**，高并发多实例需要加分布式锁或用 `SELECT ... FOR UPDATE`。
4. **H2 内存库无法横向扩展**，只适合演示。真实分库分表要按短码范围或哈希路由。
5. **`X-Forwarded-For` 可伪造**，限流要只信任自己网关写入的那一段。

---

## 面试时怎么讲这个项目

先用一句话概括：**"一个不依赖外部中间件就能跑的高并发读服务，核心是把缓存穿透、发号器、限流、UV 统计这四件事都做了真实实现并压测过。"**

然后按"问题 → 方案 → 代价"讲任意一个点，例如：

> 短链是典型的读多写少。读路径上最容易被打穿的是随机不存在的短码。我用了两道挡板：布隆过滤器判"一定不存在"直接返回，空值缓存兜住布隆 1% 的误判。代价是布隆过滤器不能删除元素，所以链接失效后过滤器的位还在，最终还是要靠数据库状态兜底——这个取舍我想清楚了才这么做的。

最后一定要主动说局限（见上一节），面试官会认为你想过生产落地，而不是只写了个 demo。
