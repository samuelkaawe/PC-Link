@echo off
cd /d %~dp0

echo ========================================
echo  LAN Link Companion - Build do Servidor
echo ========================================

if not exist ".venv" (
    echo Criando ambiente virtual...
    python -m venv .venv
)

call .venv\Scripts\Activate.ps1 || call .venv\Scripts\activate.bat

echo Instalando dependencias...
pip install -r requirements.txt
pip install pyinstaller

echo Gerando executavel com PyInstaller...
pyinstaller --clean --noconfirm pyinstaller.spec

echo ========================================
echo  Build concluido!
echo  Executavel em: dist\LAN Link Server.exe
echo ========================================
pause
