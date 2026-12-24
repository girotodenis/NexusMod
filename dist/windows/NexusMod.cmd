@echo off
setlocal EnableExtensions

rem Launcher do pacote Windows (equivalente ao AppRun do AppImage).
rem O executavel SFX extrai a aplicacao em %LOCALAPPDATA%\NexusMod\app e
rem chama este script; banco, logs e plugins ficam em %LOCALAPPDATA%\NexusMod.

set "APP_DIR=%~dp0"
if "%APP_DIR:~-1%"=="\" set "APP_DIR=%APP_DIR:~0,-1%"

set "DATA_HOME=%NEXUSMOD_HOME%"
if not defined DATA_HOME (
    if defined LOCALAPPDATA (
        set "DATA_HOME=%LOCALAPPDATA%\NexusMod"
    ) else (
        set "DATA_HOME=%USERPROFILE%\AppData\Local\NexusMod"
    )
)

for %%D in ("db" "logs" "plugins" "staging" "plugin-cache" "plugin-backups") do (
    if not exist "%DATA_HOME%\%%~D" mkdir "%DATA_HOME%\%%~D" 2>nul
)

rem Copia plugins empacotados apenas na primeira execucao; depois o diretorio do usuario manda.
if not exist "%DATA_HOME%\.seeded" (
    if exist "%APP_DIR%\plugins" (
        copy /y "%APP_DIR%\plugins\*.jar" "%DATA_HOME%\plugins\" >nul 2>nul
    )
    type nul >"%DATA_HOME%\.seeded"
)

set "APP_JAR="
for %%F in ("%APP_DIR%\bin\nexusmod-bootstrap-*.jar") do if not defined APP_JAR set "APP_JAR=%%~fF"
if not defined APP_JAR (
    echo JAR principal nao encontrado em "%APP_DIR%\bin" 1>&2
    exit /b 1
)

set "JAVA_EXE=%APP_DIR%\runtime\bin\javaw.exe"
if not exist "%JAVA_EXE%" set "JAVA_EXE=%APP_DIR%\runtime\bin\java.exe"

start "" /D "%DATA_HOME%" "%JAVA_EXE%" ^
    --enable-native-access=ALL-UNNAMED ^
    -Dapp.home="%DATA_HOME%" ^
    -Dfile.encoding=UTF-8 ^
    %NEXUSMOD_JAVA_OPTS% ^
    -jar "%APP_JAR%" %*
endlocal
