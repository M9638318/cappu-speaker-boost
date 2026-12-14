# 小米平板3 扬声器增强 · 开机自启 + root 看门狗

- 开机完成 15 秒后拉起 `com.cappu.audioprobe/.BoostService`
- 之后每 60 秒检查一次进程，发现被系统回收就重新拉起
- 模块目录被删除时看门狗自动退出，不留残余进程
- 不改动任何系统音频配置文件
- 日志：`/data/local/tmp/cappu_boost_boot.log`
- 撤销：Magisk 里删除/停用本模块后重启
