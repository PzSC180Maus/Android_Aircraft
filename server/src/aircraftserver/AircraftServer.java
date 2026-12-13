package aircraftserver;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.nio.file.Paths;
import java.util.Enumeration;

/**
 * Entry point: starts the TCP battle server on 8888 and the HTTP cloud
 * leaderboard on 8080. No third-party dependencies.
 */
public final class AircraftServer {
    private AircraftServer() {
    }

    public static void main(String[] args) throws Exception {
        int battlePort = args.length > 0 ? Integer.parseInt(args[0]) : 8888;
        int httpPort = args.length > 1 ? Integer.parseInt(args[1]) : 8080;

        CloudRankStore store = new CloudRankStore(Paths.get("cloud_ranks.tsv"));
        CloudHttpServer.start(httpPort, store);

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

        new BattleServer(battlePort).start();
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
