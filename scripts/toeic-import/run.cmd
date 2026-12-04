@echo off
setlocal
cd /d "%~dp0"
python -I import_toeic.py %*
