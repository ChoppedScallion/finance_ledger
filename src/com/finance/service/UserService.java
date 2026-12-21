package com.finance.service;

import com.finance.dao.UserDao;
import com.finance.entity.Role;
import com.finance.entity.User;
import com.finance.exception.AuthException;
import com.finance.exception.BizException;
import com.finance.util.IdGenerator;
import com.finance.util.PasswordUtil;

import java.util.List;
import java.util.stream.Collectors;

/** 用户业务：登录、注册、增删用户、改角色、重置密码、检索用户。 */
public class UserService {

    private static final int MIN_PASSWORD_LENGTH = 6;
    /** 管理员重置后的初始密码。 */
    public static final String DEFAULT_PASSWORD = "123456";

    private final UserDao userDao;
    private final UnitOfWork uow;
    private final LoginGuard loginGuard = new LoginGuard();

    public UserService(UserDao userDao, UnitOfWork uow) {
        this.userDao = userDao;
        this.uow = uow;
    }

    /**
     * 登录：校验用户名与密码摘要。
     * 失败时统一提示「用户名或密码错误」，不说明具体是哪一项错，防止有人借此枚举账号。
     * 连续失败 5 次锁定该账号 30 秒（{@link LoginGuard}）。
     */
    public User login(String username, String rawPassword) {
        String name = username == null ? "" : username.trim();
        long lockedLeft = loginGuard.lockedSecondsLeft(name);
        if (lockedLeft > 0) {//账户锁定剩余时间大于0
            throw new AuthException("尝试次数过多，请 " + lockedLeft + " 秒后再试");
        }
        //orElseThrow 的规矩：
        // 盒子里有货，把 User 倒出来，lambda 根本不跑；
        // 盒子是空的，才跑 lambda，lambda 必须返回一个异常，它就直接抛这个异常。
        // 所以这个用户查到了就正常往下验密码，查不到就当场死在「用户名或密码错误」。
        User user = userDao.findByUsername(name)//返回Optional<User> 装User对象的袋子 用来避免直接写 `null` 导致空指针异常。
                .orElseThrow(() -> {
                    loginGuard.recordFailure(name);//记录登录失败
                    return new AuthException("用户名或密码错误");
                });
        if (rawPassword == null || !PasswordUtil.matches(rawPassword, user.getPasswordHash())) {
            if (loginGuard.recordFailure(name)) {//return true 5次及以上失败
                throw new AuthException("连续 5 次失败，账号已锁定 30 秒");
            }
            throw new AuthException("用户名或密码错误");
        }
        if (PasswordUtil.isLegacy(user.getPasswordHash())) {
            String previous = user.getPasswordHash();
            String upgraded = PasswordUtil.hash(rawPassword);
            uow.commitOrRollback("升级密码摘要 " + user.getId(),
                    () -> user.setPasswordHash(upgraded), () -> user.setPasswordHash(previous));
        }
        loginGuard.recordSuccess(name);
        return user;
    }

    /** 自助注册：新用户默认为普通用户。 */
    public User register(String username, String rawPassword) {
        return createUser(username, rawPassword, Role.USER);
    }

    /** 系统里是否已经有管理员（首次启动向导判断用）。 */
    public boolean hasAdmin() {
        return userDao.findAll().stream().anyMatch(u -> u.getRole() == Role.ADMIN);
    }

    /** 首次启动向导专用：创建第一位管理员。 */
    public User createFirstAdmin(String username, String rawPassword) {
        if (hasAdmin()) {
            throw new BizException("管理员已存在，不能重复初始化");
        }
        return createUser(username, rawPassword, Role.ADMIN);
    }

    /** 密码是否还是初始密码 {@link #DEFAULT_PASSWORD}（登录后强制改密判断用）。 */
    public boolean isUsingDefaultPassword(User user) {
        return PasswordUtil.matches(DEFAULT_PASSWORD, user.getPasswordHash());
    }

    /** 管理员新增用户，可指定角色。 */
    public User createUserByAdmin(User operator, String username, String rawPassword, Role role) {
        uow.requireAdmin(operator);
        return createUser(username, rawPassword, role);
    }

    /** 创建用户（落盘由 UnitOfWork 统一负责）。 */
    private User createUser(String username, String rawPassword, Role role) {
        String name = username == null ? "" : username.trim();
        LedgerRules.text(name, true);
        if (name.isEmpty()) {
            throw new BizException("用户名不能为空");
        }
        if (rawPassword == null || rawPassword.length() < MIN_PASSWORD_LENGTH) {
            throw new BizException("密码长度不能少于 " + MIN_PASSWORD_LENGTH + " 位");
        }
        if (userDao.findByUsername(name).isPresent()) {
            throw new BizException("用户名已存在：" + name);
        }
        // 旧单据用用户名标记归属，注销后也不得把旧单据交给同名新用户。
        if (uow.getStore().getBills().values().stream().anyMatch(b -> name.equals(b.getCreatedBy()))) {
            throw new BizException("该用户名关联历史单据，请换一个用户名");
        }
        User user = new User(IdGenerator.newId("U"), name, PasswordUtil.hash(rawPassword), role);
        uow.commitOrRollback("创建用户",
                () -> userDao.save(user),
                () -> userDao.remove(user.getId()));
        return user;
    }

