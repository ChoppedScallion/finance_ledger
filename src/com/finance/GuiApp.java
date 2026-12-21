package com.finance;

import com.finance.ui.swing.LoginFrame;
import com.finance.ui.swing.Services;
import com.finance.ui.swing.Theme;

import javax.swing.*;

/**
 * GUI 版程序入口。
 * 与控制台版 App 并列：同样加锁、加载、装配，只是把 ConsoleMenu 换成 Swing 界面。
 * 运行：java -Dfile.encoding=UTF-8 -cp out com.finance.GuiApp
 */
public class GuiApp {
    public static void main(String[] args) {
        Theme.initLookAndFeel();
        Services services;
        try {
            services = Services.boot();
        } catch (IllegalStateException e) {
            JOptionPane.showMessageDialog(null, "[致命] " + e.getMessage(),
                    "启动失败", JOptionPane.ERROR_MESSAGE);
            return;
        }
        Runtime.getRuntime().addShutdownHook(new Thread(services::shutdown, "ledger-close"));
        SwingUtilities.invokeLater(() -> {
            LoginFrame login = new LoginFrame(services);
            login.setVisible(true);
        });
    }
}
