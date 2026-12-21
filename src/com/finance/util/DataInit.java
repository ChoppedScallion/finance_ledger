package com.finance.util;

import com.finance.dao.DataStore;
import com.finance.entity.Account;
import com.finance.entity.Category;
import com.finance.entity.Direction;
import com.finance.entity.Role;
import com.finance.entity.User;

import java.math.BigDecimal;

/**
 * 首次启动时的基础数据：没有 data/users.txt 时调用。
 * 只预置演示普通用户 tom（初始密码 123456，登录后强制改密）；
 * 管理员不预置，由首次启动向导设置（见 ConsoleMenu#setupFirstAdmin）。
 */
public final class DataInit {

    private DataInit() {
    }

    /**
     * 构造演示数据：两张公司银行卡和按收支方向划分的分类。
     */
    public static DataStore createDemoData() {
        DataStore store = new DataStore();

        // 演示账号：普通用户 tom / 123456，首次登录会被强制改密
        store.getUsers().put("U0002", new User("U0002", "tom", PasswordUtil.hash("123456"), Role.USER));

        // 公司银行卡：收支都从这些卡上走，可继续「新增账户」加卡
        store.getAccounts().put("A0001",
                new Account("A0001", "公司基本户", new BigDecimal("50000.00")));
        store.getAccounts().put("A0002",
                new Account("A0002", "公司储蓄卡", new BigDecimal("20000.00")));

        // 分类编号保留历史顺序。
        store.getCategories().put("C0001", new Category("C0001", "合同收入", Direction.INCOME));
        store.getCategories().put("C0002", new Category("C0002", "入股", Direction.INCOME));
        store.getCategories().put("C0003", new Category("C0003", "公司往来", Direction.EXPENSE));
        store.getCategories().put("C0004", new Category("C0004", "工资", Direction.EXPENSE));
        store.getCategories().put("C0005", new Category("C0005", "公费出差", Direction.EXPENSE));
        store.getCategories().put("C0006", new Category("C0006", "日常开销", Direction.EXPENSE));
        store.getCategories().put("C0007", new Category("C0007", "其他收入", Direction.INCOME));
        store.getCategories().put("C0008", new Category("C0008", "其他支出", Direction.EXPENSE));

        return store;
    }
}
