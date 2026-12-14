@echo off
chcp 65001 >nul
setlocal
set ADB=C:\adb\adb.exe

echo ============================================
echo   紧急关闭扬声器增强（立即恢复原声）
echo ============================================
echo.

if not exist "%ADB%" (
  echo [错误] 没找到 %ADB%
  pause
  exit /b 1
)

echo [1/3] 临时停用 Magisk 看门狗（防止它又把服务拉起来）
"%ADB%" shell "su -c 'if [ -d /data/adb/modules/cappu_speaker_boost ]; then mv /data/adb/modules/cappu_speaker_boost /data/adb/modules/cappu_speaker_boost.off && echo moved || echo mv-failed; else echo already-off; fi'"

echo [2/3] 停止增强服务并杀进程
"%ADB%" shell "su -c 'am force-stop com.cappu.audioprobe'"

echo [3/3] 确认进程已退出（没有输出即成功）
"%ADB%" shell "pidof com.cappu.audioprobe"

echo.
echo 完成：增强已关闭，声音恢复原样。
echo 要重新开启，运行「恢复增强.bat」。
echo.
pause