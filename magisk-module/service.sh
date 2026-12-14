#!/system/bin/sh
# v2 看门狗：开机拉起前台服务，并持续巡检
MODDIR=${0%/*}
LOG=/data/local/tmp/cappu_boost_boot.log
PKG=com.cappu.audioprobe
COMP=$PKG/.BoostService

echo "$(date) service.sh start" >> $LOG

# 等待 system boot completed（最多 120 秒）
i=0
while [ $i -lt 60 ]; do
  [ "$(getprop sys.boot_completed)" = "1" ] && break
  sleep 2
  i=$((i+1))
done
sleep 15

# 后台看门狗循环
(
  while true; do
    # 模块被移除则自动退出，避免残留进程
    [ -d /data/adb/modules/cappu_speaker_boost ] || { echo "$(date) module gone, watchdog exit" >> $LOG; exit 0; }

    if pm list packages 2>/dev/null | grep -q "^package:$PKG$"; then
      if ! pidof $PKG >/dev/null 2>&1; then
        echo "$(date) watchdog: process missing, start service" >> $LOG
        am start-foreground-service -n $COMP >> $LOG 2>&1
        sleep 20
      fi
    fi
    sleep 60
  done
) &

echo "$(date) watchdog started" >> $LOG
