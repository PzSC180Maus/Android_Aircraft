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
