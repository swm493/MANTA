@echo off
node "%~dp0manta_demo_server.cjs" --open
if errorlevel 1 pause
