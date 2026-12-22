package com.finance.ui.swing;

import javax.swing.JFrame;
import java.awt.Toolkit;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;

/** 只调整 Windows 原生标题栏的颜色，窗口按钮、拖动和贴靠均由系统处理。 */
final class WindowCaption {
    private static final boolean AVAILABLE = loadLibrary();

    private WindowCaption() {}

    static void install(JFrame frame) {
        if (!AVAILABLE) return;
        frame.addWindowListener(new WindowAdapter() {
            @Override public void windowOpened(WindowEvent event) {
                if (!frame.isDisplayable() || Boolean.TRUE.equals(
                        Toolkit.getDefaultToolkit().getDesktopProperty("win.highContrast.on"))) return;
                apply(frame, Theme.CAPTION.getRGB(), Theme.INK.getRGB());
            }
        });
    }

    private static boolean loadLibrary() {
        if (!System.getProperty("os.name", "").startsWith("Windows")
                || !"amd64".equalsIgnoreCase(System.getProperty("os.arch"))) return false;
        try {
            // 仅从类输出位置定位项目，兼容 out 和 IDEA 的 out/production/模块名。
            var source = WindowCaption.class.getProtectionDomain().getCodeSource();
            if (source == null) return false;
            Path dir = Path.of(source.getLocation().toURI());
            for (int i = 0; i < 3 && dir != null; i++, dir = dir.getParent()) {
                if (!dir.endsWith("out") || dir.getParent() == null) continue;
                Path dll = dir.getParent().resolve("native/windows/ledger-caption-x64.dll");
                if (!Files.isRegularFile(dll)) return false;
                System.load(dll.toString());
                return true;
            }
        } catch (URISyntaxException | IllegalArgumentException | LinkageError | SecurityException ex) {
            System.err.println("使用系统标题栏配色：" + ex.getMessage());
        }
        return false;
    }

    private static native void apply(JFrame frame, int background, int foreground);
}
