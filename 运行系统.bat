@echo off
rem =============================================
rem  物流轨迹查询系统 - 一键运行
rem  运行前请先用"启动数据库.bat"启动 MySQL
rem =============================================
cd /d D:\物流管理
"D:\JDK21\bin\javaw.exe" -Djava.io.tmpdir=D:\物流管理\_temp -cp "out;lib\mysql-connector-j-8.0.32.jar" Main
