# 怎么把这个项目传到自己 GitHub

包里已经包含完整的源码和 git 提交历史（`.git` 目录）。两条路，选一条就行。

## 路线 A：新电脑装了 Git（推荐，3 条命令）

1. 打开 <https://github.com/new>，仓库名填 `shortlink`，**不要勾选** Add a README / .gitignore / license，点 Create。
2. 解压后进入 `shortlink` 目录，执行：

```bash
git remote set-url origin https://github.com/tuneful-echo/shortlink.git
git branch -M main
git push -u origin main
```

首次 push 会弹登录窗口，选 "Sign in with your browser"，用 `tuneful-echo` 登录即可。

> 如果提示 remote 不存在，先执行 `git remote add origin https://github.com/tuneful-echo/shortlink.git`。

## 路线 B：什么都不装，用网页上传

1. 解压后，**删掉 `.git` 文件夹和 `target` 文件夹**（拖拽上传时隐藏文件夹容易出问题）。
2. 打开 <https://github.com/new>，仓库名填 `shortlink`，不要初始化任何文件，点 Create。
3. 在新仓库页面点 **uploading an existing file**，把解压出来的**所有文件和文件夹**拖进去，点 Commit changes。

## 传完之后：本地跑起来

需要 JDK 11+ 和 Maven 3.6+，**不需要 MySQL / Redis**：

```bash
mvn spring-boot:run
```

然后访问 <http://localhost:8080/api/health>，看到 `"status":"UP"` 就成功了。

```bash
# 创建一条短链
curl -X POST http://localhost:8080/api/shorten \
  -H "Content-Type: application/json" \
  -d '{"url":"https://github.com/tuneful-echo/seckill"}'

# 用返回的 code 跳转（-i 看 302 响应头）
curl -i http://localhost:8080/{code}
```

## 传完之后建议做两件事

1. 仓库右上角 About 里填描述：`SpringBoot + H2 高性能短链服务：号段发号器、手写布隆过滤器、HyperLogLog UV 估算、滑动窗口限流，无需 MySQL/Redis 一键启动`
2. 加 Topics：`spring-boot` `java` `redis` `bloom-filter` `hyperloglog` `rate-limiter` `short-url`
