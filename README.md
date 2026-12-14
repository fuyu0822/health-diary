# 身体小记 Health Diary

<p align="center">
  <img src="docs/icon-512-rounded.png" width="112" alt="身体小记">
</p>

一个安卓 App：用小米账号读小米手环的云端数据（睡眠、步数、心率、血氧、压力），每天早八点自动生成一份 AI 健康简报，还能和 AI 聊天问「我刚刚身体怎么样」。

主要给不大会用手机的长辈用，所以交互要简单、字要大。

---

## 一、技术栈

- **纯 Java + Android 原生 framework**；界面用 AndroidX + Material Components（没有 Kotlin、没有 Retrofit）
- `compileSdk 32`，`minSdk 26`，`targetSdk 32`
- Gradle 7.6 + Android Gradle Plugin 7.1.2
- JDK 17
- 数据来源：小米健康云 `hlth.io.mi.com`，RC4 + SHA1 签名是手写的（见 `core/MiApiCore.java`）

---

## 二、怎么编译

```bash
# 需要 JDK 17、Android SDK（platform 32、build-tools 32）
export JAVA_HOME=/path/to/jdk17
export ANDROID_HOME=/path/to/android-sdk

./gradlew assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk
```

没有 `gradlew` 的话，直接用装好的 Gradle：

```bash
gradle assembleDebug
```

### local.properties（必须自己建，不进版本库）

```properties
sdk.dir=C\:\\Android\\sdk
# AI 接口（任何 OpenAI 兼容 /v1/chat/completions 都可以）
aiKey=sk-你的key
aiEndpoint=https://api.dzzi.ai/v1/chat/completions
aiModel=[按次]gemini-3.8-flash
```

**没有 `aiKey` 也能编译**，只是 AI 简报和聊天会调用失败。

---

## 三、目录结构

```
health-app/
├── settings.gradle
├── build.gradle
├── gradle.properties
├── local.properties          ← 私有，含密钥，别提交
├── LICENSE
├── README.md
├── docs/                     ← 图标、截图
├── app/
│   ├── build.gradle
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── java/com/luoluo/health/
│       │   ├── SplashActivity.java      开屏
│       │   ├── SplashView.java          开屏那段动画（点 → 拉成线 → 收成点）
│       │   ├── WelcomeActivity.java     第一次打开时的引导
│       │   ├── MainActivity.java        底部三个页签的壳
│       │   ├── HomeFragment.java        首页：五张数据卡 + AI 简报
│       │   ├── ChatFragment.java        和 AI 对话
│       │   ├── SettingsFragment.java    身高体重年龄、主题、字号
│       │   ├── DietFragment.java        饮食记录
│       │   ├── BpActivity.java          血压记录
│       │   ├── WeightActivity.java      体重记录
│       │   ├── AiConfigActivity.java    AI 接口的 key 和模型
│       │   ├── LoginActivity.java       WebView 登录小米，抓登录态
│       │   ├── DailyReceiver.java       每天 08:00 的闹钟 → 拉昨天数据 → 发通知
│       │   ├── HealthRepo.java          取数、算汇总
│       │   ├── BaseActivity.java        主题和字号的共用逻辑
│       │   ├── Appearance.java          配色方案、字号档位
│       │   ├── BarChartView.java        柱状图
│       │   ├── LineChartView.java       折线图
│       │   └── Store.java               登录态和资料存 SharedPreferences
│       └── res/                         颜色、图标、背景
├── core/                     ← 纯 Java 数据层，UI 不许改这里
│   ├── MiApiCore.java        登录 + RC4 签名 + 拉数据
│   ├── AiClient.java         OpenAI 兼容的对话客户端
│   ├── MiniJson.java         极简 JSON 解析（无依赖）
│   └── TestMain.java         命令行验证工具
└── web/                      ← 网页版（iPhone 添加到主屏幕用）
    ├── public/               静态前端（PWA）
    ├── src/                  Cloudflare Worker
    ├── package.json
    └── wrangler.toml
```

`core/` 是通过 `app/build.gradle` 里的 `sourceSets { main { java.srcDirs = ['src/main/java', '../core'] } }` 编进 App 的。

---

## 四、数据层接口（这部分不要改，UI 只调用）

### MiApiCore

