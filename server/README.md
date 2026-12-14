# AircraftWar Lab 5 Server

独立 Java 服务端，无第三方依赖：

- TCP `8888`：双人联机对战（配对、实时同步得分、双方阵亡结算）
- HTTP `8080`：云排行榜（`GET/POST /api/ranks`）

## 运行

在 Windows 下双击 `run-server.bat`，或：

```bat
javac -encoding UTF-8 --add-modules jdk.httpserver -d out src\aircraftserver\*.java
java --add-modules jdk.httpserver -cp out aircraftserver.AircraftServer
```

需要 JDK 11 或以上。服务端会打印本机局域网 IP，方便真机填写。

注意上面两条命令要在 `server\` 目录下执行；在仓库根目录执行会报 `无效文件名: src\aircraftserver\*.java`。

## 端口被占用

默认端口是 `8888`（对战）和 `8080`（云排行榜）。`8080` 常被其他软件占用，
例如 National Instruments 的 **NI Application Web Server**（服务名 `NIApplicationWebServer`）
就会开机占用 8080，此时启动会报 `java.net.BindException: Address already in use: bind`。

换端口即可，脚本支持两个可选参数 `[对战端口] [云排行榜端口]`：

```bat
run-server.bat 8888 8081
```

然后在 App 的**云排行榜**页面把端口改成 `8081`（对战端口不用改）。
不要直接杀掉占用 8080 的系统服务，改端口更安全。

查询占用者：

```bat
netstat -ano | findstr :8080
```

## 客户端地址

- Android 模拟器：`10.0.2.2`
- 真机：PC 的局域网 IPv4，例如 `192.168.1.100`
- 确保 PC 防火墙放行 `8888` 和 `8080`

## 协议

客户端 → 服务端（一行一条 JSON）：

```json
{"type":"JOIN","name":"玩家"}
{"type":"SCORE","score":120}
{"type":"DEAD","score":120}
```

服务端 → 客户端：

```json
{"type":"WAITING"}
{"type":"WELCOME","player":1}
{"type":"START","player":1,"opponent":"对手"}
{"type":"SCORE","player":2,"score":80}
{"type":"OPPONENT_DEAD","score":80}
{"type":"END","winner":1,"reason":"both_dead","myScore":120,"oppScore":80}
```

`END` 的 `reason` 可能是 `both_dead` 或 `opponent_left`。
