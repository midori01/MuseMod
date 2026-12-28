package com.midori.musemod;

import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.BidiFormatter;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Consumer;

final class NetworkChats {
    private static final String GROUP = "networkChats";
    private static final String MORE = "MuseMod:more";
    private static final Object NONE = new Object();
    private static final int LIMIT = 5;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Map<Object, Long> refreshTimes = new WeakHashMap<>();
    private final Map<Object, Object> decorations = new WeakHashMap<>();
    private final Map<Object, Object> lastTabs = new WeakHashMap<>();
    private final Map<String, Object> icons = new WeakHashMap<>();
    private final Method item = Hooks.method("ncItem");
    private final Method row = Hooks.method("ncRow0");
    private final Method header = Hooks.method("ncHeader");
    private final Method divider = Hooks.method("ncDivider");
    private final Method photo = Hooks.method("ncPhoto");
    private final Method space = Hooks.method("ncSpace");
    private final Method start = Hooks.method("ncStart");
    private final Method end = Hooks.method("ncEnd");
    private final Method changed = Hooks.method("ncChanged");
    private final Method remember = Hooks.method("ncRemember");
    private final Method update = Hooks.method("ncUpdate");
    private final Method string = Hooks.method("ncString");
    private final Method active = Hooks.method("ncActive");
    private final Method available = Hooks.method("ncAvailable");
    private final Method store = Hooks.method("ncStore");
    private final Method loaded = Hooks.method("ncLoaded");
    private final Method observe = Hooks.method("ncObserve");
    private final Method fetch = Hooks.method("ncFetch");
    private final Method refresh = Hooks.method("ncRefresh");
    private final Method next = Hooks.method("ncNext");
    private final Method repository = Hooks.method("ncRepo");
    private final Method detail = Hooks.method("ncDetail");
    private final Method keys = Hooks.method("ncKeys");
    private final Constructor<?> key = Hooks.constructor("ncKey");
    private final Method navigate, current;
    private final Method invoke = row.getParameterTypes()[8].getMethod("invoke");
    private final Field block, tabCount, user, navigator, dismiss, selected, flow, people, cursor;
    private final Field id, name, agent, chat, activity, image, museAvatar, history, sheet, muse, keyChat;
    private final Field session, connection, prefetcher, exception, grouped;
    private final Object context, empty, square, toggle;
    private final ComposePref enabled, expanded;
    private Object boundary;
    private boolean on, showAll, failed;
    private int request;
    private int network, title, someone, more, less;
    private long iconId;

    static void install(ClassLoader loader) {
        Hooks.install(SettingsActivity.KEY_NETWORK_CHATS, GROUP, () -> {
            Hooks.require(GROUP, "composePref", "nav", "tabBar", "materialButtons", "panel");
            new NetworkChats(loader).hook();
        });
    }

    private NetworkChats(ClassLoader loader) throws ReflectiveOperationException {
        block = field(Hooks.findClass(Hooks.targets.getProperty("headerLambda"), loader), "headerBlock");
        Class<?> slot = item.getDeclaringClass();
        tabCount = Hooks.findField(slot, "$tabCount");
        user = Hooks.findField(slot, "$userSession");
        navigator = Hooks.findField(slot, "$navigator");
        Method push = Hooks.method("navigate");
        navigate = navigator.getType().getMethod(push.getName(), push.getParameterTypes());
        Method top = Hooks.method("current");
        current = navigator.getType().getMethod(top.getName(), top.getParameterTypes());
        dismiss = Hooks.findField(slot, "$onDismissRequest");
        selected = Hooks.findField(slot, "$openPanelKey");
        flow = field(store.getReturnType(), "ncFlow");
        people = field(loaded.getReturnType(), "ncPeople");
        cursor = field(loaded.getReturnType(), "ncCursor");
        Class<?> person = keys.getParameterTypes()[0];
        id = field(person, "ncId");
        name = field(person, "ncName");
        agent = field(person, "ncAgent");
        chat = field(person, "ncChat");
        activity = field(person, "ncActivity");
        image = field(person, "ncImage");
        museAvatar = field(person, "ncAvatar");
        history = field(keys.getReturnType(), "ncHistory");
        sheet = field(keys.getReturnType(), "ncSheet");
        muse = field(key.getDeclaringClass(), "ncMuse");
        keyChat = field(key.getDeclaringClass(), "ncKeyChat");
        Class<?> info = Hooks.findClass(Hooks.targets.getProperty("ncInfo"), loader);
        session = field(info, "ncSession");
        connection = field(info, "ncConnection");
        grouped = field(Hooks.findClass(Hooks.targets.getProperty("ncLayout"), loader), "ncGrouped");
        exception = Hooks.findField(Hooks.findClass(Hooks.targets.getProperty("ncFailure"), loader), "exception");
        prefetcher = field(fetch.getDeclaringClass(), "ncPrefetch");
        context = field(Hooks.findClass(Hooks.targets.getProperty("ncContext"), loader), "ncContextField").get(null);
        Object modifier = field(row.getParameterTypes()[1], "ncModifier").get(null);
        square = Hooks.method("ncSquare").invoke(null, modifier, 32f);
        empty = Hooks.method("tabImmutable").invoke(null, Collections.emptyList());
        enabled = new ComposePref(GROUP, loader, () -> MainHook.pref(SettingsActivity.KEY_NETWORK_CHATS, false));
        expanded = new ComposePref(GROUP, loader, () -> showAll);
        toggle = action(() -> {
            showAll = !showAll;
            expanded.refresh();
        });
    }

