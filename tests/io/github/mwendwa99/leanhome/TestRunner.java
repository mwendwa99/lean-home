package io.github.mwendwa99.leanhome;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.Comparator;

/** Runs every public static test*() method of the classes named in the arguments. */
public final class TestRunner {
    public static void main(String[] args) throws Exception {
        int failed = 0, passed = 0;
        for (String name : args) {
            Class<?> c = Class.forName("io.github.mwendwa99.leanhome." + name);
            Method[] methods = c.getDeclaredMethods();
            Arrays.sort(methods, Comparator.comparing(Method::getName));
            for (Method m : methods) {
                if (!m.getName().startsWith("test") || !Modifier.isStatic(m.getModifiers())) continue;
                try {
                    m.setAccessible(true);
                    m.invoke(null);
                    passed++;
                    System.out.println("PASS " + name + "." + m.getName());
                } catch (InvocationTargetException e) {
                    failed++;
                    System.out.println("FAIL " + name + "." + m.getName() + ": " + e.getCause());
                }
            }
        }
        if (failed > 0) {
            System.out.println(failed + " failed, " + passed + " passed");
            System.exit(1);
        }
        System.out.println(passed + " passed");
        System.out.println("All tests passed");
    }
}
