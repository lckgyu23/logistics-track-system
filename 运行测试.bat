@echo off
rem =============================================
rem  运行 Service 层 16 项真实功能测试
rem  需先启动数据库并执行过 sql\init.sql
rem =============================================
cd /d D:\物流管理
chcp 65001 >nul
"D:\JDK21\bin\java.exe" -Djava.io.tmpdir=D:\物流管理\_temp -Dstdout.encoding=UTF-8 -cp "out;lib\mysql-connector-j-8.0.32.jar" test.ServiceTest
pause