    private static Field field(Class<?> type, String key) throws NoSuchFieldException {
        return Hooks.findField(type, Hooks.targets.getProperty(key));
    }

    private void hook() throws ReflectiveOperationException {
        Hooks.deoptimize(GROUP, "ncRow");
        Hooks.deoptimize(GROUP, "ncDecoration");
        Hooks.deoptimize(GROUP, "ncCloseCaller");
        Hooks.Callback cancel = new Hooks.Callback() {
            protected void before(Hooks.Param param) {
                if (on) request++;
            }
        };
        Hooks.hook(Hooks.method("ncClose"), cancel);
        Hooks.hook(Hooks.method("ncReset"), cancel);
        Hooks.hook(Hooks.method("panelToggle"), cancel);
        Hooks.hook(Hooks.method("ncIcon"), new Hooks.Callback() {
            protected void before(Hooks.Param param) {
                if (!on) return;
                String token = (String) param.args[2];
                Object picture = icons.get(token);
                if (token != MORE && picture == null) return;
                param.setResult(null);
                try {
                    if (picture == null) space.invoke(null, param.args[0], square, 32f);
                    else photo.invoke(null, param.args[0], null, picture == NONE ? null : picture, 32f, 0, 12, 0L);
                } catch (Throwable t) {
                    fail(t);
                }
            }
        });
        Hooks.hook(divider, new Hooks.Callback() {
            protected void before(Hooks.Param param) {
                // Only the tabs/spaces boundary draws a visible divider inside the measured column.
                if (boundary == null || !(boolean) param.args[4]) return;
                Object slot = boundary;
                boundary = null;
                section(param.args[0], slot);
            }
        });
        Hooks.hook(Hooks.method("ncDecoration0"), new Hooks.Callback() {
            protected void before(Hooks.Param param) {
                if (on && !failed) boundary = decorations.get(param.thisObject);
            }

            protected void after(Hooks.Param param) {
                boundary = null;
            }
        });
        Hooks.hook(item, new Hooks.Callback() {
            private boolean last(Hooks.Param param) {
                return on && !failed && param.args[0].equals(lastTabs.get(param.thisObject));
            }

            protected void before(Hooks.Param param) {
                // Only the no-decoration fallback appends children after the lambda's skip path.
                if (last(param)) param.args[4] = (int) param.args[4] | 1;
            }

            protected void after(Hooks.Param param) {
                if (last(param)) section(param.args[3], param.thisObject);
            }
        });
        Hooks.hook(Hooks.method("ncColumn"), new Hooks.Callback() {
            protected void before(Hooks.Param param) {
                if (failed) return;
                try {
                    on = (boolean) enabled.value();
                    if (!on || !block.getDeclaringClass().isInstance(param.args[16])) return;
                    Object slot = block.get(param.args[16]);
                    if (!item.getDeclaringClass().isInstance(slot)) return;
                    List<?> items = (List<?>) param.args[17];
                    int count = tabCount.getInt(slot);
                    // The two lambdas can restart separately, and the decoration moves with the drop boundary.
                    Object decoration = block.get(param.args[15]);
                    if (count < items.size() && grouped(decoration)) decorations.put(decoration, slot);
                    else if (count > 0) lastTabs.put(slot, items.get(items.size() - 1));
                } catch (Throwable t) {
                    fail(t);
                }
            }
        });
    }

    private boolean grouped(Object decoration) throws IllegalAccessException {
        for (Field captured : decoration.getClass().getDeclaredFields()) {
            captured.setAccessible(true);
            Object value = captured.get(decoration);
            if (grouped.getDeclaringClass().isInstance(value)) return grouped.getBoolean(value);
        }
        throw new IllegalStateException("panel layout");
    }

