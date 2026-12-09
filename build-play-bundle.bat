@echo off
setlocal EnableExtensions
cd /d "%~dp0"
set "RESULT=1"
set "BUNDLE=%~dp0app\build\outputs\bundle\release\app-release.aab"

if not exist "%~dp0keystore.properties" (
    echo Missing keystore.properties. See keystore.properties.example and play-store\RELEASE.md.
    goto finish
)

echo Checking and building signed Sornex Android App Bundle...
call "%~dp0gradlew.bat" --max-workers=2 --no-parallel :app:processDebugManifest :app:testDebugUnitTest :app:lintDebug :app:bundleRelease
if errorlevel 1 (
    echo Release checks or build failed.
    goto finish
)
python "%~dp0tools\check_play_manifest.py"
if errorlevel 1 (
    echo Play manifest check failed.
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
