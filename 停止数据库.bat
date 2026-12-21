@echo off
rem  停止便携版 MySQL 8.4.10
"D:\DevTools\MySQL84\mysql-8.4.10-winx64\bin\mysqladmin.exe" -h 127.0.0.1 -P 3307 -u root shutdown
if %errorlevel%==0 (echo 数据库已正常停止) else (echo 停止失败，可能数据库本来就没在运行)
pause
