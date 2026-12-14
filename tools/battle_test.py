# -*- coding: utf-8 -*-
"""AircraftWar 联机协议测试工具（无需手机，直接打 TCP 8888）。

两种用法
--------
1) 自检（两个模拟玩家，跑完整流程并断言）
       python tools/battle_test.py --selftest

2) 假对手（配合真机/模拟器上的 App 用）
       python tools/battle_test.py --fake-opponent
   它会以“玩家”身份连上服务端并在队列里等，
   你在 App 里点“连接并等待对手”后双方配对成功；
   然后它每 2 秒把自己的分数加 10 并上报，
   让你在手机上看到 HUD 的 OPP 数字实时变化，
   20 秒后它上报“阵亡”，你手机上应显示“对手已阵亡，继续战斗”。

退出码：0 = 全部断言通过；1 = 有失败（便于接 CI）。
"""

import argparse
import json
import socket
import sys
import time

DEFAULT_HOST = "127.0.0.1"
DEFAULT_PORT = 8888


class Client:
    """一条 TCP 长连接，一行一条 JSON。

    注意：不要用 sock.makefile() 读，因为一旦 recv 超时，
    makefile 的缓冲对象会被“毒化”（再读抛 cannot read from timed out object），
    后面就测不下去了。这里自己维护字节缓冲，超时只是返回 None，连接仍可用。
    """

    def __init__(self, host, port, name, timeout=5.0):
        self.name = name
        self.sock = socket.create_connection((host, port), timeout=timeout)
        self.sock.settimeout(timeout)
        self.buf = b""
        self.send({"type": "JOIN", "name": name})

    def send(self, obj):
        line = json.dumps(obj, ensure_ascii=False) + "\n"
        self.sock.sendall(line.encode("utf-8"))

    def recv(self, timeout=5.0):
        """读一条完整报文并解析；超时或对端关闭返回 None。"""
        self.sock.settimeout(timeout)
        while b"\n" not in self.buf:
            try:
                chunk = self.sock.recv(4096)
            except (socket.timeout, TimeoutError):
                return None
            if not chunk:
                return None
            self.buf += chunk
        line, self.buf = self.buf.split(b"\n", 1)
        return json.loads(line.decode("utf-8"))

    def close(self):
        try:
            self.sock.close()
        except Exception:
            pass


def wait_for(client, wanted, timeout=5.0, skip=()):
    """读到 type == wanted 为止，途中把 skip 里的类型丢掉。返回报文或 None。"""
    deadline = time.time() + timeout
    while time.time() < deadline:
        msg = client.recv(timeout=max(0.2, deadline - time.time()))
        if msg is None:
            return None
        if msg.get("type") in skip:
            continue
        if msg.get("type") == wanted:
            return msg
        raise AssertionError("%s 期望 %s，实际收到 %s" % (client.name, wanted, msg))
    return None


# ---------------------------------------------------------------- 自检

class Checker:
    def __init__(self):
        self.failures = []
        self.passed = 0

    def check(self, label, actual, expected):
        ok = actual == expected
        print("  %s %-46s 实际=%r" % ("PASS" if ok else "FAIL", label, actual))
        if ok:
            self.passed += 1
        else:
            self.failures.append("%s：期望 %r，实际 %r" % (label, expected, actual))

    def done(self):
        print("\n%d 项通过，%d 项失败" % (self.passed, len(self.failures)))
        for f in self.failures:
            print("  - " + f)
        return 0 if not self.failures else 1


