@echo off
setlocal EnableExtensions EnableDelayedExpansion
cd /d "%~dp0"
set "RESULT=1"
set "APK=%~dp0app\build\outputs\apk\debug\app-debug.apk"
set "ADB="

if defined ANDROID_SDK_ROOT if exist "%ANDROID_SDK_ROOT%\platform-tools\adb.exe" set "ADB=%ANDROID_SDK_ROOT%\platform-tools\adb.exe"
if not defined ADB if defined ANDROID_HOME if exist "%ANDROID_HOME%\platform-tools\adb.exe" set "ADB=%ANDROID_HOME%\platform-tools\adb.exe"
if not defined ADB if exist "%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe" set "ADB=%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe"
if not defined ADB (
    where adb.exe >nul 2>&1
    if not errorlevel 1 set "ADB=adb.exe"
)
if not defined ADB (
    echo ADB was not found. Set ANDROID_SDK_ROOT or add adb.exe to PATH.
    goto finish
)

"%ADB%" start-server >nul
if errorlevel 1 (
    echo Could not start ADB.
    goto finish
)

set "SERIAL="
if not "%~1"=="" (
    set "SERIAL=%~1"
    if /I "!SERIAL:~0,9!"=="emulator-" (
        echo This script installs on a phone, not an emulator.
        goto finish
    )
    "%ADB%" -s "!SERIAL!" get-state 2>nul | findstr /x /c:"device" >nul
    if errorlevel 1 (
        echo Phone !SERIAL! is not ready. Check USB debugging and authorization.
        "%ADB%" devices -l
        goto finish
    )
) else (
    set "PHONE_COUNT=0"
    for /f "skip=1 tokens=1,2" %%A in ('"%ADB%" devices') do (
        if /I "%%B"=="device" (
            set "CANDIDATE=%%A"
            if /I not "!CANDIDATE:~0,9!"=="emulator-" (
                set /a PHONE_COUNT+=1 >nul
                set "SERIAL=%%A"
            )
        )
    )
    if !PHONE_COUNT! EQU 0 (
        echo No authorized phone found. Check the USB cable and allow USB debugging on the phone.
        "%ADB%" devices -l
        goto finish
    )
    if !PHONE_COUNT! GTR 1 (
        echo More than one phone is connected. Run this script with the phone serial as its argument.
        "%ADB%" devices -l
        goto finish
    )
)

echo Phone: !SERIAL!
echo Building debug APK...
call "%~dp0gradlew.bat" :app:assembleDebug
if errorlevel 1 (
    echo Build failed. Nothing was installed.
    goto finish
)
if not exist "%APK%" (
    echo Build finished, but the APK was not found: %APK%
    goto finish
)

echo Installing update on !SERIAL!...
"%ADB%" -s "!SERIAL!" install -r "%APK%"
if errorlevel 1 (
    echo Installation failed. Existing app data was not removed.
    goto finish
)

set "RESULT=0"
echo Update installed successfully.
"%ADB%" -s "!SERIAL!" shell am start -n dev.phoneagent/.MainActivity
if errorlevel 1 echo The app was installed, but could not be opened automatically.

:finish
if not defined PHONE_AGENT_NO_PAUSE pause
exit /b %RESULT%
