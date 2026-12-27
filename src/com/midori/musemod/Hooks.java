package com.midori.musemod;

import android.annotation.SuppressLint;
import android.content.Context;
import android.util.Log;

import java.lang.invoke.MethodType;
import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import io.github.libxposed.api.XposedModule;

// Before/after callbacks on top of the API 102 interceptor chain.
final class Hooks {
    private static XposedModule module;
    private static ClassLoader loader;
    static Properties targets;
    static String lookupError;
    private static final List<Entry> entries = new ArrayList<>();

    private Hooks() {}

    static void init(XposedModule m, ClassLoader cl) {
        loader = cl;
        module = m;
    }

    @SuppressLint("PrivateApi")
    static Context app() throws ReflectiveOperationException {
        return (Context) Class.forName("android.app.ActivityThread").getMethod("currentApplication").invoke(null);
    }

    static void log(String msg) {
        try {
            module.log(Log.INFO, MainHook.TAG, msg);
        } catch (Throwable t) {
            Log.i(MainHook.TAG, msg);
        }
    }

    interface Installer {
        void run() throws Throwable;
    }

    private static final class Entry {
        final String feature, name;
        String error;

        Entry(String feature, String name) {
            this.feature = feature;
            this.name = name;
        }
    }

    static void install(String feature, String name, Installer body) {
        synchronized (entries) {
            entries.add(new Entry(feature, name));
        }
        try {
            body.run();
        } catch (Throwable t) {
            fail(name, t);
        }
    }

    static void fail(String name, Throwable t) {
        log(name + " unavailable: " + t);
        synchronized (entries) {
            for (Entry e : entries) {
                if (e.name.equals(name)) e.error = describe(t);
            }
        }
    }

    static String describe(Throwable t) {
        return t instanceof IllegalStateException && t.getMessage() != null ? t.getMessage() : t.toString();
    }

    static JSONArray report() throws JSONException {
        JSONArray list = new JSONArray();
        synchronized (entries) {
            for (Entry e : entries) {
                list.put(new JSONObject().put("feature", e.feature).put("name", e.name).put("error", e.error));
            }
        }
        return list;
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

    static void deoptimize(String name, String prefix) throws ReflectiveOperationException {
        for (int i = 0; targets.getProperty(prefix + i) != null; i++) {
            Executable caller = member(prefix + i);
            if (!module.deoptimize(caller)) fail(name, new IllegalStateException("cannot deoptimize " + caller));
        }
    }

    static Class<?> findClass(String name, ClassLoader cl) {
        try {
            return Class.forName(name, false, cl);
        } catch (ClassNotFoundException e) {
            throw new NoClassDefFoundError(name);
        }
    }

    static void require(String... groups) {
        if (targets == null) throw new IllegalStateException(lookupError);
        for (String group : groups) {
            String error = targets.getProperty("error." + group);
            if (error != null) throw new IllegalStateException(error);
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

    // Edits the first call of inner that each call of outer makes.
    static void hookFirst(Method outer, Method inner, Callback edit) {
        ThreadLocal<Boolean> running = new ThreadLocal<>();
        hook(outer, new Callback() {
            @Override
            protected void before(Param param) {
                running.set(true);
            }

            @Override
            protected void after(Param param) {
                running.remove();
            }
        });
        hook(inner, new Callback() {
            @Override
            protected void before(Param param) throws Throwable {
                if (running.get() == null) return;
                running.remove();
                edit.before(param);
            }
        });
    }
}
