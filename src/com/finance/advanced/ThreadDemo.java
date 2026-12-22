package com.finance.advanced;

/** 演示 start() 与 run() 的区别。 */
public class ThreadDemo {

    public static void main(String[] args) {
        Runnable task = () -> System.out.println("当前线程：" + Thread.currentThread().getName());

        Thread t = new Thread(task, "worker-1");
        t.start();          // 新线程执行 task，输出 worker-1
        task.run();         // 普通方法调用，输出 main
    }
}
