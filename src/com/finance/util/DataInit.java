package com.finance.util;

import com.finance.dao.DataStore;
import com.finance.entity.*;

public final class DataInit {
    private DataInit() {}
    public static DataStore createDemoData() {
        DataStore store = new DataStore();
        for (String name : new String[]{"clerk01","handler01","handler02"}) {
            String id = IdGenerator.newId("U");
            store.getUsers().put(id, new User(id, name, PasswordUtil.hash("123456"),
                    name.startsWith("clerk") ? Role.CLERK : Role.HANDLER));
        }
        return store;
    }
}
