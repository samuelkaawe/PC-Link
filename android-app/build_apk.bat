@echo off
cd /d %~dp0

echo ========================================
echo  LAN Link Companion - Build do APK Android
echo ========================================

if not exist "gradlew.bat" (
    echo Gerando Gradle Wrapper...
    gradle wrapper --gradle-version 8.2
)

echo Sincronizando e compilando o projeto...
call gradlew.bat :app:assembleDebug

if exist "app\build\outputs\apk\debug\app-debug.apk" (
    echo ========================================
    echo  APK gerado com sucesso!
    echo  Caminho: app\build\outputs\apk\debug\app-debug.apk
    echo ========================================
) else (
    echo ERRO: APK nao foi gerado. Verifique os logs acima.
)

pause