```java
// 建对象：userId 和 passToken 来自登录
MiApiCore api = new MiApiCore(userId, passToken);

// 登录：换取 ssecurity + 业务 cookie。每次冷启动调一次即可
api.login();

// 登录态好了没
boolean ok = api.isReady();

// 拉某类数据，按日期范围（北京时间），自动翻页
List<Map<String, Object>> items = api.fetchKey("sleep", "2026-12-01", "2026-12-14");

// 导出/恢复登录态（App 存 SharedPreferences 用）
Map<String, Object> session = api.exportSession();
MiApiCore api2 = MiApiCore.fromSession(session);
```

**支持的数据 key**（就是 `fetchKey` 的第一个参数）：

| key | 内容 |
|---|---|
| `steps` | 步数、距离、卡路里 |
| `sleep` | 睡眠会话、分期、评分 |
| `heart_rate` | 心率采样（静息、实时） |
| `resting_heart_rate` | 静息心率 |
| `spo2` | 血氧 |
| `stress` | 压力分 |
| `weight` | 体重、体脂、肌肉量（需要体脂秤） |
| `calories` | 卡路里 |
| `abnormal_heart_beat` | 异常心搏事件 |

### 每条数据的结构

`fetchKey` 返回的是小米原始结构，统一长这样：

```json
{
  "time": 1795569600,        // 采集时间戳（秒）
  "zone_offset": 28800,      // 时区偏移（秒），28800 = UTC+8
  "value": "{...}"           // 真正的内容，是 JSON 字符串，要再解析一次
}
```

`value` 里的字段：

```text
steps       → {"steps": 1234, "distance": 860.5(米), "calories": 42}
sleep       → {"bedtime": ts, "wake_up_time": ts, "duration": 480(分钟),
               "score": 78, "items": [{"state": 1-5, "start_time": ts, "end_time": ts}]}
               state: 1=深睡 2/3=浅睡 4=清醒 5=REM
heart_rate  → {"bpm": 72, "type": 0}        // type 0=被动采样 1=主动测量
spo2        → {"spo2": 98}
stress      → {"stress": 37}
weight      → {"weight": 65.2, "bmi": 22.1, "body_fat_rate": 18.5, ...}
```

### AiClient

```java
// 初始化（MainActivity.onCreate 里已经做了）
AiClient.KEY = BuildConfig.AI_KEY;
AiClient.ENDPOINT = BuildConfig.AI_ENDPOINT;
AiClient.MODEL = BuildConfig.AI_MODEL;

// 单轮或多轮对话
List<Map<String, String>> msgs = AiClient.msgs(
    AiClient.sys("系统提示词"),
    AiClient.user("用户说的话")
);
String answer = AiClient.chat(msgs, 700);   // 第二个参数是 max_tokens
```

### MiniJson

```java
Map<String, Object> obj = MiniJson.parseObject(text);
Object v = MiniJson.parse(text);
String s = MiniJson.stringify(obj);
```

---

## 五、现在的界面（要被你重做掉）

1. **首页 MainActivity**：标题「身体小记」+ 日期 + 五张卡片（昨晚睡了 / 今天走了 / 心率 / 血氧 / 压力）+ 一块 AI 简报 + 两个按钮（问 AI、设置）
2. **聊天 ChatActivity**：气泡列表 + 输入框，支持多轮
3. **设置 SettingsActivity**：身高、体重、年龄、目标步数
4. **登录 LoginActivity**：WebView 打开 account.xiaomi.com，登录完自动抓 `passToken` 和 `userId`

所有 UI 都是代码里 `new LinearLayout(...)` 硬写的，没有 xml 布局，随便推翻重做。

---

## 六、给新 UI 的要求

- **给老人用**：字大（正文至少 17sp，关键数字 30sp 以上）、点击区域大、一屏看完不用滑
- **保留全部功能**：登录、五类数据、AI 简报、对话、设置、每天八点通知
- 视觉干净：白底、卡片、圆角、一种主色就够，别堆渐变
- 数据为空时要说得让人安心：「这两天的数据还没传上来」，不要显示 `null` 或 `--`
- 不要引入重型依赖；如果非要用 AndroidX 或 Material，可以，但请说明为什么

