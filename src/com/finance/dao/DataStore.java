package com.finance.dao;

import com.finance.entity.Account;
import com.finance.entity.Bill;
import com.finance.entity.Category;
import com.finance.entity.User;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 全部业务数据的容器，由 DataFileStorage 读写为可读文本（ledger.txt + bills 文件夹）。
 * 使用 LinkedHashMap：既按编号快速查找（O(1)），又保持插入顺序，便于展示。
 */
public class DataStore {

    private final Map<String, User> users = new LinkedHashMap<>();
    private final Map<String, Account> accounts = new LinkedHashMap<>();
    private final Map<String, Category> categories = new LinkedHashMap<>();
    private final Map<String, Bill> bills = new LinkedHashMap<>();

    private long billSeq = 0L;

    /**
     * transient：运行期的“有未保存修改”标记，不写入文件。
     * 文件里没有这个字段，所以读取时它是默认值 false，符合预期。
     */
    private transient boolean dirty = false;

    public Map<String, User> getUsers() {
        return users;
    }

    public Map<String, Account> getAccounts() {
        return accounts;
    }

    public Map<String, Category> getCategories() {
        return categories;
    }

    public Map<String, Bill> getBills() {
        return bills;
    }

    /** 生成下一个单号：B000001、B000002……（递增序列，便于人工核对）。 */
    public String nextBillId() {
        billSeq++;
        markDirty();
        return String.format("B%06d", billSeq);
    }

    /** 读取数据后恢复单号序列（取当前最大单号）。 */
    public void setBillSeq(long billSeq) {
        this.billSeq = billSeq;
    }

    public long getBillSeq() {
        return billSeq;
    }

    public void markDirty() {
        dirty = true;
    }

    public void clearDirty() {
        dirty = false;
    }

    public boolean isDirty() {
        return dirty;
    }
}
