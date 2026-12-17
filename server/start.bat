@echo off
cd /d "%~dp0"
set HOST=0.0.0.0
if exist DawnServer.exe (
    DawnServer.exe
) else (
    python -X utf8 server.py
)
pause
