package com.midori.musemod;

import android.util.Log;

import java.lang.invoke.MethodType;
import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Properties;

import io.github.libxposed.api.XposedModule;

// Before/after callbacks on top of the API 102 interceptor chain.
final class Hooks {
    private static XposedModule module;
    private static ClassLoader loader;
    static Properties targets;

    private Hooks() {}

    static void init(XposedModule m, ClassLoader cl) {
        loader = cl;
        module = m;
    }

    static void log(String msg) {
        try {
            module.log(Log.INFO, MainHook.TAG, msg);
        } catch (Throwable t) {
            Log.i(MainHook.TAG, msg);
        }
    }

    abstract static class Callback {
        protected void before(Param param) throws Throwable {}
        protected void after(Param param) throws Throwable {}
    }

    static final class Param {
        final Object thisObject;
        final Object[] args;
        private Object result;
        private boolean returnEarly;

        Param(Object thisObject, Object[] args) {
            this.thisObject = thisObject;
            this.args = args;
        }

        Object getResult() {
            return result;
        }

        void setResult(Object result) {
            this.result = result;
            this.returnEarly = true;
        }
    }

    static void hook(Executable executable, Callback callback) {
        executable.setAccessible(true);
        module.hook(executable).intercept(chain -> {
            Param param = new Param(chain.getThisObject(), chain.getArgs().toArray());
            callback.before(param);
            if (!param.returnEarly) {
                param.result = chain.proceed(param.args);
            }
            callback.after(param);
            return param.result;
        });
    }

    static Class<?> findClass(String name, ClassLoader cl) {
        try {
            return Class.forName(name, false, cl);
        } catch (ClassNotFoundException e) {
            throw new NoClassDefFoundError(name);
        }
    }

    static void require(String... groups) {
        for (String group : groups) {
            String error = targets.getProperty("error." + group);
            if (error != null) throw new IllegalStateException(group + ": " + error);
        }
    }

    private static Executable member(String key) throws ReflectiveOperationException {
        String descriptor = targets.getProperty(key);
        int owner = descriptor.indexOf(';');
        int args = descriptor.indexOf('(');
        Class<?> type = findClass(descriptor.substring(1, owner).replace('/', '.'), loader);
        MethodType signature = MethodType.fromMethodDescriptorString(descriptor.substring(args), loader);
        String name = descriptor.substring(owner + 3, args);
        if (name.equals("<init>")) return type.getDeclaredConstructor(signature.parameterArray());
        Method method = type.getDeclaredMethod(name, signature.parameterArray());
        method.setAccessible(true);
        return method;
    }

    static Method method(String key) throws ReflectiveOperationException {
        return (Method) member(key);
    }

    static Constructor<?> constructor(String key) throws ReflectiveOperationException {
        return (Constructor<?>) member(key);
    }

    static Field findField(Class<?> clazz, String name) throws NoSuchFieldException {
        for (Class<?> c = clazz; c != null; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {
            }
        }
        throw new NoSuchFieldException(clazz.getName() + "." + name);
    }

    static Object getStaticObjectField(Class<?> clazz, String name) {
        try {
            return findField(clazz, name).get(null);
        } catch (ReflectiveOperationException e) {
            throw new NoSuchFieldError(clazz.getName() + "." + name);
        }
    }
}
