# AircraftWar2026 Android 版

由 Windows Java Swing 版《飞机大战》迁移而来的 Android 游戏，已完成实验二至实验五：

- 三档难度、Boss、道具、主动防御、爆炸弹链；
- SurfaceView + 子线程游戏循环、触屏拖动；
- MediaPlayer + SoundPool 音频，音乐开关；
- SQLite 本地排行榜；
- **实验五：Socket 双人联机对战 + HTTP 云排行榜**。

## 环境

- Android Studio，Android SDK 36.1，Build-Tools 36.1.0
- JDK 21（Gradle Wrapper 9.3.1 / AGP 9.1.0）
- Android 11（API 30）及以上

## 运行

Android 端：

```powershell
.\gradlew.bat :app:assembleDebug
```

或 Android Studio 打开根目录，选择设备后 Run。

联机 / 云排行榜需要先启动独立服务端：

```text
server\run-server.bat
```

服务端端口：`8888`（对战）、`8080`（云排行榜）。

若 8080 被其他软件占用（如 NI Application Web Server），换端口启动：
`server\run-server.bat 8888 8081`，并在 App 云排行榜页填 `8081`。详见 [server/README.md](server/README.md)。

客户端地址：

- 模拟器：`10.0.2.2`
- 真机：PC 的局域网 IPv4（`ipconfig` 查看），防火墙放行 8888/8080

## 操作

1. 主菜单选择难度开始单机游戏；游戏结束可保存成绩、查看本地排行榜。
2. 主菜单 → **联机对战**：两台设备填同一服务端地址，点“连接并等待对手”；
   配对后实时看到双方分数，双方阵亡后弹出最终结算。
3. 主菜单 → **云排行榜**：上传本机最高分，刷新查看全服榜单。

详细设计见 [实验五实现说明.md](实验五实现说明.md) 和 [server/README.md](server/README.md)。

## 目录

- `app/src/main/java/com/example/aircraft_android/`：Activity 页面
- `app/src/main/java/edu/hitsz/application/`：游戏循环、绘制、难度
- `app/src/main/java/edu/hitsz/net/`：Socket 客户端
- `app/src/main/java/edu/hitsz/rank/`：SQLite 排行榜
- `app/src/main/java/edu/hitsz/music/`：音频
- `server/`：独立 Java 服务端
