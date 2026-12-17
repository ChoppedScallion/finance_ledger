package com.finance.entity;

import com.finance.exception.BizException;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.Objects;

public class User implements Serializable {
    private static final long serialVersionUID = 1L;

    private String id;
    private String username;
    private String passwordHash;   // 只保存摘要，绝不保存明文密码
    private Role role;
    private LocalDateTime createdAt;

    /** 无参构造器：JavaBean 规范需要，序列化与框架反射依赖它。 */
    public User() {
    }

    /** 短构造器：创建时间取当前时间。通过 this(...) 复用全参构造器。 */
    public User(String id, String username, String passwordHash, Role role) {
        this(id, username, passwordHash, role, LocalDateTime.now());
    }

    /** 全参构造器：真正赋值的地方。 */
    public User(String id, String username, String passwordHash, Role role, LocalDateTime createdAt) {
        this.id = id;                       // 主键在业务上不允许修改，因此不提供 setId
        setUsername(username);
        this.passwordHash = passwordHash;
        setRole(role);
        this.createdAt = createdAt;
    }

    public String getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    /** setter 校验：用户名不能为空，并去掉首尾空格。 */
    public void setUsername(String username) {
        if (username == null || username.trim().isEmpty()) {
            throw new BizException("用户名不能为空");
        }
        this.username = username.trim();
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public Role getRole() {
        return role;
    }

    public void setRole(Role role) {
        if (role == null) {
            throw new BizException("角色不能为空");
        }
        this.role = role;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    /** 以 id 判等：同一个用户无论对象引用如何，只要 id 相同就视为同一个。 */
    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof User)) {
            return false;
        }
        User other = (User) o;
        return id != null && id.equals(other.id);
    }

    /** 与 equals 成对：只用 id 计算哈希值。 */
    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }

    @Override
    public String toString() {
        return "User{id=" + id + ", username=" + username + ", role=" + role.getLabel() + "}";
    }
}
