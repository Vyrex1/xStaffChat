@echo off
echo Checking Java and Maven...
java -version
call mvn -version
echo.
echo Building xStaffChat (needs JDK 17 or newer)...
call mvn -B clean package
echo.
echo Done. The jar is in the "target" folder: xStaffChat-1.0.0.jar
pause
