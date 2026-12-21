@echo off
rem =============================================
rem  启动便携版 MySQL 8.4.10（127.0.0.1:3307）
rem  本窗口保持打开 = 数据库在运行
rem  停止请用"停止数据库.bat"（不要直接关窗口也行，但不推荐）
rem =============================================
"D:\DevTools\MySQL84\mysql-8.4.10-winx64\bin\mysqld.exe" --defaults-file="D:\DevTools\MySQL84\my.ini" --console
pause
