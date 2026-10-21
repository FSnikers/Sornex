@echo off
setlocal EnableExtensions
cd /d "%~dp0"
set "RESULT=1"
set "BUNDLE=%~dp0app\build\outputs\bundle\release\app-release.aab"

if not exist "%~dp0keystore.properties" (
    echo Missing keystore.properties. See keystore.properties.example and play-store\RELEASE.md.
    goto finish
)

echo Building signed Sornex Android App Bundle...
call "%~dp0gradlew.bat" :app:bundleRelease
if errorlevel 1 (
    echo Release build failed.
    goto finish
)
if not exist "%BUNDLE%" (
    echo Build finished, but the bundle was not found: %BUNDLE%
    goto finish
)

set "RESULT=0"
echo Signed bundle: %BUNDLE%
echo Keep the upload keystore and its password backed up securely.

:finish
if not defined PHONE_AGENT_NO_PAUSE pause
exit /b %RESULT%
