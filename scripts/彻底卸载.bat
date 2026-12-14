@echo off
chcp 65001 >nul
setlocal
set ADB=C:\adb\adb.exe

echo ============================================
echo   彻底卸载（App + Magisk 模块）
echo ============================================
echo.
echo 这一步会删除应用和开机自启模块。
echo 全程没有改动过系统文件，卸载后设备音频完全回到原厂状态。
echo.
set /p GO=确认继续？输入 y 回车：
if /i not "%GO%"=="y" (
  echo 已取消。
  pause
  exit /b 0
)

if not exist "%ADB%" (
  echo [错误] 没找到 %ADB%
  pause
  exit /b 1
)

echo [1/3] 停用并删除 Magisk 模块
"%ADB%" shell "su -c 'am force-stop com.cappu.audioprobe; rm -rf /data/adb/modules/cappu_speaker_boost /data/adb/modules/cappu_speaker_boost.off; rm -f /data/local/tmp/cappu_boost_boot.log; echo module-removed'"

echo [2/3] 把应用移出电池白名单
"%ADB%" shell "dumpsys deviceidle whitelist -com.cappu.audioprobe"

echo [3/3] 卸载应用
"%ADB%" uninstall com.cappu.audioprobe

echo.
echo 完成。建议重启一次，让 Magisk 彻底清掉模块挂载。
echo.
pause