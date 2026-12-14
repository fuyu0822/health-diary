# 给 minimax 的任务说明（可直接复制）

## 背景

这是一个安卓 App 的工程，叫「身体小记」。功能已经全部做完了：用小米账号读小米手环云端数据（睡眠、步数、心率、血氧、压力），每天早八点生成 AI 健康简报，还能和 AI 对话问身体状况。

数据层（`core/` 目录）写好并验证过，**不要改**。

我要你做的是：把 `app/src/main/java/com/luoluo/health/` 里的界面全部重做，做成好看、正式、能拿去 GitHub 展示的样子。

---

## 先看这些文件

1. `README.md` —— 完整说明：技术栈、编译方法、数据层接口、数据结构
2. `app/src/main/java/com/luoluo/health/MainActivity.java` —— 现在的首页
3. `app/src/main/java/com/luoluo/health/ChatActivity.java` —— 对话页
4. `app/src/main/java/com/luoluo/health/SettingsActivity.java` —— 设置页
5. `core/MiApiCore.java` —— 数据层（只看，不改）

---

## 硬性约束

- 保持纯 Java，不要换 Kotlin
- **不要动 `core/` 目录下任何文件**（MiApiCore / AiClient / MiniJson / TestMain）
- 不要改 `app/build.gradle` 里 `sourceSets` 那段
- `local.properties` 里有密钥，不要碰，也不要把它提交到任何地方
- 不要引入需要联网下载大依赖的库；最多用 AndroidX + Material Components
- 必须能 `gradle assembleDebug` 编译通过，产出 APK

---

## 功能清单（一个不能丢）

1. **首次启动**：没登录时显示「登录小米账号」按钮，点了进 WebView 登录页
2. **首页**：
   - 日期
   - 昨晚睡眠（时长 + 分数）
   - 今天步数（步数 + 公里）
   - 心率（平均 / 最高 / 最近一次）
   - 血氧
   - 压力
   - AI 写的当日简报（一段话）
   - 两个入口：「问 AI」「设置」
3. **对话页**：气泡列表 + 输入框 + 发送，多轮上下文
4. **设置页**：身高、体重、年龄、目标步数（存起来给 AI 用）
5. **每天 08:00 通知**：`DailyReceiver` 已经实现，别弄丢了

---

## 设计要求

- 主要使用者是中老年人，**字要大**：正文 17sp 起，数字 30sp 起
- 一屏看完，尽量不滑动
- 白底、卡片、圆角、一种主色，别堆渐变和花哨动画
- 数据还没同步上来时，说人话（「这两天的数据还没传上来」），不要显示 `null` 或 `--`
- 聊天页的气泡要能看清谁说的（AI 在左、用户在右）

---

## 参考风格（不强制）

- 类似 Apple 健康 App 的卡片布局
- 每张卡：左边一个小图标，上面一行小字标签，下面一个大数字
- 睡眠可以加一条横向的深睡/浅睡/清醒比例条

---

## 交付

1. 改好的完整工程
2. 能编译的 APK（`app/build/outputs/apk/debug/app-debug.apk`）
3. 一段说明：你改了哪些文件、加了什么依赖、为什么

---

## 如果卡住

先看 `README.md` 第四节「数据层接口」，所有能用的方法都在那儿。数据层返回的是小米原始结构，`value` 字段是 JSON 字符串，需要再解析一次，`README.md` 里写了每个字段的含义。
