@echo off
rem Double-click to start Iris voicemail on the connected phone.
title Iris voicemail
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0start-voicemail.ps1" start
echo.
pause