**改 UI 时只动 `app/src/main/java/com/luoluo/health/` 下的文件，不要动 `core/`。**

---

## 七、已知限制

- 小米账号必须在 App 里登录一次（网页登录 + 短信验证码），之后登录态本地保存，长期有效
- 安卓会杀后台，第一次用要点「让后台别杀它」，把 App 加进电池优化白名单
- 手环不戴就没数据，这是正常的
- 小米接口是逆向的，随时可能变；变了只需要改 `core/MiApiCore.java`

---

## 八、免责声明

这个 App 不是医疗器械，也不做诊断。

- 展示的数据全部来自小米健康云，是手环自己采的，仅供参考。App 只负责把它们取出来、整理一下、转成人话。
- AI 给出的简报和建议是模型生成的，可能不准，也可能漏。身体不舒服、数值明显异常，请直接去医院，不要拿这个当依据。
- 步数、睡眠、心率这些都有误差。手环戴松了、没戴、在充电，都会缺数据，缺数据不代表身体有问题。
- 小米的接口是逆向来的，随时可能失效。失效时 App 会提示「没连上」，那不是你的账号出了问题。

登录态只存在你自己的手机里，账号密码不会上传到任何服务器。

---

## 九、开源注意

- `local.properties` 里有 `sdk.dir` 和 `aiKey`，**绝对不要提交**
- 代码里不能出现任何真实账号、token、密钥
- 登录态只存在手机本地 SharedPreferences，不上传任何服务器

---

## 十、网页版（iPhone 添加到主屏幕当 App 用）

已经做好，放在 `web/` 目录：静态前端（PWA）+ Cloudflare Worker 代理，一体部署在同一个域名下。

> GitHub Pages 只能托管静态文件，浏览器直接请求 `hlth.io.mi.com` 会被 CORS 挡住，所以纯静态网页用不了，必须带一个代理。

### 为什么必须有代理

浏览器不能直接连小米（跨域，而且请求要 RC4 + SHA1 签名），也不能直接连 AI 接口。所以由 Worker 负责：

| 接口 | 作用 |
|---|---|
| `POST /api/login` | 小米账号密码登录；小米要验证码时把图返回给前端，人工填 |
| `POST /api/refresh` | 登录态过期时，用 passToken 换一份新的 |
| `POST /api/data` | 取手环数据，RC4 加解密和签名都在 Worker 里 |
| `POST /api/ai` | 转发 AI 对话 |
| `POST /api/models` | 拉 AI 模型列表 |

### 部署到 Cloudflare Workers

```bash
cd web
npm install          # 装 wrangler
npx wrangler login   # 登录 Cloudflare 账号
npx wrangler deploy  # 部署
```

**别用 `xxx.workers.dev` 那个默认域名。** 它在国内 DNS 会被污染，解析出来是假地址，手机上根本打不开。把自己的域名绑上去才行，`wrangler.toml` 里已经写好了：

```toml
[[routes]]
pattern = "health.你的域名.com"
custom_domain = true
```

域名只要托管在同一个 Cloudflare 账号下，`wrangler deploy` 会自动配好 DNS 和证书。部署完终端会打印 `https://health.你的域名.com`。

没有命令行、想用网页的话也可以：Cloudflare 后台 → Workers → 选中那个 Worker → Settings → Domains & Routes → Add Custom Domain。

然后用 Safari 打开那个网址 → 点底部的分享按钮 → 「添加到主屏幕」，桌面就多一个图标，用起来和安卓版一样。

本地调试：

```bash
cd web
npx wrangler dev     # 打开 http://localhost:8787
```

### 几点注意

- 登录态、AI 密钥、饮食、体重、血压都存在手机浏览器的 localStorage 里，不上传到服务器。
- 小米账号开了二次验证的话，网页登录会被挡，先在手机上的小米 App 里登录一次再试。
- 前端和 Worker 分开部署时，在 `wrangler.toml` 里把 `ALLOWED_ORIGIN` 填成前端的域名。
- 免费额度一个人用绰绰有余。

---

## 十一、协议

MIT，见 `LICENSE`。

用到了小米健康云的逆向接口，这个项目跟小米没有任何关系，也没有得到小米的授权。自己用没问题，别拿去商用，更别拿它去动别人的账号。