    private void section(Object composer, Object slot) {
        try {
            Object account = user.get(slot);
            if (!allowed(account)) return;
            Object source = store.invoke(null, account);
            start.invoke(composer, GROUP.hashCode(), source);
            try {
                draw(composer, slot, source, account);
            } finally {
                end.invoke(null, composer, false);
            }
        } catch (Throwable t) {
            fail(t);
        }
    }

    private boolean allowed(Object account) throws ReflectiveOperationException {
        return account == active.invoke(null) && (boolean) available.invoke(null);
    }

    private List<?> connections(Object state) throws IllegalAccessException {
        List<?> list = state == null ? null : (List<?>) people.get(state);
        return list == null ? Collections.emptyList() : list;
    }

    private void strings() throws ReflectiveOperationException {
        Configuration config = new Configuration();
        config.setLocale(Locale.ENGLISH);
        Resources english = Hooks.app().createConfigurationContext(config).getResources();
        for (String value : Hooks.targets.getProperty("ncStrings").split(",")) {
            int res = Integer.parseInt(value);
            CharSequence label = english.getText(res, null);
            if ("Network".equals(label)) network = res;
            if ("Conversation history".equals(label)) title = res;
            if ("Someone".equals(label)) someone = res;
            if ("Show more".equals(label)) more = res;
            if ("Show less".equals(label)) less = res;
        }
        if (network == 0 || title == 0 || someone == 0 || more == 0 || less == 0)
            throw new IllegalStateException("network strings");
    }

    private static final class Chat {
        Object peer, chat, click;
        String text, token;
        Long time;
    }

    private static final class Panel {
        Object slot;
        List<?> list;
        final List<Chat> rows = new ArrayList<>();
    }

    private void draw(Object composer, Object slot, Object source, Object account) throws ReflectiveOperationException {
        // The collected value invalidates this scope. Only the store's checked snapshot belongs to the current account.
        observe.invoke(null, composer, flow.get(source));
        Object state = loaded.invoke(source);
        Object previous = remember.invoke(composer);
        boolean open = !(previous instanceof Panel);
        Panel panel = open ? new Panel() : (Panel) previous;
        if (open) update.invoke(composer, panel);
        panel.slot = slot;
        boolean all = (boolean) expanded.value();
        List<?> list = connections(state);
        Object morePage = state == null ? null : cursor.get(state);
        Object page = all || list.isEmpty() ? morePage : null;
        boolean advance = (boolean) changed.invoke(composer, page);
        if (open || advance && page != null) main.post(() -> load(account, source, open, page));
        if (list.isEmpty()) return;
        if (network == 0) strings();
        if (list != panel.list) {
            BidiFormatter bidi = BidiFormatter.getInstance();
            Map<Object, Chat> old = new HashMap<>();
            for (Chat row : panel.rows) old.put(row.peer, row);
            panel.rows.clear();
            for (Object person : list) {
                Object peer = id.get(person);
                Chat row = old.get(peer);
                if (row == null) {
                    row = new Chat();
                    row.peer = peer;
                    row.click = action(() -> open(panel.slot, account, source, peer));
                }
                row.time = (Long) activity.get(person);
                row.chat = chat.get(person);
                row.text = (String) name.get(person);
                String museName = (String) agent.get(person);
                if (row.text.isEmpty()) row.text = museName;
                else if (!museName.isEmpty() && !museName.equals(row.text))
                    row.text = bidi.unicodeWrap(row.text) + " \u00b7 " + bidi.unicodeWrap(museName);
                Object picture = image.get(person);
                if (picture == null) picture = museAvatar.get(person);
                if (picture == null) picture = NONE;
                if (!picture.equals(icons.get(row.token))) {
                    row.token = "MuseMod:" + ++iconId;
                    icons.put(row.token, picture);
                }
                panel.rows.add(row);
            }
            panel.rows.sort(Comparator.comparing(row -> row.time, Comparator.nullsLast(Comparator.reverseOrder())));
            panel.list = list;
        }
        Object current = selected.get(slot);
        boolean inHistory = key.getDeclaringClass().isInstance(current);
        Object selectedPeer = inHistory ? muse.get(current) : null;
        Object selectedChat = inHistory ? keyChat.get(current) : null;
        String label = string.invoke(null, composer, network) + " \u00b7 " + string.invoke(null, composer, title);
        String fallback = (String) string.invoke(null, composer, someone);
        String expand = panel.rows.size() > LIMIT || morePage != null
            ? (String) string.invoke(null, composer, all ? less : more) : null;
        divider.invoke(null, composer, null, 0, 2, true);
        header.invoke(null, composer, null, label, null, 0, 2, false);
        for (int i = 0; i < panel.rows.size() && (all || i < LIMIT); i++) {
            Chat row = panel.rows.get(i);
            boolean highlight = inHistory && (row.peer.equals(selectedPeer) || selectedChat.equals(row.chat));
            drawRow(composer, row.peer, row.token, row.text.isEmpty() ? fallback : row.text, highlight, row.click);
        }
        if (expand != null) drawRow(composer, MORE, MORE, expand, false, toggle);
    }

