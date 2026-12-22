package com.finance;

import com.finance.ui.ConsoleMenu;
import com.finance.ui.swing.Services;

public final class App {
    public static void main(String[] args) {
        try (Services services=Services.boot()) {
            new ConsoleMenu(services).start();
        } catch (IllegalStateException e) { System.out.println(e.getMessage()); }
    }
}
