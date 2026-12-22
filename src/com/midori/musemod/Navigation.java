package com.midori.musemod;

import java.lang.ref.WeakReference;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class Navigation {
    private static final float PANEL_WIDTH = 336;
    // The tabs Muse offers, for the settings page.
    static volatile List<String> tabs;

    // Width of the docked side panel or its rail in dp.
    static volatile float dock;

    private static WeakReference<Object> panel = new WeakReference<>(null), navigator = new WeakReference<>(null);
    private static boolean inBar;
    private static Object source, filtered;
    private static String filter;

    static void install(ClassLoader loader) {
        Hooks.install(SettingsActivity.KEY_HIDE_TABS, "tabBar", () -> {
            Hooks.require("tabBar");
            Method provider = Hooks.method("tabProvider");
            Constructor<?> list = Hooks.constructor("tabList");
            Method immutable = Hooks.method("tabImmutable");
            Field visible = Hooks.findField(list.getDeclaringClass(), Hooks.targets.getProperty("tabVisible"));
            Field limit = Hooks.findField(list.getDeclaringClass(), Hooks.targets.getProperty("tabLimit"));
            ComposePref hidden = new ComposePref("tabBar", loader, () -> MainHook.pref(SettingsActivity.KEY_HIDDEN_TABS, ""));
            Hooks.Callback bars = new Hooks.Callback() {
                protected void before(Hooks.Param param) {
                    inBar = true;
                }

                protected void after(Hooks.Param param) {
                    inBar = false;
                }
            };
            Hooks.hook(Hooks.method("tabBar"), bars);
            if (Hooks.targets.getProperty("rail") != null) Hooks.hook(Hooks.method("rail"), bars);
            // The side panel uses the same provider and keeps all tabs.
            Hooks.hook(provider, new Hooks.Callback() {
                protected void after(Hooks.Param param) throws ReflectiveOperationException {
                    boolean bar = inBar;
                    if (!bar && !(boolean) param.args[3]) return;
                    Object original = param.getResult();
                    inBar = false;
                    String ids = bar ? (String) hidden.value() : null;
                    if (original == source && (!bar || ids.equals(filter))) {
                        if (bar) param.setResult(filtered);
                        return;
                    }
                    List<String> all = new ArrayList<>();
                    List<Object> shown = new ArrayList<>();
                    Set<String> skip = new HashSet<>(Arrays.asList(bar ? ids.split(",") : new String[0]));
                    for (Object tab : (Iterable<?>) visible.get(original)) {
                        String id = (String) tab.getClass().getMethod("getId").invoke(tab);
                        all.add(id);
                        if (!skip.contains(id)) shown.add(tab);
                    }
                    tabs = all;
                    if (!bar) return;
                    source = original;
                    filter = ids;
                    filtered = shown.isEmpty() || shown.size() == ((List<?>) visible.get(original)).size() ? original
                        : list.newInstance(immutable.invoke(null, shown), shown.size(), limit.get(original), true);
                    param.setResult(filtered);
                }
            });
        });

        Hooks.install(SettingsActivity.KEY_HIDE_TABS, "rail", () -> {
            Hooks.require("rail");
            ComposePref hidden = new ComposePref("rail", loader, () -> MainHook.pref(SettingsActivity.KEY_HIDE_TABS, false));
            Hooks.hook(Hooks.constructor("dockLayout"), new Hooks.Callback() {
                protected void before(Hooks.Param param) throws ReflectiveOperationException {
                    // Docked or not, current and target width, width of the rail, content widths while fading, opacity.
                    boolean docked = (boolean) param.args[0];
                    float rail = (float) param.args[3];
                    if (docked && rail > 0 && (boolean) hidden.value()) {
                        param.args[3] = 0f;
                        for (int i : new int[]{1, 2, 4, 5}) {
                            param.args[i] = Math.max(0, ((float) param.args[i] - rail) * PANEL_WIDTH / (PANEL_WIDTH - rail));
                        }
                    }
                    dock = docked ? (float) param.args[1] : 0;
                }
            });
        });

        Hooks.install(SettingsActivity.KEY_HIDE_MENU, "menuButton", () -> {
            Hooks.require("nav", "composePref", "panel");
            hookMenu(loader);
        });
    }

    private static void hookMenu(ClassLoader loader) throws ReflectiveOperationException {
        Constructor<?> create = Hooks.constructor("panel");
        Class<?> type = create.getDeclaringClass();
        Field requests = Hooks.findField(type, Hooks.targets.getProperty("panelRequests"));
        Field requested = Hooks.findField(type, Hooks.targets.getProperty("panelHidden"));
        Field dockState = Hooks.findField(type, Hooks.targets.getProperty("panelDock"));
        Field collapsed = Hooks.findField(type, Hooks.targets.getProperty("panelCollapsed"));
        Field docks = Hooks.findField(create.getParameterTypes()[0], "docksBesidePages");
        Method set = Hooks.method("prefSet");
        Method get = set.getDeclaringClass().getMethod("getValue");
        Class<?> chat = Hooks.findClass("com.facebook.aura.navigation.key.ConversationTabScreenKey", loader);
        Method current = Hooks.method("current");
        ComposePref hidden = new ComposePref("menuButton", loader, () -> MainHook.pref(SettingsActivity.KEY_HIDE_MENU, false));

        // Muse's gesture only opens floating panels. It gets this spare docked panel, so it moves nothing by itself.
        Object spare = null;
        for (Object mode : create.getParameterTypes()[0].getEnumConstants()) {
            if (docks.getBoolean(mode)) spare = create.newInstance(mode);
        }
        if (spare == null) throw new IllegalStateException("docked panel");
        Object still = spare;

        Hooks.hook(create, new Hooks.Callback() {
            protected void after(Hooks.Param param) {
                panel = new WeakReference<>(param.thisObject);
            }
        });
        Hooks.hook(Hooks.constructor("nav"), new Hooks.Callback() {
            protected void after(Hooks.Param param) {
                navigator = new WeakReference<>(param.thisObject);
            }
        });
        Object request = new Object();
        Hooks.hook(Hooks.method("menuButton"), new Hooks.Callback() {
            @SuppressWarnings("unchecked")
            protected void before(Hooks.Param param) throws ReflectiveOperationException {
                Object owner = panel.get(), nav = navigator.get();
                if (owner == null || nav == null) return;
                boolean hide = chat.isInstance(current.invoke(nav, false)) & (boolean) hidden.value();
                Set<Object> all = (Set<Object>) requests.get(owner);
                if (hide ? all.add(request) : all.remove(request)) set.invoke(requested.get(owner), !all.isEmpty());
            }
        });

        // Swipe on the message box to open or close a docked panel, which Muse only does with the button.
        Method gesture = Hooks.method("panelGesture"), input = Hooks.method("panelInput"), toggle = Hooks.method("panelToggle");
        Constructor<?> handler = Hooks.constructor("panelHandler");
        Object[] directions = gesture.getParameterTypes()[1].getEnumConstants();
        Hooks.hook(gesture, new Hooks.Callback() {
            protected void after(Hooks.Param param) throws ReflectiveOperationException {
                Object[] args = param.args;
                Object owner = args[3];
                if (!(boolean) args[6] || !docks.getBoolean(get.invoke(dockState.get(owner))) || !(boolean) hidden.value()) return;
                boolean open = !(boolean) get.invoke(collapsed.get(owner));
                Object direction = open == (args[1] == directions[0]) ? directions[1] : directions[0];
                Object done = Proxy.newProxyInstance(loader, new Class<?>[]{gesture.getParameterTypes()[4]}, (proxy, m, unused) -> {
                    switch (m.getName()) {
                        case "invoke": return toggle.invoke(owner, args[2]);
                        case "equals": return proxy == unused[0];
                        case "hashCode": return System.identityHashCode(proxy);
                        default: return "MuseMod";
                    }
                });
                param.setResult(input.invoke(null, args[0],
                    handler.newInstance(direction, args[5], still, done, args[2]), new Object[]{owner, direction, args[2], args[5]}));
            }
        });
    }
}
