package com.finance.service;

import com.finance.dao.UserDao;
import com.finance.entity.*;
import com.finance.exception.*;
import com.finance.util.*;
import java.util.*;
import java.util.stream.Collectors;

public final class UserService {
    public static final String DEFAULT_PASSWORD = "123456";
    private final UserDao userDao;
    private final UnitOfWork uow;
    private final LoginGuard loginGuard = new LoginGuard();

    public UserService(UserDao userDao,UnitOfWork uow) {
        this.userDao=userDao;
        this.uow=uow;
    }
    public boolean hasAdmin() { return countAdmins()>0; }
    private long countAdmins() {
        return userDao.findAll().stream().filter(u->u.getRole()==Role.ADMIN).count();
    }
    public void logout() { uow.session.logout(); }
    public boolean mustChange() { return uow.session.initial(); }
    public User login(String username,String password) {
        logout();
        if (!hasAdmin()) throw new AuthException("请先创建管理员");
        String name=Objects.toString(username,"").strip();
        long seconds=loginGuard.lockedSecondsLeft(name);
        if (seconds>0) throw new AuthException("账号已锁定，请 "+seconds+" 秒后再试");
        User user=userDao.findByUsername(name).orElse(null);
        if (user==null || !PasswordUtil.matches(password,user.getPasswordHash())) {
            if (loginGuard.recordFailure(name)) throw new AuthException("连续 5 次失败，账号已锁定 30 秒");
            throw new AuthException("用户名或密码错误");
        }
        loginGuard.recordSuccess(name);
        if (PasswordUtil.isLegacy(user.getPasswordHash()))
            user=replace(name,user,PasswordUtil.hash(password),user.getRole(),"升级密码摘要");
        uow.session.login(user,DEFAULT_PASSWORD.equals(password));
        return user;
    }
    public void createFirstAdmin(String name,String password) {
        if (hasAdmin()) throw new BizException("管理员已存在，不能重复初始化");
        create("系统",name,password,Role.ADMIN);
    }
    public User createUserByAdmin(String name,String password,Role role) {
        return create(uow.requireAdmin().getUsername(),name,password,role);
    }
    private User create(String operator,String name,String password,Role role) {
        String key=Objects.toString(name,"").strip();
        if (key.isBlank() || key.matches("(?s).*[\\p{Cntrl}|].*")) throw new BizException("请填写有效用户名，不能含控制字符或竖线");
        if (password==null || password.length()<6 || password.isBlank()) throw new BizException("密码至少 6 位");
        if (userDao.findByUsername(key).isPresent()) throw new BizException("用户名已存在");
        for (Order o:uow.store.getOrders().values())
            if (o.handler.equals(key) || o.events.stream().anyMatch(e->key.equals(e.actor)))
                throw new BizException("该用户名已用于历史订单，请换一个");
        User user=new User(IdGenerator.newId("U"),key,PasswordUtil.hash(password),role);
        uow.commitOrRollback(operator,"创建成员 "+key+" "+role,()->userDao.save(user),()->userDao.remove(user.getId()));
        return user;
    }
    private User replace(String operator,User old,String hash,Role role,String action) {
        User updated=new User(old.getId(),old.getUsername(),hash,role,old.getCreatedAt());
        uow.commitOrRollback(operator,action+" "+old.getId(),()->userDao.save(updated),()->userDao.save(old));
        return updated;
    }
    public void changePassword(String previous,String next) {
        User me=uow.identity();
        if (!PasswordUtil.matches(previous,me.getPasswordHash())) throw new BizException("原密码不正确");
        if (next==null || next.length()<6 || next.isBlank()) throw new BizException("新密码至少 6 位");
        if (DEFAULT_PASSWORD.equals(next)) throw new BizException("新密码不能是初始密码");
        User changed=replace(me.getUsername(),me,PasswordUtil.hash(next),me.getRole(),"修改密码");
        uow.session.login(changed,false);
    }
    private User other(String id) {
        User me=uow.requireAdmin();
        if (me.getId().equals(id)) throw new BizException("不能对自己的账号进行此操作");
        return userDao.findById(id).orElseThrow(()->new BizException("成员不存在"));
    }
    private void protect(User u) {
        if (u.getRole()==Role.ADMIN && countAdmins()<=1) throw new BizException("至少保留一名管理员");
        if (uow.store.getOrders().values().stream().anyMatch(o->u.getId().equals(o.handlerId) && !o.status.terminal()))
            throw new BizException("该处理员还有未结订单，请先完成订单，或由管理员结单、取消。");
    }
    public void changeRole(String id,Role role) {
        User u=other(id);
        if (u.getRole()==role) return;
        protect(u);
        replace(uow.requireAdmin().getUsername(),u,u.getPasswordHash(),role,"更改角色为 "+role);
    }
    public void resetPassword(String id) {
        User u=other(id);
        replace(uow.requireAdmin().getUsername(),u,PasswordUtil.hash(DEFAULT_PASSWORD),u.getRole(),"重置密码");
    }
    public void deleteUser(String id) {
        User u=other(id);
        protect(u);
        uow.commitOrRollback(uow.requireAdmin().getUsername(),"删除成员 "+id,()->userDao.remove(id),()->userDao.save(u));
    }
    public List<User> searchUsers(String keyword) { return searchUsers(keyword,null); }
    public List<User> searchUsers(String keyword,Boolean byId) {
        uow.requireAdmin();
        String key=Objects.toString(keyword,"").strip().toLowerCase(Locale.ROOT);
        return userDao.findAll().stream().filter(u->key.isEmpty()
                || (!Boolean.FALSE.equals(byId) && u.getId().equalsIgnoreCase(key))
                || (!Boolean.TRUE.equals(byId) && u.getUsername().toLowerCase(Locale.ROOT).contains(key)))
                .collect(Collectors.toList());
    }
}
