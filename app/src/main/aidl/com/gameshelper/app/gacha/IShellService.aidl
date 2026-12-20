package com.gameshelper.app.gacha;

/** 运行在 Shizuku/Stellar 特权进程里的命令执行服务。 */
interface IShellService {
    /** 执行一条 shell 命令并返回合并输出（stderr 已重定向）。 */
    String exec(String command);
    /** 退出特权进程。 */
    void destroy();
}
