package com.finance.ui.swing;

import com.finance.entity.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import javax.swing.*;

/** 在事件线程中创建实际面板，选择订单、检查列与按钮，并离屏绘制。 */
public final class SwingSmoke {
    private SwingSmoke() {}
    private static void collect(Component c,StringBuilder text) {
        if (c instanceof JLabel) text.append(((JLabel)c).getText());
        if (c instanceof AbstractButton) text.append(((AbstractButton)c).getText());
        if (c instanceof JTable) {
            JTable t=(JTable)c;
            if (t.getRowCount()>0) {
                int row=t.getRowCount()>1 && "订单号".equals(t.getColumnName(0)) ? 1 : 0;
                t.setRowSelectionInterval(row,row);
            }
            for (int i=0;i<t.getColumnCount();i++) text.append(t.getColumnName(i));
            for (int i=0;i<t.getRowCount();i++) for (int j=0;j<t.getColumnCount();j++) text.append(t.getValueAt(i,j));
        }
        if (c instanceof Container) for (Component child:((Container)c).getComponents()) collect(child,text);
    }
    private static void layout(Container c) {
        c.doLayout();
        for (Component child:c.getComponents()) if (child instanceof Container) layout((Container)child);
    }
    public static boolean verify(Services s,User me,String marker,java.nio.file.Path folder) throws Exception {
        boolean admin=me.getRole()==Role.ADMIN;
        StringBuilder text=new StringBuilder();
        SwingUtilities.invokeAndWait(()->{
            Theme.initLookAndFeel();
            java.util.List<MainFrame.Page> pages=new java.util.ArrayList<>();
            pages.add(new DashboardPanel(null,s,me));
            pages.add(new OrdersPanel(s,me));
            pages.add(new SettingsPanel(s,me));
            if (admin) { pages.add(new ReportsPanel(s,me)); pages.add(new UsersPanel(s,me)); }
            for (MainFrame.Page p:pages) {
                p.refresh();
                for (int width:new int[]{900,1260}) {
                    p.setSize(width,Math.max(800,p.getPreferredSize().height));
                    layout(p);
                    collect(p,text);
                    BufferedImage image=new BufferedImage(width,p.getHeight(),BufferedImage.TYPE_INT_RGB);
                    Graphics2D g=image.createGraphics();
                    g.setColor(Theme.BG);
                    g.fillRect(0,0,width,p.getHeight());
                    try { p.printAll(g); } finally { g.dispose(); }
                    if (admin) {
                        try { javax.imageio.ImageIO.write(image,"png",folder.resolve(p.getClass().getSimpleName()+width+".png").toFile()); }
                        catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
                    }
                }
            }
        });
        String output=text.toString();
        return output.contains("最近订单") && output.contains("订单管理")
                && output.contains("登记订单") && output.contains("＋ 登记订单")==(me.getRole()!=Role.HANDLER)
                && output.contains("金额")==admin && output.contains("导出全部 CSV")==admin
                && output.contains(marker)==admin && output.contains("星河设计")
                && output.contains("结单审核")==admin
                && output.contains("订单金额管理")==admin
                && output.contains("添加处理记录")==(me.getRole()!=Role.CLERK);
    }
}
