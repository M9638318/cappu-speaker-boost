#!/system/bin/sh
# 卸载时停掉增强服务；看门狗会因模块目录消失而自行退出
am force-stop com.cappu.audioprobe 2>/dev/null
echo "$(date) module uninstalled" >> /data/local/tmp/cappu_boost_boot.log
