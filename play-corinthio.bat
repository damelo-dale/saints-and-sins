@echo off
rem Launches Minecraft with the Saints & Sins: Corinthio mod, at the title screen, as the player "Tester"
rem (the name the saves use, so your characters are kept). Close Minecraft and this window closes too.
title Corinthio
cd /d "%~dp0"
if not defined JAVA_HOME set "JAVA_HOME=%USERPROFILE%\.jdks\jdk-21.0.13+9"
tasklist /fi "imagename eq java.exe" /v 2>nul | find /i "Minecraft" >nul
if not errorlevel 1 (
  echo Minecraft is already running. Close it first: this computer has too little memory for two.
  pause
  exit /b 1
)
echo Starting Corinthio... the game window opens in a minute or two.
call "%~dp0gradlew.bat" runClient --no-daemon -q "--args=--username Tester"
if errorlevel 1 (
  echo The game did not start. See the messages above.
  pause
)
