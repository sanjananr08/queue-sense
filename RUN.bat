@echo off
where mvn >nul 2>nul
if errorlevel 1 (
  echo Maven is not installed. Install JDK 17+ and Maven 3.8+, then run this file again.
  pause
  exit /b 1
)
call mvn -q clean package -DskipTests
if errorlevel 1 ( pause & exit /b 1 )
echo Open http://localhost:8080  (admin/admin123 or staff/staff123)
java -jar target\queuesense.jar
pause