    /** 修改角色（仅管理员）。系统必须至少保留一名管理员。 */
    public void changeRole(User operator, String userId, Role newRole) {
        uow.requireAdmin(operator);
        User target = userDao.findById(userId)
                .orElseThrow(() -> new BizException("用户不存在：" + userId));
        if (target.getRole() == newRole) {
            return;
        }
        if (target.getRole() == Role.ADMIN && countAdmins() <= 1) {
            throw new BizException("系统至少需要保留一名管理员");
        }
        if (operator.getId().equals(userId)) throw new BizException("不能修改自己的管理员角色");
        Role oldRole = target.getRole();
        uow.commitOrRollback("修改角色",
                () -> target.setRole(newRole),
                () -> target.setRole(oldRole));
    }

    /** 删除用户（仅管理员）。不能删除自己，也不能删除最后一名管理员。 */
    public void deleteUser(User operator, String userId) {
        uow.requireAdmin(operator);
        if (operator.getId().equals(userId)) {
            throw new BizException("不能删除当前登录的账号");
        }
        User target = userDao.findById(userId)
                .orElseThrow(() -> new BizException("用户不存在：" + userId));
        if (target.getRole() == Role.ADMIN && countAdmins() <= 1) {
            throw new BizException("系统至少需要保留一名管理员");
        }
        uow.commitOrRollback("删除用户",
                () -> userDao.remove(userId),
                () -> userDao.save(target));
    }

    /** 列出全部用户（仅管理员）。 */
    public List<User> listUsers(User operator) {
        uow.requireAdmin(operator);
        return userDao.findAll();
    }

    /**
     * 管理员重置普通用户密码为 {@link #DEFAULT_PASSWORD}。
     * 只能重置普通用户，管理员密码须本人修改，防止管理员互相锁死。
     */
    public void resetPassword(User operator, String userId) {
        uow.requireAdmin(operator);
        User target = userDao.findById(userId)
                .orElseThrow(() -> new BizException("用户不存在：" + userId));
        if (target.getRole() == Role.ADMIN) {
            throw new BizException("只能重置普通用户的密码，管理员密码请本人修改");
        }
        if (target.getId().equals(operator.getId())) {
            throw new BizException("不能重置自己的密码，请用「修改密码」功能");
        }
        String oldHash = target.getPasswordHash();
        uow.commitOrRollback("重置密码",
                () -> target.setPasswordHash(PasswordUtil.hash(DEFAULT_PASSWORD)),
                () -> target.setPasswordHash(oldHash));
    }

    /**
     * 按 ID 或用户名检索用户（仅管理员）。
     * ID 精确匹配，用户名忽略大小写模糊匹配，两者任一命中即返回。
     */
    public List<User> searchUsers(User operator, String keyword) {
        uow.requireAdmin(operator);
        String kw = keyword == null ? "" : keyword.trim();
        if (kw.isEmpty()) {
            return userDao.findAll();
        }
        String lower = kw.toLowerCase();
        return userDao.findAll().stream()
                .filter(u -> u.getId().equalsIgnoreCase(kw)
                        || u.getUsername().toLowerCase().contains(lower))
                .collect(Collectors.toList());
    }

    /** 控制台明确指定检索方式，GUI 的统一搜索框仍走两参数方法。 */
    public List<User> searchUsers(User operator, String keyword, boolean byId) {
        String kw = keyword == null ? "" : keyword.trim();
        return searchUsers(operator, kw).stream()
                .filter(u -> kw.isEmpty() || (byId ? u.getId().equalsIgnoreCase(kw)
                        : u.getUsername().toLowerCase().contains(kw.toLowerCase())))
                .collect(Collectors.toList());
    }

    /** 修改自己的密码。 */
    public void changePassword(User operator, String oldRaw, String newRaw) {
        uow.requireMember(operator);
        User target = userDao.findById(operator.getId())
                .orElseThrow(() -> new BizException("用户不存在：" + operator.getId()));
        if (oldRaw == null || !PasswordUtil.matches(oldRaw, target.getPasswordHash())) {
            throw new BizException("原密码不正确");
        }
        validateNewPassword(newRaw);
        String oldHash = target.getPasswordHash();//获取当前密码的哈希值(密文)
        uow.commitOrRollback("修改密码",
                () -> target.setPasswordHash(PasswordUtil.hash(newRaw)),//设置加盐密码到库
                () -> target.setPasswordHash(oldHash));//回滚修改密码操作
    }

    private void validateNewPassword(String newRaw) {
        if (newRaw == null || newRaw.length() < MIN_PASSWORD_LENGTH) {
            throw new BizException("新密码长度不能少于 " + MIN_PASSWORD_LENGTH + " 位");
        }
        if (DEFAULT_PASSWORD.equals(newRaw)) {
            throw new BizException("新密码不能是初始密码 " + DEFAULT_PASSWORD + "，请换一个");
        }
    }

    /** Stream 计数：统计管理员数量。 */
    private long countAdmins() {
        return userDao.findAll().stream()
                .filter(u -> u.getRole() == Role.ADMIN)
                .count();
    }
}
