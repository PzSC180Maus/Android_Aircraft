package aircraftserver;

import java.net.BindException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.nio.file.Paths;
import java.util.Enumeration;

/**
 * Entry point: starts the TCP battle server on 8888 and the HTTP cloud
 * leaderboard on 8080. No third-party dependencies.
 *
 * <p>Usage: {@code AircraftServer [battlePort] [httpPort]}. Ports already used by
 * another program (for example NI Application Web Server occupies 8080 on some
 * machines) are reported with a readable hint instead of a raw stack trace.</p>
 */
public final class AircraftServer {
    private AircraftServer() {
    }

    public static void main(String[] args) throws Exception {
        int battlePort = args.length > 0 ? Integer.parseInt(args[0]) : 8888;
        int httpPort = args.length > 1 ? Integer.parseInt(args[1]) : 8080;

        // 先探测对战端口：否则会先打印"启动成功"横幅、再报端口冲突，容易误导。
        // 只做探测，真正的监听仍在 BattleServer.start() 里，探测后的释放是立即完成的。
        try {
            new ServerSocket(battlePort).close();
        } catch (BindException e) {
            reportPortBusy("对战 TCP", battlePort,
                    "server\\run-server.bat " + nextPort(battlePort) + " " + httpPort,
                    "联机大厅");
            System.exit(1);
            return;
        }

        CloudRankStore store = new CloudRankStore(Paths.get("cloud_ranks.tsv"));
        try {
            CloudHttpServer.start(httpPort, store);
        } catch (BindException e) {
            reportPortBusy("云排行榜 HTTP", httpPort,
                    "server\\run-server.bat " + battlePort + " " + nextPort(httpPort),
                    "云排行榜页面");
            System.exit(1);
            return;
        }

        System.out.println("==============================================");
        System.out.println(" AircraftWar 联机服务端");
        System.out.println(" 对战端口: " + battlePort);
        System.out.println(" 云排行榜: http://127.0.0.1:" + httpPort + "/api/ranks");
        System.out.println(" 模拟器客户端地址: 10.0.2.2");
        System.out.println(" 可用本机地址:");
        for (String ip : localAddresses()) {
            System.out.println("   " + ip + ":" + battlePort + " (对战)");
            System.out.println("   http://" + ip + ":" + httpPort + "/api/ranks (云排行榜)");
        }
        System.out.println("==============================================");

        try {
            new BattleServer(battlePort).start();
        } catch (BindException e) {
            // 兜底：探测与实际监听之间端口被别的进程抢走的极端情况。
            reportPortBusy("对战 TCP", battlePort,
                    "server\\run-server.bat " + nextPort(battlePort) + " " + httpPort,
                    "联机大厅");
            System.exit(1);
        }
    }

    /**
     * 端口被其他程序占用时打印可直接照抄的换端口命令，而不是甩一段堆栈。
     *
     * @param command 换端口后应执行的完整命令（已包含新的端口号）
     * @param page    需要同步修改端口的 App 页面
     */
    private static void reportPortBusy(String service, int busyPort, String command, String page) {
        System.err.println("==============================================");
        System.err.println(" 启动失败：" + service + " 端口 " + busyPort + " 已被其他程序占用。");
        System.err.println(" 查询占用者: netstat -ano | findstr :" + busyPort);
        System.err.println(" 换端口启动: " + command);
        System.err.println(" 然后在 App 的" + page + "填入命令中的新端口。");
        System.err.println("==============================================");
    }

    private static int nextPort(int port) {
        return port < 65535 ? port + 1 : port - 1;
    }

    private static String[] localAddresses() {
        java.util.List<String> result = new java.util.ArrayList<>();
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces.hasMoreElements()) {
                NetworkInterface network = interfaces.nextElement();
                if (!network.isUp() || network.isLoopback()) {
                    continue;
                }
                Enumeration<InetAddress> addresses = network.getInetAddresses();
                while (addresses.hasMoreElements()) {
                    InetAddress address = addresses.nextElement();
                    if (address instanceof Inet4Address && !address.isLoopbackAddress()) {
                        result.add(address.getHostAddress());
                    }
                }
            }
        } catch (Exception ignored) {
        }
        if (result.isEmpty()) {
            result.add("127.0.0.1");
        }
        return result.toArray(new String[0]);
    }
}
