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
import com.finance.service.Permissions;
import com.finance.util.CsvExporter;
import java.io.IOException;
import java.nio.file.Path;

final class SettingsPanel extends MainFrame.Page {
    private final Services s;
    private final User me;
    private final JPasswordField old=password(),fresh=password(),again=password();
    SettingsPanel(Services services,User user) {
        s=services;me=user;
        JPanel identity=Artwork.banner();
        identity.add(stack(6,label(me.getUsername(),20,PAPER,true),label(me.getRole().getLabel()+"   /   "+me.getId(),13,PAPER,false)));
        JPanel security=surface();
        security.add(heading("修改密码"),BorderLayout.NORTH);
        security.add(stack(14,block("原密码",old),block("新密码（至少 6 位）",fresh),block("再次输入新密码",again)));
        security.add(across(new JLabel(),button("保存密码",ACCENT,this::change)),BorderLayout.SOUTH);
        JPanel info=surface();
        info.add(heading("账本信息"),BorderLayout.NORTH);
        JPanel meta=stack(14,sub("账号创建时间    "+TIME.format(me.getCreatedAt())),sub("数据保存在本机，每 5 分钟检查备份"),
                sub("当前 Java 版本    "+System.getProperty("java.version")));
        JPanel details=panel(new BorderLayout());
        details.add(meta,BorderLayout.NORTH);
        info.add(details);
        if(me.getRole()==Role.ADMIN) info.add(across(sub("含已作废单据"),button("导出全部 CSV",null,this::export)),BorderLayout.SOUTH);
        add(stack(16,title("个人设置"),identity,row(security,info)),BorderLayout.NORTH);
    }
    private void change() {
        String pw=new String(fresh.getPassword());
        if(!pw.equals(new String(again.getPassword()))) throw new BizException("两次新密码不一致");
        s.userService.changePassword(me,new String(old.getPassword()),pw);
        refresh(); info(this,"密码已更新");
    }
    private void export() {
        Permissions.requireAdmin(me);
        Path file=Path.of("export","bills-"+LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS"))+".csv");
        try {
            CsvExporter.export(file,s.billService.query(me,LocalDate.MIN,LocalDate.MAX,null));
            info(this,"单据已导出至\n"+file.toAbsolutePath());
        } catch(IOException e) { throw new BizException("导出失败，"+e.getMessage()); }
    }
    void refresh() { old.setText("");fresh.setText("");again.setText(""); }
}