    private Object action(Hooks.Installer click) {
        return Proxy.newProxyInstance(invoke.getDeclaringClass().getClassLoader(), new Class<?>[]{invoke.getDeclaringClass()},
            (proxy, m, args) -> {
                switch (m.getName()) {
                    case "invoke":
                        try {
                            click.run();
                        } catch (Throwable t) {
                            Hooks.fail(GROUP, t);
                        }
                        return null;
                    case "equals": return proxy == args[0];
                    case "hashCode": return System.identityHashCode(proxy);
                    default: return "MuseMod";
                }
            });
    }

    private void drawRow(Object composer, Object peer, String icon, String label, boolean selected, Object action)
            throws ReflectiveOperationException {
        start.invoke(composer, GROUP.hashCode(), peer);
        try {
            row.invoke(null, composer, null, null, null, null, icon, null, label, action, null, empty,
                0, 0, 0, 0x6000, false, selected, false, false);
        } finally {
            end.invoke(null, composer, false);
        }
    }

    private void load(Object account, Object source, boolean open, Object page) {
        try {
            if (failed || !(boolean) enabled.value() || !allowed(account)) return;
            Object state = loaded.invoke(source);
            long now = SystemClock.elapsedRealtime();
            if (open && (state == null || now >= refreshTimes.getOrDefault(source, 0L))) {
                if (state == null) fetch.invoke(prefetcher.get(null), account, continuation(null));
                else refresh.invoke(null, source, continuation(null));
                refreshTimes.put(source, now + 300_000L);
            }
            if (page != null && state != null && page.equals(cursor.get(state))
                    && (showAll || connections(state).isEmpty()))
                next.invoke(source, continuation(null));
        } catch (Throwable t) {
            Hooks.fail(GROUP, t);
        }
    }

    private Object find(Object account, Object source, Object peer) throws ReflectiveOperationException {
        if (failed || !(boolean) enabled.value() || !allowed(account)) return null;
        for (Object person : connections(loaded.invoke(source))) {
            if (peer.equals(id.get(person))) return person;
        }
        return null;
    }

    private void open(Object slot, Object account, Object source, Object peer) throws ReflectiveOperationException {
        request++;
        Object person = find(account, source, peer);
        if (person == null) return;
        Object targets = keys.invoke(null, person);
        Object destination = history.get(targets);
        if (destination != null) {
            push(slot, destination);
            return;
        }
        int pending = request;
        Object nav = navigator.get(slot);
        Object top = current.invoke(nav, true);
        Consumer<Object> finish = result -> main.post(() -> {
            try {
                if (pending != request || current.invoke(nav, true) != top || find(account, source, peer) == null) return;
                Object chat = session.getDeclaringClass().isInstance(result) ? session.get(result) : null;
                push(slot, chat == null ? sheet.get(targets) : key.newInstance(peer, chat, connection.get(result), false));
            } catch (Throwable t) {
                Hooks.fail(GROUP, t);
            }
        });
        Object repo = repository.invoke(null, account);
        try {
            Object result = detail.invoke(repo, peer, continuation(finish));
            if (!"COROUTINE_SUSPENDED".equals(String.valueOf(result))) finish.accept(result);
        } catch (InvocationTargetException e) {
            Hooks.log(GROUP + " " + e.getCause());
            finish.accept(null);
        }
    }

    private void push(Object slot, Object destination) throws ReflectiveOperationException {
        invoke.invoke(dismiss.get(slot));
        navigate.invoke(navigator.get(slot), false, destination);
    }

    private Object continuation(Consumer<Object> finish) {
        Class<?> type = fetch.getParameterTypes()[1];
        return Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, m, args) -> {
            switch (m.getName()) {
                case "getContext": return context;
                case "resumeWith":
                    if (exception.getDeclaringClass().isInstance(args[0])) Hooks.log(GROUP + " " + exception.get(args[0]));
                    if (finish != null) finish.accept(args[0]);
                    return null;
                case "equals": return proxy == args[0];
                case "hashCode": return System.identityHashCode(proxy);
                default: return "MuseMod";
            }
        });
    }

    private void fail(Throwable t) {
        failed = true;
        Hooks.fail(GROUP, t);
    }
}
