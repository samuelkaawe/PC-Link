# -*- mode: python ; coding: utf-8 -*-

from PyInstaller.building.api import Analysis, PYZ, EXE, COLLECT
import sys

block_cipher = None

a = Analysis(
    ['main.py'],
    pathex=['.'],
    binaries=[],
    datas=[
        ('shared', 'shared'),
        ('captures', 'captures'),
        ('assets', 'assets'),
    ],
    hiddenimports=[
        'fastapi',
        'uvicorn',
        'websockets',
        'mss',
        'PIL',
        'psutil',
        'pynput',
        'vgamepad',
        'pystray',
        'multipart',
        'starlette',
        'anyio',
        'click',
        'idna',
        'sniffio',
    ],
    hookspath=[],
    runtime_hooks=[],
    excludes=[],
    win_no_prefer_redirects=False,
    win_private_assemblies=False,
    cipher=block_cipher,
    noarchive=False,
)

pyz = PYZ(a.pure, a.zipped_data, cipher=block_cipher)

exe = EXE(
    pyz,
    a.scripts,
    a.binaries,
    a.zipfiles,
    a.datas,
    [],
    name='LAN Link Server',
    debug=False,
    bootloader_ignore_signals=False,
    strip=False,
    upx=True,
    upx_exclude=[],
    runtime_tmpdir=None,
    console=False,
    disable_windowed_traceback=False,
    target_arch=None,
    codesign_identity=None,
    entitlements_file=None,
    icon='assets/icon.ico' if __import__('os').path.exists('assets/icon.ico') else None,
)

coll = COLLECT(
    exe,
    a.binaries,
    a.zipfiles,
    a.datas,
    strip=False,
    upx=True,
    upx_exclude=[],
    name='LAN Link Server',
)
