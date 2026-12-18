@echo off
rem Opens the territory PLAN in the Corinthio map editor (http://127.0.0.1:8766). Edits save to src\tools\plans\territory-plan.json,
rem not to the live map-edits.json the game reads. Close this window (or press Ctrl+C) to stop it.
cd /d "%~dp0"
if not defined JAVA_HOME set "JAVA_HOME=%USERPROFILE%\.jdks\jdk-21.0.13+9"
call "%~dp0gradlew.bat" toolsClasses --no-daemon -q
if errorlevel 1 (
  echo Could not build the map tool.
  pause
  exit /b 1
)
"%JAVA_HOME%\bin\java.exe" -Xmx400m -XX:+UseSerialGC -cp build\classes\java\tools dev.saintsandsins.tools.MapServer ^
  src\main\resources\corinthio\corinthio.bin src\tools\map src\tools\plans\territory-plan.json 424 8766
