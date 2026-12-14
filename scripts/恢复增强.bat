@echo off
chcp 65001 >nul
setlocal
set ADB=C:\adb\adb.exe

echo ============================================
echo   恢复扬声器增强
echo ============================================
echo.

if not exist "%ADB%" (
  echo [错误] 没找到 %ADB%
  pause
  exit /b 1
)

echo [1/3] 恢复 Magisk 看门狗模块目录
"%ADB%" shell "su -c 'if [ -d /data/adb/modules/cappu_speaker_boost.off ]; then mv /data/adb/modules/cappu_speaker_boost.off /data/adb/modules/cappu_speaker_boost && echo restored || echo restore-failed; else echo already-on; fi'"

echo [2/3] 拉起增强服务
"%ADB%" shell "su -c 'am start-foreground-service -n com.cappu.audioprobe/.BoostService'"

echo [3/3] 确认进程
timeout /t 3 >nul
"%ADB%" shell "pidof com.cappu.audioprobe"

echo.
echo 完成：增强已恢复（使用上次保存的参数）。
echo.
pause