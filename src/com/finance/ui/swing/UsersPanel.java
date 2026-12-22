package com.finance.ui.swing;

import javax.swing.*;
import java.awt.*;
import com.finance.entity.*;
import java.time.*;
import java.util.List;
import static com.finance.ui.swing.Theme.*;
import com.finance.service.UserService;

final class UsersPanel extends MainFrame.Page {
    private final UserService users;
    private final User me;
    private final JTextField search=field("");
    private final LedgerTable<User> table=new LedgerTable<>("用户名","成员编号","角色","创建时间");
    private final JLabel count=sub("");
    UsersPanel(Services s,User user) {
        users=s.userService; me=user;
        add(across(title("成员管理"),button("＋ 添加成员",ACCENT,this::create)),BorderLayout.NORTH);
        JPanel p=surface();
        p.add(across(inline(heading("成员列表"),count),inline(sub("用户名或编号"),search,button("搜索",null,this::refresh),
                button("全部",null,()->{search.setText("");refresh();}))),BorderLayout.NORTH);
        search.addActionListener(e->attempt(this,this::refresh));
        p.add(table);
        p.add(across(sub("选择成员后操作"),inline(button("更改角色",null,this::role),
                button("重置密码",null,this::reset),button("删除成员",MINUS,this::removeMember))),BorderLayout.SOUTH);
        JPanel body=panel(new BorderLayout());
        body.add(p,BorderLayout.NORTH);
        add(body);
    }
    private void create() {
        JTextField username=field("");
        JPasswordField pw=password();
        JComboBox<String> role=choices("管理员","接单员","处理员");
        role.setSelectedIndex(1);
        dialog(this,"添加成员",stack(14,block("用户名",username),block("密码（至少 6 位）",pw),block("角色",role)),"确认添加",()->{
            users.createUserByAdmin(username.getText(),new String(pw.getPassword()),Role.values()[role.getSelectedIndex()]);
            search.setText(""); refresh();
        });
    }
    private void role() {
        User u=table.selected();
        JComboBox<String> role=choices("管理员","接单员","处理员");
        role.setSelectedIndex(u.getRole().ordinal());
        dialog(this,"更改角色",block("成员 "+u.getUsername(),role),"确认更改",()->{
            users.changeRole(u.getId(),Role.values()[role.getSelectedIndex()]);
            refresh();
        });
    }
    private void reset() {
        User u=table.selected();
        if(!confirm(this,"将 "+u.getUsername()+" 的密码重置为初始密码？")) return;
        users.resetPassword(u.getId());
        info(this,"已重置为 "+UserService.DEFAULT_PASSWORD+"，下次登录须修改密码");
    }
    private void removeMember() {
        User u=table.selected();
        if(!confirm(this,"确认删除成员 "+u.getUsername()+"？历史订单将保留。")) return;
        users.deleteUser(u.getId());
        refresh();
    }
    void refresh() {
        List<User> matches=users.searchUsers(search.getText());
        count.setText(matches.size()+" 人");
        table.clear();
        table.setPreferredSize(new Dimension(300,36+38*Math.min(12,Math.max(4,matches.size()))));
        revalidate();
        for(User u:matches) table.addRow(u,u.getUsername(),u.getId(),u.getRole().getLabel(),TIME.format(u.getCreatedAt()));
    }
}
