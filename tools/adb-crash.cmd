@echo off
REM ExSAMP crash collector (Windows cmd). Usage: tools\adb-crash.cmd
REM Menarik log crash Java + native + log session terakhir ke folder tools\crash-dump\

setlocal
set ADB=C:\AndroidSDK\platform-tools\adb.exe
set PKG=ren.candacandu.id
set OUT=%~dp0crash-dump

if not exist "%ADB%" (
  echo [X] adb tidak ditemukan di %ADB%
  exit /b 1
)

"%ADB%" get-state >nul 2>&1
if errorlevel 1 (
  echo [X] Perangkat tidak terhubung. Aktifkan USB debugging lalu coba lagi.
  exit /b 1
)

if not exist "%OUT%" mkdir "%OUT%"
for /f "tokens=1-6 delims=/:. " %%a in ("%date% %time%") do set STAMP=%%c%%a%%b_%%d%%e%%f
set STAMP=%STAMP: =0%

echo [1/5] Info perangkat...
"%ADB%" shell getprop ro.product.model > "%OUT%\%STAMP%_device.txt" 2>&1
"%ADB%" shell getprop ro.build.version.release >> "%OUT%\%STAMP%_device.txt" 2>&1
"%ADB%" shell getprop ro.product.cpu.abi >> "%OUT%\%STAMP%_device.txt" 2>&1
"%ADB%" shell dumpsys package %PKG% | findstr /C:"versionName" /C:"versionCode" /C:"lastUpdateTime" >> "%OUT%\%STAMP%_device.txt" 2>&1

echo [2/5] Logcat lengkap (buffer saat ini)...
"%ADB%" logcat -d -v threadtime > "%OUT%\%STAMP%_logcat_full.txt" 2>&1

echo [3/5] Ekstrak bagian crash...
findstr /C:"FATAL EXCEPTION" /C:"AndroidRuntime" /C:"Fatal signal" /C:"SIGSEGV" /C:"SIGABRT" /C:"backtrace" /C:"0.3.DL" /C:"ExSAMP Crashed" "%OUT%\%STAMP%_logcat_full.txt" > "%OUT%\%STAMP%_crash.txt"

echo [4/5] File crash internal app...
"%ADB%" shell run-as %PKG% ls /data/data/%PKG%/files 2>nul >nul
"%ADB%" pull /sdcard/Android/data/%PKG%/files/logcat "%OUT%\%STAMP%_applogcat" >nul 2>&1

echo [5/5] Tombstone terbaru (butuh root; dilewati bila gagal)...
"%ADB%" shell "su -c 'ls -t /data/tombstones/tombstone_* 2>/dev/null | head -1'" > "%OUT%\%STAMP%_tombstone_path.txt" 2>&1

echo.
echo Selesai. Hasil ada di: %OUT%
echo File utama untuk dianalisis: %STAMP%_crash.txt
endlocal