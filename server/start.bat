@echo off
cd /d "%~dp0"
set HOST=127.0.0.1
if exist DawnServer.exe (
    DawnServer.exe
) else (
    python -m pip install lupa==2.6
    python -X utf8 server.py
)
pause