def selftest(host, port):
    ck = Checker()

    print("[1/3] 配对 + 分数单向转发 + 双方阵亡结算")
    a = Client(host, port, "测试A")
    ck.check("A 收到 WAITING", wait_for(a, "WAITING")["type"], "WAITING")

    b = Client(host, port, "测试B")
    ck.check("A 被分配 player=1", wait_for(a, "WELCOME")["player"], 1)
    ck.check("B 被分配 player=2", wait_for(b, "WELCOME")["player"], 2)
    start_a = wait_for(a, "START")
    ck.check("A 的 START 里对手是 B", start_a["opponent"], "测试B")
    ck.check("B 的 START 里对手是 A", wait_for(b, "START")["opponent"], "测试A")

    a.send({"type": "SCORE", "score": 30})
    got = wait_for(b, "SCORE")
    ck.check("B 收到 A 的分数", (got["player"], got["score"]), (1, 30))

    b.send({"type": "SCORE", "score": 10})
    got = wait_for(a, "SCORE")
    ck.check("A 收到 B 的分数", (got["player"], got["score"]), (2, 10))

    a.send({"type": "DEAD", "score": 120})
    got = wait_for(b, "OPPONENT_DEAD")
    ck.check("B 收到对手阵亡（仍可继续战斗）", got["score"], 120)
    ck.check("A 阵亡后单方不应结算", wait_for(a, "END", timeout=0.8), None)

    b.send({"type": "DEAD", "score": 80})
    # A 会先收到 B 的 OPPONENT_DEAD，再收到 END，所以要跳过前者
    end_a = wait_for(a, "END", skip=("OPPONENT_DEAD",))
    end_b = wait_for(b, "END", skip=("OPPONENT_DEAD",))
    ck.check("A 的 END 胜负", (end_a["winner"], end_a["reason"]), (1, "both_dead"))
    ck.check("A 的 END 分数", (end_a["myScore"], end_a["oppScore"]), (120, 80))
    ck.check("B 的 END 分数（镜面对称）", (end_b["myScore"], end_b["oppScore"]), (80, 120))
    a.close()
    b.close()

    print("[2/3] 对手断线判负")
    c = Client(host, port, "测试C")
    d = Client(host, port, "测试D")
    wait_for(c, "WAITING", skip=("WELCOME",))
    wait_for(c, "WELCOME", skip=())
    wait_for(d, "WELCOME", skip=())
    wait_for(c, "START", skip=())
    wait_for(d, "START", skip=())
    c.close()
    end_d = wait_for(d, "END", timeout=8.0)
    ck.check("D 收到断线结算", (end_d["reason"], end_d["winner"]), ("opponent_left", 2))
    d.close()

    print("[3/3] 同分平局")
    e = Client(host, port, "测试E")
    f = Client(host, port, "测试F")
    wait_for(e, "WAITING", skip=("WELCOME",))
    wait_for(e, "WELCOME", skip=())
    wait_for(f, "WELCOME", skip=())
    wait_for(e, "START", skip=())
    wait_for(f, "START", skip=())
    e.send({"type": "DEAD", "score": 50})
    wait_for(f, "OPPONENT_DEAD", skip=())
    f.send({"type": "DEAD", "score": 50})
    end_e = wait_for(e, "END", skip=("OPPONENT_DEAD",))
    ck.check("同分 winner=0（平局）", end_e["winner"], 0)
    ck.check("平局理由", end_e["reason"], "both_dead")
    e.close()
    f.close()

    return ck.done()


# ---------------------------------------------------------- 假对手

def fake_opponent(host, port, name, rounds, interval):
    """连上服务端当假对手，等真机 App 来配对，然后用假分数刷 HUD。"""
    print("以 %r 身份连接 %s:%d，等待真实客户端进来配对..." % (name, host, port))
    me = Client(host, port, name, timeout=600)
    started = False
    score = 0
    deadline = time.time() + 300
    while time.time() < deadline:
        msg = me.recv(timeout=2.0)
        if msg is not None:
            print("  << %s" % json.dumps(msg, ensure_ascii=False))
            if msg.get("type") == "START":
                started = True
                break
            if msg.get("type") == "END":
                print("对局已结束")
                return 0
    if not started:
        print("超时：没有等到对手。请确认 App 里地址/端口填对，且双方连的是同一个服务端。")
        return 1

    print("配对成功！开始每 %ss 上报一次分数，观察手机 HUD 的 OPP 数字。" % interval)
    for i in range(rounds):
        score += 10
        me.send({"type": "SCORE", "score": score})
        print("  >> SCORE %d" % score)
        time.sleep(interval)

    print("上报 DEAD %d，手机上应显示“对手已阵亡，继续战斗”。" % score)
    me.send({"type": "DEAD", "score": score})

    print("等你的客户端阵亡以触发 END（最多 120 秒，Ctrl+C 退出）...")
    deadline = time.time() + 120
    while time.time() < deadline:
        msg = me.recv(timeout=2.0)
        if msg is None:
            continue
        print("  << %s" % json.dumps(msg, ensure_ascii=False))
        if msg.get("type") == "END":
            print("结算完成。")
            me.close()
            return 0
    me.close()
    return 0


def main():
    parser = argparse.ArgumentParser(description="AircraftWar 联机协议测试")
    parser.add_argument("--host", default=DEFAULT_HOST)
    parser.add_argument("--port", type=int, default=DEFAULT_PORT)
    parser.add_argument("--name", default="假对手")
    parser.add_argument("--selftest", action="store_true", help="两个模拟玩家跑完整流程并断言")
    parser.add_argument("--fake-opponent", action="store_true", help="作为假对手等待真机 App 配对")
    parser.add_argument("--rounds", type=int, default=10, help="假对手上报分数的次数")
    parser.add_argument("--interval", type=float, default=2.0, help="两次上报的间隔秒数")
    args = parser.parse_args()

    if not args.selftest and not args.fake_opponent:
        parser.error("请指定 --selftest 或 --fake-opponent")
    if args.selftest:
        return selftest(args.host, args.port)
    return fake_opponent(args.host, args.port, args.name, args.rounds, args.interval)


if __name__ == "__main__":
    sys.exit(main())
