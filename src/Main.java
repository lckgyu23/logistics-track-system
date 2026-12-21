import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import ui.MainFrame;

/**
 * 程序唯一入口。
 *
 * 职责：设置系统外观风格，然后在 Swing 事件分发线程（EDT）中创建并显示主窗口。
 *
 * 运行方式（在项目根目录 D:\物流管理 下）：
 *   java -cp "out;lib/mysql-connector-j-8.0.32.jar" Main
 */
public class Main {

    public static void main(String[] args) {
        // 使用 Windows 系统外观风格；设置失败则退回 Swing 默认风格，不影响功能
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception e) {
            System.out.println("设置系统外观失败，使用默认外观：" + e.getMessage());
        }

        // Swing 界面必须在事件分发线程中创建和显示
        SwingUtilities.invokeLater(() -> new MainFrame().setVisible(true));
    }
}
