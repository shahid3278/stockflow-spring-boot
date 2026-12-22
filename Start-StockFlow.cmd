@echo off
cd /d "%~dp0"
if not exist "target\stockflow-1.0.0.jar" (
  call mvn -B verify
  if errorlevel 1 goto failure
)
echo After startup, open http://127.0.0.1:8081/
java -jar target\stockflow-1.0.0.jar %*
if errorlevel 1 goto failure
exit /b 0
:failure
echo Check that Java 17+ and Maven 3.9+ are available and port 8081 is free.
pause
exit /b 1
