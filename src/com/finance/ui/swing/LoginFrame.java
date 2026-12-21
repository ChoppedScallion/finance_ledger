package com.finance.ui.swing;

import javax.swing.*;
import java.awt.*;
import com.finance.entity.*;
import java.math.BigDecimal;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.List;
import static com.finance.ui.swing.Theme.*;
import com.finance.exception.BizException;
import com.finance.context.UserContext;

/** 首次设置、登录、注册与初始密码变更使用同一窗口。 */
public final class LoginFrame extends JFrame {
    private enum Mode { SETUP, LOGIN, REGISTER, CHANGE }
    private final Services services;
    private final JPanel shell=surface();
    private final JTextField username=field("");
    private final JPasswordField password=password(), repeat=password(), next=password();
    private User pending;

    public LoginFrame(Services services) {
        super(APP_NAME);
        setIconImages(Artwork.windowIcons());
        WindowCaption.install(this);
        this.services=services;
        JPanel bg=new JPanel(new GridBagLayout()) {
            protected void paintComponent(Graphics g) {
                Graphics2D a=pen(g);
                int w=getWidth(),h=getHeight();
                a.setPaint(new GradientPaint(0,0,new Color(0xE4E5FF),w,h,new Color(0xE3F8FC)));
                a.fillRect(0,0,w,h);
                // 让单色标题栏自然过渡到登录页的斜向渐变。
                a.setPaint(new GradientPaint(0,0,CAPTION,0,88,new Color(CAPTION.getRGB() & 0xFFFFFF,true)));
                a.fillRect(0,0,w,88);
                a.setColor(new Color(111,112,233,46));
                for(int i=0;i<54;i++)
                    a.draw(new java.awt.geom.CubicCurve2D.Double(-10,h*.42+i*6,w*.36,h*1.3-i*6,w*.66,-h*.5+i*7,w+10,h*.44+i*6));
                a.dispose();
            }
        };
        pad(shell,28,36);
        bg.add(shell);
        setContentPane(bg);
        setSize(910,650);
        setMinimumSize(new Dimension(480,570));
        setLocationRelativeTo(null);
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        render(services.userService.hasAdmin()?Mode.LOGIN:Mode.SETUP);
    }
    private void render(Mode m) {
        password.setText(""); next.setText(""); repeat.setText("");
        shell.removeAll();
        JLabel logo=label(APP_NAME,17,INK,true);
        logo.setIcon(Artwork.logo(36));
        logo.setIconTextGap(10);
        String heading=m==Mode.SETUP?"创建管理员":m==Mode.REGISTER?"注册普通账号":m==Mode.CHANGE?"修改初始密码":"登录工作台";
        JLabel subtitle=sub(m==Mode.CHANGE?"请设置至少 6 位的新密码":m==Mode.SETUP?"首次使用，请先设置管理员账号":"公司收支与账户管理");
        JPanel top=stack(8,logo,title(heading),subtitle);
        top.setPreferredSize(new Dimension(322,117));
        shell.add(top,BorderLayout.NORTH);
        JPanel fields=stack(12,m==Mode.CHANGE?block("当前密码",password):block("用户名",username),
                m==Mode.CHANGE?block("新密码",next):block(m==Mode.LOGIN?"密码":"密码（至少 6 位）",password));
        if(m!=Mode.LOGIN) fields=stack(12,fields,block("确认密码",repeat));
        shell.add(fields);
        JButton go=button(m==Mode.LOGIN?"登录":m==Mode.CHANGE?"保存并进入":heading,ACCENT,()->submit(m));
        JButton alt=button(m==Mode.LOGIN?"注册账号":"返回登录",null,()->{pending=null;render(m==Mode.LOGIN?Mode.REGISTER:Mode.LOGIN);});
        shell.add(m==Mode.SETUP?go:stack(8,go,alt),BorderLayout.SOUTH);
        getRootPane().setDefaultButton(go);
        shell.revalidate(); shell.repaint();
        SwingUtilities.invokeLater(()->(m==Mode.CHANGE?password:username).requestFocusInWindow());
    }
    private void submit(Mode m) {
        String pw=new String(password.getPassword());
        if(m==Mode.LOGIN) {
            pending=services.userService.login(username.getText(),pw);
            if(services.userService.isUsingDefaultPassword(pending)){ render(Mode.CHANGE); return; }
        } else {
            String value=m==Mode.CHANGE?new String(next.getPassword()):pw;
            if(!value.equals(new String(repeat.getPassword()))) throw new BizException("两次输入的密码不一致");
            if(m==Mode.CHANGE) {
                UserContext.login(pending);
                try { services.userService.changePassword(pending,pw,value); }
                finally { UserContext.logout(); }
            } else {
                if(m==Mode.SETUP) services.userService.createFirstAdmin(username.getText(),pw);
                else services.userService.register(username.getText(),pw);
                render(Mode.LOGIN);
                info(this,"账号已创建，请登录");
                return;
            }
        }
        password.setText(""); next.setText(""); repeat.setText("");
        new MainFrame(services,pending).setVisible(true);
        dispose();
    }
}
