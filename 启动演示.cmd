@echo off
cd /d "%~dp0"
set "CMS_JAR=editorial-cms-1.0.0.jar"
if not exist "%CMS_JAR%" set "CMS_JAR=target\editorial-cms-1.0.0.jar"
if not exist "%CMS_JAR%" (
  echo Build the project with mvn clean package first.
  pause
  exit /b 1
)
java "-Dfile.encoding=UTF-8" -jar "%CMS_JAR%"
pause

