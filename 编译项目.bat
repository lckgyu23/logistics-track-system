@echo off
rem =============================================
rem  物流轨迹查询系统 - 一键编译
rem  把 src 下全部 .java 编译到 out 目录（目标 Java 8）
rem  注意：新增 java 文件后请把文件名补进下面的编译命令
rem =============================================
cd /d D:\物流管理
if not exist out mkdir out
"D:\JDK21\bin\javac.exe" --release 8 -encoding UTF-8 -cp "lib\mysql-connector-j-8.0.32.jar" -d out src\Main.java src\db\DBUtil.java src\model\Waybill.java src\model\TrackNode.java src\model\LogisticsStatus.java src\dao\WaybillDao.java src\dao\TrackDao.java src\service\WaybillService.java src\service\TrackService.java src\ui\MainFrame.java src\test\ServiceTest.java
if %errorlevel%==0 (echo. & echo 编译成功，class 文件已输出到 out 目录) else (echo. & echo 编译失败，请检查上方错误信息)
pause
